package space.stecher.scanwatch.data

/**
 * Fixed chart scale for one measure: axis range, a reference line and coloured reference ranges.
 * The ranges are general adult reference values for orientation only – no diagnosis.
 */
data class MetricScale(
    val min: Double, val max: Double,
    val ref: Double?, val refLabel: String?,
    val zones: List<Zone> = emptyList(),
) {
    enum class Level { WARN, ALERT }
    data class Zone(val from: Double, val to: Double, val level: Level, val label: String)

    /** Same scale, widened (never narrowed) so that every value is visible, with a little headroom. */
    fun fit(values: List<Double>): MetricScale {
        if (values.isEmpty()) return this
        val lo = values.min(); val hi = values.max()
        val pad = (max - min) * 0.05
        return copy(min = if (lo < min) lo - pad else min, max = if (hi > max) hi + pad else max)
    }

    /** Position of [v] on the axis: 0 = bottom (min), 1 = top (max). */
    fun frac(v: Double): Float = ((v - min) / (max - min)).toFloat().coerceIn(0f, 1f)

    /** The most severe zone that contains [v], if any. */
    fun zoneOf(v: Double): Zone? = zones.filter { v >= it.from && v < it.to }.maxByOrNull { it.level.ordinal }
}
