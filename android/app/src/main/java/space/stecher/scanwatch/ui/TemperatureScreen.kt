package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.Temperature
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * "Kontinuierliche Temperatur (Durchschnitt)" laid out like the Withings app: Tag / Woche / Monat / Jahr, day curve on a
 * fixed 35–38 °C scale with bed markers, the sleep-temperature status card ("Gewöhnlich | Erhöht", rule in
 * [Temperature]) and, per day, the detailed sleep and daytime temperature cards.
 */
enum class TempMode(val label: String) { DAY("Tag"), WEEK("Woche"), MONTH("Monat"), YEAR("Jahr") }

private val TEMP_LINE = Color(0xFF5468D4)

/** All data of the screen: readings, nights and the status of every night (by wake-up day). */
private class TempData(val pts: List<Store.Point>, val nights: List<Sleep.Night>, val statusByDay: Map<Long, Int>,
                       val dailyMean: Map<Long, Double>)

private fun loadTemp(store: Store): TempData {
    val since = System.currentTimeMillis() / 1000 - 400 * 86400L
    val pts = store.series("VasistasCbt", "temperature", since, 0.001).filter { it.value > 20 }.sortedBy { it.utc }
    val nights = store.nights(since)
    // night maximum per wake-up day, then the 16-night status like the Withings app
    val maxByDay = HashMap<Long, Double>()
    for (n in nights) {
        val r = pts.filter { it.utc >= n.start && it.utc < n.end }
        Temperature.nightValues(r, n.start)?.let { maxByDay[nightDay(n)] = it.max }
    }
    val status = maxByDay.keys.associateWith { d ->
        Temperature.status((0 until Temperature.NIGHTS).map { maxByDay[Days.start(-it, d + 43200)] })
    }
    val daily = pts.groupBy { Days.start(0, it.utc) }.mapValues { (_, v) -> v.map { it.value }.average() }
    return TempData(pts, nights, status, daily)
}

@Composable
fun TemperatureScreen(wm: WatchManager, onBack: () -> Unit) {
    val data by produceState<TempData?>(null) { value = withContext(Dispatchers.IO) { loadTemp(wm.store) } }
    var mode by remember { mutableStateOf(TempMode.DAY) }
    var offset by remember { mutableIntStateOf(0) }           // 0 = current day / week / month / 12 months, −1 = before …
    val nowS = System.currentTimeMillis() / 1000
    val canBackS = data?.let { d -> range(mode, offset, nowS).first > (d.pts.firstOrNull()?.utc ?: nowS) } ?: false
    val sw = rememberPeriodSwipe(mode.ordinal to offset, canBackS, offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(rememberScrollState()).then(sw.gesture)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Kontinuierliche Temperatur (Durchschnitt)", style = MaterialTheme.typography.titleMedium, maxLines = 1)
        }
        Pills(TempMode.entries.map { it.label }, mode.ordinal) { mode = TempMode.entries[it]; offset = 0 }
        val d = data
        if (d == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val now = System.currentTimeMillis() / 1000
        val first = d.pts.firstOrNull()?.utc ?: now
        val (from, to) = range(mode, offset, now)
        val canBack = from > first
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = canBack, onClick = { offset-- }) { Icon(Icons.Filled.KeyboardArrowLeft, "Zurück") }
            Text(rangeLabel(mode, offset, from, to), Modifier.weight(1f), style = MaterialTheme.typography.titleMedium,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            IconButton(enabled = offset < 0, onClick = { offset++ }) { Icon(Icons.Filled.KeyboardArrowRight, "Weiter") }
        }
        // statuses of the nights in the range (by wake-up day)
        val statuses = d.statusByDay.filterKeys { it in from until to }
        val events = statuses.values.count { it == Temperature.ELEVATED }
        Surface(sw.content, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(vertical = 12.dp)) {
                if (mode == TempMode.WEEK) StatusLine("STATUS", events == 0, if (events == 0) "Gewöhnlich" else "Erhöht",
                    Modifier.padding(horizontal = 16.dp, vertical = 8.dp))
                when (mode) {
                    TempMode.DAY -> {
                        val dayPts = smooth5(d.pts.filter { it.utc in from until to })
                        val beds = d.nights.flatMap { listOf(it.sleepStart, it.sleepEnd) }.filter { it in from until to }
                        TempChart(dayPts.map { it.utc to it.value }, from, to, (0..5).map { from + it * 4 * 3600L to "%02d".format(it * 4) },
                            dots = false, markers = beds, modifier = Modifier.fillMaxWidth().height(300.dp))
                    }
                    TempMode.WEEK, TempMode.MONTH -> {
                        val days = generateSequence(from) { Days.next(it) }.takeWhile { it < to }.toList()
                        val pts = days.mapNotNull { day -> d.dailyMean[day]?.let { day + 43200 to it } }
                        val labels = if (mode == TempMode.WEEK) days.mapIndexed { i, day -> day + 43200 to WEEKDAYS[i] }
                            else days.filter { Calendar.getInstance().apply { timeInMillis = it * 1000 }.get(Calendar.DAY_OF_WEEK) == Calendar.MONDAY }
                                .map { it to "Mo. " + SimpleDateFormat("dd", Locale.GERMANY).format(Date(it * 1000)) }
                        TempChart(pts, from, to, labels, dots = true, markers = emptyList(), modifier = Modifier.fillMaxWidth().height(300.dp),
                            timeLabel = { "Ø " + selDay.format(Date(it * 1000)) })
                    }
                    TempMode.YEAR -> {
                        val months = (0 until 12).map { monthStartOf(from, it) }
                        val pts = months.mapNotNull { m ->
                            val end = monthStartOf(m, 1)
                            d.dailyMean.filterKeys { it in m until end }.values.takeIf { it.isNotEmpty() }?.average()?.let { m + 15 * 86400 to it }
                        }
                        val labels = months.map { it + 15 * 86400 to SimpleDateFormat("MMMMM", Locale.GERMANY).format(Date(it * 1000)) }
                        TempChart(pts, from, to, labels, dots = true, markers = emptyList(), modifier = Modifier.fillMaxWidth().height(300.dp),
                            timeLabel = { "Ø " + selMonth.format(Date(it * 1000)) })
                    }
                }
            }
        }
        Column(sw.content.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("Überwachung Ihrer Schlaftemperatur", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text("Erhöhte Werte der Körperkerntemperatur im Schlaf können ein frühes Zeichen sein, dass der Körper " +
                        "gegen etwas ankämpft. Bewertet wird die Nacht im Vergleich zu deinen letzten 15 Nächten.",
                        style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (mode == TempMode.DAY) {
                        val s = statuses.values.firstOrNull()
                        if (s == null || s == Temperature.NO_DATA) Text("Keine Schlaftemperatur", style = MaterialTheme.typography.titleMedium)
                        else UsualElevatedGauge(s == Temperature.ELEVATED)
                    } else {
                        StatusLine("ERHÖHT", events == 0, if (events == 0) "Kein Ereignis" else "$events ${if (events == 1) "Ereignis" else "Ereignisse"}")
                    }
                }
            }
            if (mode == TempMode.DAY) DetailCards(d, from, to)
            Text("Die Temperaturmessung zeigt Abweichungen von deinem gewohnten Verlauf. Sie ist kein Fieberthermometer und " +
                "nicht zur Diagnose gedacht. Status-Regel wie in der Withings-App (Nacht-Maximum, 15 Vornächte).",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private val WEEKDAYS = listOf("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So.")

private fun cal(utc: Long) = Calendar.getInstance().apply { timeInMillis = utc * 1000 }

private fun monthStartOf(t: Long, add: Int): Long = cal(t).apply {
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, add)
}.timeInMillis / 1000

/** [from, to) of the period with [offset] steps back from the current one. */
private fun range(mode: TempMode, offset: Int, now: Long): Pair<Long, Long> = when (mode) {
    TempMode.DAY -> Days.start(offset, now).let { it to Days.next(it) }
    TempMode.WEEK -> weekStart(Days.start(0, now)).let { w -> val s = cal(w).apply { add(Calendar.DAY_OF_YEAR, 7 * offset) }.timeInMillis / 1000
        s to cal(s).apply { add(Calendar.DAY_OF_YEAR, 7) }.timeInMillis / 1000 }
    TempMode.MONTH -> monthStartOf(now, offset).let { it to monthStartOf(it, 1) }
    TempMode.YEAR -> monthStartOf(now, offset * 12 - 11).let { it to monthStartOf(it, 12) }
}

private fun rangeLabel(mode: TempMode, offset: Int, from: Long, to: Long): String {
    val dm = SimpleDateFormat("d. MMM", Locale.GERMANY)
    return when (mode) {
        TempMode.DAY -> when (offset) { 0 -> "Heute"; -1 -> "Gestern"; else -> SimpleDateFormat("EE, d. MMM", Locale.GERMANY).format(Date(from * 1000)) }
        TempMode.WEEK -> "${dm.format(Date(from * 1000))} – ${dm.format(Date((to - 1) * 1000))}"
        TempMode.MONTH -> SimpleDateFormat("MMMM yyyy", Locale.GERMANY).format(Date(from * 1000))
        TempMode.YEAR -> if (offset == 0) "Letzte 12 Monate" else
            "${SimpleDateFormat("MMM yyyy", Locale.GERMANY).format(Date(from * 1000))} – ${SimpleDateFormat("MMM yyyy", Locale.GERMANY).format(Date((to - 1) * 1000))}"
    }
}

/** 5-minute means: the watch measures every minute, the Withings curve is smooth. */
private fun smooth5(p: List<Store.Point>): List<Store.Point> =
    p.groupBy { it.utc / 300 }.map { (k, v) -> Store.Point(k * 300 + 150, v.map { it.value }.average()) }.sortedBy { it.utc }

@Composable
fun Pills(labels: List<String>, sel: Int, onSelect: (Int) -> Unit) {
    val pill = MaterialTheme.colorScheme.secondaryContainer
    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.Center) {
        labels.forEachIndexed { i, l ->
            Text(l, Modifier.padding(horizontal = 2.dp).clip(RoundedCornerShape(50)).background(if (i == sel) pill else Color.Transparent)
                .clickable { onSelect(i) }.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.titleMedium,
                color = if (i == sel) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurface)
        }
    }
}

@Composable
private fun StatusLine(caption: String, good: Boolean, text: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Text(caption, style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(26.dp).clip(CircleShape).background(if (good) SleepColors.GOOD else SleepColors.OK), contentAlignment = Alignment.Center) {
                if (good) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(18.dp))
                else Text("!", color = Color.Black, style = MaterialTheme.typography.titleMedium)
            }
            Spacer(Modifier.width(8.dp))
            Text(text, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        }
    }
}

/** Two segments "Gewöhnlich | Erhöht" with ▼ over the current one (Withings `u8x.c`: marker at 1 or 3 of 0–4). */
@Composable
private fun UsualElevatedGauge(elevated: Boolean) {
    val grey = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    Column {
        Canvas(Modifier.fillMaxWidth().height(36.dp)) {
            val barY = size.height - 6.dp.toPx(); val gap = 4.dp.toPx(); val half = size.width / 2
            drawLine(if (!elevated) SleepColors.GOOD else grey, Offset(0f + 4.dp.toPx(), barY), Offset(half - gap, barY), 10.dp.toPx(), StrokeCap.Round)
            drawLine(if (elevated) SleepColors.OK else grey, Offset(half + gap, barY), Offset(size.width - 4.dp.toPx(), barY), 10.dp.toPx(), StrokeCap.Round)
            val x = size.width * (if (elevated) 0.75f else 0.25f)
            val tri = Path().apply { moveTo(x - 8.dp.toPx(), 2.dp.toPx()); lineTo(x + 8.dp.toPx(), 2.dp.toPx()); lineTo(x, 14.dp.toPx()); close() }
            drawPath(tri, ink)
        }
        Row(Modifier.fillMaxWidth()) {
            Text("Gewöhnlich", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
            Text("Erhöht", Modifier.weight(1f), textAlign = androidx.compose.ui.text.style.TextAlign.Center, style = MaterialTheme.typography.bodyMedium)
        }
    }
}

/** "Detaillierte Ergebnisse": sleep temperature (night ending this day) and daytime temperature as swipeable cards. */
@Composable
private fun DetailCards(d: TempData, from: Long, to: Long) {
    val night = d.nights.lastOrNull { nightDay(it) == from }
    val nightRaw = night?.let { n -> d.pts.filter { it.utc >= n.sleepStart && it.utc < n.sleepEnd } }.orEmpty()
    val nightPts = smooth5(nightRaw)
    val dayFrom = night?.sleepEnd ?: from
    val dayRaw = d.pts.filter { it.utc >= dayFrom && it.utc < to && (night == null || it.utc >= night.sleepEnd) }
    val dayPts = smooth5(dayRaw)
    val status = d.statusByDay[from]
    Text("Detaillierte Ergebnisse", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val w = maxWidth * 0.88f
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            DetailCard(Modifier.width(w), "Schlaftemperatur",
                "Nachts sinkt die Körpertemperatur von selbst. Der Verlauf hängt von den Schlafphasen, dem Raum und der Erholung ab.",
                nightPts, status?.let { it == Temperature.USUAL }, night?.let { it.sleepStart to it.sleepEnd }, hourStep = 1, raw = nightRaw)
            DetailCard(Modifier.width(w), "Tagestemperatur",
                "Tagsüber schwankt die Körpertemperatur natürlich – durch Umgebung, Bewegung oder Anstrengung.",
                dayPts, null, dayPts.takeIf { it.size > 1 }?.let { it.first().utc to it.last().utc }, hourStep = 4, raw = dayRaw)
        }
    }
}

@Composable
private fun DetailCard(modifier: Modifier, title: String, desc: String, pts: List<Store.Point>, good: Boolean?,
                       window: Pair<Long, Long>?, hourStep: Int, raw: List<Store.Point> = pts) {
    Surface(modifier, shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            Text(desc, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("BEREICH", style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                if (good == true) {
                    Box(Modifier.size(24.dp).clip(CircleShape).background(SleepColors.GOOD), contentAlignment = Alignment.Center) {
                        Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(16.dp)) }
                    Spacer(Modifier.width(8.dp))
                }
                Text(if (pts.isEmpty()) "–" else "%.1f °C – %.1f °C".format(Locale.GERMANY, pts.minOf { it.value }, pts.maxOf { it.value }),
                    style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            }
            if (window != null && pts.size > 1) {
                val (a, b) = window
                val start = (a / 3600 + 1) * 3600
                val labels = generateSequence(start) { it + 3600L * hourStep }.takeWhile { it < b }
                    .filter { cal(it).get(Calendar.HOUR_OF_DAY) % hourStep == 0 }.map { it to "%02d".format(cal(it).get(Calendar.HOUR_OF_DAY)) }.toList()
                TempChart(pts.map { it.utc to it.value }, a, b, labels, dots = false, markers = emptyList(),
                    modifier = Modifier.fillMaxWidth().height(256.dp), lo = 36.0, hi = 38.0,
                    timeLabel = { SimpleDateFormat("HH:mm 'Uhr'", Locale.GERMANY).format(Date(it * 1000)) })
            }
        }
    }
}

/**
 * Line on a fixed °C scale (35–38, widened if needed), axis values right, dashed vertical grid at the labels,
 * dotted bed markers with a bed glyph at the top.
 */
@Composable
private fun TempChart(pts: List<Pair<Long, Double>>, from: Long, to: Long, labels: List<Pair<Long, String>>, dots: Boolean,
                      markers: List<Long>, modifier: Modifier, lo: Double = 35.0, hi: Double = 38.0,
                      selectable: List<Pair<Long, Double>> = pts, timeLabel: (Long) -> String = { selDateTime.format(Date(it * 1000)) }) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge.copy(color = ink)
    val bg = MaterialTheme.colorScheme.surface
    // Tapped / dragged point: the nearest plotted point (dot on the line, value matches the axis), shown above the chart.
    var sel by remember(selectable) { mutableStateOf<Int?>(null) }
    val selPoint = sel?.let { selectable.getOrNull(it) }
    Column(modifier) {
    Box(Modifier.fillMaxWidth().height(36.dp).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
        if (selPoint == null) Text(if (selectable.isEmpty()) "" else "Tippe auf das Diagramm, um einzelne Werte zu sehen",
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        else Row(verticalAlignment = Alignment.Bottom) {
            Text("%.2f °C".format(Locale.GERMANY, selPoint.second), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            Spacer(Modifier.width(10.dp))
            Text(timeLabel(selPoint.first), style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 3.dp))
        }
    }
    fun nearest(xPx: Float, width: Float, rightPx: Float): Int? {
        if (selectable.isEmpty()) return null
        val w = width - rightPx
        val u = from + ((xPx / w).coerceIn(0f, 1f) * (to - from)).toLong()
        return selectable.indices.minBy { kotlin.math.abs(selectable[it].first - u) }
    }
    Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp)
        .pointerInput(selectable) { detectTapGestures { o -> val i = nearest(o.x, size.width.toFloat(), 36.dp.toPx()); sel = if (sel == i) null else i } }
        .pointerInput(selectable) { detectDragGesturesAfterLongPress(onDragStart = { o -> sel = nearest(o.x, size.width.toFloat(), 36.dp.toPx()) }) { c, _ ->
            sel = nearest(c.position.x, size.width.toFloat(), 36.dp.toPx()) } }) {
        val minV = minOf(lo, pts.minOfOrNull { it.second } ?: lo).let { Math.floor(it) }
        val maxV = maxOf(hi, pts.maxOfOrNull { it.second } ?: hi).let { Math.ceil(it) }
        val top = 40.dp.toPx(); val bottom = 28.dp.toPx(); val right = 36.dp.toPx()
        val w = size.width - right; val h = size.height - top - bottom
        fun x(u: Long) = w * ((u - from).toFloat() / (to - from).coerceAtLeast(1))
        fun y(v: Double) = top + h * (1 - ((v - minV) / (maxV - minV))).toFloat()
        drawText(tm.measure("°C", style), topLeft = Offset(size.width - 24.dp.toPx(), top - 28.dp.toPx()))
        var v = minV
        while (v <= maxV + 1e-9) {
            drawLine(grid, Offset(0f, y(v)), Offset(w, y(v)), 1f)
            val r = tm.measure("%.0f".format(v), style); drawText(r, topLeft = Offset(size.width - r.size.width, y(v) - r.size.height / 2))
            v += 1.0
        }
        labels.forEach { (u, l) ->
            drawLine(grid, Offset(x(u), top), Offset(x(u), top + h), 1f, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4f, 6f)))
            val r = tm.measure(l, style); drawText(r, topLeft = Offset((x(u) - r.size.width / 2).coerceIn(0f, w - r.size.width), top + h + 4.dp.toPx()))
        }
        markers.forEach { u ->
            drawLine(ink, Offset(x(u), top - 6.dp.toPx()), Offset(x(u), top + h), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
            drawBed(x(u), top - 20.dp.toPx(), ink)
        }
        if (pts.isEmpty()) return@Canvas
        drawAreaCurve(pts.map { (u, value) -> Offset(x(u), y(value)) }, TEMP_LINE, top + h, top)
        if (dots) pts.forEach { (u, value) ->
            drawCircle(bg, 4.5.dp.toPx(), Offset(x(u), y(value))); drawCircle(TEMP_LINE, 4.5.dp.toPx(), Offset(x(u), y(value)), style = Stroke(2.dp.toPx()))
        }
        selPoint?.let { (u, value) ->
            drawLine(ink.copy(alpha = 0.45f), Offset(x(u), top), Offset(x(u), top + h), 1.5.dp.toPx())
            drawCircle(ink, 6.dp.toPx(), Offset(x(u), y(value))); drawCircle(TEMP_LINE, 4.dp.toPx(), Offset(x(u), y(value)))
        }
    }
    }
}

private val selDateTime = SimpleDateFormat("EE d. MMM, HH:mm 'Uhr'", Locale.GERMANY)
private val selDay = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
private val selMonth = SimpleDateFormat("MMMM yyyy", Locale.GERMANY)

/** Small bed glyph (sleep start / end) centred at [cx]. */
private fun DrawScope.drawBed(cx: Float, cy: Float, c: Color) {
    val u = 1.dp.toPx()
    drawRect(c, Offset(cx - 10 * u, cy - 2 * u), Size(20 * u, 6 * u))                 // mattress
    drawRect(c, Offset(cx - 10 * u, cy - 8 * u), Size(3 * u, 14 * u))                  // head board
    drawRect(c, Offset(cx - 6 * u, cy - 6 * u), Size(6 * u, 4 * u))                    // pillow
    drawRect(c, Offset(cx + 8 * u, cy + 4 * u), Size(2 * u, 3 * u))                    // foot
}

