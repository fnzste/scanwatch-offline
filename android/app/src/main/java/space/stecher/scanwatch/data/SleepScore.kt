package space.stecher.scanwatch.data

import java.util.Calendar
import java.util.TimeZone
import kotlin.math.sqrt

/**
 * Own sleep rating, laid out like the Withings sleep analysis (index + six aspects).
 *
 * Withings computes its "Sleep Score" on the server (`v2/activity?action=getbyuserid` → `sleep_score`); the app only
 * stores the result. These rules are therefore an own, documented estimate – not the Withings value:
 *  - Dauer: 7–9 h optimal, 6–7 h / 9–10 h ok (the Withings view marks 6 h, 7 h, 9 h)
 *  - Tiefe: share of deep + REM sleep ("Erholungsphasen"), ≥ 40 % good, ≥ 30 % ok
 *  - Unterbrechungen: wake-ups, ≤ 1 good, ≤ 3 ok
 *  - Regelmäßigkeit: spread (standard deviation) of bedtime and wake time over the last 7 nights, ≤ 30 min good, ≤ 60 ok
 *  - Herzfrequenz / HRV: compared with the own median of the last 30 nights ("personalised", like Withings)
 * Index: weighted mean of the aspect scores, duration weighs half ("über die Hälfte des Index" in the Withings text).
 */
object SleepScore {
    enum class Status { GOOD, OK, BAD }

    /** Per-night values that are not part of [Sleep.Night]. */
    data class NightValues(val hrAvg: Double?, val hrvAvg: Double?, val hrvFirst90: Double?, val hrvLast90: Double?)

    data class Rating(val status: Status, val score: Double)

    // ---- aspects -------------------------------------------------------------------------------------------------

    fun duration(asleepS: Long): Rating {
        val h = asleepS / 3600.0
        val score = when {
            h < 7 -> ((h - 4) / 3 * 100).coerceIn(0.0, 100.0)
            h <= 9 -> 100.0
            else -> (100 - (h - 9) * 20).coerceIn(40.0, 100.0)
        }
        val st = when { h in 7.0..9.0 -> Status.GOOD; h >= 6 && h <= 10 -> Status.OK; else -> Status.BAD }
        return Rating(st, score)
    }

    /** Share of deep + REM in the sleep time. */
    fun recoveryShare(n: Sleep.Night): Double = if (n.asleep > 0) (n.deep + n.rem).toDouble() / n.asleep else 0.0

    fun depth(n: Sleep.Night): Rating {
        val r = recoveryShare(n)
        return Rating(when { r >= 0.40 -> Status.GOOD; r >= 0.30 -> Status.OK; else -> Status.BAD },
            (r / 0.45 * 100).coerceIn(0.0, 100.0))
    }

    fun interruptions(wakeUps: Int): Rating =
        Rating(when { wakeUps <= 1 -> Status.GOOD; wakeUps <= 3 -> Status.OK; else -> Status.BAD },
            (100.0 - 20 * wakeUps).coerceAtLeast(0.0))

    /** Lower is better. Without enough own nights the reference is a common resting value (60 bpm). */
    fun heartRate(avg: Double, history: List<Double>): Rating {
        val ref = reference(history) ?: 60.0
        return Rating(when { avg <= ref + 3 -> Status.GOOD; avg <= ref + 8 -> Status.OK; else -> Status.BAD },
            (100 - (avg - ref - 3).coerceAtLeast(0.0) * 8).coerceIn(0.0, 100.0))
    }

    /** Higher is better, relative to the own median; null without enough own nights (HRV is too individual). */
    fun hrv(value: Double, history: List<Double>): Rating? {
        val ref = reference(history) ?: return null
        val q = value / ref
        return Rating(when { q >= 0.95 -> Status.GOOD; q >= 0.80 -> Status.OK; else -> Status.BAD },
            (q * 100).coerceIn(0.0, 100.0))
    }

    /** Regularity from bedtimes / wake times (UTC s) of the last nights; null with fewer than 3 nights. */
    fun regularity(bedtimes: List<Long>, wakeTimes: List<Long>, tz: TimeZone = TimeZone.getDefault()): Rating? {
        if (bedtimes.size < 3) return null
        val sd = maxOf(spreadMinutes(bedtimes, tz), spreadMinutes(wakeTimes, tz))
        return Rating(when { sd <= 30 -> Status.GOOD; sd <= 60 -> Status.OK; else -> Status.BAD },
            (100 - (sd - 15).coerceAtLeast(0.0) / 105 * 100).coerceIn(0.0, 100.0))
    }

    /**
     * Minutes after 18:00 local time, so that a night around midnight is continuous (22:30 → 270, 01:00 → 420).
     */
    fun minutesFrom18(utc: Long, tz: TimeZone = TimeZone.getDefault()): Int {
        val c = Calendar.getInstance(tz).apply { timeInMillis = utc * 1000 }
        return ((c.get(Calendar.HOUR_OF_DAY) * 60 + c.get(Calendar.MINUTE)) - 18 * 60 + 1440) % 1440
    }

    fun meanMinutesFrom18(times: List<Long>, tz: TimeZone = TimeZone.getDefault()): Double =
        times.map { minutesFrom18(it, tz).toDouble() }.average()

    private fun spreadMinutes(times: List<Long>, tz: TimeZone): Double {
        val m = times.map { minutesFrom18(it, tz).toDouble() }
        val mean = m.average()
        return sqrt(m.sumOf { (it - mean) * (it - mean) } / m.size)
    }

    /** Median of at least 5 own values, else null. */
    fun reference(history: List<Double>): Double? =
        history.takeIf { it.size >= 5 }?.sorted()?.let { s -> if (s.size % 2 == 1) s[s.size / 2] else (s[s.size / 2 - 1] + s[s.size / 2]) / 2 }

    // ---- index ---------------------------------------------------------------------------------------------------

    /** Weighted index 0–100; aspects without a rating (null) are left out and the weights renormalised. */
    fun index(duration: Rating, depth: Rating, interruptions: Rating, regularity: Rating?, heartRate: Rating?, hrv: Rating?): Int {
        val parts = listOfNotNull(duration to 0.50, depth to 0.15, interruptions to 0.10,
            regularity?.let { it to 0.15 }, heartRate?.let { it to 0.05 }, hrv?.let { it to 0.05 })
        val w = parts.sumOf { it.second }
        return Math.round(parts.sumOf { it.first.score * it.second } / w).toInt()
    }

    /** Colour band of an index, read off the Withings week/month views (76/82 green, 56–74 yellow, 41 red). */
    fun indexStatus(i: Int) = when { i >= 75 -> Status.GOOD; i >= 50 -> Status.OK; else -> Status.BAD }

    fun indexLabel(i: Int) = when (indexStatus(i)) { Status.GOOD -> "Gute Nacht"; Status.OK -> "Durchschnittliche Nacht"; Status.BAD -> "Unruhige Nacht" }

    /** Average of time-sorted points within [from, to) via binary search (for many nights over long series). */
    fun avgSorted(pts: List<Store.Point>, from: Long, to: Long): Double? {
        var lo = 0; var hi = pts.size
        while (lo < hi) { val m = (lo + hi) / 2; if (pts[m].utc < from) lo = m + 1 else hi = m }
        var sum = 0.0; var n = 0; var i = lo
        while (i < pts.size && pts[i].utc < to) { if (pts[i].value > 0) { sum += pts[i].value; n++ }; i++ }
        return if (n > 0) sum / n else null
    }

    /**
     * Index of every night with the same rules as the day view; [hr]/[hrv] are time-sorted series covering all nights.
     * Personal references use the 30 nights before each night.
     */
    fun indices(nights: List<Sleep.Night>, hr: List<Store.Point>, hrv: List<Store.Point>): List<Int> {
        val hrN = nights.map { avgSorted(hr, it.start, it.end) }
        val hrvN = nights.map { avgSorted(hrv, it.start, it.end) }
        return nights.indices.map { i ->
            val n = nights[i]
            val from = maxOf(0, i - 30)
            val hrHist = hrN.subList(from, i).filterNotNull(); val hrvHist = hrvN.subList(from, i).filterNotNull()
            val last7 = nights.subList(maxOf(0, i - 6), i + 1)
            index(duration(n.asleep), depth(n), interruptions(n.wakeUps),
                regularity(last7.map { it.sleepStart }, last7.map { it.sleepEnd }),
                hrN[i]?.let { heartRate(it, hrHist) }, hrvN[i]?.let { hrv(it, hrvHist) })
        }
    }

    /** Average of the points within [from, to). */
    fun avg(pts: List<Store.Point>, from: Long, to: Long): Double? =
        pts.filter { it.utc >= from && it.utc < to && it.value > 0 }.map { it.value }.takeIf { it.isNotEmpty() }?.average()
}
