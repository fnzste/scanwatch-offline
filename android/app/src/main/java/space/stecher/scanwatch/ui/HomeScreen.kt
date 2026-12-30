package space.stecher.scanwatch.ui

import androidx.compose.ui.text.font.FontWeight
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.Canvas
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
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.text.drawText
import space.stecher.scanwatch.data.MetricScale
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import space.stecher.scanwatch.data.Days
import kotlinx.coroutines.withContext
import kotlinx.coroutines.Dispatchers
import androidx.compose.runtime.produceState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.wpp.Category
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

/** A metric that is summed per hour/day (steps, distance, calories) from one field of the motion series. */
data class SumSource(val obj: String, val field: String, val scale: Double)

/** One dashboard metric and where its data comes from. */
enum class Metric(val label: String, val unit: String, val glyph: Glyph, val cat: HealthCategory, val decimals: Int,
                  val sum: SumSource? = null) {
    HEART_RATE("Puls", "bpm", Glyph.HEART, HealthCategory.HEART, 0),
    HRV("Herzfrequenzvariabilität", "ms", Glyph.WAVE, HealthCategory.HEART, 0),
    SPO2("Sauerstoffsättigung", "%", Glyph.DROP, HealthCategory.RESPIRATORY, 1),
    RESPIRATION("Atemfrequenz", "/min", Glyph.LUNGS, HealthCategory.RESPIRATORY, 0),
    TEMPERATURE("Körpertemperatur", "°C", Glyph.THERMO, HealthCategory.BODY, 1),
    STEPS("Schritte", "", Glyph.STEPS, HealthCategory.ACTIVITY, 0, SumSource("WamVasistasAwake", "steps", 1.0)),
    // WamVasistasAwake.distance in cm (÷100 = m, PROTOCOL.md §6) → km.
    DISTANCE("Distanz", "km", Glyph.ROUTE, HealthCategory.ACTIVITY, 2, SumSource("WamVasistasAwake", "distance", 0.01 / 1000)),
    // WamVasistasMetCalEarned.calories ÷100 = kcal burned through activity (not the basal rate).
    CALORIES("Aktive Kalorien", "kcal", Glyph.FLAME, HealthCategory.ACTIVITY, 0, SumSource("WamVasistasMetCalEarned", "calories", 0.01));

    val isSum get() = sum != null

    val shortLabel get() = when (this) { HRV -> "HRV"; SPO2 -> "SpO2"; TEMPERATURE -> "Temperatur"; CALORIES -> "Kalorien"; else -> label }

    fun series(store: Store, since: Long): List<Store.Point> = when (this) {
        HEART_RATE -> (store.series("VasistasHeartrate", "heartrate", since) + store.series("VasistasHrv", "hr", since))
            .filter { it.value > 0 }.sortedBy { it.utc }
        HRV -> store.series("VasistasHrv", "rmssd", since).filter { it.value > 0 }
        SPO2 -> (store.measureSeries(54, since) + store.spo2Series(since)).sortedBy { it.utc }
        RESPIRATION -> store.series("VasistasRr", "rr", since).filter { it.value > 0 }
        TEMPERATURE -> store.series("VasistasCbt", "temperature", since, 0.001).filter { it.value > 20 }
        STEPS, DISTANCE, CALORIES -> sum!!.let { s ->
            store.sumDays(s.obj, s.field, s.scale, Days.start(-6, System.currentTimeMillis() / 1000), 7) }
    }

    fun format(v: Double): String = if (isSum && decimals == 0) "%,d".format(Locale.GERMANY, Math.round(v))
        else "%.${decimals}f".format(Locale.GERMANY, v)
}

private val dayFmt = SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY)
private val tFmt = SimpleDateFormat("HH:mm", Locale.GERMANY)
private val dtFmt = SimpleDateFormat("dd.MM. HH:mm", Locale.GERMANY)

private fun ago(utc: Long): String {
    val m = (System.currentTimeMillis() / 1000 - utc) / 60
    return when {
        m < 1 -> "gerade eben"; m < 60 -> "vor $m min"; m < 24 * 60 -> "heute ${tFmt.format(Date(utc * 1000))}"
        else -> dtFmt.format(Date(utc * 1000))
    }
}

/** Everything the home screen shows, loaded off the UI thread in one go. */
class HomeData(
    val key: Pair<Int, Long>,
    val battery: space.stecher.scanwatch.data.Battery.Status?,
    val lastNight: space.stecher.scanwatch.data.Sleep.Night?,
    val steps: List<Store.Point>,
    val series: Map<Metric, List<Store.Point>>,
    val baselines: Map<Metric, Double?>,
    val now: Long,
    /** Withings tile "Durchschn. Herzfrequenz": today's awake average and last night's sleep HR. */
    val hrAwake: Double?, val hrSleep: Double?,
    /** Withings home cards: latest night (any age) with its sleep index, latest ECG, SpO2 day, detected activity. */
    val night: space.stecher.scanwatch.data.Sleep.Night? = null, val sleepIndex: Int? = null,
    val ecg: Store.Measurement? = null, val spo2: space.stecher.scanwatch.data.Spo2.Day? = null,
    val workout: space.stecher.scanwatch.data.WorkoutLog.Workout? = null,
)

/** Time window of a tile sparkline: SpO2 is mostly measured at night, so a week; everything else 24 h. */
private fun tileSpan(m: Metric) = if (m == Metric.SPO2) 7 * 86400L else 86400L

/** Last loaded [HomeData]; switching tabs shows it immediately, a sync (new lastSync) or [refresh] reloads it. */
private object HomeCache { @Volatile var data: HomeData? = null }

/**
 * At most [max] points for a tile sparkline: averages of equal-time buckets. The last point stays the real
 * latest reading, because the tile shows it as the current value.
 */
fun thin(pts: List<Store.Point>, max: Int = 120): List<Store.Point> {
    if (pts.size <= max) return pts
    val t0 = pts.first().utc; val span = (pts.last().utc - t0).coerceAtLeast(1)
    val out = pts.dropLast(1).groupBy { ((it.utc - t0) * (max - 1) / span).toInt() }.toSortedMap()
        .map { (_, b) -> Store.Point(b.sumOf { it.utc } / b.size, b.sumOf { it.value } / b.size) }
    return out + pts.last()
}

private fun loadHome(wm: WatchManager, key: Pair<Int, Long>): HomeData {
    val t0 = System.nanoTime()
    val store = wm.store
    val now = System.currentTimeMillis() / 1000
    // awake average today (outside last night) and the sleep average of last night
    val today = Days.start(0, now)
    val lastNight = store.nights(now - 2 * 86400).lastOrNull()
    val hrToday = Metric.HEART_RATE.series(store, today)
    val hrAwake = hrToday.filter { p -> lastNight == null || p.utc !in lastNight.sleepStart until lastNight.sleepEnd }
        .takeIf { it.isNotEmpty() }?.map { it.value }?.average()
    val hrSleep = lastNight?.let { n -> Metric.HEART_RATE.series(store, n.sleepStart).filter { it.utc < n.sleepEnd }
        .takeIf { it.isNotEmpty() }?.map { it.value }?.average() }
    // latest night with its index (needs up to 30 nights of history for regularity / HR / HRV)
    val nights = store.nights(now - 35 * 86400L)
    val night = nights.lastOrNull()
    val sleepIndex = night?.let {
        val from = nights.first().start
        val hr = (store.series("VasistasHeartrate", "heartrate", from) + store.series("VasistasHrv", "hr", from)).filter { p -> p.value > 0 }.sortedBy { p -> p.utc }
        space.stecher.scanwatch.data.SleepScore.indices(nights, hr, store.series("VasistasHrv", "rmssd", from)).lastOrNull()
    }
    val measures = store.measurements()
    val ecg = measures.firstOrNull { it.hasEcg }
    val spo2Day = space.stecher.scanwatch.data.Spo2.days(
        measures.filter { !it.hasEcg && (54 in it.values || (89 in it.values && 11 !in it.values && 130 !in it.values)) }
            .map { space.stecher.scanwatch.data.Spo2.Manual(it.utc, it.values[54]?.takeIf { v -> v >= 0.1 }) },
        store.spo2Series(now - 60 * 86400L)).maxByOrNull { it.key }?.value
    val m = Category.MOTION; val since = now - 35 * 86400L
    val epochs = space.stecher.scanwatch.data.Activity.epochs(
        store.seriesIn(m, "WamVasistasAwake", "steps", since), store.seriesIn(m, "WamVasistasAwake", "distance", since),
        store.seriesIn(m, "WamVasistasMetCalEarned", "calories", since), store.seriesIn(m, "WamVasistasMetCalEarned", "met", since),
        store.seriesIn(m, "WamVasistasDuration", "duration", since))
    val types = store.seriesIn(m, "VasistasActivityType", "activitySubcategory", since).associate { it.utc to it.value.toInt() }
    val workout = space.stecher.scanwatch.data.WorkoutLog.all(space.stecher.scanwatch.data.WorkoutLog.fromWatch(epochs, types),
        space.stecher.scanwatch.data.AutoDetect.detect(epochs, wm.prefs.autoDetect)).firstOrNull()
    val d = HomeData(key,
        space.stecher.scanwatch.data.Battery.analyze(store.batteryReadings(now - 60 * 86400L)),
        store.nights(now - 3 * 86400).lastOrNull()?.takeIf { now - it.end < 36 * 3600 },
        store.stepsLastDays(7),
        Metric.entries.filter { it != Metric.STEPS }
            .associateWith { m -> thin(m.series(store, now - tileSpan(m))) },
        listOf(Metric.HEART_RATE, Metric.HRV).associateWith { personalBaseline(store, it) },
        now, hrAwake, hrSleep, night, sleepIndex, ecg, spo2Day, workout)
    android.util.Log.i("HomeScreen", "loaded in ${(System.nanoTime() - t0) / 1_000_000} ms")
    return d
}

/** Loaded home data (cached), shared by the home page and the category pages. */
@Composable
fun rememberHomeData(wm: WatchManager, refresh: Int): HomeData? {
    val key = refresh to wm.prefs.lastSync
    val data by produceState(HomeCache.data, key) {
        if (value?.key != key) value = withContext(Dispatchers.IO) { loadHome(wm, key) }.also { HomeCache.data = it }
    }
    return data
}

/**
 * Home page in the Withings layout: initials and the watch (with connection dot) at the top, the category row,
 * "Mein Fokus" (editable) and "Neueste Messungen" as cards, newest first. Our sync button and the sync / battery line stay.
 */
@Composable
fun HomeScreen(wm: WatchManager, refresh: Int, onSync: () -> Unit, syncing: Boolean, onNav: (HomeNav) -> Unit,
               onCategory: (HealthCategory) -> Unit, onDevice: () -> Unit, onEditFocus: () -> Unit) {
    val home = rememberHomeData(wm, refresh)
    var connected by remember { mutableStateOf(wm.connected) }
    LaunchedEffect(Unit) { while (true) { connected = wm.connected; kotlinx.coroutines.delay(2000) } }
    val goal = wm.prefs.stepGoal
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        Row(Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            val initials = (wm.prefs.profile?.firstName ?: "").split(" ", "-").filter { it.isNotBlank() }.take(2)
                .joinToString("") { it.take(1).uppercase() }.ifEmpty { "?" }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onDevice),
                contentAlignment = Alignment.Center) { Text(initials, style = MaterialTheme.typography.titleMedium) }
            Spacer(Modifier.weight(1f))
            IconButton(onClick = onSync, enabled = !syncing && wm.prefs.keys != null) {
                if (syncing) CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) else Icon(Icons.Filled.Refresh, "Synchronisieren")
            }
            Box(Modifier.size(44.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceContainerHigh).clickable(onClick = onDevice),
                contentAlignment = Alignment.Center) {
                GlyphIcon(Glyph.WATCH, MaterialTheme.colorScheme.onSurface, 22.dp)
                Box(Modifier.align(Alignment.TopEnd).padding(6.dp).size(9.dp).clip(CircleShape)
                    .background(if (connected) Color(0xFF4CAF50) else MaterialTheme.colorScheme.outline))
            }
        }
        val last = wm.prefs.lastSync
        Text((if (last > 0) "Synchronisiert ${ago(last / 1000)}" else "Noch nicht synchronisiert") +
            (home?.battery?.let { " · " + batteryLine(it) } ?: ""),
            style = MaterialTheme.typography.labelMedium,
            color = home?.battery?.takeIf { it.latest.percent <= 25 }?.let { batteryColor(it.latest.percent) } ?: MaterialTheme.colorScheme.onSurfaceVariant)
        Spacer(Modifier.height(12.dp))
        CategoryRow(onCategory)
        if (wm.prefs.keys == null) {
            Spacer(Modifier.height(12.dp))
            SectionCard { Text("Noch keine Uhr gekoppelt – tippe oben rechts auf die Uhr.", Modifier.padding(16.dp)) }
        }
        if (home == null) { Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val focus = wm.prefs.homeFocus.mapNotNull { HomeCard.of(it) }
        Row(Modifier.fillMaxWidth().padding(top = 20.dp, bottom = 10.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("Mein Fokus", Modifier.weight(1f), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Surface(Modifier.clip(RoundedCornerShape(8.dp)).clickable(onClick = onEditFocus), color = MaterialTheme.colorScheme.secondaryContainer) {
                Text("Bearbeiten", Modifier.padding(horizontal = 12.dp, vertical = 4.dp), style = MaterialTheme.typography.labelLarge)
            }
        }
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { focus.forEach { HealthCardView(it, home, goal, onNav) } }
        Text("Neueste Messungen", Modifier.padding(top = 24.dp, bottom = 10.dp), style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { latestCards(home, goal, focus).forEach { HealthCardView(it, home, goal, onNav) } }
        Spacer(Modifier.height(16.dp))
    }
}

/** What one detail page shows for the selected day or week. */
private class DetailData(val pts: List<Store.Point>, val from: Long, val to: Long, val firstUtc: Long, val baseline: Double?)

private fun loadDetail(store: Store, m: Metric, week: Boolean, offset: Int): DetailData {
    val now = System.currentTimeMillis() / 1000
    val dayStart = Days.start(offset, now)
    val from = if (week) Days.start(offset - 6, now) else dayStart
    val to = Days.next(dayStart)
    val pts = when {
        m.isSum && week -> m.sum!!.let { store.sumDays(it.obj, it.field, it.scale, from, 7) }
        m.isSum -> m.sum!!.let { store.sumHours(it.obj, it.field, it.scale, dayStart) }
        else -> m.series(store, from).filter { it.utc < to }
    }
    return DetailData(pts, from, to, store.firstUtc(), personalBaseline(store, m))
}

private val navDayFmt = SimpleDateFormat("EEE, d. MMM", Locale.GERMANY)

@Composable
fun MetricDetail(wm: WatchManager, m: Metric, onBack: () -> Unit) {
    val c = categoryColors(m.cat)
    var week by remember { mutableStateOf(m.isSum) }
    var offset by remember { mutableIntStateOf(0) }            // 0 = today, -1 = yesterday, …
    val data by produceState<DetailData?>(null, week, offset) {
        value = withContext(Dispatchers.IO) { loadDetail(wm.store, m, week, offset) }
    }
    val now = System.currentTimeMillis() / 1000
    val d = data
    val pts = d?.pts.orEmpty()
    // Steps: only buckets with steps for the stats; the others are hours/days without data.
    val statPts = if (m.isSum) pts.filter { it.value > 0 } else pts
    val minOffset = d?.firstUtc?.takeIf { it > 0 }?.let { Days.offsetOf(it, now) } ?: 0
    val sw = rememberPeriodSwipe((if (week) 1 else 0) to offset, offset > minOffset, offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(rememberScrollState()).then(sw.gesture)) {
        Surface(color = c.hero, shape = MaterialTheme.shapes.large.copy(
            topStart = androidx.compose.foundation.shape.CornerSize(0.dp), topEnd = androidx.compose.foundation.shape.CornerSize(0.dp))) {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 24.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück", tint = c.onCard) }
                Column(sw.content.padding(start = 8.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        GlyphIcon(m.glyph, c.onCard, 22.dp); Spacer(Modifier.width(8.dp))
                        Text(m.label, style = MaterialTheme.typography.titleMedium, color = c.onCard)
                    }
                    Spacer(Modifier.height(8.dp))
                    // Today: latest reading (steps: today's total). Past days / weeks: average (steps: total).
                    val (value, sub) = when {
                        d == null -> null to " "
                        m.isSum -> pts.sumOf { it.value } to
                            if (week) "in 7 Tagen" else if (offset == 0) "heute" else "am ${navDayFmt.format(Date(d.from * 1000))}"
                        offset == 0 && !week -> pts.lastOrNull()?.let { it.value to "zuletzt ${dtFmt.format(Date(it.utc * 1000))}" }
                            ?: (null to "heute noch keine Daten")
                        else -> statPts.takeIf { it.isNotEmpty() }?.let { p -> p.map { it.value }.average() to
                            ("Ø " + if (week) "der 7 Tage" else "am ${navDayFmt.format(Date(d.from * 1000))}") }
                            ?: (null to "keine Daten im Zeitraum")
                    }
                    Row(verticalAlignment = Alignment.Bottom) {
                        Text(value?.let { m.format(it) } ?: "–", style = HeroValueStyle, color = c.onCard)
                        Spacer(Modifier.width(6.dp))
                        Text(m.unit, style = MaterialTheme.typography.titleLarge, color = c.onCard.copy(alpha = 0.8f),
                            modifier = Modifier.padding(bottom = 10.dp))
                    }
                    Text(sub, style = MaterialTheme.typography.labelMedium, color = c.onCard.copy(alpha = 0.8f))
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                listOf("Tag", "Woche").forEachIndexed { i, l ->
                    SegmentedButton(selected = week == (i == 1), onClick = { week = i == 1 },
                        shape = SegmentedButtonDefaults.itemShape(i, 2)) { Text(l) }
                }
            }
            // ‹ day › like the sleep page; the week view shows the 7 days up to the selected day.
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(enabled = offset > minOffset, onClick = { offset-- }) {
                    Icon(Icons.Filled.KeyboardArrowLeft, "Vorheriger Tag") }
                val label = d?.let {
                    if (week) "${SimpleDateFormat("d. MMM", Locale.GERMANY).format(Date(it.from * 1000))} – " +
                        navDayFmt.format(Date((it.to - 1) * 1000))
                    else when (offset) { 0 -> "Heute"; -1 -> "Gestern"; else -> navDayFmt.format(Date(it.from * 1000)) }
                } ?: ""
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.titleSmall,
                    textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                IconButton(enabled = offset < 0, onClick = { offset++ }) {
                    Icon(Icons.Filled.KeyboardArrowRight, "Nächster Tag") }
            }
            SectionCard(modifier = sw.content) {
                Box(Modifier.padding(16.dp)) {
                    if (d == null) Box(Modifier.fillMaxWidth().height(180.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                    else DetailChart(pts, c, m,
                        if (m == Metric.STEPS && week) wm.prefs.stepGoal else null, d.from, d.to, week, m.scale(d.baseline))
                }
                m.scale(d?.baseline)?.let { s ->
                    Box(Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp)) { ScaleLegend(s, c.accent) }
                }
                if (m == Metric.STEPS && week && d != null) {
                    val goal = wm.prefs.stepGoal
                    Text("Ziel ${m.format(goal.toDouble())} – erreicht an ${pts.count { it.value >= goal }} von ${pts.size} Tagen",
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 8.dp), style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (statPts.isNotEmpty()) {
                    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        val per = if (!m.isSum) "" else if (week) " Tag" else " Std."
                        Stat("Min$per", m.format(statPts.minOf { it.value }), m.unit)
                        Stat("Ø$per", m.format(statPts.map { it.value }.average()), m.unit)
                        Stat("Max$per", m.format(statPts.maxOf { it.value }), m.unit)
                    }
                }
            }
            val listPts = if (m.isSum) pts.filter { it.value > 0 } else pts
            if (listPts.isNotEmpty()) SectionCard("Werte", sw.content) {
                listPts.takeLast(30).reversed().forEachIndexed { i, p ->
                    if (i > 0) HorizontalDivider(Modifier.padding(start = 16.dp), color = MaterialTheme.colorScheme.outlineVariant)
                    Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp)) {
                        Text(when {
                            m.isSum && week -> SimpleDateFormat("EEE, dd.MM.", Locale.GERMANY).format(Date(p.utc * 1000))
                            m.isSum -> "${tFmt.format(Date(p.utc * 1000))} – ${tFmt.format(Date((p.utc + 3600) * 1000))}"
                            else -> dtFmt.format(Date(p.utc * 1000))
                        }, Modifier.weight(1f), color = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text("${m.format(p.value)} ${m.unit}", style = MaterialTheme.typography.titleSmall)
                    }
                }
            }
            if (m == Metric.SPO2 || m == Metric.HEART_RATE || m == Metric.HRV)
                Text("Nur zur persönlichen Information – keine Diagnose.", style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Stat(label: String, v: String, unit: String) = Column(horizontalAlignment = Alignment.CenterHorizontally) {
    Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Text("$v $unit".trim(), style = MaterialTheme.typography.titleMedium)
}

/** Line (or bars for steps) with dots, light grid, axis labels. */
@Composable
private fun DetailChart(pts: List<Store.Point>, c: CategoryColors, m: Metric, goal: Int?, from: Long, to: Long, week: Boolean,
                        scale: MetricScale?) {
    val labels = androidx.compose.ui.text.rememberTextMeasurer()
    val labelStyle = MaterialTheme.typography.labelSmall.copy(color = MaterialTheme.colorScheme.onSurfaceVariant)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val marker = MaterialTheme.colorScheme.onSurface
    // Selected point (index into the plotted points): the dot lies on the line and its value matches the axis.
    var sel by remember(pts) { mutableStateOf<Int?>(null) }
    Column {
        if (pts.isEmpty() || (m.isSum && pts.all { it.value <= 0 })) {
            Text("Keine Daten im Zeitraum", color = MaterialTheme.colorScheme.onSurfaceVariant); return@Column }
        val drawPts = remember(pts) { if (m.isSum) pts else smoothCurve(pts, 120) }
        // Value + time of the selected point, or a hint (fixed height so the chart does not jump).
        Box(Modifier.fillMaxWidth().height(40.dp), contentAlignment = Alignment.CenterStart) {
            val s = sel?.let { drawPts.getOrNull(it) }
            if (s == null) Text("Tippe auf das Diagramm, um einzelne Werte zu sehen", style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
            else Row(verticalAlignment = Alignment.Bottom) {
                Text("${m.format(s.value)} ${m.unit}".trim(), style = MaterialTheme.typography.titleLarge)
                Spacer(Modifier.width(10.dp))
                Text(when {
                    m.isSum && week -> SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(Date(s.utc * 1000))
                    m.isSum -> "${tFmt.format(Date(s.utc * 1000))} – ${tFmt.format(Date((s.utc + 3600) * 1000))} Uhr"
                    else -> SimpleDateFormat("EE d. MMM, HH:mm 'Uhr'", Locale.GERMANY).format(Date(s.utc * 1000))
                }, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 3.dp))
            }
        }
        val minV = pts.minOf { it.value }; val maxV = pts.maxOf { it.value }
        val pad = ((maxV - minV) * 0.15).takeIf { it > 0 } ?: (maxV * 0.05 + 1)
        val fitted = scale?.fit(pts.map { it.value })
        val lo = fitted?.min ?: if (m.isSum) 0.0 else minV - pad
        val hi = fitted?.max ?: if (m == Metric.STEPS && goal != null) maxOf(maxV, goal.toDouble()) * 1.1 else maxV + pad
        val t0 = from; val t1 = to
        fun nearest(xPx: Float, width: Float): Int =
            if (m.isSum) (xPx / (width / pts.size)).toInt().coerceIn(0, pts.lastIndex)
            else { val u = t0 + ((xPx / width) * (t1 - t0)).toLong(); drawPts.indices.minBy { kotlin.math.abs(drawPts[it].utc - u) } }
        val labelBg = MaterialTheme.colorScheme.surface
        Canvas(Modifier.fillMaxWidth().height(180.dp)
            .pointerInput(pts) {
                detectTapGestures { o -> val i = nearest(o.x, size.width.toFloat()); sel = if (sel == i) null else i }
            }
            .pointerInput(pts) {
                detectDragGesturesAfterLongPress(onDragStart = { o -> sel = nearest(o.x, size.width.toFloat()) }) { ch, _ ->
                    sel = nearest(ch.position.x, size.width.toFloat()) }
            }) {
            for (i in 0..3) { val y = size.height * i / 3; drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f) }
            fitted?.let { s -> drawScaleBackground(s, c.accent.copy(alpha = 0.8f), 0.18f) }
            fun x(u: Long) = size.width * (u - t0) / (t1 - t0).toFloat()
            fun y(v: Double) = size.height * (1 - ((v - lo) / (hi - lo))).toFloat()
            if (m.isSum) {
                goal?.let { g ->
                    val gy = y(g.toDouble())
                    drawLine(c.onCard.copy(alpha = 0.5f), Offset(0f, gy), Offset(size.width, gy), 1.5.dp.toPx(),
                        pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
                }
                val slot = size.width / pts.size.coerceAtLeast(1)
                val w = (slot * 0.6f).coerceAtMost(28.dp.toPx())
                pts.forEachIndexed { i, p ->
                    if (p.value <= 0) return@forEachIndexed
                    val top = y(p.value).coerceAtMost(size.height - 2.dp.toPx())
                    drawRoundRect(if (i == (sel ?: pts.lastIndex)) c.accent else c.accent.copy(alpha = 0.6f),
                        Offset(slot * i + (slot - w) / 2, top), androidx.compose.ui.geometry.Size(w, size.height - top),
                        androidx.compose.ui.geometry.CornerRadius(4.dp.toPx()))
                }
            } else {
                drawAreaCurve(drawPts.map { Offset(x(it.utc), y(it.value)) }, c.accent, size.height)
                if (drawPts.size <= 12) drawPts.forEach { drawCircle(c.accent, 3.5.dp.toPx(), Offset(x(it.utc), y(it.value))) }
            }
            sel?.let { drawPts.getOrNull(it) }?.let { p ->
                val cx = if (m.isSum) (size.width / pts.size) * (sel!! + 0.5f) else x(p.utc)
                drawLine(marker.copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx, size.height), 1.5.dp.toPx())
                if (!m.isSum) {
                    drawCircle(marker, 6.dp.toPx(), Offset(cx, y(p.value)))
                    drawCircle(c.accent, 4.dp.toPx(), Offset(cx, y(p.value)))
                }
            }
            // Axis values last, on a background, so bars and lines never cover them:
            // bottom and top at the left edge, the reference value right above its line.
            fitted?.let { s ->
                listOf(s.min, s.max).forEach { v ->
                    val r = labels.measure(m.format(v), labelStyle)
                    val yy = (size.height * (1 - s.frac(v)) - r.size.height / 2f).coerceIn(0f, size.height - r.size.height)
                    drawChartLabel(r, Offset(4.dp.toPx(), yy), labelBg)
                }
                s.ref?.let { v ->
                    val r = labels.measure("${m.format(v)} ${m.unit}", labelStyle)
                    val yy = (size.height * (1 - s.frac(v)) - r.size.height - 2.dp.toPx()).coerceIn(0f, size.height - r.size.height)
                    drawChartLabel(r, Offset(size.width - r.size.width - 4.dp.toPx(), yy), labelBg)
                }
            }
        }
        // Fixed axis: 0 / 12 / 24 h for a day, the weekdays for a week.
        Row(Modifier.fillMaxWidth()) {
            val labels = if (week) (0 until 7).map { SimpleDateFormat("EE", Locale.GERMANY).format(Date((Days.start(0, t0) + it * 86400L + 43200) * 1000)) }
                else listOf("0 Uhr", "12 Uhr", "24 Uhr")
            labels.forEachIndexed { i, l ->
                Text(l, Modifier.weight(1f), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = when { week -> androidx.compose.ui.text.style.TextAlign.Center; i == 0 -> androidx.compose.ui.text.style.TextAlign.Start
                        i == labels.lastIndex -> androidx.compose.ui.text.style.TextAlign.End; else -> androidx.compose.ui.text.style.TextAlign.Center })
            }
        }
    }
}
