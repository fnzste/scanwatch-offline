package space.stecher.scanwatch.ui

import android.app.Activity
import android.content.pm.ActivityInfo
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import space.stecher.scanwatch.data.EcgStatus
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * EKG like the Withings app: "Messung" (status, heart rate, curve on ECG paper, play, full screen, status
 * explanation), "Monat" (calendar with the result per day) and the list of all recordings grouped by month.
 * Our extras stay: raw signal and the technical data of the recording.
 */

private val ECG_LINE = Color(0xFF7D95F7)
private val GOOD = Color(0xFF4CAF50)
private val WARN = Color(0xFFF2A93B)
private val BAD = Color(0xFFE5534B)

private fun levelColor(l: EcgStatus.Level, neutral: Color) = when (l) {
    EcgStatus.Level.GOOD -> GOOD; EcgStatus.Level.WARN -> WARN; EcgStatus.Level.BAD -> BAD; EcgStatus.Level.NEUTRAL -> neutral
}

private class EcgEntry(val m: Store.Measurement) {
    val utc get() = m.utc
    val hr get() = m.values[11]
    val code get() = m.values[130]?.toInt()
    val status get() = EcgStatus.of(code)
}

private fun dateTitle(utc: Long): String {
    val c = Calendar.getInstance()
    val thisYear = c.get(Calendar.YEAR)
    c.timeInMillis = utc * 1000
    val p = if (c.get(Calendar.YEAR) == thisYear) "EEEE, d. MMMM, HH:mm" else "EEEE, d. MMMM yyyy, HH:mm"
    return SimpleDateFormat(p, Locale.GERMANY).format(Date(utc * 1000))
}

@Composable
fun EcgScreen(wm: WatchManager, startUtc: Long, onBack: () -> Unit) {
    val entries = remember { wm.store.measurements().filter { it.hasEcg }.map { EcgEntry(it) } }   // newest first
    var idx by remember { mutableIntStateOf(entries.indexOfFirst { it.utc == startUtc }.coerceAtLeast(0)) }
    var month by remember { mutableStateOf(false) }
    var list by remember { mutableStateOf(false) }
    BackHandler(enabled = list) { list = false }
    if (list) { EcgList(entries, onBack = { list = false }) { idx = it; month = false; list = false }; return }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("EKG", Modifier.weight(1f), style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { list = true }) { Icon(Icons.AutoMirrored.Filled.List, "Alle EKGs") }
        }
        Pills(listOf("Messung", "Monat"), if (month) 1 else 0) { month = it == 1 }
        if (entries.isEmpty()) { Text("Noch kein EKG. Miss an der Uhr ein EKG und synchronisiere.", Modifier.padding(16.dp)); return@Column }
        if (month) EcgMonth(entries, entries[idx].utc) { idx = it; month = false }
        else EcgMeasurement(wm, entries, idx) { idx = it }
    }
}

// ---- Messung --------------------------------------------------------------------------------------------------------

@Composable
private fun EcgMeasurement(wm: WatchManager, entries: List<EcgEntry>, idx: Int, onSelect: (Int) -> Unit) {
    val e = entries[idx]
    val ecg = remember(e.utc) { wm.store.ecg(e.utc) }
    val shown = ecg?.channels?.lastOrNull()          // channel 2 is the filtered curve the Withings app shows
    var playing by remember(e.utc) { mutableStateOf(false) }
    var full by remember { mutableStateOf(false) }
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            // newest first: "back in time" is the next index
            IconButton(onClick = { onSelect(idx + 1) }, enabled = idx < entries.lastIndex) { Icon(Icons.Filled.KeyboardArrowLeft, "Älteres EKG") }
            Text(dateTitle(e.utc), Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
            IconButton(onClick = { onSelect(idx - 1) }, enabled = idx > 0) { Icon(Icons.Filled.KeyboardArrowRight, "Neueres EKG") }
        }
    }
    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
        Column(Modifier.weight(1f)) {
            Text("STATUS", style = MaterialTheme.typography.labelMedium, color = muted)
            Row(verticalAlignment = Alignment.CenterVertically) {
                StatusDot(e.status, 22)
                Spacer(Modifier.width(6.dp))
                Text(e.status.title, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            }
        }
        Column(horizontalAlignment = Alignment.End) {
            Text("HERZFREQUENZ", style = MaterialTheme.typography.labelMedium, color = muted)
            Text(e.hr?.let { "%.0f bpm".format(it) } ?: "–", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
        }
    }
    if (shown == null) Text("Keine Kurve gespeichert.", Modifier.padding(16.dp))
    else {
        Box {
            if (playing) EcgSweep(shown, ecg.fs, Modifier.fillMaxWidth().height(240.dp)) { playing = false }
            else Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                EcgStrip(shown, ecg.fs, pxPerSecDp = 65f, pxPerMvDp = 120f, Modifier.height(240.dp))
            }
            IconButton(onClick = { full = true }, Modifier.align(Alignment.TopEnd).padding(8.dp).size(36.dp).clip(CircleShape)
                .background(MaterialTheme.colorScheme.onSurface)) {
                Icon(ExpandIcon, "Vollbild", tint = MaterialTheme.colorScheme.surface)
            }
        }
        Button(onClick = { playing = !playing }, Modifier.fillMaxWidth().padding(16.dp).height(52.dp),
            colors = ButtonDefaults.buttonColors(containerColor = Color(0xFF2B3A6B), contentColor = Color.White)) {
            if (playing) Text("❚❚", Modifier.padding(end = 10.dp)) else Icon(Icons.Filled.PlayArrow, null, Modifier.padding(end = 6.dp))
            Text("EKG abspielen")
        }
        if (full) EcgFullscreen(shown, ecg.fs) { full = false }
    }
    Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        SectionCard {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("EKG-Status", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(e.status.description, style = MaterialTheme.typography.bodyLarge)
                Text(EcgStatus.DISCLAIMER, style = MaterialTheme.typography.bodySmall, color = muted)
            }
        }
        // our extras: raw signal and technical data
        if (ecg != null) SectionCard {
            ExpandableRow("Weitere Daten", "Rohsignal und Aufnahmedetails", icon = Icons.AutoMirrored.Filled.List, divider = false) {
                if (ecg.channels.size > 1) {
                    Text("Rohsignal (Kanal 1, ungefiltert)", style = MaterialTheme.typography.labelLarge)
                    Box(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState())) {
                        EcgStrip(ecg.channels.first(), ecg.fs, 65f, 90f, Modifier.height(200.dp))
                    }
                }
                val n = shown?.size ?: 0
                listOf("Dauer" to "%.0f s".format(n.toFloat() / ecg.fs), "Abtastrate" to "${ecg.fs} Hz",
                    "Ableitung" to "I (linker und rechter Arm)", "Einstufung der Uhr" to "Code ${e.code ?: "–"} · ${e.status.short}",
                    "Algorithmus" to (ecg.algoVersion?.toString() ?: "–"), "Firmware" to (ecg.firmware?.toString() ?: "–")).forEach { (k, v) ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Text(k, Modifier.weight(1f), color = muted); Text(v)
                    }
                }
                Text("Kurve in mV (Umrechnung aus der Uhr-Metadaten erschlossen). Die ersten 0,2 s enthalten ein Einschwing-Artefakt und werden ausgeblendet.",
                    style = MaterialTheme.typography.labelSmall, color = muted)
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun StatusDot(s: EcgStatus, sizeDp: Int) {
    val c = levelColor(s.level, MaterialTheme.colorScheme.onSurfaceVariant)
    Box(Modifier.size(sizeDp.dp).clip(CircleShape).background(c), contentAlignment = Alignment.Center) {
        Text(when (s.level) { EcgStatus.Level.GOOD -> "✓"; EcgStatus.Level.BAD -> "!"; else -> "?" }, color = Color.White,
            style = MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold))
    }
}

/** Diagonal two-arrow "expand" glyph like the Withings button. */
private val ExpandIcon by lazy {
    androidx.compose.ui.graphics.vector.ImageVector.Builder("expand", 24.dp, 24.dp, 24f, 24f).apply {
        addPath(androidx.compose.ui.graphics.vector.addPathNodes("M14,4h6v6h-2V7.4l-3.3,3.3-1.4-1.4L16.6,6H14zM4,14h2v2.6l3.3-3.3 1.4,1.4L7.4,18H10v2H4z"),
            fill = androidx.compose.ui.graphics.SolidColor(Color.Black))
    }.build()
}

// ---- drawing ----------------------------------------------------------------------------------------------------------

/** ECG paper: small squares 0.04 s / 0.1 mV, large squares 0.2 s / 0.5 mV, in the subtle Withings look. */
private fun DrawScope.drawEcgPaper(pxPerSec: Float, pxPerMv: Float, baseY: Float, ink: Color) {
    val minor = ink.copy(alpha = 0.05f); val major = ink.copy(alpha = 0.10f)
    var i = 0
    while (i * 0.04f * pxPerSec <= size.width) {
        val x = i * 0.04f * pxPerSec; drawLine(if (i % 5 == 0) major else minor, Offset(x, 0f), Offset(x, size.height), 1f); i++
    }
    val step = 0.1f * pxPerMv
    var k = 0
    while (baseY - k * step >= 0 || baseY + k * step <= size.height) {
        val c = if (k % 5 == 0) major else minor
        drawLine(c, Offset(0f, baseY - k * step), Offset(size.width, baseY - k * step), 1f)
        if (k > 0) drawLine(c, Offset(0f, baseY + k * step), Offset(size.width, baseY + k * step), 1f)
        k++
    }
}

private fun baseline(s: FloatArray) = s.sortedArray()[s.size / 2]

private fun DrawScope.drawTrace(s: FloatArray, from: Int, to: Int, x: (Int) -> Float, y: (Float) -> Float) {
    if (to - from < 2) return
    val p = Path(); p.moveTo(x(from), y(s[from]))
    for (i in from + 1 until to) p.lineTo(x(i), y(s[i]))
    drawPath(p, ECG_LINE, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
}

/** Whole recording side by side (scroll horizontally), on ECG paper. */
@Composable
private fun EcgStrip(s: FloatArray, fs: Int, pxPerSecDp: Float, pxPerMvDp: Float, modifier: Modifier) {
    val ink = MaterialTheme.colorScheme.onSurface
    val skip = (fs * 0.2).toInt().coerceAtMost(s.size - 1)
    val base = remember(s) { baseline(s) }
    val w = ((s.size - skip).toFloat() / fs * pxPerSecDp).dp
    Canvas(modifier.width(w)) {
        val pps = pxPerSecDp.dp.toPx(); val ppm = pxPerMvDp.dp.toPx(); val by = size.height * 0.62f
        drawEcgPaper(pps, ppm, by, ink)
        drawTrace(s, skip, s.size, { (it - skip) * pps / fs }, { by - (it - base) * ppm })
    }
}

/** "EKG abspielen": a monitor sweep writing the recording window by window in real time, with a gap ahead of the pen. */
@Composable
private fun EcgSweep(s: FloatArray, fs: Int, modifier: Modifier, onEnd: () -> Unit) {
    val ink = MaterialTheme.colorScheme.onSurface
    val skip = (fs * 0.2).toInt().coerceAtMost(s.size - 1)
    val base = remember(s) { baseline(s) }
    var t by remember { mutableFloatStateOf(0f) }
    val total = (s.size - skip).toFloat() / fs
    LaunchedEffect(s) {
        val t0 = withFrameNanos { it }
        while (t < total) { t = withFrameNanos { (it - t0) / 1e9f } }
        onEnd()
    }
    Canvas(modifier) {
        val pps = 65.dp.toPx(); val ppm = 120.dp.toPx(); val by = size.height * 0.62f
        drawEcgPaper(pps, ppm, by, ink)
        val win = size.width / pps                         // seconds per window
        val k = (t / win).toInt(); val inWin = t - k * win
        val gap = 0.25f
        fun idx(sec: Float) = (skip + sec * fs).toInt().coerceIn(skip, s.size)
        val y = { v: Float -> by - (v - base) * ppm }
        // previous window still visible behind the gap
        if (k > 0) drawTrace(s, idx((k - 1) * win + inWin + gap), idx(k * win), { ((it - skip).toFloat() / fs - (k - 1) * win) * pps }, y)
        val head = idx(t)
        drawTrace(s, idx(k * win), head, { ((it - skip).toFloat() / fs - k * win) * pps }, y)
        if (head > skip && head < s.size) drawCircle(ECG_LINE, 4.dp.toPx(), Offset(inWin * pps, y(s[head])))
    }
}

/** Full screen at real scale (25 mm/s, 10 mm/mV) with seconds, landscape on demand. */
@Composable
private fun EcgFullscreen(s: FloatArray, fs: Int, onClose: () -> Unit) {
    val activity = LocalContext.current as? Activity
    var landscape by remember { mutableStateOf(false) }
    DisposableEffect(landscape) {
        activity?.requestedOrientation = if (landscape) ActivityInfo.SCREEN_ORIENTATION_SENSOR_LANDSCAPE else ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED
        onDispose { }
    }
    DisposableEffect(Unit) { onDispose { activity?.requestedOrientation = ActivityInfo.SCREEN_ORIENTATION_UNSPECIFIED } }
    val dm = LocalContext.current.resources.displayMetrics
    val density = LocalDensity.current.density
    val mmDp = dm.xdpi / 25.4f / density                    // dp per real millimetre
    Dialog(onDismissRequest = onClose, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.surface) {
            Column {
                Box(Modifier.weight(1f)) {
                    Box(Modifier.fillMaxSize().horizontalScroll(rememberScrollState())) {
                        Column {
                            EcgStrip(s, fs, 25f * mmDp, 10f * mmDp, Modifier.weight(1f))
                            SecondsAxis(s.size, fs, 25f * mmDp)
                        }
                    }
                    Column(Modifier.align(Alignment.TopEnd).padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                        IconButton(onClick = onClose, Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant)) {
                            Icon(Icons.Filled.Close, "Schließen") }
                        IconButton(onClick = { landscape = !landscape }, Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.onSurface)) {
                            Text("⟲", color = MaterialTheme.colorScheme.surface, style = MaterialTheme.typography.titleLarge) }
                    }
                }
                HorizontalDivider()
                Row(Modifier.fillMaxWidth().padding(16.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(12.dp).clip(MaterialTheme.shapes.extraSmall).background(ECG_LINE))
                    Spacer(Modifier.width(8.dp))
                    Text("EKG-Signal", Modifier.weight(1f), style = MaterialTheme.typography.labelLarge)
                    Text("10 mm/mV, 25 mm/s", style = MaterialTheme.typography.labelLarge)
                }
            }
        }
    }
}

@Composable
private fun SecondsAxis(n: Int, fs: Int, pxPerSecDp: Float) {
    val skip = (fs * 0.2).toInt()
    val secs = ((n - skip) / fs)
    Box(Modifier.width(((n - skip).toFloat() / fs * pxPerSecDp).dp).height(28.dp)) {
        for (sec in 1..secs) Text("${sec}s", Modifier.padding(start = (sec * pxPerSecDp - 10).dp),
            style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

// ---- Monat ----------------------------------------------------------------------------------------------------------

@Composable
private fun EcgMonth(entries: List<EcgEntry>, around: Long, onOpen: (Int) -> Unit) {
    var shift by remember { mutableIntStateOf(0) }
    val month = monthShift(around, shift)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val inMonth = entries.withIndex().filter { (_, e) -> sameMonth(e.utc, month) }.groupBy { (_, e) -> dayOfMonth(e.utc) }
    MonthGrid(month, monthShift(month, 1) <= System.currentTimeMillis() / 1000, { shift += it },
        dot = { d -> inMonth[d]?.first()?.value?.status?.level?.let { levelColor(it, muted).copy(alpha = 0.85f) } },
        onDay = { d -> inMonth[d]?.first()?.index?.let(onOpen) })
    Text("Tippe auf einen markierten Tag, um das EKG zu öffnen.", Modifier.padding(16.dp),
        style = MaterialTheme.typography.labelMedium, color = muted)
}

// ---- Liste ----------------------------------------------------------------------------------------------------------

@Composable
private fun EcgList(entries: List<EcgEntry>, onBack: () -> Unit, onOpen: (Int) -> Unit) {
    val now = Calendar.getInstance().get(Calendar.YEAR)
    val groups = entries.withIndex().groupBy { (_, e) ->
        val c = Calendar.getInstance().apply { timeInMillis = e.utc * 1000 }
        SimpleDateFormat(if (c.get(Calendar.YEAR) == now) "MMMM" else "MMM yyyy", Locale.GERMANY).format(c.time)
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("EKG", style = MaterialTheme.typography.titleLarge)
        }
        groups.forEach { (label, items) ->
            Row(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 16.dp, bottom = 8.dp), verticalAlignment = Alignment.Bottom) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                Text(if (items.size == 1) "1 Ereignis" else "${items.size} Ereignisse", style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            Column(Modifier.padding(horizontal = 16.dp)) {
                SectionCard {
                    items.forEachIndexed { i, (index, e) ->
                        if (i > 0) HorizontalDivider(Modifier.padding(start = 56.dp), color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().clickable { onOpen(index) }.padding(horizontal = 16.dp, vertical = 12.dp),
                            verticalAlignment = Alignment.CenterVertically) {
                            StatusDot(e.status, 24)
                            Spacer(Modifier.width(16.dp))
                            Column(Modifier.weight(1f)) {
                                Text(e.status.title, style = MaterialTheme.typography.titleMedium)
                                Text(dateTitle(e.utc) + (e.hr?.let { " · %.0f bpm".format(it) } ?: ""), style = MaterialTheme.typography.bodySmall,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                            }
                            Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        }
                    }
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}
