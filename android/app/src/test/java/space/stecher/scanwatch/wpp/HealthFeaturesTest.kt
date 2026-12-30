package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.HealthFeatures
import space.stecher.scanwatch.data.HealthFeatures.RespiratoryScan
import java.util.TimeZone

class HealthFeaturesTest {
    private val tz = TimeZone.getTimeZone("Europe/Berlin")
    private val now = 1762768800L                      // 2025-11-10 11:00 Berlin

    @Test fun defaultsSaveBattery() {
        // SpO2 on demand (no tag 5), respiratory scan automatic without a planned night yet (no tag 9)
        assertEquals(listOf(1, 2, 3, 4, 10, 11, 13, 14, 15, 17, 22), HealthFeatures().ids())
    }

    @Test fun everyNightScanIsTag9WithoutWindow() {
        val t = HealthFeatures(respiratoryScan = RespiratoryScan.ALWAYS).tags(tz).single { it.id == 9 }
        assertEquals(0L, t.start); assertEquals(0L, t.end)
        assertFalse(11 in HealthFeatures(respiratoryScan = RespiratoryScan.ALWAYS).ids())
    }

    @Test fun automaticScanSendsOnlyThePlannedNight() {
        val day = Days.start(0, now, tz)
        val t = HealthFeatures(scanNight = day).tags(tz).single { it.id == 9 }
        assertEquals(day + 18 * 3600, t.start)                       // 18:00
        assertEquals(Days.next(day, tz) + 12 * 3600, t.end)         // next day 12:00
    }

    @Test fun planMovesOnAfterTheWindow() {
        val first = HealthFeatures().planned(now, tz).scanNight!!
        assertEquals(Days.start(7, now, tz), first)                  // first scan a week ahead
        val after = HealthFeatures(scanNight = Days.start(-1, now, tz)).planned(now + 2 * 86400, tz).scanNight!!
        assertTrue(after > now)
        assertEquals(Days.start(HealthFeatures.SCAN_INTERVAL_DAYS, Days.start(-1, now, tz), tz), after)
    }

    @Test fun switchesOnlyDropTheirOwnTag() {
        val t = HealthFeatures(spo2Sleep = true, afibMonitoring = false, restingHrAlerts = false, respiratoryScan = RespiratoryScan.OFF).ids()
        assertEquals(listOf(1, 2, 3, 4, 5, 10, 13, 14, 15), t)
    }
}
