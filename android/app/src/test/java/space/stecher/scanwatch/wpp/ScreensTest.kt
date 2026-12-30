package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Screens

class ScreensTest {
    @Test fun idsAreUniqueAndDefaultIsKnown() {
        assertEquals(Screens.ALL.size, Screens.ALL.map { it.id }.toSet().size)
        assertTrue(Screens.DEFAULT.all { id -> Screens.ALL.any { it.id == id } })
    }

    /** Verified on the watch by video: this list shows exactly this order (2026-11-06, FW 3411). */
    @Test fun withingsDefaultOrder() = assertEquals(
        listOf("Herzfrequenz", "Körpertemperatur", "Schritte", "Distanz", "Workout", "EKG", "SpO2", "Atmen", "Uhr", "Einstellungen", "Schlaf"),
        Screens.DEFAULT.map { Screens.byId(it).name })
}
