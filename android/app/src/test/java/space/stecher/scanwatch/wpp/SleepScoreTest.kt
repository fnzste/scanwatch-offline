package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.SleepScore
import space.stecher.scanwatch.data.SleepScore.Status
import java.util.TimeZone

class SleepScoreTest {
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")
    private fun night(deep: Long, light: Long, rem: Long, wakeUps: Int) =
        Sleep.Night(0, deep + light + rem, light, deep, rem, 0, 0, 0, 0, wakeUps, emptyList())

    @Test fun durationBands() {
        assertEquals(Status.GOOD, SleepScore.duration(8 * 3600).status)
        assertEquals(Status.OK, SleepScore.duration(6 * 3600 + 13 * 60).status)   // 6 h 13 like the screenshot
        assertEquals(Status.BAD, SleepScore.duration(5 * 3600).status)
        assertEquals(100.0, SleepScore.duration(7 * 3600).score, 0.0)
    }

    @Test fun depthAndInterruptions() {
        val n = night(deep = 2 * 3600 + 55 * 60, light = 3 * 3600 + 9 * 60, rem = 9 * 60, wakeUps = 3)
        assertEquals(0.493, SleepScore.recoveryShare(n), 0.001)                   // Withings shows 46 % + 2 % (each floored)
        assertEquals(Status.GOOD, SleepScore.depth(n).status)
        assertEquals(Status.OK, SleepScore.interruptions(3).status)
        assertEquals(Status.BAD, SleepScore.interruptions(5).status)
    }

    @Test fun personalReferences() {
        val hist = listOf(55.0, 56.0, 57.0, 58.0, 60.0)
        assertEquals(Status.GOOD, SleepScore.heartRate(59.0, hist).status)
        assertEquals(Status.OK, SleepScore.heartRate(64.0, hist).status)
        assertNull(SleepScore.hrv(24.0, listOf(30.0)))                           // too few nights
        assertEquals(Status.OK, SleepScore.hrv(24.0, listOf(26.0, 27.0, 28.0, 28.0, 29.0))!!.status)
    }

    @Test fun regularityAcrossMidnight() {
        // bedtimes 23:50, 00:10, 23:55 and wake 06:00 ± 5 min → regular, no midnight jump
        val base = 1793833200L                                                   // 2026-11-05 00:00 CET
        val bed = listOf(base - 600, base + 600 + 86400, base - 300 + 2 * 86400)
        val wake = listOf(base + 6 * 3600, base + 6 * 3600 + 300 + 86400, base + 6 * 3600 - 300 + 2 * 86400)
        assertEquals(Status.GOOD, SleepScore.regularity(bed, wake, berlin)!!.status)
        assertEquals(370, SleepScore.minutesFrom18(base + 600, berlin))          // 00:10 → 6 h 10 after 18:00
    }

    @Test fun indexIsWeightedAndLabelled() {
        val i = SleepScore.index(SleepScore.duration(8 * 3600), SleepScore.Rating(Status.GOOD, 100.0),
            SleepScore.interruptions(0), null, null, null)
        assertEquals(100, i)
        assertTrue(SleepScore.indexLabel(72) == "Durchschnittliche Nacht")
    }
}

class SleepScoreIndicesTest {
    @Test fun avgSortedMatchesFilter() {
        val pts = (0 until 100).map { space.stecher.scanwatch.data.Store.Point(it * 60L, (it % 7 + 50).toDouble()) }
        val ref = pts.filter { it.utc >= 600 && it.utc < 1800 }.map { it.value }.average()
        org.junit.Assert.assertEquals(ref, SleepScore.avgSorted(pts, 600, 1800)!!, 1e-9)
        org.junit.Assert.assertNull(SleepScore.avgSorted(pts, 10_000, 20_000))
    }

    @Test fun indexBands() {
        org.junit.Assert.assertEquals(Status.GOOD, SleepScore.indexStatus(76))
        org.junit.Assert.assertEquals(Status.OK, SleepScore.indexStatus(56))
        org.junit.Assert.assertEquals(Status.BAD, SleepScore.indexStatus(41))
    }
}
