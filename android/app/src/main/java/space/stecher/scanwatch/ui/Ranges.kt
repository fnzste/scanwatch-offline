package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.MetricScale
import space.stecher.scanwatch.data.MetricScale.Level
import space.stecher.scanwatch.data.MetricScale.Zone
import space.stecher.scanwatch.data.Store
import java.util.Calendar

val WarnColor = Color(0xFFF0A448)
val AlertColor = Color(0xFFDC2E5F)
fun zoneColor(l: Level) = if (l == Level.ALERT) AlertColor else WarnColor

/**
 * Chart scale per metric. Fixed reference lines where a general value exists (37 °C, 95 % SpO2, 16 breaths/min);
 * personal ones for pulse and HRV, which differ a lot between people ([personal] = own 7-day value, may be null).
 * Reference ranges: common adult values (fever ≥ 38 °C, SpO2 < 90 % low, breathing 12–20/min) – orientation only.
 */
fun Metric.scale(personal: Double?): MetricScale? = when (this) {
    Metric.TEMPERATURE -> MetricScale(34.0, 40.0, 37.0, "37 °C Richtwert", listOf(
        Zone(-100.0, 35.5, Level.WARN, "unter 35,5 °C – niedrig"),
        Zone(38.0, 39.0, Level.WARN, "ab 38 °C – Fieber"),
        Zone(39.0, 100.0, Level.ALERT, "ab 39 °C – hohes Fieber")))
    Metric.SPO2 -> MetricScale(80.0, 100.0, 95.0, "95 % untere Normgrenze", listOf(
        Zone(90.0, 95.0, Level.WARN, "90–94 % – leicht erniedrigt"),
        Zone(-100.0, 90.0, Level.ALERT, "unter 90 % – niedrig")))
    Metric.RESPIRATION -> MetricScale(5.0, 30.0, 16.0, "16 /min Richtwert", listOf(
        Zone(-100.0, 10.0, Level.WARN, "unter 10 /min – langsam"),
        Zone(24.0, 100.0, Level.WARN, "über 24 /min – schnell")))
    Metric.HEART_RATE -> MetricScale(40.0, 140.0, personal, personal?.let { "Ruhepuls ${Math.round(it)} bpm (Median nachts, 7 Tage)" }, listOf(
        Zone(-100.0, 45.0, Level.WARN, "unter 45 bpm – sehr niedrig"),
        Zone(120.0, 400.0, Level.WARN, "über 120 bpm – hoch (in Ruhe)")))
    Metric.HRV -> MetricScale(0.0, 150.0, personal, personal?.let { "dein Median ${Math.round(it)} ms (7 Tage)" })
    Metric.STEPS, Metric.DISTANCE, Metric.CALORIES -> null
}

/** Own baseline from the last 7 days: pulse = median at night (01–06 h), HRV = median of all values. */
fun personalBaseline(store: Store, m: Metric): Double? {
    if (m != Metric.HEART_RATE && m != Metric.HRV) return null
    val pts = m.series(store, Days.start(-7, System.currentTimeMillis() / 1000))
    val vals = if (m == Metric.HEART_RATE) pts.filter { p ->
        Calendar.getInstance().apply { timeInMillis = p.utc * 1000 }.get(Calendar.HOUR_OF_DAY) in 1..5
    }.map { it.value } else pts.map { it.value }
    if (vals.size < 10) return null
    return vals.sorted()[vals.size / 2]
}

/** Coloured bands and the dashed reference line, shared by tile and detail chart. */
fun DrawScope.drawScaleBackground(s: MetricScale, refColor: Color, bandAlpha: Float) {
    fun y(v: Double) = size.height * (1 - s.frac(v))
    for (z in s.zones) {
        val top = y(z.to); val bottom = y(z.from)
        if (bottom - top > 0.5f) drawRect(zoneColor(z.level).copy(alpha = bandAlpha), Offset(0f, top), Size(size.width, bottom - top))
    }
    s.ref?.let { r ->
        drawLine(refColor, Offset(0f, y(r)), Offset(size.width, y(r)), 1.5.dp.toPx(),
            pathEffect = PathEffect.dashPathEffect(floatArrayOf(10f, 8f)))
    }
}

/** Tile sparkline on the metric's fixed scale: reference line, faint bands, line in the category colour. */
@Composable
fun ScaledSparkline(points: List<Store.Point>, color: Color, scale: MetricScale, from: Long, to: Long, modifier: Modifier) {
    val s = scale.fit(points.map { it.value })
    Canvas(modifier) {
        drawScaleBackground(s, color.copy(alpha = 0.55f), 0.16f)
        if (points.isEmpty()) return@Canvas
        fun x(u: Long) = size.width * ((u - from).toFloat() / (to - from).coerceAtLeast(1)).coerceIn(0f, 1f)
        fun y(v: Double) = size.height * (1 - s.frac(v))
        val path = Path()
        points.forEachIndexed { i, p -> if (i == 0) path.moveTo(x(p.utc), y(p.value)) else path.lineTo(x(p.utc), y(p.value)) }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Legend under the detail chart: reference line and the coloured ranges. */
@Composable
fun ScaleLegend(s: MetricScale, lineColor: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        s.refLabel?.let { LegendRow(lineColor, dashed = true, text = "Bezugslinie: $it") }
        s.zones.forEach { LegendRow(zoneColor(it.level), dashed = false, text = it.label) }
        if (s.zones.isNotEmpty()) Text("Richtwerte für Erwachsene zur Orientierung – keine Diagnose.",
            style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
private fun LegendRow(color: Color, dashed: Boolean, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        if (dashed) Canvas(Modifier.size(16.dp, 10.dp)) {
            drawLine(color, Offset(0f, size.height / 2), Offset(size.width, size.height / 2), 2.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(8f, 6f)))
        } else Box(Modifier.size(16.dp, 10.dp).clip(RoundedCornerShape(2.dp)).background(color.copy(alpha = 0.45f)))
        Spacer(Modifier.width(8.dp))
        Text(text, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}
