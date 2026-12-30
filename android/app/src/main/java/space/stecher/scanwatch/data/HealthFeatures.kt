package space.stecher.scanwatch.data

import java.util.TimeZone

/**
 * Health settings of the watch, as the Withings app shows them under "Gesundheit" on the device page.
 *
 * The firmware has no individual switches for these. They are platform feature tags
 * (`PlatformFeatureHelper`) and the app always sends the complete list of active tags
 * (`CMD_FEATURE_TAGS_SET_DEPRECATED_V2`, see PROTOCOL.md §7); every tag can carry a time window:
 *  - SpO2: 3/15 active = on demand; plus 5 = also measure automatically during sleep (every 30 min).
 *  - Respiratory scan: 10 = activated; plus 9 = scanning; 11 = "automatic". In the Withings app "automatic" means
 *    the server plans a few scan nights per quarter and sends tag 9 only with the window of the planned night
 *    (`m1m`: next scan = owner start/end date). Tag 9 without a window = scan every night, LED on all night.
 *  - Signs of AFib: 13/14 active; plus 17 = rhythm monitoring on.
 *  - High/low resting HR: tag 22; the bpm limits go via `CMD_THRESHOLDS_SET`.
 */
data class HealthFeatures(
    val spo2Sleep: Boolean = false,
    val respiratoryScan: RespiratoryScan = RespiratoryScan.AUTO,
    val afibMonitoring: Boolean = true,
    val restingHrAlerts: Boolean = true,
    val restingHrHigh: Int = DEFAULT_HIGH,
    val restingHrLow: Int = DEFAULT_LOW,
    /** Start of the day whose night gets the next planned respiratory scan (AUTO only). */
    val scanNight: Long? = null,
) {
    enum class RespiratoryScan(val label: String, val description: String) {
        OFF("aus", "Keine Bewertung der Atemqualität."),
        AUTO("automatisch", "Ein Scan etwa alle ${SCAN_INTERVAL_DAYS} Tage – so wie die Withings-App „einige Male pro Quartal“ plant."),
        ALWAYS("jede Nacht", "Jeden Morgen ein Ergebnis – die LED läuft die ganze Nacht, das kostet viel Akku."),
    }

    /** One feature tag; [start] / [end] in epoch s, 0 = no limit. */
    data class Tag(val id: Int, val start: Long = 0, val end: Long = 0)

    /** Window of the planned scan night: [day] 18:00 until the next day 12:00 (local time). */
    fun scanWindow(day: Long, tz: TimeZone = TimeZone.getDefault()): Pair<Long, Long> {
        val next = Days.next(day, tz)
        return day + 18 * 3600 to next + 12 * 3600
    }

    /** Tags in the order the app has always sent them, so an unchanged setup produces the same list. */
    fun tags(tz: TimeZone = TimeZone.getDefault()): List<Tag> = buildList {
        add(Tag(1)); add(Tag(2)); add(Tag(3)); add(Tag(4))
        if (spo2Sleep) add(Tag(5))
        when (respiratoryScan) {
            RespiratoryScan.ALWAYS -> add(Tag(9))
            RespiratoryScan.AUTO -> scanNight?.let { val (s, e) = scanWindow(it, tz); add(Tag(9, s, e)) }
            RespiratoryScan.OFF -> {}
        }
        add(Tag(10))
        if (respiratoryScan == RespiratoryScan.AUTO) add(Tag(11))
        add(Tag(13)); add(Tag(14)); add(Tag(15))
        if (afibMonitoring) add(Tag(17))
        if (restingHrAlerts) add(Tag(22))
    }

    fun ids(): List<Int> = tags().map { it.id }

    /** AUTO: the planned night, moved on by [SCAN_INTERVAL_DAYS] once its window is over; first plan 7 days ahead. */
    fun planned(now: Long, tz: TimeZone = TimeZone.getDefault()): HealthFeatures {
        if (respiratoryScan != RespiratoryScan.AUTO) return this
        var d = scanNight ?: Days.start(7, now, tz)
        while (scanWindow(d, tz).second <= now) d = Days.start(SCAN_INTERVAL_DAYS, d, tz)
        return if (d == scanNight) this else copy(scanNight = d)
    }

    val spo2Label get() = if (spo2Sleep) "im Schlaf" else "bei Bedarf"

    companion object {
        /** Withings defaults when the user never changed the thresholds (`kr`: High 140, Low 35). */
        const val DEFAULT_HIGH = 140
        const val DEFAULT_LOW = 35
        val HIGH_RANGE = 100..180
        val LOW_RANGE = 30..60
        /** "A few times per quarter": one planned night every three weeks. */
        const val SCAN_INTERVAL_DAYS = 21
    }
}
