package space.stecher.scanwatch.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import space.stecher.scanwatch.data.Battery
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private val dayFmt = SimpleDateFormat("EE d. MMM", Locale.GERMANY)
private val dayTimeFmt = SimpleDateFormat("EE d. MMM, HH:mm", Locale.GERMANY)

/** "3 T 4 h", "5 h 10 min", "12 min". */
fun span(s: Long): String {
    val d = s / 86400; val h = (s % 86400) / 3600; val m = (s % 3600) / 60
    return when { d > 0 -> "$d T $h h"; h > 0 -> "$h h $m min"; else -> "$m min" }
}

/** Short line for the home screen, e.g. "Uhr-Akku 78 % · noch ca. 9 Tage". */
fun batteryLine(s: Battery.Status, now: Long = System.currentTimeMillis() / 1000): String {
    val left = s.emptyAt?.let { ((it - now) / 86400.0) }
    return "Uhr-Akku ${s.latest.percent} %" + when {
        s.charging -> " · lädt"
        left == null -> ""
        left >= 1.5 -> " · noch ca. ${Math.round(left)} Tage"
        else -> " · noch ca. ${span(((left * 86400).toLong()).coerceAtLeast(0))}"
    }
}

fun batteryColor(p: Int): Color = when {
    p <= 10 -> Color(0xFFDC2E5F); p <= 25 -> Color(0xFFF0A448); else -> Color(0xFF3FA66B)
}

@Composable
fun BatteryCard(s: Battery.Status?) {
    SectionCard("Akku") {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (s == null) {
                Text("Noch kein Akkustand – wird bei jedem Sync gelesen.", style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant)
                return@Column
            }
            val now = System.currentTimeMillis() / 1000
            Row(verticalAlignment = Alignment.Bottom) {
                Text("${s.latest.percent}", style = ValueStyle, color = batteryColor(s.latest.percent))
                Text(" %", style = MaterialTheme.typography.titleMedium, modifier = Modifier.padding(bottom = 5.dp))
                Spacer(Modifier.weight(1f))
                Text(if (s.charging) "lädt" else "gemessen ${dayTimeFmt.format(Date(s.latest.utc * 1000))}",
                    style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(bottom = 6.dp))
            }
            BatteryChart(s, Modifier.fillMaxWidth().height(120.dp))
            Spacer(Modifier.height(4.dp))
            val since = if (s.chargeSeen) (if (s.fromFull) "Seit voller Ladung" else "Seit letzter Ladung")
                else "Seit Beginn der Aufzeichnung"
            Row2(since, "${span(now - s.phaseStart)} (ab ${s.phase.first().percent} %)")
            Row2("Verbrauch", s.ratePerDay?.let { "%.1f %% pro Tag".format(Locale.GERMANY, it) } ?: "noch zu wenig Daten")
            if (s.emptyAt != null && !s.charging) {
                Row2("Prognose leer", "ca. ${dayFmt.format(Date(s.emptyAt * 1000))} (noch ${span((s.emptyAt - now).coerceAtLeast(0))})")
                Row2("Prognose gesamt", "ca. ${span(s.emptyAt - s.phaseStart)} pro Ladung")
            }
            Text("Schätzung aus dem Verlauf der letzten Tage (Akkustand wird bei jedem Sync gespeichert). " +
                "Sie ändert sich, wenn du die Uhr anders nutzt, z. B. SpO2 nachts, EKG oder viele Benachrichtigungen.",
                style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun Row2(label: String, value: String) {
    Row(Modifier.fillMaxWidth()) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        Spacer(Modifier.width(8.dp))
        Text(value, style = MaterialTheme.typography.titleSmall)
    }
}

/** Level 0–100 % over the discharge phase, plus a dashed line to the forecast "empty" time. */
@Composable
private fun BatteryChart(s: Battery.Status, modifier: Modifier) {
    val line = batteryColor(s.latest.percent)
    val grid = MaterialTheme.colorScheme.outlineVariant
    val ink = MaterialTheme.colorScheme.onSurface
    val sel = androidx.compose.runtime.remember(s) { androidx.compose.runtime.mutableStateOf<Int?>(null) }
    val picked = sel.value?.let { s.phase.getOrNull(it) }
    val t0 = s.phaseStart
    val t1 = maxOf(s.emptyAt ?: s.latest.utc, s.latest.utc, t0 + 3600)
    PickHeader(picked?.let { "${it.percent} %" }, picked?.let { SimpleDateFormat("EE d. MMM, HH:mm 'Uhr'", Locale.GERMANY).format(Date(it.utc * 1000)) },
        s.phase.isNotEmpty())
    Canvas(modifier.pickNearest(s, sel, s.phase.size) { i, width -> width * (s.phase[i].utc - t0) / (t1 - t0).toFloat() }) {
        fun x(t: Long) = size.width * (t - t0) / (t1 - t0).toFloat()
        fun y(p: Int) = size.height * (1 - p / 100f)
        listOf(0, 50, 100).forEach { p -> drawLine(grid, Offset(0f, y(p)), Offset(size.width, y(p)), 1f) }
        drawAreaCurve(s.phase.map { r -> Offset(x(r.utc), y(r.percent)) }, line, size.height)
        drawCircle(line, 4.dp.toPx(), Offset(x(s.latest.utc), y(s.latest.percent)))
        if (s.emptyAt != null) drawLine(line.copy(alpha = 0.6f), Offset(x(s.latest.utc), y(s.latest.percent)),
            Offset(x(s.emptyAt), y(0)), 2.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(12f, 10f)))
        picked?.let { r -> drawPick(x(r.utc), y(r.percent), 0f, size.height, ink, line) }
    }
}
