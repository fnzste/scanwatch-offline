package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** Our own simple metric glyphs (24×24 grid), drawn in code. */
enum class Glyph { HEART, DROP, THERMO, WAVE, LUNGS, STEPS, ECG, WATCH, MOON, FLAME, ROUTE }

@Composable
fun GlyphIcon(g: Glyph, tint: Color, size: Dp = 24.dp, modifier: Modifier = Modifier) {
    Canvas(modifier.size(size)) {
        val s = this.size.width / 24f
        val stroke = Stroke(width = 2f * s, cap = StrokeCap.Round)
        fun p(vararg pts: Float) = Path().apply {
            moveTo(pts[0] * s, pts[1] * s)
            var i = 2
            while (i < pts.size) { lineTo(pts[i] * s, pts[i + 1] * s); i += 2 }
        }
        when (g) {
            Glyph.HEART -> drawPath(Path().apply {
                moveTo(12 * s, 20.5f * s)
                cubicTo(4 * s, 15 * s, 2 * s, 11 * s, 2.5f * s, 8 * s)
                cubicTo(3 * s, 4.5f * s, 8 * s, 3 * s, 12 * s, 7 * s)
                cubicTo(16 * s, 3 * s, 21 * s, 4.5f * s, 21.5f * s, 8 * s)
                cubicTo(22 * s, 11 * s, 20 * s, 15 * s, 12 * s, 20.5f * s)
                close()
            }, tint)
            Glyph.DROP -> drawPath(Path().apply {
                moveTo(12 * s, 2.5f * s)
                cubicTo(16 * s, 8 * s, 19 * s, 11.5f * s, 19 * s, 14.5f * s)
                cubicTo(19 * s, 18.5f * s, 15.9f * s, 21.5f * s, 12 * s, 21.5f * s)
                cubicTo(8.1f * s, 21.5f * s, 5 * s, 18.5f * s, 5 * s, 14.5f * s)
                cubicTo(5 * s, 11.5f * s, 8 * s, 8 * s, 12 * s, 2.5f * s)
                close()
            }, tint)
            Glyph.THERMO -> {
                drawRoundRect(tint, Offset(9.5f * s, 2.5f * s), Size(5 * s, 13 * s), CornerRadius(2.5f * s), style = stroke)
                drawCircle(tint, 4.2f * s, Offset(12 * s, 18 * s))
                drawLine(tint, Offset(12 * s, 8 * s), Offset(12 * s, 16 * s), 2.4f * s, StrokeCap.Round)
            }
            Glyph.WAVE -> drawPath(p(2f, 13f, 6f, 13f, 8.5f, 7f, 11.5f, 18f, 14.5f, 9f, 16.5f, 13f, 22f, 13f), tint, style = stroke)
            Glyph.ECG -> drawPath(p(2f, 13f, 7f, 13f, 9f, 11f, 10.5f, 13f, 12f, 4f, 13.5f, 19f, 15f, 13f, 22f, 13f), tint, style = stroke)
            Glyph.LUNGS -> {
                drawLine(tint, Offset(12 * s, 3 * s), Offset(12 * s, 11 * s), 2 * s, StrokeCap.Round)
                drawPath(Path().apply {
                    moveTo(10.5f * s, 9 * s); cubicTo(7 * s, 7 * s, 4 * s, 11 * s, 3.5f * s, 17 * s)
                    cubicTo(3.3f * s, 20 * s, 6 * s, 21 * s, 8 * s, 20 * s); cubicTo(10 * s, 19 * s, 10.5f * s, 16 * s, 10.5f * s, 9 * s)
                    close()
                    moveTo(13.5f * s, 9 * s); cubicTo(17 * s, 7 * s, 20 * s, 11 * s, 20.5f * s, 17 * s)
                    cubicTo(20.7f * s, 20 * s, 18 * s, 21 * s, 16 * s, 20 * s); cubicTo(14 * s, 19 * s, 13.5f * s, 16 * s, 13.5f * s, 9 * s)
                    close()
                }, tint)
            }
            Glyph.STEPS -> {
                drawOval(tint, Offset(4 * s, 3 * s), Size(5.5f * s, 9 * s))
                drawOval(tint, Offset(4.5f * s, 13 * s), Size(4.5f * s, 3.5f * s))
                drawOval(tint, Offset(14.5f * s, 7 * s), Size(5.5f * s, 9 * s))
                drawOval(tint, Offset(15 * s, 17 * s), Size(4.5f * s, 3.5f * s))
            }
            Glyph.MOON -> drawPath(Path().apply {
                moveTo(15 * s, 2.5f * s)
                cubicTo(9 * s, 3.5f * s, 5.5f * s, 8 * s, 5.5f * s, 12.5f * s)
                cubicTo(5.5f * s, 17.5f * s, 9.5f * s, 21.5f * s, 14.5f * s, 21.5f * s)
                cubicTo(17 * s, 21.5f * s, 19.3f * s, 20.4f * s, 20.8f * s, 18.6f * s)
                cubicTo(15 * s, 18.5f * s, 11 * s, 14.5f * s, 11 * s, 9.5f * s)
                cubicTo(11 * s, 6.8f * s, 12.5f * s, 4.2f * s, 15 * s, 2.5f * s)
                close()
            }, tint)
            Glyph.FLAME -> drawPath(Path().apply {
                moveTo(12 * s, 2 * s)
                cubicTo(13 * s, 6 * s, 18.5f * s, 9 * s, 18.5f * s, 14.5f * s)
                cubicTo(18.5f * s, 18.6f * s, 15.6f * s, 21.5f * s, 12 * s, 21.5f * s)
                cubicTo(8.4f * s, 21.5f * s, 5.5f * s, 18.6f * s, 5.5f * s, 14.5f * s)
                cubicTo(5.5f * s, 11.5f * s, 7 * s, 9.5f * s, 8.5f * s, 8 * s)
                cubicTo(8.5f * s, 10.5f * s, 9.5f * s, 12 * s, 11 * s, 12.5f * s)
                cubicTo(10.5f * s, 8.5f * s, 11 * s, 5 * s, 12 * s, 2 * s)
                close()
            }, tint)
            Glyph.ROUTE -> {
                drawCircle(tint, 2.6f * s, Offset(5.5f * s, 18.5f * s))
                drawCircle(tint, 2.6f * s, Offset(18.5f * s, 5.5f * s))
                drawPath(Path().apply {
                    moveTo(5.5f * s, 18.5f * s); cubicTo(5.5f * s, 12 * s, 18.5f * s, 13 * s, 18.5f * s, 9 * s)
                }, tint, style = Stroke(2f * s, cap = StrokeCap.Round,
                    pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(2.5f * s, 2.5f * s))))
            }
            Glyph.WATCH -> {
                drawRoundRect(tint, Offset(9 * s, 1.5f * s), Size(6 * s, 4 * s), CornerRadius(1 * s))
                drawRoundRect(tint, Offset(9 * s, 18.5f * s), Size(6 * s, 4 * s), CornerRadius(1 * s))
                drawCircle(tint, 7 * s, Offset(12 * s, 12 * s), style = stroke)
                drawLine(tint, Offset(12 * s, 12 * s), Offset(12 * s, 8 * s), 1.8f * s, StrokeCap.Round)
                drawLine(tint, Offset(12 * s, 12 * s), Offset(14.8f * s, 13.5f * s), 1.8f * s, StrokeCap.Round)
            }
        }
    }
}

@Suppress("unused")
private fun DrawScope.unused() = Unit
