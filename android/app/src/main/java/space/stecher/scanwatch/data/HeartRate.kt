package space.stecher.scanwatch.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min

/**
 * Heart-rate analysis like the Withings app.
 *  - Zones (`ljd`): max HR = 220 − age (men, gender 0) or 200 − age; light < 50 %, moderate 50–70 %, intense 70–90 %,
 *    peak ≥ 90 % (all floored).
 *  - Time per zone (`ops.c`): between two readings at most [MAX_GAP_S] apart the time is split linearly where the line
 *    crosses a zone boundary; a reading after a longer gap only counts its own sample duration.
 *  - Resting-HR events: the watch alerts above/below thresholds (`CMD_THRESHOLDS_SET`, Withings examples 130 / 35).
 *    The events are not synced, so they are derived here: resting = awake and no steps in the previous 10 min.
 *  - Sleep HR bands of the "Herzfrequenz im Schlaf" view: optimal < 55, normal 55–80, not optimal ≥ 80.
 *  - "Entwicklung" = average of the period − average of the period before (matches all Withings screenshots).
 */
object HeartRate {
    enum class Zone(val label: String) { LIGHT("Leicht"), MODERATE("Mäßig"), INTENSE("Intensiv"), PEAK("Spitze") }

    data class Zones(val max: Int, val moderate: Int, val intense: Int, val peak: Int) {
        fun of(bpm: Double): Zone = when { bpm < moderate -> Zone.LIGHT; bpm < intense -> Zone.MODERATE; bpm < peak -> Zone.INTENSE; else -> Zone.PEAK }
        /** Lower bound of each zone (light starts at 0). */
        fun bound(z: Zone) = when (z) { Zone.LIGHT -> 0; Zone.MODERATE -> moderate; Zone.INTENSE -> intense; Zone.PEAK -> peak }
    }

    const val SAMPLE_S = 60L
    const val MAX_GAP_S = 10 * 60L
    const val HIGH_RESTING = 130
    const val LOW_RESTING = 35
    const val SLEEP_OPTIMAL = 55
    const val SLEEP_NOT_OPTIMAL = 80

    fun age(birthUnix: Long, now: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        val b = Calendar.getInstance(tz).apply { timeInMillis = birthUnix * 1000 }
        val n = Calendar.getInstance(tz).apply { timeInMillis = now * 1000 }
        var a = n.get(Calendar.YEAR) - b.get(Calendar.YEAR)
        if (n.get(Calendar.DAY_OF_YEAR) < b.get(Calendar.DAY_OF_YEAR)) a--
        return a.coerceAtLeast(0)
    }

    fun zones(age: Int, gender: Int): Zones {
        val max = (if (gender == 0) 220 else 200) - age
        return Zones(max, floor(0.5 * max).toInt(), floor(0.7 * max).toInt(), floor(0.9 * max).toInt())
    }

    /** Seconds per zone for time-sorted readings. */
    fun timeInZones(pts: List<Store.Point>, z: Zones): Map<Zone, Long> {
        val t = Zone.entries.associateWith { 0.0 }.toMutableMap()
        for (i in pts.indices) {
            val a = pts[i]; val b = pts.getOrNull(i + 1)
            if (b == null || b.utc - a.utc > MAX_GAP_S) { t[z.of(a.value)] = t[z.of(a.value)]!! + SAMPLE_S; continue }
            val dt = (b.utc - a.utc).toDouble()
            val za = z.of(a.value); val zb = z.of(b.value)
            if (za == zb) { t[za] = t[za]!! + dt; continue }
            val lo = min(a.value, b.value); val hi = max(a.value, b.value); val span = hi - lo
            for (zone in Zone.entries) {
                val from = z.bound(zone).toDouble()
                val to = Zone.entries.getOrNull(zone.ordinal + 1)?.let { z.bound(it).toDouble() } ?: Double.MAX_VALUE
                val part = (min(hi, to) - max(lo, from)).coerceAtLeast(0.0)
                if (part > 0) t[zone] = t[zone]!! + part / span * dt
            }
        }
        return t.mapValues { Math.round(it.value) }
    }

    data class Event(val start: Long, val end: Long, val peak: Double)

    /**
     * Resting readings beyond the threshold, merged into events when less than [MAX_GAP_S] apart.
     * [steps]: per-minute step samples; [asleep]: sleep windows (excluded – the sleep HR has its own view).
     */
    fun restingEvents(hr: List<Store.Point>, steps: List<Store.Point>, asleep: List<Pair<Long, Long>>, high: Boolean,
                      threshold: Int = if (high) HIGH_RESTING else LOW_RESTING): List<Event> {
        val active = steps.filter { it.value > 0 }.map { it.utc }.sorted()
        fun resting(u: Long): Boolean {
            if (asleep.any { u >= it.first && u < it.second }) return false
            val i = active.binarySearch(u).let { if (it < 0) -it - 1 else it + 1 }   // first step after u
            val prev = active.getOrNull(i - 1)
            return prev == null || u - prev >= 10 * 60
        }
        val hits = hr.filter { (if (high) it.value > threshold else it.value < threshold) && resting(it.utc) }
        val out = ArrayList<Event>()
        for (p in hits) {
            val last = out.lastOrNull()
            if (last != null && p.utc - last.end <= MAX_GAP_S) out[out.lastIndex] = last.copy(end = p.utc,
                peak = if (high) max(last.peak, p.value) else min(last.peak, p.value))
            else out += Event(p.utc, p.utc, p.value)
        }
        return out
    }

    enum class SleepBand(val label: String) { OPTIMAL("Optimal"), NORMAL("Normal"), NOT_OPTIMAL("Nicht optimal") }
    fun sleepBand(avg: Double) = when { avg < SLEEP_OPTIMAL -> SleepBand.OPTIMAL; avg < SLEEP_NOT_OPTIMAL -> SleepBand.NORMAL; else -> SleepBand.NOT_OPTIMAL }
}
