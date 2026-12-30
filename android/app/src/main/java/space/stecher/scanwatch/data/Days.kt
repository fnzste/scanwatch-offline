package space.stecher.scanwatch.data

import java.util.Calendar
import java.util.TimeZone

/** Local calendar days as UTC seconds (DST-safe: always via [Calendar]). */
object Days {
    /** Local midnight of the day [offset] days from the day containing [now] (0 = today, -1 = yesterday). */
    fun start(offset: Int, now: Long, tz: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(tz).apply {
            timeInMillis = now * 1000
            set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
            add(Calendar.DAY_OF_YEAR, offset)
        }.timeInMillis / 1000

    /** Local midnight following [dayStart]. */
    fun next(dayStart: Long, tz: TimeZone = TimeZone.getDefault()): Long =
        Calendar.getInstance(tz).apply { timeInMillis = dayStart * 1000; add(Calendar.DAY_OF_YEAR, 1) }.timeInMillis / 1000

    /** Offset (≤ 0) of the day that contains [utc], relative to the day containing [now]. */
    fun offsetOf(utc: Long, now: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        var o = 0
        while (start(o, now, tz) > utc) o--
        return o
    }
}
