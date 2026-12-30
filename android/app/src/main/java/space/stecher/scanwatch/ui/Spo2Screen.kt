package space.stecher.scanwatch.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.Spo2
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/*
 * "Sauerstoffsättigung" like the Withings app: Tag (circle with the average and status, gauge 85–100 %, explanation,
 * list of measurements) and Monat (calendar + awake / sleep averages). Our extra: the night curve of the automatic
 * measurements during sleep, in the sleep-analysis style.
 */

private val SPO2_NORMAL = Color(0xFF6DB36D)
private val SPO2_BELOW = Color(0xFF9CC57A)
private val SPO2_LOW = Color(0xFFF2C94C)
private val SPO2_NIGHT = Color(0xFF18A9E8)

private fun statusColor(s: Spo2.Status, neutral: Color) = when (s) {
    Spo2.Status.NORMAL -> SPO2_NORMAL; Spo2.Status.BELOW_AVERAGE -> SPO2_BELOW; Spo2.Status.LOW -> SPO2_LOW; Spo2.Status.INCONCLUSIVE -> neutral
}

private fun description(s: Spo2.Status?, sleepOnly: Boolean): String = when {
    s == Spo2.Status.INCONCLUSIVE ->
        "Die Uhr konnte die Sauerstoffsättigung nicht bestimmen, weil bei der Messung etwas gestört hat. Arm ruhig auf einer Unterlage " +
            "ablegen, Armband etwas fester ziehen, Hand flach und offen halten und erneut messen."
    s == Spo2.Status.LOW ->
        "Unter 90 % kann der Wert auf einen niedrigen Sauerstoffgehalt im Blut (Hypoxämie) hindeuten. Messwerte hängen u. a. von " +
            "Gesundheitszustand, Umgebung und Messung ab. Bei wiederholt niedrigen Werten oder Beschwerden ärztlich abklären lassen."
    s == Spo2.Status.BELOW_AVERAGE ->
        "Der Sauerstoffgehalt im Blut liegt unter dem Durchschnitt, ist aber noch im normalen Bereich. Messwerte hängen u. a. von " +
            "Gesundheitszustand, Umgebung und Messung ab."
    sleepOnly ->
        "Die Sauerstoffsättigung (SpO2) zeigt, wie viel Sauerstoff deine roten Blutkörperchen transportieren. Im Schlaf misst die Uhr " +
            "automatisch etwa alle 30 Minuten; oben steht der Durchschnitt dieser Werte. Wiederholt niedrige Werte im Schlaf können ein " +
            "Hinweis auf Atemprobleme sein."
    else ->
        "Die Sauerstoffsättigung (SpO2) zeigt, wie viel Sauerstoff deine roten Blutkörperchen transportieren. Die Ergebnisse hängen u. a. " +
            "von Gesundheitszustand, Umgebung und der Messung ab. Liegen sie dauerhaft unter 95 % oder hast du Beschwerden, sprich mit " +
            "deiner Ärztin oder deinem Arzt."
}

private class Spo2Data(val days: Map<Long, Spo2.Day>, val first: Long)

private fun loadSpo2(wm: WatchManager): Spo2Data {
    val s = wm.store
    // spot measurements: type 54 = SpO2; a group with only type 89 (no ECG values) is a failed SpO2 measurement
    val manual = s.measurements().filter { !it.hasEcg && (54 in it.values || (89 in it.values && 11 !in it.values && 130 !in it.values)) }
        .map { Spo2.Manual(it.utc, it.values[54]?.takeIf { v -> v >= 0.1 }) }
    val night = s.spo2Series(System.currentTimeMillis() / 1000 - 400 * 86400L)
    val days = Spo2.days(manual, night)
    return Spo2Data(days, days.keys.minOrNull() ?: Days.start(0, System.currentTimeMillis() / 1000))
}

@Composable
fun Spo2Screen(wm: WatchManager, onBack: () -> Unit) {
    val data by produceState<Spo2Data?>(null) { value = withContext(Dispatchers.IO) { loadSpo2(wm) } }
    var month by remember { mutableStateOf(false) }
    var offset by remember { mutableIntStateOf(0) }          // 0 = today, -1 = yesterday, …
    var allOpen by remember { mutableStateOf(false) }
    BackHandler(enabled = allOpen) { allOpen = false }
    val d = data
    val today = Days.start(0, System.currentTimeMillis() / 1000)
    val days = remember(d) {
        if (d == null) listOf(today) else generateSequence(Days.start(0, d.first)) { Days.next(it) }.takeWhile { it <= today }.toList().ifEmpty { listOf(today) }
    }
    val idx = (days.lastIndex + offset).coerceIn(0, days.lastIndex)
    val day = d?.days?.get(days[idx])
    if (allOpen && day != null) { Spo2AllMeasurements(day) { allOpen = false }; return }
    val sw = rememberPeriodSwipe(0 to offset, idx > 0, offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(rememberScrollState()).then(if (month) Modifier else sw.gesture)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Sauerstoffsättigung", style = MaterialTheme.typography.titleLarge)
        }
        Pills(listOf("Tag", "Monat"), if (month) 1 else 0) { month = it == 1 }
        if (d == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        if (month) { Spo2Month(d, days[idx]) { u -> offset = days.indexOf(u) - days.lastIndex; month = false }; return@Column }
        val fmt = SimpleDateFormat("EE, d. MMM", Locale.GERMANY)
        PeriodTabs(days.size, idx, { i -> if (days[i] == today) "Heute" else fmt.format(Date(days[i] * 1000)) }) { offset = it - days.lastIndex }
        Column(sw.content) { Spo2DayView(day) { allOpen = true } }
    }
}

@Composable
private fun Spo2DayView(day: Spo2.Day?, onAll: () -> Unit) {
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    if (day == null || (day.manual.isEmpty() && day.night.isEmpty())) {
        Text("An diesem Tag wurde keine Sauerstoffsättigung gemessen.", Modifier.fillMaxWidth().padding(32.dp),
            textAlign = TextAlign.Center, color = muted)
        return
    }
    val awake = day.awakeAvg; val sleep = day.sleepAvg
    val sleepOnly = awake == null && day.manual.none() && sleep != null
    val main = awake ?: if (day.manual.isNotEmpty() && sleep == null) null else sleep
    val st = if (main == null) Spo2.Status.INCONCLUSIVE else Spo2.status(main)
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column(Modifier.fillMaxWidth().padding(16.dp)) {
            Text(if (sleepOnly) "Durchschnitt im Schlaf" else "Durchschnitt im Wachzustand", style = MaterialTheme.typography.titleMedium)
            Box(Modifier.fillMaxWidth().padding(vertical = 16.dp), contentAlignment = Alignment.Center) {
                Box(Modifier.size(200.dp).clip(CircleShape).background(statusColor(st, MaterialTheme.colorScheme.surfaceVariant)),
                    contentAlignment = Alignment.Center) {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(main?.let { "%.0f%%".format(it) } ?: "--", fontSize = 40.sp, fontWeight = FontWeight.Bold,
                            color = if (st == Spo2.Status.INCONCLUSIVE) MaterialTheme.colorScheme.onSurface else Color(0xFF15211A))
                        Text(st.label, style = MaterialTheme.typography.titleMedium,
                            color = if (st == Spo2.Status.INCONCLUSIVE) MaterialTheme.colorScheme.onSurface else Color(0xFF15211A))
                    }
                }
            }
            Spo2Gauge(main)
        }
    }
    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionCard {
            Text(description(if (main == null) Spo2.Status.INCONCLUSIVE else st, sleepOnly), Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                style = MaterialTheme.typography.bodyLarge)
        }
        // awake and sleep on the same day: the second average as a row (Withings month card style)
        if (!sleepOnly && sleep != null) SectionCard {
            AvgRow("Durchschnitt im Schlaf", sleep)
        }
        // our extra: the automatic night values as a curve (sleep-analysis style, tappable)
        if (day.night.size >= 2) {
            Text("Im Schlaf", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            SectionCard {
                Box(Modifier.padding(16.dp)) {
                    NightCurve(day.night, day.night.first().utc - 900, day.night.last().utc + 900, Modifier.fillMaxWidth().height(196.dp), "%", axisMax = 100.0)
                }
                Text("Automatische Messungen im Schlaf (etwa alle 30 Minuten). Min. %.0f %% · Max. %.0f %%".format(
                    day.night.minOf { it.value }, day.night.maxOf { it.value }), Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
                    style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
        if (day.manual.isNotEmpty()) {
            Text("Messungen", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            SectionCard {
                day.manual.take(3).forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ManualRow(m)
                }
                if (day.manual.size > 3) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().clickable(onClick = onAll).padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text("${day.manual.size - 3} weitere Messungen", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                        Icon(Icons.Filled.KeyboardArrowRight, null)
                    }
                }
            }
        }
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun AvgRow(label: String, v: Double?) {
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        if (v != null) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(Spo2.status(v), MaterialTheme.colorScheme.outline)))
            Spacer(Modifier.width(8.dp))
            Text("%.0f".format(v), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text(" %", style = MaterialTheme.typography.titleSmall)
        } else Text("–", style = MaterialTheme.typography.headlineSmall)
    }
}

@Composable
private fun ManualRow(m: Spo2.Manual) {
    val st = Spo2.status(m.value)
    Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(st, MaterialTheme.colorScheme.outline)))
        Spacer(Modifier.width(16.dp))
        Column(Modifier.weight(1f)) {
            Text(st.label, style = MaterialTheme.typography.bodyLarge)
            Text(SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(m.utc * 1000)) + " · Manuell",
                style = MaterialTheme.typography.titleSmall.copy(fontWeight = FontWeight.Bold))
        }
        Text(m.value?.let { "%.0f".format(it) } ?: "--", style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold))
        if (m.value != null) Text(" %", style = MaterialTheme.typography.titleSmall)
    }
}

/** Gauge 85–100 %: Niedrig (yellow, below 90) | Unterdurchschnittlich (90–95) | Normal (95–100), marker at the value. */
@Composable
private fun Spo2Gauge(v: Double?) {
    val ink = MaterialTheme.colorScheme.onSurface
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val lo = Spo2.GAUGE_MIN; val hi = 100.0
    fun f(x: Double) = ((x - lo) / (hi - lo)).toFloat().coerceIn(0f, 1f)
    Column {
        Box(Modifier.fillMaxWidth()) {
            Text("< 85%", style = MaterialTheme.typography.labelMedium, color = muted)
            Row(Modifier.fillMaxWidth()) {
                Spacer(Modifier.weight(f(90.0)))
                Text("90%", style = MaterialTheme.typography.labelMedium, color = muted)
                Spacer(Modifier.weight(f(95.0) - f(90.0)))
                Text("95%", style = MaterialTheme.typography.labelMedium, color = muted)
                Spacer(Modifier.weight(1f - f(95.0)))
                Text("100%", style = MaterialTheme.typography.labelMedium, color = muted)
            }
        }
        Canvas(Modifier.fillMaxWidth().height(22.dp)) {
            val h = 6.dp.toPx(); val y = size.height - h - 2.dp.toPx(); val gap = 2.dp.toPx()
            fun seg(a: Double, b: Double, c: Color) = drawRoundRect(c, Offset(size.width * f(a) + gap / 2, y),
                Size(size.width * (f(b) - f(a)) - gap, h), CornerRadius(h / 2))
            seg(lo, 90.0, SPO2_LOW); seg(90.0, 95.0, SPO2_BELOW); seg(95.0, hi, SPO2_NORMAL)
            v?.let {
                val x = size.width * f(it)
                drawLine(ink, Offset(x, 4.dp.toPx()), Offset(x, y + h), 2.dp.toPx())
                drawCircle(ink, 5.dp.toPx(), Offset(x, 5.dp.toPx()))
            }
        }
        Row(Modifier.fillMaxWidth()) {
            Text("Niedrig", Modifier.weight(f(90.0)), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted)
            Text("Unterdurchschnittlich", Modifier.weight(f(95.0) - f(90.0)), textAlign = TextAlign.Center, maxLines = 1,
                style = MaterialTheme.typography.labelSmall, color = muted)
            Text("Normal", Modifier.weight(1f - f(95.0)), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted)
        }
    }
}

@Composable
private fun Spo2AllMeasurements(day: Spo2.Day, onBack: () -> Unit) {
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Messungen", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Manuelle Messungen", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
            SectionCard {
                day.manual.forEachIndexed { i, m ->
                    if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    ManualRow(m)
                }
            }
            if (day.night.isNotEmpty()) {
                Text("Kontinuierliche Messungen", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                SectionCard {
                    day.night.sortedByDescending { it.utc }.forEachIndexed { i, p ->
                        if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(12.dp).clip(CircleShape).background(statusColor(Spo2.status(p.value), MaterialTheme.colorScheme.outline)))
                            Spacer(Modifier.width(16.dp))
                            Text(SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(p.utc * 1000)) + " · im Schlaf", Modifier.weight(1f))
                            Text("%.0f %%".format(p.value), style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

// ---- Monat ----------------------------------------------------------------------------------------------------------

@Composable
private fun Spo2Month(d: Spo2Data, around: Long, onOpen: (Long) -> Unit) {
    var shift by remember { mutableIntStateOf(0) }
    val month = monthShift(around, shift)
    val neutral = MaterialTheme.colorScheme.outline
    val inMonth = d.days.filterKeys { sameMonth(it, month) }
    val byDom = inMonth.entries.associate { (k, v) -> dayOfMonth(k) to (k to v) }
    MonthGrid(month, monthShift(month, 1) <= System.currentTimeMillis() / 1000, { shift += it },
        dot = { dom -> byDom[dom]?.second?.let { statusColor(Spo2.status(it.main), neutral) } },
        onDay = { dom -> byDom[dom]?.first?.let(onOpen) })
    Column(Modifier.padding(16.dp)) {
        SectionCard {
            val awake = inMonth.values.flatMap { it.manual }.mapNotNull { it.value }.takeIf { it.isNotEmpty() }?.average()
            val sleep = inMonth.values.flatMap { it.night }.map { it.value }.takeIf { it.isNotEmpty() }?.average()
            AvgRow("Durchschnitt im Wachzustand", awake)
            HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
            AvgRow("Durchschnitt im Schlaf", sleep)
        }
    }
}
