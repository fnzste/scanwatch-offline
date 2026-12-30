package space.stecher.scanwatch.data

/**
 * Withings workout categories (ids as in the Withings API; confirmed by the app's Health Connect
 * mapping `cyc`). [faceMode] follows WorkoutScreenSetConversation: 2 = pace, 3 = speed, 1 = plain.
 * [healthConnect] is the matching ExerciseSessionRecord type (for a later export).
 */
data class WorkoutType(val id: Long, val name: String, val faceMode: Int = 1, val healthConnect: Int = 0)

object Workouts {
    val ALL = listOf(
        WorkoutType(1, "Gehen", 2, 79),
        WorkoutType(2, "Laufen", 2, 56),
        WorkoutType(3, "Wandern", 1, 37),
        WorkoutType(6, "Radfahren", 3, 8),
        WorkoutType(7, "Schwimmen", 1, 74),
        WorkoutType(306, "Gehen (drinnen)", 1, 79),
        WorkoutType(307, "Laufband", 1, 57),
        WorkoutType(308, "Indoor-Rad", 1, 9),
        WorkoutType(187, "Rudern", 1, 54),
        WorkoutType(18, "Crosstrainer", 1, 25),
        WorkoutType(16, "Krafttraining", 1, 81),
        WorkoutType(17, "Gymnastik", 1, 36),
        WorkoutType(28, "Yoga", 1, 83),
        WorkoutType(19, "Pilates", 1, 48),
        WorkoutType(29, "Tanzen", 1, 16),
        WorkoutType(188, "Zumba", 1, 16),
        WorkoutType(30, "Boxen", 1, 11),
        WorkoutType(33, "Kampfsport", 1, 44),
        WorkoutType(32, "Ringen", 1, 44),
        WorkoutType(31, "Fechten", 1, 27),
        WorkoutType(12, "Tennis", 1, 76),
        WorkoutType(13, "Tischtennis", 1, 75),
        WorkoutType(14, "Squash", 1, 66),
        WorkoutType(15, "Badminton", 1, 2),
        WorkoutType(21, "Fußball", 1, 64),
        WorkoutType(20, "Basketball", 1, 5),
        WorkoutType(24, "Volleyball", 1, 78),
        WorkoutType(192, "Handball", 1, 35),
        WorkoutType(22, "Football", 1, 28),
        WorkoutType(23, "Rugby", 1, 55),
        WorkoutType(191, "Baseball", 1, 4),
        WorkoutType(193, "Hockey", 1, 52),
        WorkoutType(194, "Eishockey", 1, 38),
        WorkoutType(27, "Golf", 1, 32),
        WorkoutType(26, "Reiten", 1, 0),
        WorkoutType(195, "Klettern", 1, 51),
        WorkoutType(34, "Ski", 1, 61),
        WorkoutType(35, "Snowboard", 1, 62),
        WorkoutType(196, "Eislaufen", 1, 39),
        WorkoutType(4, "Inlineskaten", 1, 60),
        WorkoutType(8, "Surfen", 1, 72),
        WorkoutType(9, "Kitesurfen", 1, 72),
        WorkoutType(10, "Windsurfen", 1, 72),
        WorkoutType(25, "Wasserball", 1, 80),
        WorkoutType(36, "Sonstiges", 1, 0),
    )
    private val byId = ALL.associateBy { it.id }
    fun byId(id: Long): WorkoutType = byId[id] ?: WorkoutType(id, "Training $id")
}
