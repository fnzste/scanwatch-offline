package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Activity
import space.stecher.scanwatch.data.Activity.Epoch
import java.util.TimeZone

class ActivityTest {
    private val tz = TimeZone.getTimeZone("Europe/Berlin")

    @Test fun bmrMifflinStJeor() {
        assertEquals(1786.25, Activity.bmr(0, 81.0, 181.0, 32), 1e-9)       // 10·81 + 6.25·181 − 5·32 + 5
        assertEquals(1620.25, Activity.bmr(1, 81.0, 181.0, 32), 1e-9)       // −161 for women
        assertEquals(0.0, Activity.bmr(0, 0.0, 181.0, 32), 0.0)
    }

    @Test fun metClassesLikeWithings() {
        assertEquals(0, Activity.metClass(1.0)); assertEquals(0, Activity.metClass(2.99))
        assertEquals(1, Activity.metClass(3.0)); assertEquals(1, Activity.metClass(6.0)); assertEquals(2, Activity.metClass(6.01))
    }

    @Test fun dayAggregateAndBasal() {
        val day = 1793833200L                                                   // 2026-11-05 00:00 CET
        val es = listOf(Epoch(day + 3600, 600, 500.0, 400.0, 20.0, 2.0),        // soft 10 min
            Epoch(day + 7200, 1200, 2000.0, 1600.0, 90.0, 4.5),                 // moderate 20 min
            Epoch(day + 9000, 300, 800.0, 900.0, 40.0, 7.0))                    // intense 5 min
        val d = Activity.days(es, tz)[day]!!
        assertEquals(3300, d.steps); assertEquals(2900.0, d.distanceM, 1e-9); assertEquals(150.0, d.activeKcal, 1e-9)
        assertEquals(25L, d.activeMinutes)                                     // moderate + intense
        // whole past day: (1440 − 35) min × BMR / 1440
        assertEquals((1440 - 35) * 1786.25 / 1440, Activity.basalKcal(d, 1786.25, day + 3 * 86400, tz), 1e-6)
        // today at 06:00: (360 − 35) min
        assertEquals((360 - 35) * 1786.25 / 1440, Activity.basalKcal(d, 1786.25, day + 6 * 3600, tz), 1e-6)
    }
}
