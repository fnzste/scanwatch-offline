package space.stecher.scanwatch.data

/**
 * Night temperature status exactly as the Withings app computes it locally:
 *
 * 1. Per night (`aqi.a`): the "night maximum" = mean of the readings in the first 2 h after the night starts that are
 *    at or above the 90th percentile of those readings (all readings of the night if the first 2 h are empty).
 *    Also the night mean and the mean between the 10th and 30th percentile.
 * 2. Status (`libvitality.so` → `compute_night_temperature_max_status`, 16 nights: today + 15 before, −1 = no data):
 *    baseline = mean of the previous nights (needs ≥ 3); a CUSUM `acc = max(0, acc + (v − baseline) − 0.2)` runs from
 *    the oldest night to today; **elevated** if today > 37.8 °C, |today − baseline| > 0.3 °C and acc > 0.4.
 *    0 = no data tonight, 1 = usual, 2 = elevated.
 */
object Temperature {
    const val NIGHTS = 16          // nativeConstantNightTemperatureDays
    const val USUAL = 1
    const val ELEVATED = 2
    const val NO_DATA = 0

    data class NightTemp(val mean: Double, val max: Double, val low: Double)

    fun nightValues(readings: List<Store.Point>, start: Long): NightTemp? {
        if (readings.isEmpty()) return null
        val all = readings.map { it.value }.sorted()
        val first = readings.filter { it.utc >= start && it.utc < start + 2 * 3600 }.map { it.value }.sorted().ifEmpty { all }
        val p90 = first[((first.size - 1) * 0.9).toInt()]
        val p30 = all[((all.size - 1) * 0.3).toInt()]
        val p10 = all[((all.size - 1) * 0.1).toInt()]
        return NightTemp(all.average(), first.filter { it >= p90 }.average(), all.filter { it in p10..p30 }.average())
    }

    /** [maxima]: index 0 = this night, 1 … 15 = the nights before; null = no data. */
    fun status(maxima: List<Double?>): Int {
        val v = (0 until NIGHTS).map { maxima.getOrNull(it)?.toFloat() ?: -1f }
        val today = v[0]
        if (today == -1f) return NO_DATA
        val prev = v.subList(1, NIGHTS).filter { it != -1f }
        val baseline = if (prev.size > 2) prev.sum() / prev.size else 0f
        var acc = 0f
        for (i in NIGHTS - 1 downTo 0) {
            if (v[i] != -1f) { acc = acc + (v[i] - baseline) - 0.2f; if (acc <= 0f) acc = 0f }
        }
        val deviates = baseline != 0f && (today > baseline + 0.3f || today < baseline - 0.3f)
        return if (today > 37.8f && deviates && acc > 0.4f) ELEVATED else USUAL
    }
}
