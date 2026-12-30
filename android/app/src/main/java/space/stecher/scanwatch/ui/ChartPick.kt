package space.stecher.scanwatch.ui

import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.MutableState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import kotlin.math.abs

/*
 * Shared chart interaction: tap selects (or deselects) the nearest point, long press + drag scrubs along the chart.
 * The selected value is shown in a fixed-height header above the chart, the chart marks it with a line and a dot.
 * Labels inside the plot are drawn last on a background so curves and bars never cut through them.
 */

/** Tap / long-press-drag selection of the point whose x position (from [xAt]) is nearest to the finger. */
fun Modifier.pickNearest(key: Any?, sel: MutableState<Int?>, count: Int, xAt: Density.(i: Int, width: Float) -> Float): Modifier =
    pointerInput(key, count) {
        fun near(x: Float): Int? = if (count == 0) null else (0 until count).minBy { abs(xAt(it, size.width.toFloat()) - x) }
        detectTapGestures { o -> val i = near(o.x); sel.value = if (sel.value == i) null else i }
    }.pointerInput(key, count) {
        fun near(x: Float): Int? = if (count == 0) null else (0 until count).minBy { abs(xAt(it, size.width.toFloat()) - x) }
        detectDragGesturesAfterLongPress(onDragStart = { o -> sel.value = near(o.x) }) { c, _ -> sel.value = near(c.position.x) }
    }

/** Value + time of the selection, or a hint; fixed height so the chart below does not jump. */
@Composable
fun PickHeader(value: String?, detail: String?, hasData: Boolean, modifier: Modifier = Modifier) {
    Box(modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (value == null) Text(if (hasData) "Tippe auf das Diagramm, um einzelne Werte zu sehen" else "",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Row(verticalAlignment = Alignment.Bottom) {
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            if (detail != null) {
                Spacer(Modifier.width(10.dp))
                Text(detail, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp))
            }
        }
    }
}

/** Vertical line from [top] to [bottom] at [x] and, if [y] is given, a ringed dot on the value. */
fun DrawScope.drawPick(x: Float, y: Float?, top: Float, bottom: Float, ink: Color, color: Color) {
    drawLine(ink.copy(alpha = 0.45f), Offset(x, top), Offset(x, bottom), 1.5.dp.toPx())
    if (y != null) { drawCircle(ink, 6.dp.toPx(), Offset(x, y)); drawCircle(color, 4.dp.toPx(), Offset(x, y)) }
}

/** Text on a rounded, slightly transparent background in the chart's surface colour. */
fun DrawScope.drawChartLabel(r: TextLayoutResult, topLeft: Offset, bg: Color) {
    val px = 4.dp.toPx(); val py = 1.dp.toPx()
    drawRoundRect(bg.copy(alpha = 0.85f), Offset(topLeft.x - px, topLeft.y - py), Size(r.size.width + 2 * px, r.size.height + 2 * py),
        CornerRadius(6.dp.toPx()))
    drawText(r, topLeft = topLeft)
}
