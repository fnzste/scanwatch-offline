package space.stecher.scanwatch.ui

import androidx.activity.compose.BackHandler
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
import androidx.compose.material.icons.filled.List
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Activity
import space.stecher.scanwatch.data.AutoDetect
import space.stecher.scanwatch.data.HeartRate
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.data.WorkoutLog
import space.stecher.scanwatch.wpp.Category
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * "Alle Workouts" like the Withings app: list by month (type, duration, distance | kcal, date, icon), filter by type
 * with counts, detail page with duration, distance, pace / speed and kcal. Our extra in the detail: heart rate during
 * the training (average, maximum, curve, time in zones), steps and where the training comes from.
 */

private class WorkoutData(val all: List<WorkoutLog.Workout>, val hr: List<Store.Point>, val zones: HeartRate.Zones?)

private fun loadWorkouts(wm: WatchManager): WorkoutData {
    val s = wm.store; val m = Category.MOTION
    val since = System.currentTimeMillis() / 1000 - 400 * 86400L
    val epochs = Activity.epochs(s.seriesIn(m, "WamVasistasAwake", "steps", since), s.seriesIn(m, "WamVasistasAwake", "distance", since),
        s.seriesIn(m, "WamVasistasMetCalEarned", "calories", since), s.seriesIn(m, "WamVasistasMetCalEarned", "met", since),
        s.seriesIn(m, "WamVasistasDuration", "duration", since))
    val types = s.seriesIn(m, "VasistasActivityType", "activitySubcategory", since).associate { it.utc to it.value.toInt() }
    val all = WorkoutLog.all(WorkoutLog.fromWatch(epochs, types), AutoDetect.detect(epochs, wm.prefs.autoDetect))
    val hr = (s.series("VasistasHeartrate", "heartrate", all.lastOrNull()?.start ?: since) +
        s.series("VasistasHrv", "hr", all.lastOrNull()?.start ?: since)).filter { it.value > 0 }.sortedBy { it.utc }
    val zones = wm.prefs.profile?.let { HeartRate.zones(HeartRate.age(it.birthUnix, System.currentTimeMillis() / 1000), it.gender) }
    return WorkoutData(all, hr, zones)
}

private fun fmtDuration(s: Long) = if (s >= 3600) "${s / 3600} h %02d min".format((s % 3600) / 60) else "${s / 60} min"
private fun fmtDistance(m: Double) = if (m < 1000) "${Math.round(m)} m" else "%.1f km".format(Locale.GERMANY, m / 1000)
private fun workoutDate(u: Long): String {
    val y = Calendar.getInstance().apply { timeInMillis = u * 1000 }.get(Calendar.YEAR)
    return SimpleDateFormat(if (y == Calendar.getInstance().get(Calendar.YEAR)) "EE, d. MMM, HH:mm" else "EE, d. MMM yyyy, HH:mm", Locale.GERMANY)
        .format(Date(u * 1000))
}

private val WORKOUT_GOLD = Color(0xFFE8C230)

@Composable
private fun WorkoutIconCircle(id: Long, size: Int) {
    Box(Modifier.size(size.dp).clip(CircleShape).background(WORKOUT_GOLD.copy(alpha = 0.35f)), contentAlignment = Alignment.Center) {
        Icon(workoutIcon(id), null, Modifier.size((size * 0.55f).dp), tint = WORKOUT_GOLD)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WorkoutsScreen(wm: WatchManager, openAt: Long? = null, onBack: () -> Unit) {
    val data by produceState<WorkoutData?>(null) { value = withContext(Dispatchers.IO) { loadWorkouts(wm) } }
    var filter by remember { mutableStateOf<Long?>(null) }
    var sheet by remember { mutableStateOf(false) }
    var open by remember { mutableStateOf(openAt) }
    BackHandler(enabled = open != null && openAt == null) { open = null }
    val d = data
    if (d != null && open != null) {
        val list = d.all
        val i = list.indexOfFirst { it.start == open }.takeIf { it >= 0 } ?: list.indices.firstOrNull()
        if (i != null) { WorkoutDetail(d, list, i, onSelect = { open = list[it].start }) { if (openAt != null) onBack() else open = null }; return }
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text(filter?.let { id -> d?.all?.firstOrNull { it.type.id == id }?.type?.name } ?: "Alle Trainings", Modifier.weight(1f),
                style = MaterialTheme.typography.titleLarge)
            IconButton(onClick = { sheet = true }) { Icon(Icons.Filled.List, "Filtern") }
        }
        if (d == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val shown = d.all.filter { filter == null || it.type.id == filter }
        if (shown.isEmpty()) Text("Noch keine Trainings. Starte ein Training an der Uhr oder lass die automatische Erkennung arbeiten " +
            "(Gerät → Automatische Aktivitätserkennung).", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        val now = Calendar.getInstance().get(Calendar.YEAR)
        shown.groupBy { w ->
            val c = Calendar.getInstance().apply { timeInMillis = w.start * 1000 }
            SimpleDateFormat(if (c.get(Calendar.YEAR) == now) "MMMM" else "MMMM yyyy", Locale.GERMANY).format(c.time)
        }.forEach { (month, items) ->
            Text(month, Modifier.padding(start = 16.dp, top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.headlineSmall)
            items.forEachIndexed { i, w ->
                if (i > 0) HorizontalDivider(Modifier.padding(horizontal = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().clickable { open = w.start }.padding(horizontal = 16.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(w.type.name, style = MaterialTheme.typography.titleMedium)
                        Text(fmtDuration(w.durationS), fontSize = 28.sp, fontWeight = FontWeight.Bold)
                        Text(listOfNotNull(w.distanceM.takeIf { it >= 10 }?.let { fmtDistance(it) }, "${Math.round(w.kcal)} kcal").joinToString(" | ") +
                            if (w.source == WorkoutLog.Source.DETECTED) " · automatisch" else "",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(workoutDate(w.start), style = MaterialTheme.typography.labelMedium)
                            Icon(Icons.Filled.KeyboardArrowRight, null, Modifier.size(18.dp))
                        }
                        Spacer(Modifier.height(8.dp))
                        WorkoutIconCircle(w.type.id, 40)
                    }
                }
            }
        }
        Spacer(Modifier.height(24.dp))
    }
    if (sheet && d != null) ModalBottomSheet(onDismissRequest = { sheet = false }) {
        val counts = d.all.groupingBy { it.type.id }.eachCount().entries.sortedByDescending { it.value }
        Column(Modifier.padding(bottom = 24.dp)) {
            listOf<Pair<Long?, Pair<String, Int>>>(null to ("Alle Trainings" to d.all.size))
                .plus(counts.map { (id, n) -> id to (d.all.first { it.type.id == id }.type.name to n) }).forEach { (id, p) ->
                    Row(Modifier.fillMaxWidth().clickable { filter = id; sheet = false }.padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically) {
                        Text(p.first, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge,
                            fontWeight = if (filter == id) FontWeight.Bold else FontWeight.Normal)
                        Text("${p.second}", style = MaterialTheme.typography.titleMedium)
                        Icon(Icons.Filled.KeyboardArrowRight, null)
                    }
                }
        }
    }
}

@Composable
private fun WorkoutDetail(d: WorkoutData, list: List<WorkoutLog.Workout>, idx: Int, onSelect: (Int) -> Unit, onBack: () -> Unit) {
    val w = list[idx]
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    val hr = remember(w) { d.hr.filter { it.utc in w.start..w.end } }
    BackHandler { onBack() }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text(w.type.name, style = MaterialTheme.typography.titleLarge)
        }
        // newer / older training like the Withings tabs (list is newest first)
        PeriodTabs(list.size, list.lastIndex - idx, { i -> workoutDate(list[list.lastIndex - i].start) }) { onSelect(list.lastIndex - it) }
        Surface(Modifier.fillMaxWidth().padding(16.dp), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surfaceContainer) {
            Column(Modifier.padding(vertical = 24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                WorkoutIconCircle(w.type.id, 120)
                Spacer(Modifier.height(16.dp))
                Text(w.type.name, style = MaterialTheme.typography.headlineSmall)
            }
        }
        val pace = w.paceSPerKm?.let { "%d:%02d".format((it / 60).toInt(), (it % 60).toInt()) to "min/km" }
            ?: w.speedKmh?.let { "%.1f".format(Locale.GERMANY, it) to "km/h" }
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
            listOfNotNull("%d:%02d".format(w.durationS / 60, w.durationS % 60) to "Dauer",
                (if (w.distanceM >= 1000) "%.1f".format(Locale.GERMANY, w.distanceM / 1000) to "km" else (if (w.distanceM >= 10) "${Math.round(w.distanceM)}" else "-") to "m"),
                pace ?: ("-" to if (w.type.faceMode == 3) "km/h" else "min/km"),
                "${Math.round(w.kcal)}" to "kcal").forEach { (v, l) ->
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(v, style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                    Text(l, style = MaterialTheme.typography.labelMedium, color = muted)
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            // our extra: heart rate during the training
            if (hr.size >= 2) {
                Text("Herzfrequenz", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
                SectionCard {
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 8.dp)) {
                        Column(Modifier.weight(1f)) { Text("Durchschnitt", color = muted, style = MaterialTheme.typography.labelMedium)
                            Text("%.0f bpm".format(hr.map { it.value }.average()), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) }
                        Column(Modifier.weight(1f)) { Text("Maximum", color = muted, style = MaterialTheme.typography.labelMedium)
                            Text("%.0f bpm".format(hr.maxOf { it.value }), style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold)) }
                    }
                    Box(Modifier.padding(16.dp)) { NightCurve(hr, w.start, w.end, Modifier.fillMaxWidth().height(196.dp), "bpm") }
                    d.zones?.let { z ->
                        val t = HeartRate.timeInZones(hr, z)
                        Column(Modifier.padding(horizontal = 16.dp).padding(bottom = 12.dp)) {
                            Text("Zeit in Herzfrequenzzonen", style = MaterialTheme.typography.labelLarge)
                            HeartRate.Zone.entries.reversed().forEach { zone ->
                                Row(Modifier.fillMaxWidth().padding(vertical = 3.dp)) {
                                    Text(zone.label, Modifier.weight(1f), color = muted)
                                    Text("${(t[zone] ?: 0) / 60} min")
                                }
                            }
                        }
                    }
                }
            }
            SectionCard {
                Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Beginn" to workoutDate(w.start), "Ende" to SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(w.end * 1000)),
                        "Schritte" to "%,d".format(Locale.GERMANY, w.steps), "Erfassung" to w.source.label).forEach { (k, v) ->
                        Row(Modifier.fillMaxWidth()) { Text(k, Modifier.weight(1f), color = muted); Text(v) }
                    }
                }
            }
            Text("Datenquelle\nScanWatch 2", Modifier.fillMaxWidth().padding(top = 8.dp), textAlign = TextAlign.Center,
                style = MaterialTheme.typography.bodyMedium, color = muted)
            Spacer(Modifier.height(16.dp))
        }
    }
}
