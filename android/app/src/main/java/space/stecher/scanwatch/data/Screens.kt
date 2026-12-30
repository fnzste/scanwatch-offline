package space.stecher.scanwatch.data

/**
 * Built-in screens of the ScanWatch 2 (FW 3411). The Withings app gets this catalog from its server, so the
 * firmware numbers (embeddedId) were determined on the watch: lists sent with CMD_SCREEN_LIST_SET and the
 * resulting screens read off a video (2026-11-06). The time/date screen is always first and not part of the list.
 */
data class WatchScreen(val id: Int, val name: String, val note: String? = null)

object Screens {
    val ALL = listOf(
        WatchScreen(4, "Herzfrequenz"),
        WatchScreen(20, "Körpertemperatur", "zeigt bis zur Kalibrierung nur „Kalibrierung“"),
        WatchScreen(1, "Schritte"),
        WatchScreen(2, "Distanz"),
        WatchScreen(3, "Kalorien"),
        WatchScreen(12, "Etagen"),
        WatchScreen(11, "Workout"),
        WatchScreen(9, "EKG"),
        WatchScreen(10, "SpO2"),
        WatchScreen(18, "Atmen"),
        WatchScreen(16, "Uhr", "Wecker, Stoppuhr, Timer"),
        WatchScreen(17, "Einstellungen"),
        WatchScreen(22, "Schlaf"),
        WatchScreen(21, "Zyklusverfolgung", "braucht die Zyklus-Einrichtung, sonst „Aktualisieren Sie …“"),
    )
    /** The Withings default for this watch (as found on the user's watch). */
    val DEFAULT = listOf(4, 20, 1, 2, 11, 9, 10, 18, 16, 17, 22)
    private val byId = ALL.associateBy { it.id }
    fun byId(id: Int) = byId[id] ?: WatchScreen(id, "Bildschirm $id")
}
