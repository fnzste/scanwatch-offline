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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.HeartRate
import space.stecher.scanwatch.data.HeartRate.SleepBand
import space.stecher.scanwatch.data.HeartRate.Zone
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.SleepScore
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

private val HR_AWAKE = Color(0xFF6385F7)
private val HR_ASLEEP = Color(0xFF9E9893)
private val HR_NIGHT = Color(0xFF18A9E8)
private val ZONE_LABEL = Color(0xFF7D8FE8)
private val BAND_LINE = Color(0xFF3CCB86)

/** Colours of the sleep-HR bands; the Withings ones are for a light background, the dark set keeps the same hues muted. */
private data class BandPalette(val not: Color, val normal: Color, val optimal: Color, val divider: Color, val label: Color,
                               val pill: Color, val tip: Color, val tipText: Color, val marker: Color, val gaugeGreen: Color)

private val LIGHT_BANDS = BandPalette(Color(0xFFFFEFC8), Color(0xFFE9F3E9), Color(0xFFDDEFDF), Color(0xFFBFDCC3), Color(0xFF7A7570),
    Color.White.copy(alpha = 0.7f), Color.White, Color.Black, Color(0xFF7FA8C9), Color(0xFFC6E3C9))
private val DARK_BANDS = BandPalette(Color(0xFF3A3121), Color(0xFF1F2C22), Color(0xFF18251B), Color(0xFF35503C), Color(0xFFB4BEB6),
    Color(0xFF101410).copy(alpha = 0.6f), Color(0xFF3A3D3A), Color.White, Color(0xFF6E9CC0), Color(0xFF4E7D57))

@Composable
private fun bands(): BandPalette = if (MaterialTheme.colorScheme.background.luminance() < 0.5f) DARK_BANDS else LIGHT_BANDS

/** Everything the heart-rate screens show. */
private class HrData(
    val hr: List<Store.Point>, val steps: List<Store.Point>, val nights: List<Sleep.Night>, val zones: HeartRate.Zones,
    /** average sleep HR per wake-up day */ val sleepAvg: Map<Long, Double>,
)

private fun loadHr(wm: WatchManager): HrData {
    val now = System.currentTimeMillis() / 1000
    val since = now - 400 * 86400L
    val s = wm.store
    val hr = (s.series("VasistasHeartrate", "heartrate", since) + s.series("VasistasHrv", "hr", since)).filter { it.value > 0 }.sortedBy { it.utc }
    val steps = s.series("WamVasistasAwake", "steps", since)
    val nights = s.nights(since)
    val p = wm.prefs.profile
    val zones = HeartRate.zones(p?.let { HeartRate.age(it.birthUnix, now) } ?: 40, p?.gender ?: 0)
    val sleepAvg = nights.mapNotNull { n -> SleepScore.avgSorted(hr, n.sleepStart, n.sleepEnd)?.let { nightDay(n) to it } }.toMap()
    return HrData(hr, steps, nights, zones, sleepAvg)
}

private enum class HrPage { AWAKE, HIGH, LOW, SLEEP }

/** Awake readings of a day: everything outside the sleep windows. */
private fun awake(d: HrData, from: Long, to: Long) = d.hr.filter { p ->
    p.utc in from until to && d.nights.none { p.utc >= it.sleepStart && p.utc < it.sleepEnd }
}

@Composable
fun HeartRateScreen(wm: WatchManager, onBack: () -> Unit) {
    val data by produceState<HrData?>(null) { value = withContext(Dispatchers.IO) { loadHr(wm) } }
    var offset by remember { mutableIntStateOf(0) }
    var page by remember { mutableStateOf<HrPage?>(null) }
    val scroll = rememberScrollState()
    BackHandler(enabled = page != null) { page = null }
    val d = data
    val now = System.currentTimeMillis() / 1000
    val from = Days.start(offset, now); val to = Days.next(from)
    if (d != null) when (page) {
        HrPage.AWAKE -> { AwakePage(d, from, to, offset) { page = null }; return }
        HrPage.HIGH, HrPage.LOW -> { EventPage(d, from, to, page == HrPage.HIGH) { page = null }; return }
        HrPage.SLEEP -> { SleepHrScreen(d) { page = null }; return }
        null -> {}
    }
    val firstHr = d?.hr?.firstOrNull()?.let { Days.start(0, it.utc) } ?: from
    val sw = rememberPeriodSwipe(0 to offset, from > firstHr, offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(scroll).then(sw.gesture)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Herzfrequenz", style = MaterialTheme.typography.titleLarge)
        }
        if (d == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val firstDay = d.hr.firstOrNull()?.let { Days.start(0, it.utc) } ?: from
        val days = generateSequence(firstDay) { Days.next(it) }.takeWhile { it <= Days.start(0, now) }.toList().ifEmpty { listOf(from) }
        val idx = (days.indexOf(from)).let { if (it < 0) days.lastIndex else it }
        PeriodTabs(days.size, idx, { i -> when (days.lastIndex - i) { 0 -> "Heute"; 1 -> "Gestern"
            else -> SimpleDateFormat("EE, d. MMM", Locale.GERMANY).format(Date(days[i] * 1000)) } }) { offset = it - days.lastIndex }
        Surface(sw.content, color = MaterialTheme.colorScheme.surface) {
            DayHrChart(d, from, to, Modifier.fillMaxWidth().height(356.dp).padding(vertical = 12.dp))
        }
        val aw = awake(d, from, to)
        val sleep = d.sleepAvg[from]
        val high = HeartRate.restingEvents(d.hr.filter { it.utc in from until to }, d.steps, d.nights.map { it.sleepStart to it.sleepEnd }, true)
        val low = HeartRate.restingEvents(d.hr.filter { it.utc in from until to }, d.steps, d.nights.map { it.sleepStart to it.sleepEnd }, false)
        Column(sw.content.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HrTile("Durchschn. wach", aw.takeIf { it.isNotEmpty() }?.let { "%.0f bpm".format(it.map { p -> p.value }.average()) } ?: "–",
                    null, Modifier.weight(1f)) { page = HrPage.AWAKE }
                HrTile("Durchschnitt Schlaf", sleep?.let { "%.0f bpm".format(it) } ?: "–",
                    sleep?.let { HeartRate.sleepBand(it) != SleepBand.NOT_OPTIMAL }, Modifier.weight(1f)) { page = HrPage.SLEEP }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                HrTile("Hohe Ruhe-HF", events(high.size), high.isEmpty(), Modifier.weight(1f)) { page = HrPage.HIGH }
                HrTile("Niedrige Ruhe-HF", events(low.size), low.isEmpty(), Modifier.weight(1f)) { page = HrPage.LOW }
            }
            Text("Zonen nach Withings: Maximalpuls ${d.zones.max} bpm (${if ((wm.prefs.profile?.gender ?: 0) == 0) 220 else 200} − Alter); " +
                "Leicht < 50 %, Mäßig 50–70 %, Intensiv 70–90 %, Spitze ab 90 %. Nur zur Information – keine Diagnose.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun events(n: Int) = if (n == 1) "1 Ereignis" else "$n Ereignisse"

@Composable
private fun HrTile(title: String, value: String, good: Boolean?, modifier: Modifier, onClick: () -> Unit) {
    // Withings layout: title with status dot and chevron in one row, the value below over the full width.
    Surface(modifier.clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Column(Modifier.padding(start = 16.dp, top = 12.dp, end = 8.dp, bottom = 16.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, maxLines = 2)
                good?.let { Box(Modifier.size(14.dp).clip(CircleShape).background(if (it) SleepColors.GOOD else SleepColors.OK)) }
                Icon(Icons.Filled.KeyboardArrowRight, null)
            }
            Spacer(Modifier.height(4.dp))
            Text(value, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
        }
    }
}

/**
 * Day curve with the HR zones as grid (Leicht / Mäßig / Intensiv / Spitze at the left, bounds at the right),
 * grey while asleep, blue while awake, alarm clock at the wake-up time.
 */
@Composable
private fun DayHrChart(d: HrData, from: Long, to: Long, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge.copy(color = ink)
    val zoneStyle = MaterialTheme.typography.bodyLarge.copy(color = ZONE_LABEL)
    val bg = MaterialTheme.colorScheme.surface
    val pts = remember(d, from) { smoothCurve(smoothHr(d.hr.filter { it.utc in from until to }, 300), 144) }
    val wakes = d.nights.map { it.sleepEnd }.filter { it in from until to }
    // the selection uses the plotted (smoothed) points, so the dot lies on the curve and matches the axis
    val raw = pts
    val sel = remember(raw) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { raw.getOrNull(it) }
    Column(modifier) {
    PickHeader(picked?.let { "%.0f bpm".format(it.value) }, picked?.let { hrTime.format(Date(it.utc * 1000)) }, raw.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp)
        .pickNearest(raw, sel, raw.size) { i, width -> (width - 40.dp.toPx()) * ((raw[i].utc - from).toFloat() / (to - from)) }) {
        val z = d.zones
        val lo = 50.0; val hi = maxOf(z.peak + (z.peak - z.intense) * 0.6, (pts.maxOfOrNull { it.value } ?: 0.0) + 5)
        val top = 40.dp.toPx(); val bottom = 28.dp.toPx(); val right = 40.dp.toPx()
        val w = size.width - right; val h = size.height - top - bottom
        fun x(u: Long) = w * ((u - from).toFloat() / (to - from))
        fun y(v: Double) = top + h * (1 - ((v.coerceIn(lo, hi) - lo) / (hi - lo))).toFloat()
        val bounds = listOf(lo, z.moderate.toDouble(), z.intense.toDouble(), z.peak.toDouble())
        bounds.forEach { v -> drawLine(grid, Offset(0f, y(v)), Offset(size.width, y(v)), 1f) }
        listOf(6, 12, 18).forEach { hh ->
            val u = from + hh * 3600L
            val r = tm.measure("%02d:00".format(hh), style); drawText(r, topLeft = Offset(x(u) - r.size.width / 2, top + h + 6.dp.toPx()))
        }
        wakes.forEach { u ->
            drawLine(grid, Offset(x(u), top - 4.dp.toPx()), Offset(x(u), top + h), 1.5f)
            drawAlarm(x(u), top - 16.dp.toPx(), ink, bg)
        }
        // sleep-analysis style: smooth line with a fading area, grey while asleep, blue while awake;
        // a new piece starts at gaps > 30 min and where the state changes (sharing the boundary point)
        fun asleep(u: Long) = d.nights.any { u >= it.sleepStart && u < it.sleepEnd }
        runsOf(pts, 30 * 60L) { it.utc }.forEach { run ->
            var piece = ArrayList<Store.Point>()
            run.forEach { p ->
                if (piece.isNotEmpty() && asleep(piece.last().utc) != asleep(p.utc)) {
                    drawAreaCurve((piece + p).map { Offset(x(it.utc), y(it.value)) }, if (asleep(piece.last().utc)) HR_ASLEEP else HR_AWAKE, top + h, top)
                    piece = arrayListOf(p)
                } else piece += p
            }
            drawAreaCurve(piece.map { Offset(x(it.utc), y(it.value)) }, if (asleep(piece.last().utc)) HR_ASLEEP else HR_AWAKE, top + h, top)
        }
        // labels last, on a background, so the curve never cuts through them: bounds at the right,
        // zone names just above the lower bound of each zone
        bounds.forEach { v ->
            val r = tm.measure("%.0f".format(v), style); drawChartLabel(r, Offset(size.width - r.size.width - 4.dp.toPx(), y(v) + 4.dp.toPx()), bg)
        }
        listOf(Zone.LIGHT to lo, Zone.MODERATE to z.moderate.toDouble(), Zone.INTENSE to z.intense.toDouble(), Zone.PEAK to z.peak.toDouble())
            .forEach { (zone, v) -> val r = tm.measure(zone.label, zoneStyle); drawChartLabel(r, Offset(8.dp.toPx(), y(v) - r.size.height - 4.dp.toPx()), bg) }
        picked?.let { p -> drawPick(x(p.utc), y(p.value), top, top + h, ink, HR_AWAKE) }
    }
    }
}

private val hrTime = SimpleDateFormat("EE d. MMM, HH:mm 'Uhr'", Locale.GERMANY)

private fun DrawScope.drawAlarm(cx: Float, cy: Float, c: Color, bg: Color) {
    val u = 1.dp.toPx()
    drawCircle(c, 3 * u, Offset(cx - 7 * u, cy - 7 * u)); drawCircle(c, 3 * u, Offset(cx + 7 * u, cy - 7 * u))
    drawCircle(c, 9 * u, Offset(cx, cy)); drawCircle(bg, 6.5f * u, Offset(cx, cy))
    drawLine(c, Offset(cx, cy), Offset(cx, cy - 4.5f * u), 1.6f * u); drawLine(c, Offset(cx, cy), Offset(cx + 3.5f * u, cy + 1.5f * u), 1.6f * u)
}

/** Means per [bucketS] seconds (the Withings curves are smoothed). */
private fun smoothHr(p: List<Store.Point>, bucketS: Long): List<Store.Point> =
    p.groupBy { it.utc / bucketS }.map { (k, v) -> Store.Point(k * bucketS + bucketS / 2, v.map { it.value }.average()) }.sortedBy { it.utc }

// ---- detail pages ---------------------------------------------------------------------------------------------------

@Composable
private fun DetailHeader(title: String, value: String, good: Boolean?, onBack: () -> Unit) {
    IconButton(onClick = onBack, Modifier.padding(top = 8.dp)) { Icon(Icons.Filled.ArrowBack, "Zurück") }
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(title, style = MaterialTheme.typography.titleMedium)
            Text(value, style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
        }
        good?.let {
            Box(Modifier.size(64.dp).clip(CircleShape).background(if (it) SleepColors.GOOD else SleepColors.OK), contentAlignment = Alignment.Center) {
                if (it) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
                else Text("!", style = MaterialTheme.typography.headlineMedium, color = Color.White)
            }
        }
    }
    HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
}

private fun hm(s: Long) = "%dh%02dmin".format(s / 3600, (s % 3600) / 60)

@Composable
private fun AwakePage(d: HrData, from: Long, to: Long, offset: Int, onBack: () -> Unit) {
    val aw = awake(d, from, to)
    val avg = aw.takeIf { it.isNotEmpty() }?.map { it.value }?.average()
    val zones = HeartRate.timeInZones(aw, d.zones)
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        DetailHeader("Durchschnitt im Wachzustand", avg?.let { "%.0f bpm".format(it) } ?: "–", null, onBack)
        val day = if (offset == 0) "Heute" else if (offset == -1) "Gestern" else SimpleDateFormat("EE, d. MMM", Locale.GERMANY).format(Date(from * 1000))
        Text(avg?.let { "$day hattest du im Wachzustand durchschnittlich %.0f bpm.".format(it) } ?: "Keine Werte im Wachzustand.",
            style = MaterialTheme.typography.bodyLarge)
        Spacer(Modifier.height(24.dp))
        Text(day, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        val maxS = (zones.values.maxOrNull() ?: 1L).coerceAtLeast(1)
        Zone.entries.reversed().filter { (zones[it] ?: 0) >= 60 }.forEach { z ->
            val s = zones[z]!!
            Text(z.label.uppercase(), Modifier.padding(top = 16.dp), style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.fillMaxWidth(0.55f * s / maxS + 0.05f).height(30.dp).clip(RoundedCornerShape(4.dp)).background(zoneColor(z)))
                Spacer(Modifier.width(12.dp))
                Text(hm(s), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            }
        }
        HorizontalDivider(Modifier.padding(top = 24.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp)) {
            Text("Bereich", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(if (aw.isEmpty()) "–" else "%.0f – %.0f bpm".format(aw.minOf { it.value }, aw.maxOf { it.value }),
                style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Text("Der Puls ergibt erst im Zusammenhang Sinn: Überleg dir, wie dein Tag war – Stress, Sport, Kaffee – und schau, " +
            "wie er sich im Verlauf zeigt. Zeit pro Zone wie in der Withings-App berechnet.",
            Modifier.padding(vertical = 16.dp), style = MaterialTheme.typography.bodyLarge)
    }
}

private fun zoneColor(z: Zone) = when (z) {
    Zone.LIGHT -> Color(0xFF7F9BFF); Zone.MODERATE -> Color(0xFF6385F7); Zone.INTENSE -> Color(0xFF4A63D9); Zone.PEAK -> Color(0xFF2E3FA8)
}

@Composable
private fun EventPage(d: HrData, from: Long, to: Long, high: Boolean, onBack: () -> Unit) {
    val ev = HeartRate.restingEvents(d.hr.filter { it.utc in from until to }, d.steps, d.nights.map { it.sleepStart to it.sleepEnd }, high)
    val thr = if (high) HeartRate.HIGH_RESTING else HeartRate.LOW_RESTING
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        DetailHeader(if (high) "Hoher Ruhepuls" else "Niedriger Ruhepuls", events(ev.size), ev.isEmpty(), onBack)
        Text(if (ev.isEmpty()) "Deine Ruhe-HF ${if (high) "stieg nie über" else "fiel nie unter"} $thr bpm."
            else "Deine Ruhe-HF lag ${ev.size} Mal ${if (high) "über" else "unter"} $thr bpm:", style = MaterialTheme.typography.bodyLarge)
        ev.forEach { e ->
            Text("• ${SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(e.start * 1000))}" +
                (if (e.end > e.start) "–${SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(e.end * 1000))}" else "") +
                " Uhr, %s %.0f bpm".format(if (high) "bis" else "bis hinab", e.peak), Modifier.padding(top = 6.dp), style = MaterialTheme.typography.bodyLarge)
        }
        Spacer(Modifier.height(16.dp))
        Text("Der Ruhepuls liegt bei Erwachsenen meist zwischen 60 und 100 Schlägen pro Minute. Als Ruhe gilt hier: wach und " +
            "seit 10 Minuten keine Schritte. Tabak, Alkohol, Kaffee oder Stress beeinflussen den Herzschlag. Treten solche Werte " +
            "häufig auf und ist keine Herzerkrankung bekannt, sprich mit einer Ärztin oder einem Arzt.", style = MaterialTheme.typography.bodyLarge)
    }
}

// ---- "Herzfrequenz im Schlaf" -------------------------------------------------------------------------------------

private enum class SleepHrMode(val label: String) { NIGHT("Nacht"), QUARTER("Quartal"), YEAR("Jahr") }

private fun calOf(u: Long) = Calendar.getInstance().apply { timeInMillis = u * 1000 }
private fun monthStart(u: Long, add: Int) = calOf(u).apply {
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
    add(Calendar.MONTH, add)
}.timeInMillis / 1000

private fun periodRange(mode: SleepHrMode, offset: Int, now: Long): Pair<Long, Long> = when (mode) {
    SleepHrMode.NIGHT -> 0L to 0L
    SleepHrMode.QUARTER -> { val m = calOf(now).get(Calendar.MONTH); val s = monthStart(now, -(m % 3) + 3 * offset); s to monthStart(s, 3) }
    SleepHrMode.YEAR -> { val m = calOf(now).get(Calendar.MONTH); val s = monthStart(now, -m + 12 * offset); s to monthStart(s, 12) }
}

@Composable
private fun SleepHrScreen(d: HrData, onClose: () -> Unit) {
    var mode by remember { mutableStateOf(SleepHrMode.NIGHT) }
    var offset by remember { mutableIntStateOf(0) }
    val now = System.currentTimeMillis() / 1000
    val nights = d.nights.filter { d.sleepAvg.containsKey(nightDay(it)) }
    val canBackS = nights.isNotEmpty() && (if (mode == SleepHrMode.NIGHT) nights.lastIndex + offset > 0
        else periodRange(mode, offset, now).first > nightDay(nights.first()))
    val sw = rememberPeriodSwipe(mode.ordinal to offset, canBackS, offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(rememberScrollState()).then(sw.gesture)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "Schließen") }
            Text("Herzfrequenz im Schlaf", style = MaterialTheme.typography.titleLarge)
        }
        Pills(SleepHrMode.entries.map { it.label }, mode.ordinal) { mode = SleepHrMode.entries[it]; offset = 0 }
        if (nights.isEmpty()) { Text("Noch keine Nacht mit Pulswerten.", Modifier.padding(16.dp)); return@Column }
        val (from, to) = periodRange(mode, offset, now)
        val nightIdx = (nights.lastIndex + offset).coerceIn(0, nights.lastIndex)
        val canBack = if (mode == SleepHrMode.NIGHT) nightIdx > 0 else from > nightDay(nights.first())
        val canFwd = offset < 0
        val label = when (mode) {
            SleepHrMode.NIGHT -> if (nightIdx == nights.lastIndex) "Letzte Nacht" else SimpleDateFormat("EE, d. MMM", Locale.GERMANY).format(Date(nights[nightIdx].sleepEnd * 1000))
            SleepHrMode.QUARTER -> if (offset == 0) "Dieses Quartal" else "${SimpleDateFormat("MMM", Locale.GERMANY).format(Date(from * 1000))} – " +
                SimpleDateFormat("MMM yyyy", Locale.GERMANY).format(Date((to - 1) * 1000))
            SleepHrMode.YEAR -> if (offset == 0) "Dieses Jahr" else SimpleDateFormat("yyyy", Locale.GERMANY).format(Date(from * 1000))
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            IconButton(enabled = canBack, onClick = { offset-- }) { Icon(Icons.Filled.KeyboardArrowLeft, "Zurück") }
            Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleMedium, textAlign = TextAlign.Center)
            IconButton(enabled = canFwd, onClick = { offset++ }) { Icon(Icons.Filled.KeyboardArrowRight, "Weiter") }
        }
        var avg: Double? = null
        Surface(sw.content, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                if (mode == SleepHrMode.NIGHT) {
                    val n = nights[nightIdx]
                    avg = d.sleepAvg[nightDay(n)]
                    Caption("DURCHSCHNITT")
                    Row(Modifier.padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        avg?.let { a -> val good = HeartRate.sleepBand(a) != SleepBand.NOT_OPTIMAL
                            Box(Modifier.size(32.dp).clip(CircleShape).background(if (good) SleepColors.GOOD else SleepColors.OK), contentAlignment = Alignment.Center) {
                                if (good) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(20.dp)) else Text("!", color = Color.White) }
                            Spacer(Modifier.width(10.dp)) }
                        Text(avg?.let { "%.0f bpm".format(it) } ?: "–", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                    }
                    val pts = smoothHr(d.hr.filter { it.utc >= n.sleepStart && it.utc < n.sleepEnd }, 600)
                    NightHrChart(pts, n.sleepStart, n.sleepEnd, Modifier.fillMaxWidth().height(316.dp).padding(top = 16.dp))
                } else {
                    val inRange = d.sleepAvg.filterKeys { it in from until to }.toSortedMap()
                    val (pf, pt) = periodRange(mode, offset - 1, now)
                    val prev = d.sleepAvg.filterKeys { it in pf until pt }.values
                    val a = inRange.values.takeIf { it.isNotEmpty() }?.average()
                    avg = a
                    val trend = if (a != null && prev.isNotEmpty()) Math.round(a - prev.average()).toInt() else null
                    Row(Modifier.padding(horizontal = 16.dp)) {
                        Column(Modifier.padding(end = 32.dp)) {
                            Caption("DURCHSCHNITT", pad = false)
                            Text(avg?.let { "%.0f bpm".format(it) } ?: "–", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                        }
                        Column {
                            Caption("ENTWICKLUNG", pad = false)
                            Row(verticalAlignment = Alignment.CenterVertically) {
                                Box(Modifier.size(32.dp).clip(CircleShape).background(HR_AWAKE), contentAlignment = Alignment.Center) {
                                    Text(when { trend == null -> "–"; trend > 0 -> "↗"; trend < 0 -> "↘"; else -> "→" }, color = Color.White,
                                        style = MaterialTheme.typography.titleMedium) }
                                Spacer(Modifier.width(8.dp))
                                Text(trend?.let { "$it bpm" } ?: "–", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                    val lastDay = nightDay(nights.last())
                    BandChart(inRange.map { it.key + 43200 to it.value }, from, to,
                        if (mode == SleepHrMode.QUARTER) (0 until 3).map { monthStart(from, it) + 15 * 86400 to SimpleDateFormat("MMM", Locale.GERMANY).format(Date(monthStart(from, it) * 1000)) }
                        else listOf(1, 4, 7, 10).map { monthStart(from, it) + 15 * 86400 to SimpleDateFormat("MMM", Locale.GERMANY).format(Date(monthStart(from, it) * 1000)) },
                        d.sleepAvg[lastDay]?.takeIf { lastDay in from until to }?.let { lastDay + 43200 to it },
                        Modifier.fillMaxWidth().height(396.dp).padding(top = 12.dp))
                }
            }
        }
        Column(sw.content.padding(16.dp)) {
            SectionCard {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                    Text("Im Schlaf wird der Puls langsamer, damit sich Körper und Kopf erholen können. Ein gesundes Herz arbeitet " +
                        "dann weniger, deshalb ist ein niedriger Puls im Schlaf ein gutes Zeichen.", style = MaterialTheme.typography.bodyLarge)
                    avg?.let { SleepBandGauge(it) }
                }
            }
        }
    }
}

@Composable
private fun Caption(t: String, pad: Boolean = true) {
    Text(t, if (pad) Modifier.padding(horizontal = 16.dp, vertical = 4.dp) else Modifier,
        style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** Night curve with light-blue area, axis 30 / 50 / 75 / 100 (Withings "Nacht"). */
@Composable
private fun NightHrChart(pts: List<Store.Point>, from: Long, to: Long, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge.copy(color = ink)
    val curve = remember(pts) { smoothCurve(pts) }
    val sel = remember(pts) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { curve.getOrNull(it) }
    Column(modifier) {
    PickHeader(picked?.let { "%.0f bpm".format(it.value) }, picked?.let { hrTime.format(Date(it.utc * 1000)) }, pts.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f)
        .pickNearest(curve, sel, curve.size) { i, width -> (width - 36.dp.toPx()) * ((curve[i].utc - from).toFloat() / (to - from).coerceAtLeast(1)) }) {
        if (curve.size < 2) return@Canvas
        val (ticks, lo, hi) = curveAxis(curve.minOf { it.value }, curve.maxOf { it.value })
        val right = 36.dp.toPx(); val bottom = 28.dp.toPx(); val w = size.width - right; val h = size.height - bottom
        fun x(u: Long) = w * ((u - from).toFloat() / (to - from).coerceAtLeast(1))
        fun y(v: Double) = h * (1 - ((v - lo) / (hi - lo))).toFloat()
        ticks.forEach { v ->
            drawLine(grid, Offset(0f, y(v)), Offset(size.width, y(v)), 1f)
            val r = tm.measure("%.0f".format(v), style); drawText(r, topLeft = Offset(size.width - r.size.width, y(v) + 2.dp.toPx()))
        }
        drawAreaCurve(curve.map { Offset(x(it.utc), y(it.value)) }, HR_NIGHT, h)
        val span = to - from; val step = if (span > 6 * 3600) 2 * 3600L else 3600L
        var t = ((from / step) + 1) * step
        while (t < to) {
            val r = tm.measure(SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(t * 1000)), style)
            drawText(r, topLeft = Offset(x(t) - r.size.width / 2, h + 6.dp.toPx())); t += step
        }
        picked?.let { p -> drawPick(x(p.utc), y(p.value.coerceIn(lo, hi)), 0f, h, ink, HR_NIGHT) }
    }
    }
}

/** Nightly averages over the bands Optimal / Normal / Nicht optimal with the last night marked (Quartal / Jahr). */
@Composable
private fun BandChart(pts: List<Pair<Long, Double>>, from: Long, to: Long, labels: List<Pair<Long, String>>, last: Pair<Long, Double>?,
                      modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val pal = bands()
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge.copy(color = pal.label)
    val sel = remember(pts) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { pts.getOrNull(it) }
    Column(modifier) {
    PickHeader(picked?.let { "%.0f bpm".format(it.second) }, picked?.let { "Nacht zum " + bandDay.format(Date(it.first * 1000)) }, pts.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f)
        .pickNearest(pts, sel, pts.size) { i, width -> (width - 40.dp.toPx()) * ((pts[i].first - from).toFloat() / (to - from)) }) {
        val lo = 35.0; val hi = 100.0
        val right = 40.dp.toPx(); val bottom = 40.dp.toPx(); val w = size.width - right; val h = size.height - bottom
        fun x(u: Long) = w * ((u - from).toFloat() / (to - from))
        fun y(v: Double) = h * (1 - ((v - lo) / (hi - lo))).toFloat()
        drawRect(pal.not, Offset(0f, 0f), Size(size.width, y(80.0)))
        drawRect(pal.normal, Offset(0f, y(80.0)), Size(size.width, y(55.0) - y(80.0)))
        drawRect(pal.optimal, Offset(0f, y(55.0)), Size(size.width, size.height - y(55.0)))
        listOf(80.0, 55.0).forEach { v ->
            drawLine(pal.divider, Offset(0f, y(v)), Offset(w, y(v)), 1.5f)
            val r = tm.measure("%.0f".format(v), style); drawText(r, topLeft = Offset(size.width - r.size.width, y(v) - r.size.height / 2))
        }
        labels.forEach { (u, l) -> val r = tm.measure(l, style); drawText(r, topLeft = Offset(x(u) - r.size.width / 2, h + 10.dp.toPx())) }
        if (pts.size >= 2) {
            val path = Path(); pts.forEachIndexed { i, (u, v) -> if (i == 0) path.moveTo(x(u), y(v)) else path.lineTo(x(u), y(v)) }
            drawPath(path, BAND_LINE, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        } else pts.forEach { (u, v) -> drawCircle(BAND_LINE, 4.dp.toPx(), Offset(x(u), y(v))) }
        // band names after the line, so it never runs through them
        listOf("Nicht optimal" to 4.dp.toPx(), "Normal" to y(80.0) + 4.dp.toPx(), "Optimal" to y(55.0) + 4.dp.toPx()).forEach { (t, yy) ->
            val r = tm.measure(t, style)
            drawRoundRect(pal.pill, Offset(6.dp.toPx(), yy), Size(r.size.width + 16.dp.toPx(), r.size.height + 4.dp.toPx()),
                androidx.compose.ui.geometry.CornerRadius(20f))
            drawText(r, topLeft = Offset(14.dp.toPx(), yy + 2.dp.toPx()))
        }
        picked?.let { (u, v) -> drawPick(x(u), y(v), 0f, h, ink, BAND_LINE) }
        if (picked == null) last?.let { (u, v) ->
            drawLine(pal.marker, Offset(x(u), 70.dp.toPx()), Offset(x(u), size.height), 1.5.dp.toPx())
            val t1 = tm.measure("%.0f bpm".format(v), androidx.compose.ui.text.TextStyle(color = pal.tipText, fontWeight = FontWeight.Bold,
                fontSize = androidx.compose.ui.unit.TextUnit(20f, androidx.compose.ui.unit.TextUnitType.Sp)))
            val t2 = tm.measure("Letzte Nacht", style.copy(color = pal.tipText.copy(alpha = 0.75f)))
            val bw = maxOf(t1.size.width, t2.size.width) + 32.dp.toPx(); val bh = t1.size.height + t2.size.height + 12.dp.toPx()
            val left = (x(u) - bw / 2).coerceIn(0f, size.width - bw)
            drawRoundRect(pal.tip, Offset(left, 16.dp.toPx()), Size(bw, bh), androidx.compose.ui.geometry.CornerRadius(12f))
            drawText(t1, topLeft = Offset(left + 16.dp.toPx(), 20.dp.toPx())); drawText(t2, topLeft = Offset(left + 16.dp.toPx(), 20.dp.toPx() + t1.size.height))
        }
    }
    }
}

private val bandDay = SimpleDateFormat("EE d. MMM", Locale.GERMANY)

/** "Optimal | Normal | Nicht optimal" with ▼ at the average (segments 35–55, 55–80, 80–100). */
@Composable
private fun SleepBandGauge(avg: Double) {
    val ink = MaterialTheme.colorScheme.onSurface
    val green = bands().gaugeGreen
    Column {
        Canvas(Modifier.fillMaxWidth().height(32.dp)) {
            val barY = size.height - 6.dp.toPx(); val third = size.width / 3; val gap = 3.dp.toPx()
            listOf(green, green, SleepColors.OK).forEachIndexed { i, c ->
                drawLine(c, Offset(i * third + gap + 4.dp.toPx(), barY), Offset((i + 1) * third - gap - 4.dp.toPx(), barY), 10.dp.toPx(), StrokeCap.Round)
            }
            val bounds = listOf(35.0, 55.0, 80.0, 100.0)
            val seg = (0 until 3).firstOrNull { avg < bounds[it + 1] } ?: 2
            val f = ((avg - bounds[seg]) / (bounds[seg + 1] - bounds[seg])).coerceIn(0.0, 1.0)
            val x = third * (seg + f.toFloat())
            drawPath(Path().apply { moveTo(x - 9.dp.toPx(), 0f); lineTo(x + 9.dp.toPx(), 0f); lineTo(x, 14.dp.toPx()); close() }, ink)
        }
        Row(Modifier.fillMaxWidth()) {
            SleepBand.entries.forEach { Text(it.label, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyMedium) }
        }
    }
}
