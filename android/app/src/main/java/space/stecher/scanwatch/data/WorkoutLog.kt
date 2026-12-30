package space.stecher.scanwatch.data

/**
 * All trainings like the Withings list "Alle Workouts":
 *  - started on the watch: the watch marks every minute of a training with VasistasActivityType.activitySubcategory
 *    = workout category id (37 = sleep, ignored; app: VasistasSyncConversation). Consecutive minutes with the same id
 *    (gaps up to [MAX_GAP_S]) form one training.
 *  - detected automatically: our own rules ([AutoDetect]); dropped where they overlap a training from the watch.
 */
object WorkoutLog {
    const val MAX_GAP_S = 5 * 60L
    const val SLEEP_ID = 37

    enum class Source(val label: String) { WATCH("an der Uhr gestartet"), DETECTED("automatisch erkannt") }

    data class Workout(val type: WorkoutType, val start: Long, val end: Long, val source: Source,
                       val steps: Int, val distanceM: Double, val kcal: Double) {
        val durationS get() = end - start
        /** Pace in s/km for walking / running, speed in km/h for cycling (Withings faceMode 2 / 3). */
        val paceSPerKm: Double? get() = if (type.faceMode == 2 && distanceM >= 50) durationS / (distanceM / 1000) else null
        val speedKmh: Double? get() = if (type.faceMode == 3 && distanceM >= 50) distanceM / 1000 / (durationS / 3600.0) else null
    }

    /** [types]: epoch start → activitySubcategory from the stored VasistasActivityType objects. */
    fun fromWatch(epochs: List<Activity.Epoch>, types: Map<Long, Int>): List<Workout> {
        val marked = epochs.filter { (types[it.utc] ?: 0).let { t -> t > 0 && t != SLEEP_ID } }.sortedBy { it.utc }
        val out = ArrayList<Workout>()
        var run = ArrayList<Activity.Epoch>()
        fun flush() {
            if (run.isNotEmpty()) {
                val id = types.getValue(run.first().utc)
                out += Workout(Workouts.byId(id.toLong()), run.first().utc, run.last().let { it.utc + it.durationS }, Source.WATCH,
                    run.sumOf { it.steps }.toInt(), run.sumOf { it.distanceM }, run.sumOf { it.kcal })
            }
            run = ArrayList()
        }
        for (e in marked) {
            val last = run.lastOrNull()
            if (last != null && (types[e.utc] != types[last.utc] || e.utc - (last.utc + last.durationS) > MAX_GAP_S)) flush()
            run += e
        }
        flush()
        return out
    }

    fun fromDetected(s: AutoDetect.Session) =
        Workout(Workouts.byId(s.kind.workoutId), s.start, s.end, Source.DETECTED, s.steps, s.distanceM, s.kcal)

    /** Newest first; detected sessions that overlap a watch training are dropped. */
    fun all(watch: List<Workout>, detected: List<AutoDetect.Session>): List<Workout> =
        (watch + detected.map { fromDetected(it) }.filter { d -> watch.none { w -> d.start < w.end && w.start < d.end } })
            .sortedByDescending { it.start }
}
