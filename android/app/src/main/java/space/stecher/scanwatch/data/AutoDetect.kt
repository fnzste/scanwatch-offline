package space.stecher.scanwatch.data

/**
 * Automatic activity detection, our own rules.
 *
 * The Withings app classifies the watch's minute data with a native library (`libactirec`) and a per-user
 * model downloaded from the Withings server; the switches per workout type only filter that result
 * (table ActirecCategoryDetection). That model is not available offline, so we classify transparently:
 *  - a minute counts when it is a full motion epoch (≤ 60 s) and either
 *    - cadence ≥ [RUN_CADENCE] steps/min → running, ≥ [WALK_CADENCE] → walking, or
 *    - MET ≥ [OTHER_MET] with fewer steps → other workout (e.g. cycling, strength)
 *  - active minutes separated by at most [MAX_GAP_S] form one session
 *  - a session needs at least [Settings.minMinutes] active minutes; its type is the one with the most minutes
 */
object AutoDetect {
    const val WALK_CADENCE = 60.0
    const val RUN_CADENCE = 130.0
    const val OTHER_MET = 3.0
    const val MAX_GAP_S = 120L

    enum class Kind(val label: String, val workoutId: Long) { WALK("Gehen", 1), RUN("Laufen", 2), OTHER("Sonstiges Training", 36) }

    data class Settings(val enabled: Boolean = true, val kinds: Set<Kind> = Kind.entries.toSet(), val minMinutes: Int = 10)

    data class Session(val kind: Kind, val start: Long, val end: Long, val activeMinutes: Int, val steps: Int,
                       val distanceM: Double, val kcal: Double) {
        val durationS get() = end - start
    }

    fun minuteKind(e: Activity.Epoch): Kind? {
        if (e.durationS <= 0 || e.durationS > 60) return null
        val cadence = e.steps * 60.0 / e.durationS
        return when {
            cadence >= RUN_CADENCE -> Kind.RUN
            cadence >= WALK_CADENCE -> Kind.WALK
            (e.met ?: 0.0) >= OTHER_MET -> Kind.OTHER
            else -> null
        }
    }

    fun detect(epochs: List<Activity.Epoch>, s: Settings = Settings()): List<Session> {
        if (!s.enabled) return emptyList()
        val out = ArrayList<Session>()
        var group = ArrayList<Pair<Activity.Epoch, Kind>>()
        fun flush() {
            if (group.size >= s.minMinutes) {
                val kind = group.groupingBy { it.second }.eachCount().maxBy { it.value }.key
                val es = group.map { it.first }
                if (kind in s.kinds) out += Session(kind, es.first().utc, es.last().let { it.utc + it.durationS }, group.size,
                    es.sumOf { it.steps }.toInt(), es.sumOf { it.distanceM }, es.sumOf { it.kcal })
            }
            group = ArrayList()
        }
        for (e in epochs.sortedBy { it.utc }) {
            val k = minuteKind(e) ?: continue
            val last = group.lastOrNull()?.first
            if (last != null && e.utc - (last.utc + last.durationS) > MAX_GAP_S) flush()
            group += e to k
        }
        flush()
        return out
    }
}
