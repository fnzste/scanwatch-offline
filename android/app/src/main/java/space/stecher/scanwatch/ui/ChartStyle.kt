package space.stecher.scanwatch.ui

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Store

/*
 * One look for all continuous series, taken from the Withings sleep analysis ("Schlafqualität"):
 * a smoothed line with a soft area below it that fades out, thin grid lines, axis values at the right
 * just below their line. Bars (steps) and band charts keep their own form.
 */

/** Line width and area alphas of the sleep-analysis curves. */
const val CURVE_STROKE_DP = 2f
private const val AREA_TOP_ALPHA = 0.35f
private const val AREA_BOTTOM_ALPHA = 0.06f

/** At most [max] points, then a 3-point moving average (the watch delivers minute samples). */
fun smoothCurve(p: List<Store.Point>, max: Int = 80): List<Store.Point> {
    val t = thin(p, max)
    return if (t.size < 3) t else t.indices.map { i ->
        val a = t.subList(maxOf(0, i - 1), minOf(t.size, i + 2)); Store.Point(t[i].utc, a.sumOf { it.value } / a.size)
    }
}

/** Three round axis values around the data (sleep analysis: step of 5, 10, …) and the axis range with some air. */
data class CurveAxis(val ticks: List<Double>, val lo: Double, val hi: Double)

fun curveAxis(minV: Double, maxV: Double, minStep: Double = 5.0, cap: Double? = null): CurveAxis {
    val step = (Math.ceil((maxV - minV) / 2 / minStep) * minStep).coerceAtLeast(minStep)
    val lo = Math.floor(minV / step) * step
    var ticks = listOf(lo, lo + step, lo + 2 * step).let { if (maxV > it.last()) it.map { v -> v + step } else it }
    // values that cannot exceed a limit (SpO2 ≤ 100 %): end the axis at the limit
    if (cap != null && ticks.last() > cap) ticks = ticks.map { it - (ticks.last() - cap) }
    return CurveAxis(ticks, ticks.first() - step * 0.3, ticks.last() + step * 0.3)
}

/**
 * Smooth (cubic, horizontal tangents) line through [pts] in pixel coordinates with the fading area down to
 * [baseY]. [areaTop] is where the gradient starts (normally the top of the plot).
 */
fun DrawScope.drawAreaCurve(pts: List<Offset>, color: Color, baseY: Float, areaTop: Float = 0f, area: Boolean = true) {
    if (pts.isEmpty()) return
    if (pts.size == 1) { drawCircle(color, 3.dp.toPx(), pts[0]); return }
    val path = Path()
    pts.forEachIndexed { i, p ->
        if (i == 0) path.moveTo(p.x, p.y) else {
            val q = pts[i - 1]; val mx = (q.x + p.x) / 2
            path.cubicTo(mx, q.y, mx, p.y, p.x, p.y)
        }
    }
    if (area) {
        val fill = Path().apply { addPath(path); lineTo(pts.last().x, baseY); lineTo(pts.first().x, baseY); close() }
        drawPath(fill, Brush.verticalGradient(listOf(color.copy(alpha = AREA_TOP_ALPHA), color.copy(alpha = AREA_BOTTOM_ALPHA)),
            startY = areaTop, endY = baseY))
    }
    drawPath(path, color, style = Stroke(CURVE_STROKE_DP.dp.toPx(), cap = StrokeCap.Round))
}

/** Splits a time series into runs at gaps longer than [maxGapS] (no line across missing data). */
fun <T> runsOf(pts: List<T>, maxGapS: Long, utc: (T) -> Long): List<List<T>> {
    val out = ArrayList<List<T>>(); var cur = ArrayList<T>()
    for (p in pts) {
        if (cur.isNotEmpty() && utc(p) - utc(cur.last()) > maxGapS) { out += cur; cur = ArrayList() }
        cur += p
    }
    if (cur.isNotEmpty()) out += cur
    return out
}
