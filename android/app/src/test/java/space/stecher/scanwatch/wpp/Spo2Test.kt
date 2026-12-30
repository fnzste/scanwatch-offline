package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Spo2
import space.stecher.scanwatch.data.Spo2.Status
import space.stecher.scanwatch.data.Store
import java.util.TimeZone

class Spo2Test {
    private val tz = TimeZone.getTimeZone("Europe/Berlin")

    @Test fun statusThresholdsLikeWithings() {
        assertEquals(Status.NORMAL, Spo2.status(95.0))
        assertEquals(Status.BELOW_AVERAGE, Spo2.status(94.9))
        assertEquals(Status.BELOW_AVERAGE, Spo2.status(90.0))
        assertEquals(Status.LOW, Spo2.status(89.9))
        assertEquals(Status.INCONCLUSIVE, Spo2.status(0.0))
        assertEquals(Status.INCONCLUSIVE, Spo2.status(null))
    }

    @Test fun nightValuesBelongToTheWakeUpDay() {
        val evening = 1762380000L        // 2025-11-05 23:00 Berlin
        val morning = evening + 4 * 3600 // 2025-11-06 03:00
        val days = Spo2.days(emptyList(), listOf(Store.Point(evening, 96.0), Store.Point(morning, 94.0)), tz)
        assertEquals(1, days.size)
        assertEquals(95.0, days.values.single().sleepAvg!!, 1e-9)
    }

    @Test fun awakeAverageIgnoresInconclusiveMeasurements() {
        val t = 1762416000L              // 2025-11-06 09:00
        val d = Spo2.days(listOf(Spo2.Manual(t, 97.0), Spo2.Manual(t + 60, null), Spo2.Manual(t + 120, 95.0)), emptyList(), tz).values.single()
        assertEquals(96.0, d.awakeAvg!!, 1e-9)
        assertEquals(96.0, d.main!!, 1e-9)
    }
}
