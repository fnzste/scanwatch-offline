package space.stecher.scanwatch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.KeyboardArrowLeft
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import java.text.SimpleDateFormat
import java.util.Calendar
import java.util.Locale

/**
 * Month calendar of the Withings measurement views (EKG, SpO2): ‹ month ›, weeks starting Monday, a coloured circle on
 * days with a result ([dot] returns its colour), weekday initials below. [month] is any time in the month (epoch s).
 */
@Composable
fun MonthGrid(month: Long, canNext: Boolean, onMonth: (Int) -> Unit, dot: (day: Int) -> Color?, onDay: (day: Int) -> Unit) {
    val m = Calendar.getInstance().apply { timeInMillis = month * 1000; set(Calendar.DAY_OF_MONTH, 1) }
    val thisYear = Calendar.getInstance().get(Calendar.YEAR)
    val muted = MaterialTheme.colorScheme.onSurfaceVariant
    Surface(color = MaterialTheme.colorScheme.surfaceContainer) {
        Column {
            Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { onMonth(-1) }) { Icon(Icons.Filled.KeyboardArrowLeft, "Voriger Monat") }
                Text(SimpleDateFormat(if (m.get(Calendar.YEAR) == thisYear) "MMMM" else "MMMM yyyy", Locale.GERMANY).format(m.time),
                    Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.titleSmall)
                IconButton(onClick = { onMonth(1) }, enabled = canNext) { Icon(Icons.Filled.KeyboardArrowRight, "Nächster Monat") }
            }
            val lead = (m.get(Calendar.DAY_OF_WEEK) + 5) % 7          // Monday first
            val days = m.getActualMaximum(Calendar.DAY_OF_MONTH)
            for (r in 0 until (lead + days + 6) / 7) Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp)) {
                for (c in 0 until 7) {
                    val d = r * 7 + c - lead + 1
                    Box(Modifier.weight(1f).aspectRatio(1.2f), contentAlignment = Alignment.Center) {
                        if (d in 1..days) {
                            val col = dot(d)
                            if (col != null) Box(Modifier.size(36.dp).clip(CircleShape).background(col).clickable { onDay(d) })
                            Text("$d", style = MaterialTheme.typography.bodyLarge, color = if (col != null) Color.White else MaterialTheme.colorScheme.onSurface)
                        }
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
                listOf("Mo.", "Di.", "Mi.", "Do.", "Fr.", "Sa.", "So.").forEach {
                    Text(it, Modifier.weight(1f), textAlign = TextAlign.Center, style = MaterialTheme.typography.labelMedium, color = muted)
                }
            }
        }
    }
}

/** Start of the month that is [shift] months away from the month containing [around] (epoch s). */
fun monthShift(around: Long, shift: Int): Long = Calendar.getInstance().apply {
    timeInMillis = around * 1000; set(Calendar.DAY_OF_MONTH, 1); set(Calendar.HOUR_OF_DAY, 0); set(Calendar.MINUTE, 0)
    set(Calendar.SECOND, 0); set(Calendar.MILLISECOND, 0); add(Calendar.MONTH, shift)
}.timeInMillis / 1000

fun sameMonth(a: Long, b: Long): Boolean {
    val x = Calendar.getInstance().apply { timeInMillis = a * 1000 }; val y = Calendar.getInstance().apply { timeInMillis = b * 1000 }
    return x.get(Calendar.YEAR) == y.get(Calendar.YEAR) && x.get(Calendar.MONTH) == y.get(Calendar.MONTH)
}

fun dayOfMonth(u: Long) = Calendar.getInstance().apply { timeInMillis = u * 1000 }.get(Calendar.DAY_OF_MONTH)
