package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val hm = SimpleDateFormat("HH:mm", Locale.GERMANY)
private val nightFmt = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
private fun clock(utc: Long) = hm.format(Date(utc * 1000))
fun hMin(s: Long): String = "%d h %02d".format(s / 3600, (s % 3600) / 60)
private fun minutes(s: Long) = "${s / 60} min"

/** Stage colours: lighter = closer to awake, like the original hypnogram. */
@Composable
private fun stageColor(level: Int): Color = SleepColors.of(level)

private fun stageName(level: Int) = when (level) {
    Sleep.AWAKE -> "Wach"; Sleep.REM -> "REM"; Sleep.LIGHT -> "Leicht"; Sleep.DEEP -> "Tief"; else -> "Unbestimmt"
}

/** Row height in the hypnogram (Withings SleepLevel.barHeight: awake 4 … deep 1). */
private fun stageRow(level: Int) = when (level) { Sleep.AWAKE -> 0; Sleep.REM -> 1; Sleep.LIGHT -> 2; Sleep.DEEP -> 3; else -> 2 }

/** Full-width dashboard tile for last night. */
@Composable
fun SleepTile(night: Sleep.Night?, onClick: () -> Unit) {
    val c = categoryColors(HealthCategory.SLEEP)
    Surface(Modifier.fillMaxWidth().clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = c.card) {
        Column(Modifier.padding(16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GlyphIcon(Glyph.MOON, c.accent, 20.dp); Spacer(Modifier.width(8.dp))
                Text("Schlaf", style = MaterialTheme.typography.labelLarge, color = c.onCard, modifier = Modifier.weight(1f))
                night?.let { Text("${clock(it.sleepStart)} – ${clock(it.sleepEnd)}", style = MaterialTheme.typography.labelMedium,
                    color = c.onCard.copy(alpha = 0.8f)) }
            }
            Spacer(Modifier.height(12.dp))
            if (night == null) {
                Text("Noch keine Nacht aufgezeichnet", style = MaterialTheme.typography.titleMedium, color = c.onCard)
                Text("Uhr nachts tragen und morgens synchronisieren.", style = MaterialTheme.typography.labelSmall,
                    color = c.onCard.copy(alpha = 0.7f))
            } else {
                Row(verticalAlignment = Alignment.Bottom) {
                    Text("${night.asleep / 3600}", style = ValueStyle, color = c.onCard)
                    Text(" h ", style = MaterialTheme.typography.titleSmall, color = c.onCard.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = 5.dp))
                    Text("%02d".format((night.asleep % 3600) / 60), style = ValueStyle, color = c.onCard)
                    Text(" min", style = MaterialTheme.typography.titleSmall, color = c.onCard.copy(alpha = 0.75f), modifier = Modifier.padding(bottom = 5.dp))
                    Spacer(Modifier.weight(1f))
                    Text("${night.wakeUps}× wach", style = MaterialTheme.typography.labelMedium, color = c.onCard.copy(alpha = 0.8f),
                        modifier = Modifier.padding(bottom = 6.dp))
                }
                Spacer(Modifier.height(10.dp))
                TimelineBar(night, Modifier.fillMaxWidth().height(14.dp), outline = c.onCard.copy(alpha = 0.3f))
                Row(Modifier.fillMaxWidth().padding(top = 2.dp)) {
                    Text(clock(night.start), style = MaterialTheme.typography.labelSmall, color = c.onCard.copy(alpha = 0.6f), modifier = Modifier.weight(1f))
                    Text(clock(night.end), style = MaterialTheme.typography.labelSmall, color = c.onCard.copy(alpha = 0.6f))
                }
                Spacer(Modifier.height(8.dp))
                val ph = phases(night); val tot = ph.sumOf { it.second }.coerceAtLeast(1)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    ph.forEach { (lvl, d) ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(8.dp).clip(CircleShape).background(stageColor(lvl)).border(1.dp, c.onCard.copy(alpha = 0.3f), CircleShape))
                            Spacer(Modifier.width(4.dp))
                            Text("${stageName(lvl)} ${Math.round(100.0 * d / tot)} %", style = MaterialTheme.typography.labelSmall,
                                color = c.onCard.copy(alpha = 0.8f))
                        }
                    }
                }
            }
        }
    }
}

/** Phases with a duration > 0, in display order (deep, light, REM, awake, unspecified). */
fun phases(n: Sleep.Night) = listOf(Sleep.DEEP to n.deep, Sleep.LIGHT to n.light, Sleep.REM to n.rem, Sleep.AWAKE to n.awake,
    Sleep.UNSPECIFIED to n.unspecified).filter { it.second > 0 }

/** One stacked bar: each phase gets its share of the night; [gap] is the separator colour (card background). */
@Composable
fun PhaseBar(n: Sleep.Night, gap: androidx.compose.ui.graphics.Color, modifier: Modifier,
             outline: androidx.compose.ui.graphics.Color? = null) {
    val ph = phases(n); val total = ph.sumOf { it.second }.coerceAtLeast(1)
    val shape = RoundedCornerShape(50)
    Row(modifier.clip(shape).let { m -> outline?.let { m.border(1.dp, it, shape) } ?: m }) {
        ph.forEachIndexed { i, (lvl, d) ->
            Box(Modifier.weight(d.toFloat() / total).fillMaxHeight().background(stageColor(lvl)))
            if (i < ph.lastIndex) Spacer(Modifier.width(2.dp).fillMaxHeight().background(gap))
        }
    }
}

/**
 * One bar in time order: each segment sits where it happened, so the awake phases show up as orange marks
 * at the time you woke. Awake segments get a minimum width and are drawn last so short wake-ups stay visible.
 */
@Composable
fun TimelineBar(n: Sleep.Night, modifier: Modifier, outline: androidx.compose.ui.graphics.Color? = null) {
    val shape = RoundedCornerShape(50)
    val colors = listOf(Sleep.AWAKE, Sleep.REM, Sleep.LIGHT, Sleep.DEEP, Sleep.UNSPECIFIED).associateWith { stageColor(it) }
    Canvas(modifier.clip(shape).let { m -> outline?.let { m.border(1.dp, it, shape) } ?: m }) {
        val span = (n.end - n.start).coerceAtLeast(1).toFloat()
        val minAwake = 3.dp.toPx()
        n.segments.sortedBy { it.level == Sleep.AWAKE }.forEach { s ->
            var x0 = size.width * (s.start - n.start) / span
            var x1 = size.width * (s.end - n.start) / span
            if (s.level == Sleep.AWAKE && x1 - x0 < minAwake) { val m = (x0 + x1) / 2; x0 = m - minAwake / 2; x1 = m + minAwake / 2 }
            drawRect(colors[s.level] ?: colors.getValue(Sleep.UNSPECIFIED), Offset(x0, 0f), Size((x1 - x0).coerceAtLeast(1f), size.height))
        }
    }
}

@Composable
fun Hypnogram(n: Sleep.Night, modifier: Modifier, compact: Boolean = false) {
    val colors = listOf(Sleep.AWAKE, Sleep.REM, Sleep.LIGHT, Sleep.DEEP, Sleep.UNSPECIFIED).associateWith { stageColor(it) }
    Canvas(modifier) {
        val span = (n.end - n.start).coerceAtLeast(1).toFloat()
        val rowH = size.height / 4
        val gap = if (compact) 1.dp.toPx() else 2.dp.toPx()
        n.segments.forEach { s ->
            val x0 = size.width * (s.start - n.start) / span
            val x1 = size.width * (s.end - n.start) / span
            val r = stageRow(s.level)
            drawRoundRect(colors.getValue(if (s.level in colors) s.level else Sleep.UNSPECIFIED),
                Offset(x0, r * rowH + gap / 2), Size((x1 - x0).coerceAtLeast(1f), rowH - gap), CornerRadius(3.dp.toPx()))
        }
    }
}

/** Detail page of a night: the Withings-style sleep analysis (SleepAnalysis.kt). */
@Composable
fun SleepDetail(wm: WatchManager, onBack: () -> Unit, onOpenHr: () -> Unit = {}) = SleepAnalysisScreen(wm, onBack, onOpenHr)
