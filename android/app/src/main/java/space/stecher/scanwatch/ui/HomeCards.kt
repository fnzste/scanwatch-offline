package space.stecher.scanwatch.ui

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
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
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
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.EcgStatus
import space.stecher.scanwatch.data.SleepScore
import space.stecher.scanwatch.data.Spo2
import space.stecher.scanwatch.data.WatchManager
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/*
 * Home page building blocks in the Withings layout: one card per value ("Mein Fokus" / "Neueste Messungen") with a
 * coloured icon, title, date ›, large value, a status line and a small chart on the right; the category row on top
 * and the category pages behind it.
 */

/** Where a card leads to. */
sealed interface HomeNav {
    data class Open(val m: Metric) : HomeNav
    data object Sleep : HomeNav
    data class Ecg(val utc: Long) : HomeNav
    data object Workouts : HomeNav
    data class Workout(val start: Long) : HomeNav
}

/** The cards of the home page (Withings "Kennzahlen"). */
enum class HomeCard(val title: String, val glyph: Glyph, val cat: HealthCategory) {
    STEPS("Schritte", Glyph.STEPS, HealthCategory.ACTIVITY),
    SLEEP("Schlafqualität", Glyph.MOON, HealthCategory.SLEEP),
    HEART_RATE("Durchschn. Herzfrequenz", Glyph.HEART, HealthCategory.HEART),
    HRV("Herzfrequenzvariabilität", Glyph.WAVE, HealthCategory.HEART),
    ECG("EKG", Glyph.ECG, HealthCategory.HEART),
    SPO2("Sauerstoffsättigung", Glyph.DROP, HealthCategory.RESPIRATORY),
    RESPIRATION("Atemfrequenz", Glyph.LUNGS, HealthCategory.RESPIRATORY),
    TEMPERATURE("Körpertemperatur", Glyph.THERMO, HealthCategory.BODY),
    WORKOUT("Training", Glyph.STEPS, HealthCategory.ACTIVITY),
    DISTANCE("Distanz", Glyph.ROUTE, HealthCategory.ACTIVITY),
    CALORIES("Aktive Kalorien", Glyph.FLAME, HealthCategory.ACTIVITY);

    companion object { fun of(name: String) = entries.firstOrNull { it.name == name } }
}

val CATEGORY_LABEL = mapOf(HealthCategory.HEART to "Herz", HealthCategory.SLEEP to "Schlaf", HealthCategory.ACTIVITY to "Aktivität",
    HealthCategory.RESPIRATORY to "Atmung", HealthCategory.BODY to "Körper")
private val CATEGORY_GLYPH = mapOf(HealthCategory.HEART to Glyph.HEART, HealthCategory.SLEEP to Glyph.MOON, HealthCategory.ACTIVITY to Glyph.STEPS,
    HealthCategory.RESPIRATORY to Glyph.LUNGS, HealthCategory.BODY to Glyph.THERMO)

private val GOOD = Color(0xFF4CAF50); private val WARN = Color(0xFFF2A93B); private val BAD = Color(0xFFE5534B)

/** Content of one card, computed from [HomeData]. */
private class CardContent(val utc: Long?, val value: String?, val unit: String, val sub: String, val subColor: Color? = null,
                          val chart: (@Composable () -> Unit)? = null, val nav: HomeNav, val footer: String? = null,
                          val footerNav: HomeNav? = null)

private fun dateLabel(utc: Long, now: Long): String {
    val d = Days.start(0, utc); val today = Days.start(0, now)
    return when (d) {
        today -> "Heute"; Days.start(-1, now) -> "Gestern"
        else -> {
            val thisYear = Calendar.getInstance().get(Calendar.YEAR)
            val y = Calendar.getInstance().apply { timeInMillis = utc * 1000 }.get(Calendar.YEAR)
            SimpleDateFormat(if (y == thisYear) "EE, d. MMM" else "EE, d. MMM yyyy", Locale.GERMANY).format(Date(utc * 1000))
        }
    }
}

@Composable
private fun content(card: HomeCard, h: HomeData, goal: Int): CardContent {
    val now = h.now
    val accents = HealthCategory.entries.associateWith { categoryColors(it).accent }
    fun metricCard(m: Metric, sub: String? = null): CardContent {
        val pts = h.series[m].orEmpty(); val last = pts.lastOrNull()
        val color = accents.getValue(m.cat)
        val scale = m.scale(h.baselines[m])
        return CardContent(last?.utc, last?.let { m.format(it.value) }, m.unit, sub ?: (last?.let { "zuletzt " + SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(it.utc * 1000)) } ?: "keine Daten"),
            chart = if (pts.size >= 2) ({ if (scale != null) ScaledSparkline(pts, color, scale, now - 86400, now, Modifier.width(130.dp).height(48.dp))
                else Sparkline(pts, color, Modifier.width(130.dp).height(48.dp)) }) else null, nav = HomeNav.Open(m))
    }
    return when (card) {
        HomeCard.STEPS -> {
            val today = h.steps.lastOrNull()?.value ?: 0.0
            CardContent(Days.start(0, now), Metric.STEPS.format(today), "", "${Math.round(100 * today / goal.coerceAtLeast(1))} % vom Ziel",
                chart = { MiniBars(h.steps.map { it.value }, goal.toDouble(), categoryColors(HealthCategory.ACTIVITY).accent) }, nav = HomeNav.Open(Metric.STEPS))
        }
        HomeCard.DISTANCE, HomeCard.CALORIES -> {
            val m = if (card == HomeCard.DISTANCE) Metric.DISTANCE else Metric.CALORIES
            val days = h.series[m].orEmpty()
            CardContent(Days.start(0, now), m.format(days.lastOrNull()?.value ?: 0.0), m.unit, "heute",
                chart = { MiniBars(days.map { it.value }, null, categoryColors(HealthCategory.ACTIVITY).accent) }, nav = HomeNav.Open(m))
        }
        HomeCard.SLEEP -> {
            val n = h.night
            val idx = h.sleepIndex
            if (n == null) CardContent(null, null, "", "Noch keine Nacht aufgezeichnet", nav = HomeNav.Sleep)
            else CardContent(n.end, "${n.asleep / 3600} h %02d".format((n.asleep % 3600) / 60), "",
                idx?.let { "Ergebnis: $it" } ?: "Ergebnis: –",
                subColor = idx?.let { when (SleepScore.indexStatus(it)) { SleepScore.Status.GOOD -> GOOD; SleepScore.Status.OK -> WARN; else -> BAD } },
                chart = { MiniHypnogram(n) }, nav = HomeNav.Sleep)
        }
        HomeCard.HEART_RATE -> metricCard(Metric.HEART_RATE, "Schlaf-HF: " + (h.hrSleep?.let { "%.0f bpm".format(it) } ?: "–")).let {
            CardContent(it.utc, h.hrAwake?.let { v -> "%.0f".format(v) } ?: it.value, "bpm", it.sub, chart = it.chart, nav = it.nav)
        }
        HomeCard.HRV -> metricCard(Metric.HRV)
        HomeCard.RESPIRATION -> metricCard(Metric.RESPIRATION)
        HomeCard.TEMPERATURE -> metricCard(Metric.TEMPERATURE)
        HomeCard.SPO2 -> {
            val d = h.spo2
            val v = d?.main
            val st = Spo2.status(v)
            val t = d?.let { (it.manual.map { m -> m.utc } + it.night.map { p -> p.utc }).maxOrNull() }
            val c = metricCard(Metric.SPO2)
            CardContent(t, v?.let { "%.0f".format(it) }, "%", if (d == null) "keine Daten" else st.label,
                subColor = if (d == null) null else when (st) { Spo2.Status.NORMAL -> GOOD; Spo2.Status.BELOW_AVERAGE -> WARN; Spo2.Status.LOW -> BAD; else -> null },
                chart = c.chart, nav = HomeNav.Open(Metric.SPO2))
        }
        HomeCard.ECG -> {
            val e = h.ecg
            val st = EcgStatus.of(e?.values?.get(130)?.toInt())
            CardContent(e?.utc, e?.values?.get(11)?.let { "%.0f".format(it) }, "bpm", if (e == null) "keine Daten" else st.short,
                subColor = if (e == null) null else when (st.level) { EcgStatus.Level.GOOD -> GOOD; EcgStatus.Level.BAD -> BAD; EcgStatus.Level.WARN -> WARN; else -> null },
                nav = if (e != null) HomeNav.Ecg(e.utc) else HomeNav.Ecg(0))
        }
        HomeCard.WORKOUT -> {
            val w = h.workout
            CardContent(w?.end, w?.let { "${it.durationS / 60}" }, "min", w?.source?.label ?: "Noch kein Training",
                chart = w?.let { { WorkoutBadge(it.type.id) } }, nav = w?.let { HomeNav.Workout(it.start) } ?: HomeNav.Workouts,
                footer = "Alle Trainings anzeigen", footerNav = HomeNav.Workouts)
        }
    }
}

@Composable
private fun WorkoutBadge(id: Long) {
    Box(Modifier.size(44.dp).clip(CircleShape).background(categoryColors(HealthCategory.ACTIVITY).accent), contentAlignment = Alignment.Center) {
        androidx.compose.material3.Icon(workoutIcon(id), null, Modifier.size(26.dp), tint = Color(0xFF2A2410))
    }
}

/**
 * Night as in the Withings home card: one bar per phase from the bottom, the height by phase (deep lowest, light,
 * REM higher, awake as a thin grey bar over almost the full height), same colours and heights as the large hypnogram.
 */
@Composable
private fun MiniHypnogram(n: space.stecher.scanwatch.data.Sleep.Night) {
    Canvas(Modifier.width(130.dp).height(56.dp)) {
        val span = (n.end - n.start).coerceAtLeast(1).toFloat()
        fun x(u: Long) = size.width * (u - n.start) / span
        val minAwake = 1.5.dp.toPx()
        // awake last so short wake-ups stay visible on top
        n.segments.sortedBy { it.level == space.stecher.scanwatch.data.Sleep.AWAKE }.forEach { s ->
            var x0 = x(s.start); var x1 = x(s.end)
            val awake = s.level == space.stecher.scanwatch.data.Sleep.AWAKE
            if (awake && x1 - x0 < minAwake) { val m = (x0 + x1) / 2; x0 = m - minAwake / 2; x1 = m + minAwake / 2 }
            val top = size.height * (1 - levelHeight(s.level))
            drawRect(SleepColors.of(s.level), Offset(x0, top), Size((x1 - x0).coerceAtLeast(1f), size.height - top))
        }
    }
}

/** Small daily bars (last 7 days), the last one highlighted; dashed goal line if given. */
@Composable
private fun MiniBars(values: List<Double>, goal: Double?, color: Color) {
    Canvas(Modifier.width(130.dp).height(48.dp)) {
        if (values.isEmpty()) return@Canvas
        val max = maxOf(values.max(), goal ?: 0.0, 1.0)
        val slot = size.width / values.size; val w = slot * 0.55f
        values.forEachIndexed { i, v ->
            val h = (size.height * (v / max)).toFloat().coerceAtLeast(2.dp.toPx())
            drawRoundRect(if (i == values.lastIndex) color else color.copy(alpha = 0.45f), Offset(slot * i + (slot - w) / 2, size.height - h),
                Size(w, h), CornerRadius(3.dp.toPx()))
        }
        goal?.let { g ->
            val y = (size.height * (1 - g / max)).toFloat()
            drawLine(color.copy(alpha = 0.7f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(),
                pathEffect = androidx.compose.ui.graphics.PathEffect.dashPathEffect(floatArrayOf(6f, 6f)))
        }
    }
}

/** Card in the Withings home style. */
@Composable
fun HealthCardView(card: HomeCard, h: HomeData, goal: Int, onNav: (HomeNav) -> Unit) {
    val c = content(card, h, goal)
    val col = categoryColors(card.cat)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(Modifier.fillMaxWidth(), shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Column(Modifier.clickable { onNav(c.nav) }.padding(16.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(card.glyph, col.accent, 18.dp)
                    Spacer(Modifier.width(8.dp))
                    Text(if (card == HomeCard.WORKOUT && h.workout != null) h.workout.type.name else card.title, Modifier.weight(1f),
                        style = MaterialTheme.typography.titleMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    c.utc?.let { Text(dateLabel(it, h.now), style = MaterialTheme.typography.labelMedium, color = muted) }
                    Icon(Icons.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = muted)
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f).padding(top = 6.dp)) {
                        Row(verticalAlignment = Alignment.Bottom) {
                            val v = c.value ?: "–"
                            if (" h " in v) Text(androidx.compose.ui.text.buildAnnotatedString {
                                val (hh, mm) = v.split(" h ")
                                append(hh); pushStyle(androidx.compose.ui.text.SpanStyle(fontSize = 18.sp)); append(" h "); pop(); append(mm)
                            }, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            else Text(v, fontSize = 30.sp, fontWeight = FontWeight.Bold)
                            if (c.unit.isNotEmpty() && c.value != null) Text(" " + c.unit, style = MaterialTheme.typography.titleMedium,
                                modifier = Modifier.padding(bottom = 5.dp))
                        }
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            c.subColor?.let { Box(Modifier.size(10.dp).clip(CircleShape).background(it)); Spacer(Modifier.width(6.dp)) }
                            Text(c.sub,
                                style = MaterialTheme.typography.bodyMedium, color = muted)
                        }
                    }
                    c.chart?.invoke()
                }
            }
            c.footer?.let { f ->
                HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().clickable { onNav(c.footerNav ?: c.nav) }.padding(horizontal = 16.dp, vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(f, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                    Icon(Icons.Filled.KeyboardArrowRight, null, Modifier.size(20.dp), tint = muted)
                }
            }
        }
    }
}

/** Cards of "Neueste Messungen": everything not in the focus, newest first; cards without data at the end. */
@Composable
fun latestCards(h: HomeData, goal: Int, exclude: Collection<HomeCard>, only: HealthCategory? = null): List<HomeCard> =
    HomeCard.entries.filter { it !in exclude && (only == null || it.cat == only) }
        .map { it to content(it, h, goal).let { c -> if (c.value == null) null else c.utc } }
        .sortedWith(compareByDescending<Pair<HomeCard, Long?>> { it.second != null }.thenByDescending { it.second ?: 0 })
        .map { it.first }

/** Category row at the top of the home page (Withings: Vitalität / Gesundheitswert / Aktivität). */
@Composable
fun CategoryRow(onOpen: (HealthCategory) -> Unit) {
    Row(Modifier.horizontalScroll(rememberScrollState()).padding(vertical = 4.dp), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        listOf(HealthCategory.HEART, HealthCategory.SLEEP, HealthCategory.ACTIVITY, HealthCategory.RESPIRATORY, HealthCategory.BODY).forEach { cat ->
            val c = categoryColors(cat)
            Surface(Modifier.clickable { onOpen(cat) }, shape = RoundedCornerShape(16.dp), color = MaterialTheme.colorScheme.surfaceContainer) {
                Column(Modifier.width(118.dp).padding(14.dp)) {
                    GlyphBadge(CATEGORY_GLYPH.getValue(cat), c, 36)
                    Spacer(Modifier.height(10.dp))
                    Text(CATEGORY_LABEL.getValue(cat), style = MaterialTheme.typography.titleSmall)
                }
            }
        }
    }
}

/** Category page like Withings "Aktivität": coloured header, then the latest cards of that category. */
@Composable
fun CategoryScreen(cat: HealthCategory, h: HomeData?, goal: Int, onBack: () -> Unit, onNav: (HomeNav) -> Unit) {
    val c = categoryColors(cat)
    Column(Modifier.verticalScroll(rememberScrollState())) {
        Surface(color = c.hero) {
            Column(Modifier.fillMaxWidth().padding(start = 8.dp, end = 16.dp, top = 8.dp, bottom = 28.dp)) {
                IconButton(onClick = onBack) { Icon(Icons.Filled.Close, "Schließen", tint = c.onCard) }
                Row(Modifier.padding(start = 8.dp, top = 24.dp), verticalAlignment = Alignment.CenterVertically) {
                    GlyphIcon(CATEGORY_GLYPH.getValue(cat), c.accent, 32.dp)
                    Spacer(Modifier.width(12.dp))
                    Text(CATEGORY_LABEL.getValue(cat), style = MaterialTheme.typography.headlineMedium.copy(fontWeight = FontWeight.Bold), color = c.onCard)
                }
            }
        }
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Text("Neueste Messungen", style = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold))
            if (h != null) latestCards(h, goal, emptyList(), cat).forEach { HealthCardView(it, h, goal, onNav) }
            Spacer(Modifier.height(8.dp))
        }
    }
}

/** "Mein Fokus" editor like Withings: selected cards (order, uncheck) and the other values to add. */
@Composable
fun FocusEditor(wm: WatchManager, onDone: () -> Unit) {
    var sel by remember { mutableStateOf(wm.prefs.homeFocus.mapNotNull { HomeCard.of(it) }) }
    BackHandler { onDone() }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        IconButton(onClick = onDone, Modifier.padding(top = 8.dp)) { Icon(Icons.Filled.ArrowBack, "Zurück") }
        Text("Wähle die Kennzahlen, die oben auf deiner Startseite stehen sollen.", Modifier.padding(vertical = 12.dp),
            style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Ausgewählte Kennzahlen", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = { sel = listOf(HomeCard.STEPS, HomeCard.SLEEP) }) { Text("Auf Standard zurücksetzen") }
        }
        SectionCard {
            sel.forEachIndexed { i, c ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(true, { sel = sel - c })
                    Text(c.title, Modifier.weight(1f))
                    IconButton(onClick = { sel = sel.toMutableList().apply { add(i - 1, removeAt(i)) } }, enabled = i > 0) { Icon(Icons.Filled.KeyboardArrowUp, "nach oben") }
                    IconButton(onClick = { sel = sel.toMutableList().apply { add(i + 1, removeAt(i)) } }, enabled = i < sel.lastIndex) { Icon(Icons.Filled.KeyboardArrowDown, "nach unten") }
                }
            }
            if (sel.isEmpty()) Text("Keine Kennzahl ausgewählt.", Modifier.padding(16.dp), color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Text("Weitere Kennzahlen", Modifier.padding(top = 20.dp, bottom = 8.dp), style = MaterialTheme.typography.titleMedium)
        Text("Nicht ausgewählte Werte bleiben unter „Neueste Messungen“.", Modifier.padding(bottom = 8.dp),
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        SectionCard {
            HomeCard.entries.filter { it !in sel }.forEachIndexed { i, c ->
                if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                Row(Modifier.fillMaxWidth().clickable { sel = sel + c }.padding(horizontal = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                    Checkbox(false, { sel = sel + c })
                    Text(c.title)
                }
            }
        }
        Button(onClick = { wm.prefs.homeFocus = sel.map { it.name }; onDone() }, Modifier.fillMaxWidth().padding(vertical = 16.dp)) { Text("Bestätigen") }
    }
}
