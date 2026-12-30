package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.SleepScore
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

enum class SleepMode(val label: String) { DAY("Tag"), WEEK("Woche"), MONTH("Monat") }

/** "Tag  Woche  Monat" with the selected one as a pill, like the Withings header. */
@Composable
fun ModePills(mode: SleepMode, onChange: (SleepMode) -> Unit) {
    val pill = MaterialTheme.colorScheme.secondaryContainer
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        SleepMode.entries.forEach { m ->
            val sel = m == mode
            Text(m.label, Modifier.padding(horizontal = 4.dp).clip(RoundedCornerShape(50))
                .background(if (sel) pill else Color.Transparent).clickable { onChange(m) }
                .padding(horizontal = 18.dp, vertical = 8.dp),
                style = MaterialTheme.typography.titleMedium,
                color = if (sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
        }
    }
}

/** Previous | current (underlined) | next, used for nights, weeks and months. */
@Composable
fun PeriodTabs(count: Int, idx: Int, label: (Int) -> String, onSelect: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.Bottom) {
        Box(Modifier.weight(1f).clickable(enabled = idx > 0) { onSelect(idx - 1) }.padding(12.dp), contentAlignment = Alignment.CenterStart) {
            if (idx > 0) Text(label(idx - 1), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
        Column(Modifier.weight(1.3f), horizontalAlignment = Alignment.CenterHorizontally) {
            Text(label(idx), Modifier.padding(vertical = 12.dp), style = MaterialTheme.typography.titleMedium, maxLines = 1)
            Box(Modifier.fillMaxWidth().height(2.dp).background(MaterialTheme.colorScheme.onSurface))
        }
        Box(Modifier.weight(1f).clickable(enabled = idx < count - 1) { onSelect(idx + 1) }.padding(12.dp), contentAlignment = Alignment.CenterEnd) {
            if (idx < count - 1) Text(label(idx + 1), color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
}

// ---- grouping ------------------------------------------------------------------------------------------------------

/** Local day a night belongs to: the day you wake up (Withings shows the night on the morning's date). */
fun nightDay(n: Sleep.Night): Long = Days.start(0, n.sleepEnd)

private fun cal(utc: Long) = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; timeInMillis = utc * 1000 }

/** Monday 00:00 of the week containing [day]. */
fun weekStart(day: Long): Long = cal(day).apply {
    set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    set(Calendar.DAY_OF_WEEK, Calendar.MONDAY)
}.timeInMillis / 1000

/** First day of the month containing [day]. */
fun monthStart(day: Long): Long = cal(day).apply {
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis / 1000

private fun addDays(day: Long, n: Int) = cal(day).apply { add(Calendar.DAY_OF_YEAR, n) }.timeInMillis / 1000
private fun addMonths(day: Long, n: Int) = cal(day).apply { add(Calendar.MONTH, n) }.timeInMillis / 1000

/** All period starts from the first night up to today (oldest first). */
fun periods(nights: List<Sleep.Night>, mode: SleepMode): List<Long> {
    val now = System.currentTimeMillis() / 1000
    val first = nights.firstOrNull()?.let { nightDay(it) } ?: Days.start(0, now)
    val out = ArrayList<Long>()
    var p = if (mode == SleepMode.WEEK) weekStart(first) else monthStart(first)
    val last = if (mode == SleepMode.WEEK) weekStart(Days.start(0, now)) else monthStart(Days.start(0, now))
    while (p <= last) { out += p; p = if (mode == SleepMode.WEEK) addDays(p, 7) else addMonths(p, 1) }
    return out
}

private val dayMonth = SimpleDateFormat("d. MMM", Locale.GERMANY)
private val monthName = SimpleDateFormat("MMMM", Locale.GERMANY)
private val monthYear = SimpleDateFormat("MMMM yyyy", Locale.GERMANY)

fun periodLabel(starts: List<Long>, i: Int, mode: SleepMode): String {
    val fromEnd = starts.lastIndex - i
    return when (mode) {
        SleepMode.WEEK -> when (fromEnd) { 0 -> "Diese Woche"; 1 -> "Letzte Woche"
            else -> "${dayMonth.format(Date(starts[i] * 1000))} – ${dayMonth.format(Date(addDays(starts[i], 6) * 1000))}" }
        SleepMode.MONTH -> when (fromEnd) { 0 -> "Diesen Monat"; 1 -> "Letzten Monat"
            else -> (if (cal(starts[i]).get(Calendar.YEAR) == cal(System.currentTimeMillis() / 1000).get(Calendar.YEAR)) monthName else monthYear)
                .format(Date(starts[i] * 1000)) }
        SleepMode.DAY -> ""
    }
}

// ---- views ---------------------------------------------------------------------------------------------------------

private val weekLetters = listOf("M", "D", "M", "D", "F", "S", "S")

/** Week: bars bedtime → wake time per day in the index colour, summary, small index rings (Withings "Woche"). */
@Composable
fun WeekView(start: Long, nights: List<Sleep.Night>, indices: List<Int>, onOpen: (Int) -> Unit) {
    val days = (0 until 7).map { addDays(start, it) }
    // index of the night per day (the last one if there are several)
    val perDay = days.map { d -> nights.indices.lastOrNull { nightDay(nights[it]) == d } }
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val shown = perDay.filterNotNull()
    Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
        if (shown.isEmpty()) {
            Text("Keine Nächte in dieser Woche", Modifier.padding(32.dp).fillMaxWidth(), textAlign = TextAlign.Center,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            val bed = shown.map { SleepScore.minutesFrom18(nights[it].sleepStart).toDouble() }
            val wake = shown.map { SleepScore.minutesFrom18(nights[it].sleepEnd).toDouble() }
            val step = if (wake.max() - bed.min() > 9 * 60) 180.0 else 120.0
            val lo = Math.floor((bed.min() - 20) / step) * step
            val hi = maxOf(Math.ceil((wake.max() + 20) / step) * step, lo + 3 * step)
            Canvas(Modifier.fillMaxWidth().height(300.dp).pointerInput(perDay) {
                detectTapGestures { o -> val k = ((o.x / (size.width - 56.dp.toPx())) * 7).toInt().coerceIn(0, 6); perDay[k]?.let(onOpen) }
            }) {
                val labelW = 56.dp.toPx(); val w = size.width - labelW
                fun y(m: Double) = (size.height * ((m - lo) / (hi - lo))).toFloat()
                var t = lo
                while (t <= hi + 1) {
                    drawLine(grid, Offset(0f, y(t)), Offset(size.width, y(t)), 1f)
                    val r = tm.measure(clock18(t), style)
                    drawText(r, topLeft = Offset(size.width - r.size.width, (y(t) + 2.dp.toPx()).coerceAtMost(size.height - r.size.height)))
                    t += step
                }
                val slot = w / 7f
                perDay.forEachIndexed { k, ni ->
                    ni ?: return@forEachIndexed
                    val n = nights[ni]
                    val cx = slot * k + slot / 2
                    drawLine(SleepColors.of(SleepScore.indexStatus(indices[ni])),
                        Offset(cx, y(SleepScore.minutesFrom18(n.sleepStart).toDouble())),
                        Offset(cx, y(SleepScore.minutesFrom18(n.sleepEnd).toDouble())), 9.dp.toPx(), StrokeCap.Round)
                }
            }
        }
        DayLetters(Modifier.padding(end = 56.dp))
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PeriodSummary(shown.map { nights[it] }, shown.map { indices[it] })
        Text("Schlafqualitäts-Index", Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        SectionCard {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp, horizontal = 8.dp)) {
                perDay.forEachIndexed { k, ni ->
                    Column(Modifier.weight(1f).clickable(enabled = ni != null) { ni?.let(onOpen) }, horizontalAlignment = Alignment.CenterHorizontally) {
                        Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                            if (ni != null) { IndexRing(indices[ni], Modifier.size(40.dp)); Text("${indices[ni]}", style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold)) }
                        }
                        Spacer(Modifier.height(8.dp))
                        Text(weekLetters[k], style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
        }
    }
}

/** Month: calendar with one circle per day in the index colour (Withings "Monat"). */
@Composable
fun MonthView(start: Long, nights: List<Sleep.Night>, indices: List<Int>, onOpen: (Int) -> Unit) {
    val c = cal(start)
    val daysInMonth = c.getActualMaximum(Calendar.DAY_OF_MONTH)
    val lead = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7          // Monday = 0
    val days = (0 until daysInMonth).map { addDays(start, it) }
    val perDay = days.map { d -> nights.indices.lastOrNull { nightDay(nights[it]) == d } }
    val today = Days.start(0, System.currentTimeMillis() / 1000)
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
        val cells = List(lead) { -1 } + days.indices.toList()
        cells.chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                (0 until 7).forEach { k ->
                    val di = week.getOrNull(k) ?: -1
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (di >= 0) {
                            val ni = perDay[di]
                            val bg = ni?.let { SleepColors.of(SleepScore.indexStatus(indices[it])) }
                            Box(Modifier.size(40.dp).clip(CircleShape)
                                .background(bg ?: Color.Transparent)
                                .clickable(enabled = ni != null) { ni?.let(onOpen) },
                                contentAlignment = Alignment.Center) {
                                Text("${di + 1}", style = MaterialTheme.typography.bodyMedium,
                                    color = when {
                                        bg == SleepColors.OK -> Color.White.copy(alpha = 0.95f)
                                        bg != null -> Color.White
                                        days[di] > today -> MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.4f)
                                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                                    })
                            }
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
        DayLetters()
    }
    Column(Modifier.padding(16.dp)) {
        val shown = perDay.filterNotNull()
        PeriodSummary(shown.map { nights[it] }, shown.map { indices[it] })
    }
}

@Composable
private fun DayLetters(modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().padding(top = 8.dp)) {
        weekLetters.forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge) }
    }
}

/** Average index, average sleep on weekdays (nights ending Mon–Fri) and on the weekend (Sat, Sun). */
@Composable
private fun PeriodSummary(nights: List<Sleep.Night>, indices: List<Int>) {
    SectionCard {
        Column(Modifier.padding(horizontal = 16.dp)) {
            Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                Text("Durchschnittliche Punktzahl", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                if (indices.isEmpty()) Text("–", style = MaterialTheme.typography.headlineMedium)
                else {
                    val avg = Math.round(indices.average()).toInt()
                    Box(Modifier.size(14.dp).clip(CircleShape).background(SleepColors.of(SleepScore.indexStatus(avg))))
                    Spacer(Modifier.width(10.dp))
                    Text("$avg", style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
                }
            }
            fun avgSleep(weekend: Boolean): String {
                val sel = nights.filter { val d = cal(nightDay(it)).get(Calendar.DAY_OF_WEEK)
                    (d == Calendar.SATURDAY || d == Calendar.SUNDAY) == weekend }
                return if (sel.isEmpty()) "–" else hMin(sel.map { it.asleep }.average().toLong())
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SummaryRow("Wochentag-Durchschnitt", avgSleep(false))
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SummaryRow("Wochenend-Durchschnitt", avgSleep(true))
        }
    }
}

@Composable
private fun SummaryRow(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
    }
}

/** Small ring: grey track, coloured arc for the index. */
@Composable
fun IndexRing(index: Int, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Canvas(modifier.aspectRatio(1f)) {
        val sw = 3.dp.toPx()
        drawArc(track, -90f, 360f, false, style = Stroke(sw), topLeft = Offset(sw / 2, sw / 2),
            size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw))
        drawArc(SleepColors.of(SleepScore.indexStatus(index)), -90f, 360f * index / 100f, false, style = Stroke(sw, cap = StrokeCap.Round),
            topLeft = Offset(sw / 2, sw / 2), size = androidx.compose.ui.geometry.Size(size.width - sw, size.height - sw))
    }
}

private fun clock18(m: Double): String { val t = ((m.toInt() + 18 * 60) % 1440); return "%02d:%02d".format(t / 60, t % 60) }
