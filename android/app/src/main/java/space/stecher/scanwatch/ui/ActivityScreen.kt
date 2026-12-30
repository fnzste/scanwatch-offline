package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Activity
import space.stecher.scanwatch.data.AutoDetect
import space.stecher.scanwatch.data.Days
import space.stecher.scanwatch.data.HeartRate
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.wpp.Category
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Date
import java.util.Locale

/**
 * "Aktivität" as in the Withings app: Tag / Woche / Monat, steps chart, the day card (steps with goal ring, active
 * minutes, distance, active calories, basal metabolic rate, total calories), weekly totals with "x/7 ☆" and the month
 * calendar with daily averages. Values and rules from the Withings aggregate code, see [Activity].
 */
private val STEP_BLUE = Color(0xFF7D95F7)

private class ActData(val days: Map<Long, Activity.Day>, val bmr: Double, val goal: Int, val sessions: List<AutoDetect.Session>)

private fun loadAct(wm: WatchManager): ActData {
    val since = System.currentTimeMillis() / 1000 - 400 * 86400L
    val s = wm.store
    val m = Category.MOTION
    val epochs = Activity.epochs(
        s.seriesIn(m, "WamVasistasAwake", "steps", since), s.seriesIn(m, "WamVasistasAwake", "distance", since),
        s.seriesIn(m, "WamVasistasMetCalEarned", "calories", since), s.seriesIn(m, "WamVasistasMetCalEarned", "met", since),
        s.seriesIn(m, "WamVasistasDuration", "duration", since))
    val p = wm.prefs.profile
    val now = System.currentTimeMillis() / 1000
    val bmr = p?.let { Activity.bmr(it.gender, it.weightKg, it.heightCm.toDouble(), HeartRate.age(it.birthUnix, now)) } ?: 0.0
    return ActData(Activity.days(epochs), bmr, wm.prefs.stepGoal, AutoDetect.detect(epochs, wm.prefs.autoDetect))
}

private enum class ActMode(val label: String) { DAY("Tag"), WEEK("Woche"), MONTH("Monat") }

private fun fmtInt(v: Number) = "%,d".format(Locale.GERMANY, Math.round(v.toDouble()))
private fun fmtDist(m: Double) = if (m < 1000) "${Math.round(m)} m" else "%.2f km".format(Locale.GERMANY, m / 1000)

@Composable
fun ActivityScreen(wm: WatchManager, onBack: () -> Unit) {
    val data by produceState<ActData?>(null) { value = withContext(Dispatchers.IO) { loadAct(wm) } }
    var mode by remember { mutableStateOf(ActMode.DAY) }
    var offset by remember { mutableIntStateOf(0) }
    val periodCount = data?.let { actPeriods(it, mode).size } ?: 1
    val sw = rememberPeriodSwipe(mode.ordinal to offset, offset > -(periodCount - 1), offset < 0, { offset-- }, { offset++ })
    Column(Modifier.verticalScroll(rememberScrollState()).then(sw.gesture)) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Aktivität", style = MaterialTheme.typography.titleLarge)
        }
        Pills(ActMode.entries.map { it.label }, mode.ordinal) { mode = ActMode.entries[it]; offset = 0 }
        val d = data
        if (d == null) { Box(Modifier.fillMaxWidth().padding(48.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }; return@Column }
        val now = System.currentTimeMillis() / 1000
        val today = Days.start(0, now)
        val starts = actPeriods(d, mode)
        val idx = (starts.lastIndex + offset).coerceIn(0, starts.lastIndex)
        val dm = SimpleDateFormat("d. MMM", Locale.GERMANY)
        PeriodTabs(starts.size, idx, { i ->
            val st = starts[i]
            when (mode) {
                ActMode.DAY -> SimpleDateFormat("EE, d. MMM", Locale.GERMANY).format(Date(st * 1000))
                ActMode.WEEK -> "${dm.format(Date(st * 1000))} – ${dm.format(Date(addDaysA(st, 6) * 1000))}"
                ActMode.MONTH -> SimpleDateFormat("MMMM", Locale.GERMANY).format(Date(st * 1000))
            }
        }) { offset = it - starts.lastIndex }
        val from = starts[idx]
        val to = when (mode) { ActMode.DAY -> Days.next(from); ActMode.WEEK -> addDaysA(from, 7); ActMode.MONTH -> addMonthsA(from, 1) }
        val days = d.days.filterKeys { it in from until to }.values.sortedBy { it.day }
        Surface(sw.content, color = MaterialTheme.colorScheme.surface) {
            when (mode) {
                ActMode.DAY -> DayStepsChart(d.days[from], from, Modifier.fillMaxWidth().height(356.dp).padding(vertical = 16.dp))
                ActMode.WEEK -> WeekStepsChart(from, d, Modifier.fillMaxWidth().height(356.dp).padding(vertical = 16.dp))
                ActMode.MONTH -> MonthCalendar(from, d)
            }
        }
        Column(sw.content.padding(16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            val steps = days.sumOf { it.steps }
            val active = days.sumOf { it.activeKcal }
            val basal = days.sumOf { Activity.basalKcal(it, d.bmr, now) }
            SectionCard {
                Column(Modifier.padding(horizontal = 16.dp)) {
                    Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f)) {
                            Text(if (mode == ActMode.DAY) "Schritte" else "Gesamtschrittzahl", style = MaterialTheme.typography.titleMedium)
                            Text(fmtInt(steps), style = MaterialTheme.typography.displaySmall.copy(fontWeight = FontWeight.Bold))
                        }
                        if (mode == ActMode.DAY) GoalRing(steps.toDouble() / d.goal.coerceAtLeast(1), "${Math.round(100.0 * steps / d.goal.coerceAtLeast(1))}%", fmtInt(d.goal))
                        else {
                            val reached = days.count { it.steps >= d.goal }
                            val total = ((to - from) / 86400).toInt().coerceAtLeast(1)
                            GoalRing(reached.toDouble() / total, "$reached/$total", "☆")
                        }
                    }
                    val rows = buildList {
                        add("Aktive Minuten" to "${days.sumOf { it.activeMinutes }} min")
                        add((if (mode == ActMode.DAY) "Distanz" else "Gesamtdistanz") to fmtDist(days.sumOf { it.distanceM }))
                        add((if (mode == ActMode.MONTH) "Gesamte verbrannte Kalorien" else "Verbrannte Kalorien") to "${fmtInt(active)} kcal")
                        if (mode != ActMode.MONTH) {
                            add((if (mode == ActMode.DAY) "Grundumsatz" else "Kalorienverbrauch im Ruhezustand") to "${fmtInt(basal)} kcal")
                            add("Gesamtkalorien" to "${fmtInt(active + basal)} kcal")
                        }
                    }
                    rows.forEach { (k, v) ->
                        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                            Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                            Text(v, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                        }
                    }
                }
            }
            val found = d.sessions.filter { it.start in from until to }
            if (mode != ActMode.MONTH && found.isNotEmpty()) {
                Text("Erkannte Aktivitäten", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                SectionCard {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        val tf = SimpleDateFormat(if (mode == ActMode.DAY) "HH:mm" else "EE HH:mm", Locale.GERMANY)
                        found.forEachIndexed { i, a ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
                                Icon(workoutIcon(a.kind.workoutId), null, Modifier.size(28.dp), tint = STEP_BLUE)
                                Column(Modifier.weight(1f).padding(start = 12.dp)) {
                                    Text(a.kind.label, style = MaterialTheme.typography.titleMedium)
                                    Text("${tf.format(Date(a.start * 1000))} – ${SimpleDateFormat("HH:mm", Locale.GERMANY).format(Date(a.end * 1000))}" +
                                        (if (a.steps > 0) " · ${fmtInt(a.steps)} Schritte · ${fmtDist(a.distanceM)}" else ""),
                                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                                Column(horizontalAlignment = Alignment.End) {
                                    Text("${a.durationS / 60} min", style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                                    Text("${fmtInt(a.kcal)} kcal", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                }
                            }
                        }
                    }
                }
            }
            if (mode == ActMode.MONTH) {
                // Withings averages over the days that have an aggregate (days with data), not over the calendar days
                val n = days.size.coerceAtLeast(1)
                Text("Täglicher Durchschnitt", style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
                SectionCard {
                    Column(Modifier.padding(horizontal = 16.dp)) {
                        listOf("Schritte" to fmtInt(steps.toDouble() / n), "Distanz" to fmtDist(days.sumOf { it.distanceM } / n),
                            "Verbrannte Kalorien" to "${fmtInt(active / n)} kcal").forEachIndexed { i, (k, v) ->
                            if (i > 0) HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
                            Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
                                Text(k, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                                Text(v, style = MaterialTheme.typography.titleMedium.copy(fontWeight = FontWeight.Bold))
                            }
                        }
                    }
                }
            }
            Text("Berechnung wie in der Withings-App: aktive Minuten = Zeit ab 3 MET, Grundumsatz nach Mifflin-St Jeor " +
                "(%s kcal/Tag aus deinem Profil), anteilig für die Zeit ohne Aktivität.".format(fmtInt(d.bmr)),
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

/** Period starts from the first day with data up to today, like the Withings tabs. */
private fun actPeriods(d: ActData, mode: ActMode): List<Long> {
    val today = Days.start(0, System.currentTimeMillis() / 1000)
    val firstDay = d.days.keys.minOrNull() ?: today
    return when (mode) {
        ActMode.DAY -> generateSequence(firstDay) { Days.next(it) }.takeWhile { it <= today }.toList()
        ActMode.WEEK -> generateSequence(weekStart(firstDay)) { addDaysA(it, 7) }.takeWhile { it <= today }.toList()
        ActMode.MONTH -> generateSequence(monthStartA(firstDay)) { addMonthsA(it, 1) }.takeWhile { it <= today }.toList()
    }.ifEmpty { listOf(today) }
}

private fun calA(u: Long) = Calendar.getInstance().apply { firstDayOfWeek = Calendar.MONDAY; timeInMillis = u * 1000 }
private fun addDaysA(u: Long, n: Int) = calA(u).apply { add(Calendar.DAY_OF_YEAR, n) }.timeInMillis / 1000
private fun addMonthsA(u: Long, n: Int) = calA(u).apply { add(Calendar.MONTH, n) }.timeInMillis / 1000
private fun monthStartA(u: Long) = calA(u).apply {
    set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0); set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0)
}.timeInMillis / 1000

/** Ring with the share of the goal (Withings: "0%" over "6.000", or "0/7" over "☆"). */
@Composable
private fun GoalRing(frac: Double, big: String, small: String) {
    val track = MaterialTheme.colorScheme.outlineVariant
    Box(Modifier.size(110.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(110.dp)) {
            val sw = 4.dp.toPx()
            drawArc(track, -90f, 360f, false, style = Stroke(sw))
            drawArc(STEP_BLUE, -90f, (360f * frac.toFloat()).coerceIn(0f, 360f).coerceAtLeast(2f), false, style = Stroke(sw, cap = StrokeCap.Round))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(big, style = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold))
            Text(small, style = MaterialTheme.typography.labelMedium)
        }
    }
}

/** Day: one thin bar per motion epoch at its time, dotted baseline, 06:00 / 12:00 / 18:00. */
@Composable
private fun DayStepsChart(day: Activity.Day?, from: Long, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val ink = MaterialTheme.colorScheme.onSurface
    val style = MaterialTheme.typography.labelLarge.copy(color = ink)
    val es = remember(day) { day?.epochs?.filter { it.steps > 0 }.orEmpty() }
    val sel = remember(es) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { es.getOrNull(it) }
    val hm = SimpleDateFormat("HH:mm", Locale.GERMANY)
    Column(modifier) {
    PickHeader(picked?.let { "${fmtInt(it.steps)} Schritte" },
        picked?.let { "${hm.format(Date(it.utc * 1000))} – ${hm.format(Date((it.utc + it.durationS) * 1000))} Uhr" }, es.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp)
        .pickNearest(es, sel, es.size) { i, width -> width * ((es[i].utc + es[i].durationS / 2 - from).toFloat() / 86400) }) {
        val bottom = 32.dp.toPx(); val h = size.height - bottom
        val to = from + 86400
        fun x(u: Long) = size.width * ((u - from).toFloat() / (to - from))
        var dx = 0f
        while (dx < size.width) { drawCircle(STEP_BLUE, 1.6.dp.toPx(), Offset(dx, h)); dx += 9.dp.toPx() }
        listOf(6, 12, 18).forEach { hh ->
            val r = tm.measure("%02d:00".format(hh), style); drawText(r, topLeft = Offset(x(from + hh * 3600L) - r.size.width / 2, h + 10.dp.toPx()))
        }
        val max = (es.maxOfOrNull { it.steps } ?: 1.0).coerceAtLeast(1.0)
        es.forEachIndexed { i, e ->
            val cx = x(e.utc + e.durationS / 2)
            if (i == sel.value) drawLine(ink.copy(alpha = 0.45f), Offset(cx, 0f), Offset(cx, h), 1.5.dp.toPx())
            drawLine(if (picked == null || i == sel.value) STEP_BLUE else STEP_BLUE.copy(alpha = 0.45f), Offset(cx, h),
                Offset(cx, h - (h - 16.dp.toPx()) * (e.steps / max).toFloat()), 3.dp.toPx(), StrokeCap.Round)
        }
    }
    }
}

/** Week: daily steps as a line with dots, goal line with a star, half-goal grid label (Withings "Woche"). */
@Composable
private fun WeekStepsChart(from: Long, d: ActData, modifier: Modifier) {
    val tm = rememberTextMeasurer()
    val style = MaterialTheme.typography.labelLarge.copy(color = MaterialTheme.colorScheme.onSurface)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val days = (0 until 7).map { addDaysA(from, it) }
    val today = Days.start(0, System.currentTimeMillis() / 1000)
    val ink = MaterialTheme.colorScheme.onSurface
    val bg = MaterialTheme.colorScheme.surface
    val shown = remember(from, d) { days.indices.filter { i -> days[i] <= today && d.days.containsKey(days[i]) } }
    val sel = remember(shown) { mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { shown.getOrNull(it) }
    Column(modifier) {
    PickHeader(picked?.let { "${fmtInt(d.days[days[it]]?.steps ?: 0)} Schritte" },
        picked?.let { SimpleDateFormat("EEEE, d. MMMM", Locale.GERMANY).format(Date(days[it] * 1000)) }, shown.isNotEmpty())
    Canvas(Modifier.fillMaxWidth().weight(1f).padding(horizontal = 8.dp)
        .pickNearest(shown, sel, shown.size) { k, width -> width / 7 * shown[k] + width / 14 }) {
        val bottom = 40.dp.toPx(); val top = 24.dp.toPx(); val h = size.height - bottom - top
        val maxV = maxOf(d.goal * 1.25, (days.mapNotNull { d.days[it]?.steps }.maxOrNull() ?: 0) * 1.1)
        fun y(v: Double) = top + h * (1 - (v / maxV)).toFloat()
        val slot = size.width / 7
        fun cx(i: Int) = slot * i + slot / 2
        drawLine(grid, Offset(0f, y(d.goal / 2.0)), Offset(size.width, y(d.goal / 2.0)), 1.5f)
        drawLine(STEP_BLUE, Offset(0f, y(d.goal.toDouble())), Offset(size.width, y(d.goal.toDouble())), 1.5.dp.toPx())
        drawStar(size.width - 14.dp.toPx(), y(d.goal.toDouble()) - 14.dp.toPx(), 10.dp.toPx())
        val pts = days.mapIndexedNotNull { i, day -> if (day > today) null else (d.days[day]?.steps ?: 0).let { i to it.toDouble() } }
            .filter { (i, _) -> d.days.containsKey(days[i]) }
        if (pts.size > 1) {
            val path = Path(); pts.forEachIndexed { k, (i, v) -> if (k == 0) path.moveTo(cx(i), y(v)) else path.lineTo(cx(i), y(v)) }
            drawPath(path, STEP_BLUE, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
        }
        pts.forEach { (i, v) -> drawCircle(STEP_BLUE, 5.dp.toPx(), Offset(cx(i), y(v))) }
        // half-goal value after the line, on a background, so the line never runs through it
        val r = tm.measure(fmtInt(d.goal / 2), style)
        drawChartLabel(r, Offset(size.width - r.size.width - 4.dp.toPx(), y(d.goal / 2.0) + 4.dp.toPx()), bg)
        picked?.let { i -> val v = (d.days[days[i]]?.steps ?: 0).toDouble(); drawPick(cx(i), y(v), top, top + h, ink, STEP_BLUE) }
        listOf("M", "D", "M", "D", "F", "S", "S").forEachIndexed { i, l ->
            val t = tm.measure(l, style); drawText(t, topLeft = Offset(cx(i) - t.size.width / 2, size.height - t.size.height))
        }
    }
}
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.drawStar(cx: Float, cy: Float, r: Float) {
    val p = Path()
    for (k in 0 until 10) {
        val a = Math.toRadians(-90.0 + k * 36.0)
        val rr = if (k % 2 == 0) r else r * 0.45f
        val x = cx + (rr * Math.cos(a)).toFloat(); val y = cy + (rr * Math.sin(a)).toFloat()
        if (k == 0) p.moveTo(x, y) else p.lineTo(x, y)
    }
    p.close(); drawPath(p, STEP_BLUE)
}

/** Month: calendar, Monday first; days with data get a light circle, goal reached a full one. */
@Composable
private fun MonthCalendar(from: Long, d: ActData) {
    val c = calA(from)
    val n = c.getActualMaximum(Calendar.DAY_OF_MONTH)
    val lead = (c.get(Calendar.DAY_OF_WEEK) + 5) % 7
    val days = (0 until n).map { addDaysA(from, it) }
    Column(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 16.dp)) {
        (List(lead) { -1 } + days.indices.toList()).chunked(7).forEach { week ->
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
                (0 until 7).forEach { k ->
                    val di = week.getOrNull(k) ?: -1
                    Box(Modifier.weight(1f), contentAlignment = Alignment.Center) {
                        if (di >= 0) {
                            val day = d.days[days[di]]
                            val bg = when { day == null -> Color.Transparent; day.steps >= d.goal -> STEP_BLUE; else -> STEP_BLUE.copy(alpha = 0.35f) }
                            Box(Modifier.size(40.dp).clip(CircleShape).background(bg), contentAlignment = Alignment.Center) {
                                Text("${di + 1}", style = MaterialTheme.typography.bodyLarge,
                                    color = if (day != null && day.steps >= d.goal) Color.White else MaterialTheme.colorScheme.onSurface)
                            }
                        }
                    }
                }
            }
        }
        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
            listOf("M", "D", "M", "D", "F", "S", "S").forEach { Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.bodyLarge) }
        }
    }
}

