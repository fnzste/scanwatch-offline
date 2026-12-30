package space.stecher.scanwatch.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import kotlinx.coroutines.launch
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Store

/** Round badge with a glyph, used in lists and headers. */
@Composable
fun GlyphBadge(g: Glyph, c: CategoryColors, size: Int = 40) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(c.card), contentAlignment = Alignment.Center) {
        GlyphIcon(g, c.accent, (size * 0.55f).dp)
    }
}

/** Dashboard tile: category colour, label, big value, small sparkline. */
@Composable
fun MetricTile(label: String, value: String, unit: String, sub: String, glyph: Glyph, cat: HealthCategory,
               points: List<Store.Point>, modifier: Modifier = Modifier,
               chart: (@Composable () -> Unit)? = null, onClick: () -> Unit) {
    val c = categoryColors(cat)
    Surface(modifier.clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = c.card) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(glyph, c.accent, 20.dp)
                Spacer(Modifier.width(8.dp))
                Text(label, style = MaterialTheme.typography.labelLarge, color = c.onCard, maxLines = 1,
                    overflow = TextOverflow.Ellipsis)
            }
            Spacer(Modifier.height(14.dp))
            Row(verticalAlignment = Alignment.Bottom) {
                Text(value, style = ValueStyle, color = c.onCard)
                Spacer(Modifier.width(4.dp))
                Text(unit, style = MaterialTheme.typography.titleSmall, color = c.onCard.copy(alpha = 0.75f),
                    modifier = Modifier.padding(bottom = 5.dp))
            }
            Text(sub, style = MaterialTheme.typography.labelSmall, color = c.onCard.copy(alpha = 0.7f))
            Spacer(Modifier.height(10.dp))
            if (chart != null) chart() else Sparkline(points, c.accent, Modifier.fillMaxWidth().height(28.dp))
        }
    }
}

@Composable
fun Sparkline(points: List<Store.Point>, color: Color, modifier: Modifier) {
    Canvas(modifier) {
        if (points.size < 2) {
            drawLine(color.copy(alpha = 0.3f), androidx.compose.ui.geometry.Offset(0f, size.height / 2),
                androidx.compose.ui.geometry.Offset(size.width, size.height / 2), 2.dp.toPx(), StrokeCap.Round)
            return@Canvas
        }
        val minV = points.minOf { it.value }; val maxV = points.maxOf { it.value }
        val span = (maxV - minV).takeIf { it > 0 } ?: 1.0
        val t0 = points.first().utc; val t1 = points.last().utc
        val path = Path()
        points.forEachIndexed { i, p ->
            val x = if (t1 > t0) size.width * (p.utc - t0) / (t1 - t0).toFloat() else 0f
            val y = size.height * (1 - ((p.value - minV) / span)).toFloat()
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, color, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** White card with a title, like the grouped sections of the original app. */
@Composable
fun SectionCard(title: String? = null, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(modifier.fillMaxWidth(), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(vertical = 8.dp)) {
            title?.let {
                Text(it, style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
            }
            content()
        }
    }
}

/** Settings row that expands its content in place. */
@Composable
fun ExpandableRow(title: String, subtitle: String? = null, glyph: Glyph? = null, cat: HealthCategory? = null,
                  initiallyOpen: Boolean = false, divider: Boolean = true,
                  icon: androidx.compose.ui.graphics.vector.ImageVector? = null, content: @Composable ColumnScope.() -> Unit) {
    var open by remember { mutableStateOf(initiallyOpen) }
    Column {
        Row(Modifier.fillMaxWidth().clickable { open = !open }.padding(horizontal = 16.dp, vertical = 14.dp),
            verticalAlignment = Alignment.CenterVertically) {
            if (icon != null) {
                Icon(icon, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.width(14.dp))
            } else if (glyph != null) {
                if (cat != null) GlyphBadge(glyph, categoryColors(cat), 36)
                else GlyphIcon(glyph, MaterialTheme.colorScheme.onSurfaceVariant, 24.dp)
                Spacer(Modifier.width(14.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.titleSmall)
                subtitle?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
            }
            Icon(if (open) Icons.Filled.KeyboardArrowDown else Icons.Filled.KeyboardArrowRight, null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        AnimatedVisibility(open) {
            Column(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp),
                content = content)
        }
        if (divider) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Large page title like "Heute". */
@Composable
fun PageTitle(title: String, subtitle: String? = null, trailing: @Composable (() -> Unit)? = null) {
    Row(Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.headlineLarge)
            subtitle?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) }
        }
        trailing?.invoke()
    }
}


/** Steps tile: today against the goal, plus the last 7 days as small bars (today highlighted). */
@Composable
fun StepsTile(days: List<Store.Point>, goal: Int, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val c = categoryColors(HealthCategory.ACTIVITY)
    val today = days.lastOrNull()?.value ?: 0.0
    val fmt = { v: Double -> "%,d".format(java.util.Locale.GERMANY, v.toLong()) }
    Surface(modifier.clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = c.card) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.STEPS, c.accent, 20.dp)
                Spacer(Modifier.width(8.dp))
                Text("Schritte", style = MaterialTheme.typography.labelLarge, color = c.onCard)
            }
            Spacer(Modifier.height(14.dp))
            Text(fmt(today), style = ValueStyle, color = c.onCard)
            Text("von ${fmt(goal.toDouble())} heute", style = MaterialTheme.typography.labelSmall, color = c.onCard.copy(alpha = 0.7f))
            Spacer(Modifier.height(8.dp))
            // progress towards today's goal
            Box(Modifier.fillMaxWidth().height(6.dp).clip(CircleShape).background(c.onCard.copy(alpha = 0.15f))) {
                Box(Modifier.fillMaxWidth((today / goal).toFloat().coerceIn(0f, 1f)).height(6.dp).clip(CircleShape).background(c.accent))
            }
            Spacer(Modifier.height(8.dp))
            val max = maxOf(days.maxOfOrNull { it.value } ?: 0.0, goal.toDouble())
            Canvas(Modifier.fillMaxWidth().height(28.dp)) {
                val n = days.size.coerceAtLeast(1)
                val slot = size.width / n
                val w = slot * 0.55f
                days.forEachIndexed { i, p ->
                    val h = (size.height * (p.value / max)).toFloat().coerceAtLeast(2.dp.toPx())
                    val x = slot * i + (slot - w) / 2
                    drawRoundRect(if (i == days.lastIndex) c.accent else c.accent.copy(alpha = 0.4f),
                        androidx.compose.ui.geometry.Offset(x, size.height - h), androidx.compose.ui.geometry.Size(w, h),
                        androidx.compose.ui.geometry.CornerRadius(2.dp.toPx()))
                }
            }
        }
    }
}

/**
 * Swipe through periods (days / weeks / months) with motion, like the Withings pager.
 * [gesture] goes on the whole page, [content] on the parts that change with the period (charts, cards):
 * the content follows the finger, slides in from the side on a change and springs back if the swipe was too short.
 * Swipe right → older ([onPrev]), swipe left → newer ([onNext]). [key] is (mode, period index) – a change of the index
 * within the same mode (also by arrow or tab) slides the new content in; a mode change does not.
 */
class PeriodSwipe internal constructor(val gesture: Modifier, val content: Modifier)

@Composable
fun rememberPeriodSwipe(key: Pair<Int, Int>, canPrev: Boolean, canNext: Boolean, onPrev: () -> Unit, onNext: () -> Unit): PeriodSwipe {
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val x = remember { androidx.compose.animation.core.Animatable(0f) }
    var width by remember { mutableStateOf(1f) }
    val prev by androidx.compose.runtime.rememberUpdatedState(onPrev)
    val next by androidx.compose.runtime.rememberUpdatedState(onNext)
    val cp by androidx.compose.runtime.rememberUpdatedState(canPrev)
    val cn by androidx.compose.runtime.rememberUpdatedState(canNext)
    val threshold = with(androidx.compose.ui.platform.LocalDensity.current) { 72.dp.toPx() }
    val spring = androidx.compose.animation.core.spring<Float>(dampingRatio = 0.85f, stiffness = 380f)
    var last by remember { mutableStateOf(key) }
    // new period: slide in from the side it comes from (newer from the right, older from the left)
    androidx.compose.runtime.LaunchedEffect(key) {
        val old = last; last = key
        if (old.first == key.first && old.second != key.second) {
            x.snapTo(if (key.second > old.second) width * 0.35f else -width * 0.35f)
            x.animateTo(0f, spring)
        }
    }
    val gesture = Modifier.pointerInput(Unit) {
        detectHorizontalDragGestures(
            onDragEnd = {
                when {
                    x.value > threshold && cp -> prev()
                    x.value < -threshold && cn -> next()
                    else -> scope.launch { x.animateTo(0f, spring) }
                }
            },
            onDragCancel = { scope.launch { x.animateTo(0f, spring) } },
        ) { change, d ->
            change.consume()
            // resistance where there is nothing more to show
            val allowed = if (x.value + d > 0) cp else cn
            scope.launch { x.snapTo(x.value + if (allowed) d else d * 0.25f) }
        }
    }
    val content = Modifier
        .onSizeChanged { width = it.width.toFloat().coerceAtLeast(1f) }
        .graphicsLayer {
            translationX = x.value
            alpha = 1f - (kotlin.math.abs(x.value) / width).coerceIn(0f, 0.6f)
        }
    return PeriodSwipe(gesture, content)
}
