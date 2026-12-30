package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.HeartRate
import space.stecher.scanwatch.data.HeartRate.Zone
import space.stecher.scanwatch.data.Store.Point

class HeartRateTest {
    @Test fun zonesLikeWithings() {
        val z = HeartRate.zones(age = 32, gender = 0)          // 188 max → 94 / 131 / 169
        assertEquals(188, z.max); assertEquals(94, z.moderate); assertEquals(131, z.intense); assertEquals(169, z.peak)
        assertEquals(Zone.LIGHT, z.of(93.9)); assertEquals(Zone.MODERATE, z.of(94.0)); assertEquals(Zone.PEAK, z.of(170.0))
        assertEquals(178, HeartRate.zones(22, 1).max)          // women: 200 − age
    }

    @Test fun timeSplitsAtZoneBoundary() {
        val z = HeartRate.zones(32, 0)
        // 84 → 104 over 60 s crosses 94 exactly in the middle
        val t = HeartRate.timeInZones(listOf(Point(0, 84.0), Point(60, 104.0)), z)
        assertEquals(30 + 0L, t[Zone.LIGHT]); assertEquals(30 + 60L, t[Zone.MODERATE])   // + last sample's 60 s
    }

    @Test fun longGapCountsOnlySampleDuration() {
        val z = HeartRate.zones(32, 0)
        val t = HeartRate.timeInZones(listOf(Point(0, 70.0), Point(3600, 70.0)), z)
        assertEquals(120L, t[Zone.LIGHT])
    }

    @Test fun restingEventsNeedTenQuietMinutes() {
        val hr = listOf(Point(1000, 135.0), Point(1060, 140.0), Point(5000, 136.0))
        val steps = listOf(Point(500, 20.0))                   // walking 8 min before the first spike
        val e = HeartRate.restingEvents(hr, steps, emptyList(), high = true)
        assertEquals(1, e.size)                                // 1000 and 1060 are < 10 min after the steps at 500
        assertEquals(5000L, e[0].start)
    }

    @Test fun sleepBands() {
        assertEquals(HeartRate.SleepBand.NORMAL, HeartRate.sleepBand(59.0))
        assertEquals(HeartRate.SleepBand.OPTIMAL, HeartRate.sleepBand(54.9))
        assertEquals(HeartRate.SleepBand.NOT_OPTIMAL, HeartRate.sleepBand(80.0))
    }
}
