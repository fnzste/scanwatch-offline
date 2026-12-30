package space.stecher.scanwatch.data

import java.util.TimeZone
import kotlin.math.max

/**
 * Daily activity like the Withings app (local aggregate `vpe` → `aggregatewam`):
 *  - steps, distance (m) and active calories are sums of the motion epochs (WamVasistasAwake, WamVasistasMetCalEarned)
 *  - MET per epoch = met / 100 + 1; time is classified (`v75`, `a0` cases 18/19): soft 1 ≤ MET < 3,
 *    moderate 3 ≤ MET ≤ 6, intense > 6
 *  - "Aktive Minuten" = moderate + intense (`v2`: bs.p + bs.q)
 *  - basal calories (`jmx.j`): (minutes of the day so far − soft − moderate − intense) × BMR / 1440, BMR by
 *    Mifflin–St Jeor (`jmx.h`): 10·kg + 6.25·cm − 5·age + 5 (men) / −161 (women)
 *  - total calories = active + basal; daily averages over the days that have an aggregate
 */
object Activity {
    data class Epoch(val utc: Long, val durationS: Long, val steps: Double, val distanceM: Double, val kcal: Double, val met: Double?)

    data class Day(val day: Long, val steps: Int, val distanceM: Double, val activeKcal: Double,
                   val softS: Long, val moderateS: Long, val intenseS: Long, val epochs: List<Epoch>) {
        val activeMinutes get() = (moderateS + intenseS) / 60
        val metS get() = softS + moderateS + intenseS
    }

    fun bmr(gender: Int, weightKg: Double, heightCm: Double, age: Int): Double =
        if (weightKg <= 0 || heightCm <= 0 || age <= 0) 0.0
        else heightCm / 100 * 625 + weightKg * 10 - age * 5 + if (gender == 0) 5 else -161

    /** Basal calories of [d] up to [now] (whole day for past days). */
    fun basalKcal(d: Day, bmr: Double, now: Long, tz: TimeZone = TimeZone.getDefault()): Double {
        val end = Days.next(d.day, tz)
        val minutes = (minOf(now, end) - d.day).coerceAtLeast(0) / 60.0
        return max(0.0, minutes - d.metS / 60.0) * bmr / 1440
    }

    fun metClass(met: Double): Int = when { met < 1 -> -1; met < 3 -> 0; met <= 6 -> 1; else -> 2 }

    /** Groups epochs by local day. */
    fun days(epochs: List<Epoch>, tz: TimeZone = TimeZone.getDefault()): Map<Long, Day> =
        epochs.groupBy { Days.start(0, it.utc, tz) }.mapValues { (day, es) ->
            var soft = 0L; var mod = 0L; var intense = 0L
            for (e in es) when (e.met?.let { metClass(it) }) { 0 -> soft += e.durationS; 1 -> mod += e.durationS; 2 -> intense += e.durationS; else -> {} }
            Day(day, es.sumOf { it.steps }.toInt(), es.sumOf { it.distanceM }, es.sumOf { it.kcal }, soft, mod, intense, es.sortedBy { it.utc })
        }

    /** Builds epochs from the stored motion series (all keyed by the epoch's start time). */
    fun epochs(steps: List<Store.Point>, distanceCm: List<Store.Point>, kcal100: List<Store.Point>, met100: List<Store.Point>,
               durations: List<Store.Point>): List<Epoch> {
        val dist = distanceCm.associate { it.utc to it.value / 100 }
        val cal = kcal100.associate { it.utc to it.value / 100 }
        val met = met100.associate { it.utc to it.value / 100 + 1 }
        val dur = durations.associate { it.utc to it.value.toLong() }
        val keys = (steps.map { it.utc } + cal.keys).toSortedSet()
        val st = steps.associate { it.utc to it.value }
        return keys.map { u -> Epoch(u, dur[u] ?: 60, st[u] ?: 0.0, dist[u] ?: 0.0, cal[u] ?: 0.0, met[u]) }
    }
}
