package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.Sleep.AWAKE
import space.stecher.scanwatch.data.Sleep.DEEP
import space.stecher.scanwatch.data.Sleep.LIGHT
import space.stecher.scanwatch.data.Sleep.REM

class SleepTest {
    /** Builds 1-minute epochs from (level, minutes) runs. */
    private fun night(start: Long, vararg runs: Pair<Int, Int>): List<Sleep.Epoch> {
        var t = start
        return runs.flatMap { (lvl, min) -> List(min) { Sleep.Epoch(t, 60, lvl).also { t += 60 } } }
    }

    @Test fun durationsWakeUpsAndLatencies() {
        val es = night(0, AWAKE to 12, LIGHT to 30, DEEP to 60, AWAKE to 5, REM to 20, LIGHT to 40, AWAKE to 8)
        val n = Sleep.nights(es).single()
        assertEquals(70 * 60L, n.light); assertEquals(60 * 60L, n.deep); assertEquals(20 * 60L, n.rem)
        assertEquals(25 * 60L, n.awake)
        assertEquals(12 * 60L, n.toSleep); assertEquals(8 * 60L, n.toWakeUp)
        assertEquals(1, n.wakeUps)
        assertEquals(150 * 60L, n.asleep)
        assertEquals(12 * 60L, n.sleepStart); assertEquals(n.end - 8 * 60L, n.sleepEnd)
        assertEquals(7, n.segments.size)
    }

    @Test fun gapOverTwoHoursStartsNewNight() {
        val a = night(0, LIGHT to 60)
        val b = night(60 * 60L + 2 * 3600 + 60, DEEP to 30)
        assertEquals(2, Sleep.nights(a + b).size)
        val c = night(60 * 60L + 3600, DEEP to 30)                // 1 h gap → same night
        assertEquals(1, Sleep.nights(a + c).size)
    }

    @Test fun shortOrAwakeOnlyDropped() {
        assertTrue(Sleep.nights(night(0, LIGHT to 5)).isEmpty())  // < 8 min
        assertTrue(Sleep.nights(night(0, AWAKE to 60)).isEmpty())
    }

    @Test fun epochDurationFromWatch() {
        val es = listOf(Sleep.Epoch(0, 600, LIGHT), Sleep.Epoch(600, 300, DEEP))
        val n = Sleep.nights(es).single()
        assertEquals(600L, n.light); assertEquals(300L, n.deep)
    }

    @Test fun overlappingEpochsNotCountedTwice() {
        val es = listOf(Sleep.Epoch(0, 600, LIGHT), Sleep.Epoch(300, 600, LIGHT))
        assertEquals(900L, Sleep.nights(es).single().light)
    }
}
