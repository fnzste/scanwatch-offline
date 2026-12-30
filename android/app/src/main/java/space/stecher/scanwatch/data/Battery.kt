package space.stecher.scanwatch.data

/**
 * Battery history and runtime forecast from the readings stored at every sync (`CMD_BATTERY_STATUS`).
 *
 * The watch only reports the current percentage, so everything else is derived here:
 * - **Charge detection:** a rise of more than [RISE_TOLERANCE] percentage points between two readings, or a reading the
 *   watch marks as charging. The discharge phase starts at the first reading after the last charge.
 * - **Rate:** Theil–Sen slope (median of all pairwise slopes) over the last [RATE_WINDOW] s of the discharge phase. It is
 *   robust against single outliers and adapts when usage changes (SpO2 at night, many notifications, ...).
 * - **Forecast:** current percentage / rate. Only shown with enough data ([MIN_SPAN] s and [MIN_DROP] points of drop);
 *   it is always an estimate.
 */
object Battery {
    data class Reading(val utc: Long, val percent: Int, val state: Int, val mv: Long)

    data class Status(
        val latest: Reading,
        val charging: Boolean,
        /** Readings of the current discharge phase (since the last charge, or since the first reading). */
        val phase: List<Reading>,
        /** Whether a charge was seen before [phase]; false means the phase starts with the first stored reading. */
        val chargeSeen: Boolean,
        /** Whether the phase started at (nearly) full charge. */
        val fromFull: Boolean,
        /** Discharge in percentage points per day, null while there is too little data. */
        val ratePerDay: Double?,
        /** Estimated time (UTC s) at which the battery reaches 0 %, null without a rate. */
        val emptyAt: Long?,
    ) {
        val phaseStart get() = phase.first().utc
    }

    const val RISE_TOLERANCE = 1
    const val MIN_SPAN = 6 * 3600L
    const val MIN_DROP = 2
    const val RATE_WINDOW = 7 * 86400L
    const val FULL = 95

    /**
     * [chargingState]: the `BatteryStatus.batteryState` value that means "charging", or null to detect charges only by
     * a rising level. The Withings app only warns about a low battery when the state is not 0
     * (`Wam01SyncConversation`), which suggests 0 = charging – still to be confirmed on the watch.
     */
    fun analyze(readings: List<Reading>, chargingState: Int? = null): Status? {
        val r = readings.sortedBy { it.utc }
        if (r.isEmpty()) return null
        val latest = r.last()
        fun isCharging(x: Reading) = chargingState != null && x.state == chargingState
        // Walk back from the newest reading while the level only falls (within tolerance) and nothing charges.
        var start = r.lastIndex
        while (start > 0 && r[start - 1].percent + RISE_TOLERANCE >= r[start].percent
            && !isCharging(r[start - 1])) start--
        val chargeSeen = start > 0
        val phase = r.subList(start, r.size).filter { !isCharging(it) }.ifEmpty { listOf(latest) }
        val charging = isCharging(latest)

        val window = phase.filter { it.utc >= latest.utc - RATE_WINDOW }
        val rate = if (!charging && window.size >= 2 && window.last().utc - window.first().utc >= MIN_SPAN
            && window.first().percent - window.last().percent >= MIN_DROP) {
            -theilSen(window) * 86400
        } else null
        val emptyAt = rate?.takeIf { it > 0 }?.let { latest.utc + (latest.percent / it * 86400).toLong() }
        return Status(latest, charging, phase, chargeSeen, phase.first().percent >= FULL, rate?.takeIf { it > 0 }, emptyAt)
    }

    /** Median of the pairwise slopes in percentage points per second. */
    fun theilSen(r: List<Reading>): Double {
        val slopes = ArrayList<Double>(r.size * (r.size - 1) / 2)
        for (i in r.indices) for (j in i + 1 until r.size) {
            val dt = r[j].utc - r[i].utc
            if (dt > 0) slopes += (r[j].percent - r[i].percent).toDouble() / dt
        }
        if (slopes.isEmpty()) return 0.0
        slopes.sort()
        val m = slopes.size / 2
        return if (slopes.size % 2 == 1) slopes[m] else (slopes[m - 1] + slopes[m]) / 2
    }
}
