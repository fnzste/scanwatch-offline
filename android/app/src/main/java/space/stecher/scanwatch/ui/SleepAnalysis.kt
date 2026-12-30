package space.stecher.scanwatch.ui

import androidx.compose.foundation.layout.fillMaxSize
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Sleep
import space.stecher.scanwatch.data.SleepScore
import space.stecher.scanwatch.data.SleepScore.Rating
import space.stecher.scanwatch.data.SleepScore.Status
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

// ---- colours (from the Withings sleep view) ----------------------------------------------------------------------

object SleepColors {
    val AWAKE = Color(0xFFA8A19B)
    val REM = Color(0xFFADC3FF)
    val LIGHT = Color(0xFF6385F7)
    val DEEP = Color(0xFF34479C)
    val GOOD = Color(0xFF3B8A3E)
    val OK = Color(0xFFFFD45C)
    val BAD = Color(0xFFD63A3A)
    val BELOW = Color(0xFFADC3FF)
    fun of(level: Int) = when (level) {
        Sleep.AWAKE -> AWAKE; Sleep.REM -> REM; Sleep.LIGHT, Sleep.MANUAL -> LIGHT; Sleep.DEEP -> DEEP; else -> LIGHT
    }
    fun of(s: Status) = when (s) { Status.GOOD -> GOOD; Status.OK -> OK; Status.BAD -> BAD }
}

private val hhmm = SimpleDateFormat("HH:mm", Locale.GERMANY)
private fun hm(utc: Long) = hhmm.format(Date(utc * 1000))
private val tabDay = SimpleDateFormat("EE, d. MMM", Locale.GERMANY)

/** Height of a stage in the hypnogram (fraction of the chart, Withings order: deep lowest, awake highest). */
fun levelHeight(level: Int) = when (level) {
    Sleep.DEEP -> 0.22f; Sleep.LIGHT, Sleep.MANUAL, Sleep.UNSPECIFIED -> 0.44f; Sleep.REM -> 0.66f; else -> 0.88f
}
private fun stageLabel(level: Int) = when (level) {
    Sleep.AWAKE -> "Wach"; Sleep.REM -> "REM"; Sleep.LIGHT, Sleep.MANUAL -> "Leicht"; Sleep.DEEP -> "Tief"; else -> "Unbestimmt"
}

// ---- data ----------------------------------------------------------------------------------------------------------

enum class Aspect(val title: String) { DURATION("Dauer"), HEART_RATE("Herzfrequenz"), HRV("HRV"), REGULARITY("Regelmäßigkeit"),
    DEPTH("Tiefe"), INTERRUPTIONS("Unterbrechungen") }

/** Everything the analysis of one night shows, loaded off the UI thread. */
class NightAnalysis(
    val night: Sleep.Night,
    val hr: List<Store.Point>, val hrv: List<Store.Point>, val rr: List<Store.Point>,
    val spo2: List<Store.Point>, val temp: List<Store.Point>,
    val values: SleepScore.NightValues, val rrAvg: Double?,
    val hrRef: Double?, val hrvRef: Double?,
    val last7: List<Sleep.Night>,
    val ratings: Map<Aspect, Rating?>,
    val index: Int,
)

private fun analyse(store: Store, nights: List<Sleep.Night>, i: Int): NightAnalysis {
    val n = nights[i]
    val from = n.start; val to = n.end
    fun hrSeries(a: Long) = (store.series("VasistasHeartrate", "heartrate", a) + store.series("VasistasHrv", "hr", a))
        .filter { it.value > 0 }.sortedBy { it.utc }
    val hr = hrSeries(from).filter { it.utc < to }
    val hrv = store.series("VasistasHrv", "rmssd", from).filter { it.utc < to && it.value > 0 }
    val rr = store.series("VasistasRr", "rr", from).filter { it.utc < to && it.value > 0 }
    val spo2 = store.spo2Series(from).filter { it.utc < to }
    val temp = store.series("VasistasCbt", "temperature", from, 0.001).filter { it.utc < to && it.value > 20 }
    val values = SleepScore.NightValues(SleepScore.avg(hr, from, to), SleepScore.avg(hrv, from, to),
        SleepScore.avg(hrv, n.sleepStart, n.sleepStart + 90 * 60), SleepScore.avg(hrv, n.sleepEnd - 90 * 60, n.sleepEnd))
    // Personal references: the 30 nights before this one.
    val previous = nights.subList(maxOf(0, i - 30), i)
    val first = previous.firstOrNull()?.start
    val allHr = first?.let { hrSeries(it) }.orEmpty()
    val allHrv = first?.let { store.series("VasistasHrv", "rmssd", it) }.orEmpty()
    val hrHist = previous.mapNotNull { SleepScore.avg(allHr, it.start, it.end) }
    val hrvHist = previous.mapNotNull { SleepScore.avg(allHrv, it.start, it.end) }
    val last7 = nights.subList(maxOf(0, i - 6), i + 1)
    val ratings = mapOf(
        Aspect.DURATION to SleepScore.duration(n.asleep),
        Aspect.HEART_RATE to values.hrAvg?.let { SleepScore.heartRate(it, hrHist) },
        Aspect.HRV to values.hrvAvg?.let { SleepScore.hrv(it, hrvHist) },
        Aspect.REGULARITY to SleepScore.regularity(last7.map { it.sleepStart }, last7.map { it.sleepEnd }),
        Aspect.DEPTH to SleepScore.depth(n),
        Aspect.INTERRUPTIONS to SleepScore.interruptions(n.wakeUps),
    )
    val index = SleepScore.index(ratings[Aspect.DURATION]!!, ratings[Aspect.DEPTH]!!, ratings[Aspect.INTERRUPTIONS]!!,
        ratings[Aspect.REGULARITY], ratings[Aspect.HEART_RATE], ratings[Aspect.HRV])
    return NightAnalysis(n, hr, hrv, rr, spo2, temp, values, SleepScore.avg(rr, from, to),
        SleepScore.reference(hrHist), SleepScore.reference(hrvHist), last7, ratings, index)
}

// ---- screen --------------------------------------------------------------------------------------------------------

@Composable
fun SleepAnalysisScreen(wm: WatchManager, onBack: () -> Unit, onOpenHr: () -> Unit = {}) {
    val nights by produceState<List<Sleep.Night>?>(null) {
        value = withContext(Dispatchers.IO) { wm.store.nights(System.currentTimeMillis() / 1000 - 400 * 86400L) }
    }
    var idx by remember { mutableIntStateOf(-1) }
    var mode by remember { mutableStateOf(SleepMode.DAY) }
    var period by remember { mutableIntStateOf(-1) }
    var aspect by remember { mutableStateOf<Aspect?>(null) }
    val list = nights
    if (list != null && idx == -1) idx = list.lastIndex
    val a by produceState<NightAnalysis?>(null, list, idx) {
        value = if (list != null && idx in list.indices) withContext(Dispatchers.IO) { analyse(wm.store, list, idx) } else null
    }
    BackHandler(enabled = aspect != null) { aspect = null }
    val analysis = a
    // Hoisted so that the position survives a visit to an aspect page.
    val scroll = rememberScrollState()
    if (aspect != null && analysis != null) { AspectPage(aspect!!, analysis) { aspect = null }; return }
    // periods of the week / month views (hoisted for the swipe navigation)
    val starts = remember(list, mode) { if (list != null && list.isNotEmpty() && mode != SleepMode.DAY) periods(list, mode) else emptyList() }
    val canPrev = if (mode == SleepMode.DAY) idx > 0 else period > 0
    val canNext = if (mode == SleepMode.DAY) list != null && idx < list.lastIndex else period in 0 until starts.lastIndex

    val sw = rememberPeriodSwipe(mode.ordinal to (if (mode == SleepMode.DAY) idx else period), canPrev, canNext,
        { if (mode == SleepMode.DAY) idx-- else period-- }, { if (mode == SleepMode.DAY) idx++ else period++ })
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Schlafqualität", style = MaterialTheme.typography.titleLarge)
        }
        if (list == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        if (list.isEmpty()) { Text("Noch keine Nacht aufgezeichnet. Uhr nachts tragen und morgens synchronisieren.", Modifier.padding(16.dp)); return@Column }
        ModePills(mode) { mode = it; period = -1 }
        if (mode != SleepMode.DAY) Column(Modifier.weight(1f).verticalScroll(scroll).then(sw.gesture)) {
            // Index of every night, computed once for the week and month views.
            val indices by produceState<List<Int>?>(null, list) {
                value = withContext(Dispatchers.IO) {
                    val from = list.first().start
                    val hr = (wm.store.series("VasistasHeartrate", "heartrate", from) + wm.store.series("VasistasHrv", "hr", from))
                        .filter { it.value > 0 }.sortedBy { it.utc }
                    SleepScore.indices(list, hr, wm.store.series("VasistasHrv", "rmssd", from))
                }
            }
            if (period !in starts.indices) period = starts.lastIndex
            PeriodTabs(starts.size, period, { periodLabel(starts, it, mode) }) { period = it }
            val ind = indices
            if (ind == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
            val open: (Int) -> Unit = { i -> idx = i; mode = SleepMode.DAY }
            Column(sw.content) { if (mode == SleepMode.WEEK) WeekView(starts[period], list, ind, open) else MonthView(starts[period], list, ind, open) }
        }
        if (mode != SleepMode.DAY) return@Column
        PeriodTabs(list.size, idx, { i -> if (i == list.lastIndex) "Letzte Nacht" else tabDay.format(Date(list[i].end * 1000)) }) { idx = it }
        if (analysis == null || analysis.night != list[idx]) {
            Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column
        }
        val n = analysis.night
        // Withings keeps the hypnogram on top and shrinks it while the page scrolls
        val density = androidx.compose.ui.platform.LocalDensity.current
        val full = 260.dp; val compact = 104.dp
        val shrink = with(density) { (scroll.value.toFloat() / (full - compact).toPx()).coerceIn(0f, 1f) }
        Surface(sw.content, color = MaterialTheme.colorScheme.surface) {
            Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
                SleepHypnogram(n, Modifier.fillMaxWidth().height(full - (full - compact) * shrink))
                StageLegend()
            }
        }
        Column(Modifier.weight(1f).verticalScroll(scroll).then(sw.gesture)) {
        Column(sw.content.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            ScoreCard(analysis.index)
            Aspect.entries.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { asp -> AspectTile(asp, analysis, Modifier.weight(1f)) { aspect = asp } }
                }
            }
            Spacer(Modifier.height(8.dp))
            CurveSection("Herzfrequenz", analysis.hr, n, "bpm") {
                ValueRow("Durchschn. Herzfrequenz", analysis.values.hrAvg?.let { "%.0f bpm".format(it) } ?: "–",
                    analysis.ratings[Aspect.HEART_RATE]?.status)
                Explain("Die Herzfrequenz im Schlaf über längere Zeit zu verfolgen, ist ein guter Hinweis auf die Gesundheit von Herz " +
                    "und Kreislauf. Je niedriger, desto besser.")
                androidx.compose.material3.OutlinedButton(onClick = onOpenHr, Modifier.padding(bottom = 4.dp)) { Text("Verlauf ansehen") }
            }
            CurveSection("Herzfrequenzvariabilität", analysis.hrv, n, "ms") {
                ValueRow("Durchschn. erste 90 Min HRV", analysis.values.hrvFirst90?.let { "%.0f ms".format(it) } ?: "–")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ValueRow("Durchschn. letzte 90 Min HRV", analysis.values.hrvLast90?.let { "%.0f ms".format(it) } ?: "–")
                Explain("Im Schlaf, vor allem in den Erholungsphasen, steigt die HRV normalerweise an. Ein höherer Wert am Ende " +
                    "der Nacht als am Anfang spricht für eine erholsame Nacht.")
            }
            CurveSection("Atemfrequenz", analysis.rr, n, "/min") {
                ValueRow("Durchschnitt", analysis.rrAvg?.let { "%.0f /min".format(it) } ?: "–")
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ValueRow("Bereich (min – max)", if (analysis.rr.isEmpty()) "–" else
                    "%.0f – %.0f /min".format(analysis.rr.minOf { it.value }, analysis.rr.maxOf { it.value }))
                Explain("Die Atemfrequenz im Schlaf über längere Zeit zu beobachten, gibt Einblick in dein Wohlbefinden und zeigt, " +
                    "ob kleine Änderungen deine Atmung und deine Schlafqualität verbessern.")
            }
            SectionCard("Weitere Werte") {
                val rows = listOf(
                    "Im Bett" to "${hm(n.start)} – ${hm(n.end)} (${hMin(n.inBed)})",
                    "Eingeschlafen nach" to "${n.toSleep / 60} min",
                    "Wach im Bett am Morgen" to "${n.toWakeUp / 60} min",
                    "SpO2 Ø / min" to (if (analysis.spo2.isEmpty()) "–" else
                        "%.1f %% / %.1f %%".format(analysis.spo2.map { it.value }.average(), analysis.spo2.minOf { it.value })),
                    "Körpertemperatur" to (if (analysis.temp.isEmpty()) "–" else
                        "%.1f – %.1f °C".format(analysis.temp.minOf { it.value }, analysis.temp.maxOf { it.value })),
                )
                rows.forEachIndexed { i, (k, v) ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
                        Text(k, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(v, style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            Text("Schlafphasen von der Uhr. Index und Bewertungen sind eine eigene Berechnung nach festen Regeln – " +
                "Withings berechnet seinen Schlafqualitäts-Index auf dem Server, deshalb weichen die Zahlen ab. Keine Diagnose.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("Datenquelle\nScanWatch 2", Modifier.fillMaxWidth().padding(vertical = 12.dp), textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        }
    }
}

// ---- hypnogram -----------------------------------------------------------------------------------------------------

/**
 * Hypnogram in the Withings layout: each phase is a bar from the bottom up to the phase's height (deep lowest,
 * awake highest), start and end time in chips, total sleep in the middle. Tap or drag shows the phase and its time.
 * [highlightAwake]: grey phases with yellow wake-ups (the "Unterbrechungen" view).
 */
@Composable
fun SleepHypnogram(n: Sleep.Night, modifier: Modifier, highlightAwake: Boolean = false) {
    val tm = rememberTextMeasurer()
    val onSurface = MaterialTheme.colorScheme.onSurface
    val grid = MaterialTheme.colorScheme.outlineVariant
    val chip = MaterialTheme.colorScheme.surfaceVariant
    val small = MaterialTheme.typography.labelLarge.copy(color = onSurface)
    val big = MaterialTheme.typography.titleMedium.copy(color = onSurface.copy(alpha = 0.8f))
    var sel by remember(n) { mutableStateOf<Sleep.Segment?>(null) }
    val span = (n.end - n.start).coerceAtLeast(1)
    fun segAt(x: Float, w: Float): Sleep.Segment? {
        val u = n.start + (x / w * span).toLong()
        return n.segments.firstOrNull { u >= it.start && u < it.end } ?: n.segments.minByOrNull { minOf(kotlin.math.abs(it.start - u), kotlin.math.abs(it.end - u)) }
    }
    Canvas(modifier
        .pointerInput(n) { detectTapGestures { o -> val s = segAt(o.x, size.width.toFloat()); sel = if (sel == s) null else s } }
        .pointerInput(n) { detectDragGesturesAfterLongPress(onDragStart = { o -> sel = segAt(o.x, size.width.toFloat()) }) { c, _ ->
            sel = segAt(c.position.x, size.width.toFloat()) } }) {
        val top = 64.dp.toPx(); val pad = 16.dp.toPx()
        val h = size.height - top; val w = size.width - 2 * pad
        fun x(u: Long) = pad + w * (u - n.start) / span.toFloat()
        fun y(f: Float) = top + h * (1 - f)
        // grid at the phase heights
        listOf(0.22f, 0.44f, 0.66f, 0.88f, 1f).forEach { f -> drawLine(grid, Offset(0f, y(f)), Offset(size.width, y(f)), 1f) }
        // start / end markers
        listOf(n.start, n.end).forEach { u ->
            drawLine(grid, Offset(x(u), top - 20.dp.toPx()), Offset(x(u), size.height), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        val minAwake = 3.dp.toPx()
        // awake drawn last so short wake-ups stay visible on top
        n.segments.sortedBy { it.level == Sleep.AWAKE }.forEach { s ->
            var x0 = x(s.start); var x1 = x(s.end)
            if (s.level == Sleep.AWAKE && x1 - x0 < minAwake) { val m = (x0 + x1) / 2; x0 = m - minAwake / 2; x1 = m + minAwake / 2 }
            val color = if (highlightAwake) {
                when (s.level) { Sleep.AWAKE -> SleepColors.OK; Sleep.DEEP -> Color(0xFF5F5A56); Sleep.REM -> Color(0xFFB9B3AD); else -> Color(0xFF8A847F) }
            } else SleepColors.of(s.level)
            val f = if (highlightAwake && s.level == Sleep.AWAKE) 0.88f else levelHeight(s.level)
            val alpha = if (sel != null && sel != s) 0.55f else 1f
            drawRect(color.copy(alpha = alpha), Offset(x0, y(f)), Size((x1 - x0).coerceAtLeast(1f), y(0f) - y(f)))
        }
        // chips with start / end time, total sleep in the middle
        fun chipAt(text: String, cx: Float) {
            val r = tm.measure(text, small)
            val bw = r.size.width + 20.dp.toPx(); val bh = r.size.height + 10.dp.toPx()
            val left = (cx - bw / 2).coerceIn(0f, size.width - bw)
            drawRoundRect(chip, Offset(left, 4.dp.toPx()), Size(bw, bh), CornerRadius(bh / 2))
            drawText(r, topLeft = Offset(left + 10.dp.toPx(), 4.dp.toPx() + 5.dp.toPx()))
        }
        val s = sel
        if (s == null) {
            chipAt(hm(n.start), x(n.start)); chipAt(hm(n.end), x(n.end))
            val d = tm.measure(hMin(n.asleep), big)
            drawText(d, topLeft = Offset((size.width - d.size.width) / 2, 6.dp.toPx()))
        } else {
            val cx = (x(s.start) + x(s.end)) / 2
            drawLine(onSurface, Offset(cx, top - 8.dp.toPx()), Offset(cx, size.height), 2.dp.toPx())
            val t1 = tm.measure(stageLabel(s.level), MaterialTheme_title(onSurface))
            val t2 = tm.measure("${hm(s.start)} – ${hm(s.end)}", small)
            val bw = maxOf(t1.size.width, t2.size.width) + 24.dp.toPx(); val bh = t1.size.height + t2.size.height + 10.dp.toPx()
            val left = (cx - bw / 2).coerceIn(0f, size.width - bw)
            drawRoundRect(chip, Offset(left, 0f), Size(bw, bh), CornerRadius(6.dp.toPx()))
            drawText(t1, topLeft = Offset(left + 12.dp.toPx(), 4.dp.toPx()))
            drawText(t2, topLeft = Offset(left + 12.dp.toPx(), 4.dp.toPx() + t1.size.height))
        }
    }
}

private fun MaterialTheme_title(c: Color) = androidx.compose.ui.text.TextStyle(color = c, fontSize = 17.sp, fontWeight = FontWeight.Bold)

@Composable
private fun StageLegend() {
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        listOf(Sleep.AWAKE, Sleep.REM, Sleep.LIGHT, Sleep.DEEP).forEach { l ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(SleepColors.of(l)))
                Spacer(Modifier.width(8.dp))
                Text(stageLabel(l), style = MaterialTheme.typography.bodyMedium)
            }
        }
    }
}

// ---- score + tiles -------------------------------------------------------------------------------------------------

@Composable
private fun ScoreCard(index: Int) {
    val ringBg = MaterialTheme.colorScheme.outlineVariant
    SectionCard {
        Column(Modifier.fillMaxWidth().padding(20.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Box(Modifier.size(120.dp), contentAlignment = Alignment.Center) {
                Canvas(Modifier.size(120.dp)) {
                    val sw = 5.dp.toPx()
                    drawArc(ringBg, -90f, 360f, false, style = Stroke(sw))
                    val c = SleepColors.of(SleepScore.indexStatus(index))
                    drawArc(c, -90f, 360f * index / 100f, false, style = Stroke(sw, cap = StrokeCap.Round))
                }
                Text("$index", style = MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold))
            }
            Spacer(Modifier.height(12.dp))
            Text("Schlafqualitäts-Index", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text(SleepScore.indexLabel(index), style = MaterialTheme.typography.bodyLarge)
            Text("Hier eine detaillierte Darstellung:", style = MaterialTheme.typography.bodyLarge)
            Text("eigene Berechnung", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

private fun aspectValue(asp: Aspect, a: NightAnalysis): String = when (asp) {
    Aspect.DURATION -> hMin(a.night.asleep)
    Aspect.HEART_RATE -> a.values.hrAvg?.let { "%.0f bpm".format(it) } ?: "–"
    Aspect.HRV -> a.values.hrvAvg?.let { "%.0f ms".format(it) } ?: "–"
    Aspect.REGULARITY, Aspect.DEPTH -> a.ratings[asp]?.status?.let { when (it) { Status.GOOD -> "Gut"; Status.OK -> "Mittel"; Status.BAD -> "Gering" } } ?: "–"
    Aspect.INTERRUPTIONS -> "${a.night.wakeUps} Mal"
}

@Composable
private fun AspectTile(asp: Aspect, a: NightAnalysis, modifier: Modifier, onClick: () -> Unit) {
    Surface(modifier.clickable(onClick = onClick), shape = MaterialTheme.shapes.medium, color = MaterialTheme.colorScheme.surface) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(asp.title, style = MaterialTheme.typography.bodyMedium, maxLines = 1)
                Spacer(Modifier.height(6.dp))
                Text(aspectValue(asp, a), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold), maxLines = 1)
            }
            a.ratings[asp]?.let { Box(Modifier.size(14.dp).clip(CircleShape).background(SleepColors.of(it.status))) }
            Icon(Icons.Filled.KeyboardArrowRight, null)
        }
    }
}

// ---- night curves --------------------------------------------------------------------------------------------------

@Composable
private fun CurveSection(title: String, pts: List<Store.Point>, n: Sleep.Night, unit: String, rows: @Composable () -> Unit) {
    Text(title, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
    SectionCard {
        Box(Modifier.padding(16.dp)) {
            if (pts.size < 2) Text("Keine Daten in dieser Nacht", color = MaterialTheme.colorScheme.onSurfaceVariant)
            else NightCurve(pts, n.start, n.end, Modifier.fillMaxWidth().height(196.dp), unit)
        }
        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) { rows() }
    }
}

/** Smoothed line with area fill and three axis values at the right, like the Withings night charts. */
@Composable
fun NightCurve(raw: List<Store.Point>, from: Long, to: Long, modifier: Modifier, unit: String = "", axisMax: Double? = null) {
    val line = SleepColors.LIGHT
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val tm = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val pts = remember(raw) { smoothCurve(raw) }
    // the selection uses the plotted (smoothed) points, so the dot lies on the curve and matches the axis
    val sel = remember(raw) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { pts.getOrNull(it) }
    Column(modifier) {
    PickHeader(picked?.let { fmtCurve(it.value) + if (unit.isNotEmpty()) " $unit" else "" },
        picked?.let { SimpleDateFormat("HH:mm 'Uhr'", Locale.GERMANY).format(Date(it.utc * 1000)) }, raw.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f)
        .pickNearest(pts, sel, pts.size) { i, width -> (width - 36.dp.toPx()) * (pts[i].utc - from) / (to - from).coerceAtLeast(1).toFloat() }) {
        val (ticks, axisLo, axisHi) = curveAxis(pts.minOf { it.value }, pts.maxOf { it.value }, cap = axisMax)
        val labelW = 36.dp.toPx(); val w = size.width - labelW
        fun x(u: Long) = w * (u - from) / (to - from).coerceAtLeast(1).toFloat()
        fun y(v: Double) = size.height * (1 - ((v - axisLo) / (axisHi - axisLo))).toFloat()
        ticks.forEach { t ->
            drawLine(grid, Offset(0f, y(t)), Offset(size.width, y(t)), 1f)
            val r = tm.measure("%.0f".format(t), style)
            drawText(r, topLeft = Offset(size.width - r.size.width, y(t) + 2.dp.toPx()))
        }
        drawAreaCurve(pts.map { Offset(x(it.utc), y(it.value)) }, line, size.height)
        picked?.let { p -> drawPick(x(p.utc), y(p.value.coerceIn(axisLo, axisHi)), 0f, size.height, ink, line) }
    }
    }
}

private fun fmtCurve(v: Double) = if (v == Math.floor(v) || kotlin.math.abs(v) >= 20) "%.0f".format(v) else "%.1f".format(Locale.GERMANY, v)


@Composable
private fun ValueRow(label: String, value: String, status: Status? = null) {
    Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        status?.let { Spacer(Modifier.width(8.dp)); Box(Modifier.size(14.dp).clip(CircleShape).background(SleepColors.of(it))) }
    }
}

@Composable
private fun Explain(text: String) {
    Text(text, Modifier.padding(vertical = 8.dp), style = MaterialTheme.typography.bodyMedium)
}

// ---- aspect pages --------------------------------------------------------------------------------------------------

@Composable
private fun AspectPage(asp: Aspect, a: NightAnalysis, onBack: () -> Unit) {
    val r = a.ratings[asp]
    val n = a.night
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        IconButton(onClick = onBack, Modifier.padding(top = 8.dp)) { Icon(Icons.Filled.ArrowBack, "Zurück") }
        Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(if (asp == Aspect.HRV) "Herzfrequenzvariabilität" else asp.title, style = MaterialTheme.typography.titleMedium)
                Text(aspectValue(asp, a), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
            }
            r?.let { StatusBadge(it.status) }
        }
        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        Text(message(asp, a), style = MaterialTheme.typography.bodyLarge)
        HorizontalDivider(Modifier.padding(vertical = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
        when (asp) {
            Aspect.DURATION -> {
                Heading("Ihre Nacht")
                RangeBar(n.asleep / 3600.0, listOf(0.0, 6.0, 7.0, 9.0, 12.0), optimal = 2, r?.status ?: Status.OK) { "%d h 00".format(it.toInt()) }
                Explain("Die Schlafdauer zählt am meisten: In dieser App macht sie die Hälfte des Index aus. Für Erwachsene " +
                    "gelten 7 bis 9 Stunden als gut. Gleichmäßige Zeiten fürs Zubettgehen und Aufstehen helfen zusätzlich.")
            }
            Aspect.HEART_RATE -> {
                Heading("Ihre Nacht")
                val ref = a.hrRef ?: 60.0
                a.values.hrAvg?.let { v ->
                    RangeBar(v, listOf(ref - 15, ref + 3, ref + 8, ref + 20), optimal = 0, r?.status ?: Status.OK, markerLabel = "%.0f bpm".format(v))
                }
                Explain("Der Durchschnittspuls im Schlaf zeigt, wie gut sich der Körper erholt; niedriger ist meist besser. " +
                    (if (a.hrRef != null) "Der optimale Bereich richtet sich nach deinen eigenen Nächten (Median %.0f bpm, letzte 30 Nächte).".format(a.hrRef)
                    else "Für einen persönlichen Bereich braucht es mindestens 5 Nächte; bis dahin gilt 60 bpm als Bezug."))
            }
            Aspect.HRV -> {
                Heading("Ihre Nacht")
                val ref = a.hrvRef
                val v = a.values.hrvAvg
                if (ref != null && v != null) RangeBar(v, listOf(0.0, ref * 0.80, ref * 0.95, ref * 1.6), optimal = 2, r?.status ?: Status.OK)
                else Text("Für einen persönlichen HRV-Bereich braucht es mindestens 5 Nächte mit HRV-Werten.",
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                Explain("Die HRV zeigt, wie gut sich der Körper über Nacht erholt; höher ist meist besser. Sie ist sehr " +
                    "individuell, deshalb vergleicht die App mit deinen eigenen letzten 30 Nächten" +
                    (ref?.let { " (Median %.0f ms).".format(it) } ?: "."))
            }
            Aspect.REGULARITY -> {
                Heading("Letzte 7 Nächte")
                RegularityChart(a.last7)
                val bed = SleepScore.meanMinutesFrom18(a.last7.map { it.sleepStart })
                val wake = SleepScore.meanMinutesFrom18(a.last7.map { it.sleepEnd })
                ValueRow("Durchschn. Schlafenszeit", clockFrom18(bed))
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                ValueRow("Durchschn. Aufstehzeit", clockFrom18(wake))
                Explain("Die innere Uhr mag feste Zeiten. Je näher die Balken an den gestrichelten Linien liegen, desto " +
                    "regelmäßiger. Bewertet wird die Streuung von Einschlaf- und Aufwachzeit über die letzten 7 Nächte.")
            }
            Aspect.DEPTH -> {
                Heading("Analyse Ihrer Nacht")
                DepthView(n)
                Explain("Die Schlafphasen lassen sich nicht direkt steuern. Wer deutlich später als sonst ins Bett geht, hat aber " +
                    "oft weniger Tiefschlaf – auch hier hilft Regelmäßigkeit.")
            }
            Aspect.INTERRUPTIONS -> {
                Heading("Ihre Nacht")
                SleepHypnogram(n, Modifier.fillMaxWidth().height(240.dp), highlightAwake = true)
                Row(Modifier.fillMaxWidth().padding(8.dp), horizontalArrangement = Arrangement.Center, verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(RoundedCornerShape(3.dp)).background(SleepColors.OK)); Spacer(Modifier.width(8.dp))
                    Text("Unterbrechungen", style = MaterialTheme.typography.bodyMedium)
                }
                ValueRow("Gesamte Wachdauer", "${n.awake / 60} min")
                Explain("Unterbrechungen setzen die Schlafphasen zurück und lassen die Nacht oft weniger erholsam wirken. " +
                    "Häufig kommen sie von außen, etwa durch Geräusche, Licht oder Wärme.")
            }
        }
        Spacer(Modifier.height(24.dp))
    }
}

private fun message(asp: Aspect, a: NightAnalysis): String {
    val s = a.ratings[asp]?.status
    val n = a.night
    return when (asp) {
        Aspect.DURATION -> when { n.asleep < 7 * 3600 -> "Versuche, etwas früher ins Bett zu gehen oder später aufzustehen."
            n.asleep > 9 * 3600 -> "Du hast länger als 9 Stunden geschlafen."; else -> "Deine Schlafdauer lag im optimalen Bereich." }
        Aspect.HEART_RATE -> when (s) { Status.GOOD -> "Dein Puls im Schlaf lag in deinem optimalen Bereich."
            Status.OK -> "Dein Puls im Schlaf war etwas höher als gewöhnlich."; Status.BAD -> "Dein Puls im Schlaf war deutlich höher als gewöhnlich."
            null -> "Keine Pulswerte in dieser Nacht." }
        Aspect.HRV -> when (s) { Status.GOOD -> "Deine nächtliche HRV lag in deinem gewohnten Bereich."
            Status.OK -> "Deine nächtliche HRV war etwas niedriger als gewöhnlich."; Status.BAD -> "Deine nächtliche HRV war deutlich niedriger als gewöhnlich."
            null -> "Noch zu wenige Nächte für einen Vergleich." }
        Aspect.REGULARITY -> when (s) { Status.GOOD -> "Deine Schlafens- und Aufstehzeiten passen zu denen der letzten Tage."
            Status.OK -> "Deine Schlafens- und Aufstehzeiten schwanken etwas."; Status.BAD -> "Deine Schlafens- und Aufstehzeiten schwanken stark."
            null -> "Für die Regelmäßigkeit braucht es mindestens 3 Nächte." }
        Aspect.DEPTH -> "${if (s == Status.GOOD) "Deine Nacht war erholsam. " else ""}Du hast " +
            "${(SleepScore.recoveryShare(n) * 100).toInt()} % davon in Erholungsphasen (Tief- und REM-Schlaf) verbracht."
        Aspect.INTERRUPTIONS -> if (n.wakeUps == 0) "Du hast letzte Nacht durchgeschlafen." else "Du bist letzte Nacht ${n.wakeUps} Mal aufgewacht."
    }
}

@Composable
private fun Heading(t: String) {
    Text(t, Modifier.padding(bottom = 12.dp), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
}

@Composable
private fun StatusBadge(s: Status) {
    Box(Modifier.size(64.dp).clip(CircleShape).background(SleepColors.of(s)), contentAlignment = Alignment.Center) {
        if (s == Status.GOOD) Icon(Icons.Filled.Check, null, tint = Color.White, modifier = Modifier.size(32.dp))
        else Text("!", style = MaterialTheme.typography.headlineMedium, color = Color.White)
    }
}

/**
 * Segmented range with the value as a pin (Withings "Ihre Nacht"): equal-width segments between [bounds], the segment
 * with the value in the status colour, the ones below it light blue, the rest grey; "OPTIMALWERT" under [optimal].
 */
@Composable
private fun RangeBar(value: Double, bounds: List<Double>, optimal: Int, status: Status, markerLabel: String? = null,
                     boundLabel: ((Double) -> String)? = null) {
    val segs = bounds.size - 1
    val i = (0 until segs).firstOrNull { value < bounds[it + 1] } ?: (segs - 1)
    val frac = ((value - bounds[i]) / (bounds[i + 1] - bounds[i])).coerceIn(0.0, 1.0)
    val pos = ((i + frac) / segs).toFloat()
    val grey = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val tm = rememberTextMeasurer()
    val label = MaterialTheme.typography.labelLarge.copy(color = ink)
    Column(Modifier.fillMaxWidth().padding(vertical = 8.dp)) {
        Canvas(Modifier.fillMaxWidth().height(56.dp)) {
            val barY = size.height - 6.dp.toPx(); val gap = 4.dp.toPx(); val sw = size.width / segs
            for (k in 0 until segs) {
                val c = when { k == i -> SleepColors.of(status); k < i -> SleepColors.BELOW; else -> grey }
                drawLine(c, Offset(k * sw + gap / 2, barY), Offset((k + 1) * sw - gap / 2, barY), 5.dp.toPx(), StrokeCap.Round)
            }
            boundLabel?.let { f ->
                for (k in 1 until segs) { val r = tm.measure(f(bounds[k]), label); drawText(r, topLeft = Offset(k * sw - r.size.width / 2, 0f)) }
            }
            val px = size.width * pos
            drawLine(ink, Offset(px, barY - 18.dp.toPx()), Offset(px, barY), 2.dp.toPx())
            drawCircle(ink, 5.dp.toPx(), Offset(px, barY - 18.dp.toPx()))
            markerLabel?.let { val r = tm.measure(it, label); drawText(r, topLeft = Offset((px - r.size.width / 2).coerceIn(0f, size.width - r.size.width), 0f)) }
        }
        Row(Modifier.fillMaxWidth()) {
            Spacer(Modifier.weight((optimal.toFloat()).coerceAtLeast(0.001f)))
            Text("OPTIMALWERT", Modifier.weight(1f), style = MaterialTheme.typography.labelMedium, textAlign = TextAlign.Center)
            Spacer(Modifier.weight((segs - optimal - 1).toFloat().coerceAtLeast(0.001f)))
        }
    }
}

private fun clockFrom18(m: Double): String { val t = ((m.toInt() + 18 * 60) % 1440); return "%02d:%02d".format(t / 60, t % 60) }

/** Vertical bars from bedtime to wake time for the last nights, with dashed averages (Withings "Regelmäßigkeit"). */
@Composable
private fun RegularityChart(nights: List<Sleep.Night>) {
    val tm = rememberTextMeasurer()
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelMedium.copy(color = ink)
    val bed = nights.map { SleepScore.minutesFrom18(it.sleepStart).toDouble() }
    val wake = nights.map { SleepScore.minutesFrom18(it.sleepEnd).toDouble() }
    val lo = (Math.floor((bed.min() - 30) / 180) * 180); val hi = (Math.ceil((wake.max() + 30) / 180) * 180).coerceAtLeast(lo + 360)
    val sel = remember(nights) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { nights.getOrNull(it) }
    val hm = SimpleDateFormat("HH:mm", Locale.GERMANY)
    PickHeader(picked?.let { "${hm.format(Date(it.sleepStart * 1000))} – ${hm.format(Date(it.sleepEnd * 1000))}" },
        picked?.let { "Nacht zum " + SimpleDateFormat("EE d. MMM", Locale.GERMANY).format(Date(it.end * 1000)) }, nights.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().height(260.dp)
        .pickNearest(nights, sel, nights.size) { k, width -> val slot = (width - 48.dp.toPx()) / 7f; slot * (7 - nights.size + k) + slot / 2 }) {
        val labelW = 48.dp.toPx(); val w = size.width - labelW; val bottomPad = 24.dp.toPx(); val h = size.height - bottomPad
        fun y(m: Double) = (h * ((m - lo) / (hi - lo))).toFloat()
        var t = lo
        while (t <= hi) {
            drawLine(grid, Offset(0f, y(t)), Offset(size.width, y(t)), 1f)
            val r = tm.measure(clockFrom18(t), style); drawText(r, topLeft = Offset(size.width - r.size.width, y(t) + 2.dp.toPx()))
            t += 180
        }
        listOf(bed.average(), wake.average()).forEach { m ->
            drawLine(ink.copy(alpha = 0.5f), Offset(0f, y(m)), Offset(w, y(m)), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
        val slot = w / 7f
        nights.forEachIndexed { k, n ->
            val cx = slot * (7 - nights.size + k) + slot / 2
            if (picked != null && k == sel.value) drawLine(ink.copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx, h), 1.5.dp.toPx())
            drawLine(SleepColors.LIGHT.copy(alpha = if (picked == null || k == sel.value) 1f else 0.5f), Offset(cx, y(bed[k])), Offset(cx, y(wake[k])),
                10.dp.toPx(), StrokeCap.Round)
            val d = tm.measure(SimpleDateFormat("EEEEE", Locale.GERMANY).format(Date(n.end * 1000)), style)
            drawText(d, topLeft = Offset(cx - d.size.width / 2, size.height - d.size.height))
        }
    }
    }
}

/** Stacked bar deep / REM / light with duration and share per phase (Withings "Tiefe"). */
@Composable
private fun DepthView(n: Sleep.Night) {
    val parts = listOf(Sleep.DEEP to n.deep, Sleep.REM to n.rem, Sleep.LIGHT to n.light + n.unspecified).filter { it.second > 0 }
    val total = parts.sumOf { it.second }.coerceAtLeast(1)
    Row(Modifier.fillMaxWidth().height(10.dp).padding(horizontal = 8.dp), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
        parts.forEach { (l, d) -> Box(Modifier.weight(d.toFloat() / total).height(10.dp).clip(RoundedCornerShape(5.dp)).background(SleepColors.of(l))) }
    }
    Spacer(Modifier.height(12.dp))
    parts.forEach { (l, d) ->
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(12.dp).clip(CircleShape).background(SleepColors.of(l))); Spacer(Modifier.width(16.dp))
            Text(stageLabel(l), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            val dur = if (d >= 3600) hMin(d) else "${d / 60} min"
            Text("$dur – ${(100 * d / total)} %", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
        }
    }
}
