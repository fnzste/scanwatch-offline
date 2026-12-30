package space.stecher.scanwatch.wpp

import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.data.Days
import java.util.TimeZone

class DaysTest {
    private val berlin = TimeZone.getTimeZone("Europe/Berlin")

    @Test fun midnightAndOffsets() {
        val now = 1793887242L                       // 2026-11-05 15:00:42 CET
        val today = Days.start(0, now, berlin)
        assertEquals(1793833200L, today)            // 2026-11-05 00:00 CET
        assertEquals(today - 86400, Days.start(-1, now, berlin))
        assertEquals(today + 86400, Days.next(today, berlin))
        assertEquals(-1, Days.offsetOf(today - 1, now, berlin))
        assertEquals(0, Days.offsetOf(today, now, berlin))
    }

    @Test fun dstDayHas25Hours() {
        val oct25 = Days.start(0, 1792918800L, berlin)   // 2026-10-25, clocks go back
        assertEquals(25 * 3600L, Days.next(oct25, berlin) - oct25)
    }
}
