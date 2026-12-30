package space.stecher.scanwatch.data

/**
 * Sleep nights from the watch's motion epochs – same rules as the Withings app's local
 * track computation (`e35`, LogCategory.SleepTrackComputation):
 *
 *  - an epoch is a SLEEP epoch if it carries WamVasistasSleep; its `level` is the stage
 *    (SleepLevel: 0 awake, 1 light, 2 deep, 3 REM, 4 manual, 5 unspecified)
 *  - epoch length = WamVasistasDuration (s), 60 s if missing
 *  - an epoch belongs to the current night if it starts at most 2 h after the night's end
 *  - awake before the first sleep stage → time to fall asleep; awake after the last one →
 *    time to get up; awake in between counts as a wake-up when sleep resumes
 *  - nights shorter than 8 minutes are dropped
 */
object Sleep {
    const val AWAKE = 0
    const val LIGHT = 1
    const val DEEP = 2
    const val REM = 3
    const val MANUAL = 4
    const val UNSPECIFIED = 5
    private val SLEEPING = setOf(LIGHT, DEEP, REM, MANUAL)
    const val MAX_GAP_S = 2 * 3600L
    const val MIN_NIGHT_S = 8 * 60L

    data class Epoch(val utc: Long, val durationS: Long, val level: Int) {
        val end get() = utc + durationS
    }

    data class Segment(val start: Long, val end: Long, val level: Int)

    data class Night(
        val start: Long, val end: Long,
        val light: Long, val deep: Long, val rem: Long, val unspecified: Long, val awake: Long,
        val toSleep: Long, val toWakeUp: Long, val wakeUps: Int,
        val segments: List<Segment>,
    ) {
        val asleep get() = light + deep + rem + unspecified
        val inBed get() = end - start
        /** First and last sleeping moment. */
        val sleepStart get() = segments.firstOrNull { it.level in SLEEPING || it.level == UNSPECIFIED }?.start ?: start
        val sleepEnd get() = segments.lastOrNull { it.level in SLEEPING || it.level == UNSPECIFIED }?.end ?: end
    }

    fun nights(epochs: List<Epoch>): List<Night> {
        val groups = ArrayList<MutableList<Epoch>>()
        for (e in epochs.sortedBy { it.utc }) {
            val g = groups.lastOrNull()
            if (g == null || e.utc > g.maxOf { it.end } + MAX_GAP_S) groups += mutableListOf(e) else g += e
        }
        return groups.mapNotNull { night(it) }.filter { it.inBed >= MIN_NIGHT_S && it.asleep > 0 }
    }

    private fun night(es: List<Epoch>): Night? {
        if (es.isEmpty()) return null
        var light = 0L; var deep = 0L; var rem = 0L; var unspec = 0L; var awake = 0L
        var toSleep = 0L; var trailingAwake = 0L; var wakeUps = 0
        var sleepStarted = false; var prevAwake = false
        var covered = es.first().utc
        val segs = ArrayList<Segment>()
        for (e in es) {
            // Overlapping epochs only count with the part beyond what is already covered.
            val from = maxOf(e.utc, covered)
            val d = (e.end - from).coerceAtLeast(0)
            covered = maxOf(covered, e.end)
            if (d == 0L) continue
            when (e.level) {
                DEEP -> deep += d
                LIGHT, MANUAL -> light += d
                REM -> rem += d
                UNSPECIFIED -> unspec += d
                AWAKE -> { awake += d; if (!sleepStarted) toSleep += d }
            }
            if (e.level in SLEEPING || e.level == UNSPECIFIED) {
                if (sleepStarted && prevAwake) wakeUps++
                sleepStarted = true; trailingAwake = 0; prevAwake = false
            } else if (e.level == AWAKE) {
                trailingAwake += d; prevAwake = true
            }
            val last = segs.lastOrNull()
            if (last != null && last.level == e.level && last.end >= from) segs[segs.size - 1] = last.copy(end = e.end)
            else segs += Segment(from, e.end, e.level)
        }
        if (!sleepStarted) return null
        return Night(es.first().utc, covered, light, deep, rem, unspec, awake, toSleep, trailingAwake, wakeUps, segs)
    }
}
