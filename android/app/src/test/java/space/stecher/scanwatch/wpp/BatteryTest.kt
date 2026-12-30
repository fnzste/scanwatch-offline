package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Battery
import space.stecher.scanwatch.data.Battery.Reading

class BatteryTest {
    private val h = 3600L
    private fun r(hours: Long, p: Int, state: Int = 1) = Reading(1_000_000 + hours * h, p, state, 3900)

    @Test fun emptyHistory() = assertNull(Battery.analyze(emptyList()))

    @Test fun tooLittleDataGivesNoForecast() {
        val s = Battery.analyze(listOf(r(0, 80), r(2, 80)))!!
        assertNull(s.ratePerDay); assertNull(s.emptyAt); assertFalse(s.chargeSeen)
    }

    @Test fun steadyDischargeForecast() {
        // 100 % → 90 % in 48 h = 5 %/day; 90 % left → 18 days
        val list = (0..48 step 4).map { r(it.toLong(), 100 - it * 10 / 48) }
        val s = Battery.analyze(list)!!
        assertEquals(5.0, s.ratePerDay!!, 0.6)
        assertTrue(s.fromFull)
        val days = (s.emptyAt!! - s.latest.utc) / 86400.0
        assertEquals(18.0, days, 2.5)
    }

    @Test fun phaseStartsAfterLastCharge() {
        val list = listOf(r(0, 40), r(10, 35), r(11, 70), r(12, 100), r(20, 98), r(40, 94))
        val s = Battery.analyze(list)!!
        assertTrue(s.chargeSeen)
        assertEquals(r(12, 100).utc, s.phaseStart)
        assertTrue(s.fromFull)
        assertNotNull(s.ratePerDay)
    }

    @Test fun smallJitterIsNotACharge() {
        val list = listOf(r(0, 90), r(6, 88), r(12, 89), r(18, 86))
        val s = Battery.analyze(list)!!
        assertFalse(s.chargeSeen)
        assertEquals(4, s.phase.size)
    }

    @Test fun chargingStateStopsForecast() {
        val list = listOf(r(0, 90), r(10, 85), r(12, 86, state = 0))
        val s = Battery.analyze(list, chargingState = 0)!!
        assertTrue(s.charging); assertNull(s.emptyAt)
    }

    @Test fun theilSenIgnoresOneOutlier() {
        val base = (0..10).map { r(it * 6L, 100 - it) }
        val withOutlier = base.toMutableList().also { it[5] = r(30, 80) }
        assertEquals(Battery.theilSen(base), Battery.theilSen(withOutlier), 0.2 / h)
    }
}
