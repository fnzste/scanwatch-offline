package space.stecher.scanwatch.data

import java.util.TimeZone

/**
 * SpO2 like the Withings app (`SpO2Status`, `j08.j`): ≥ 95 % normal, ≥ 90 % below average, below that low;
 * a missing / zero value (failed measurement) is inconclusive. Gauge 85 – 100 %.
 * Manual measurements count for "Durchschnitt im Wachzustand", the automatic night values
 * (VasistasSpo2, only error = 0) for "Durchschnitt im Schlaf" of the wake-up day.
 */
object Spo2 {
    const val NORMAL = 95.0
    const val BELOW_AVERAGE = 90.0
    const val GAUGE_MIN = 85.0

    enum class Status(val label: String) { NORMAL("Normal"), BELOW_AVERAGE("Unterdurchschnittlich"), LOW("Niedrig"), INCONCLUSIVE("Nicht eindeutig") }

    fun status(v: Double?): Status = when {
        v == null || v < 0.1 -> Status.INCONCLUSIVE
        v >= NORMAL -> Status.NORMAL
        v >= BELOW_AVERAGE -> Status.BELOW_AVERAGE
        else -> Status.LOW
    }

    /** One spot measurement; [value] null = inconclusive. */
    data class Manual(val utc: Long, val value: Double?)

    data class Day(val day: Long, val manual: List<Manual>, val night: List<Store.Point>) {
        val awakeAvg: Double? get() = manual.mapNotNull { it.value?.takeIf { v -> v >= 0.1 } }.takeIf { it.isNotEmpty() }?.average()
        val sleepAvg: Double? get() = night.takeIf { it.isNotEmpty() }?.map { it.value }?.average()
        /** The value the day stands for (Withings shows the awake average when there is one). */
        val main: Double? get() = awakeAvg ?: sleepAvg
    }

    /** Night values belong to the day you wake up on (like the sleep views): shift by 12 h before taking the day. */
    fun nightDay(utc: Long, tz: TimeZone = TimeZone.getDefault()) = Days.start(0, utc + 12 * 3600, tz)

    fun days(manual: List<Manual>, night: List<Store.Point>, tz: TimeZone = TimeZone.getDefault()): Map<Long, Day> {
        val m = manual.groupBy { Days.start(0, it.utc, tz) }
        val n = night.groupBy { nightDay(it.utc, tz) }
        return (m.keys + n.keys).associateWith { d ->
            Day(d, m[d].orEmpty().sortedByDescending { it.utc }, n[d].orEmpty().sortedBy { it.utc })
        }
    }
}
