package space.stecher.scanwatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.painter.Painter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.ancs.MonoIcon
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.data.Workouts
import space.stecher.scanwatch.wpp.Session

/** Material icons (WorkoutIcons), never the Withings artwork. */
fun workoutIcon(id: Long): ImageVector = when (id) {
    1L, 306L -> WorkoutIcons.WALK
    2L, 307L -> WorkoutIcons.RUN
    3L -> WorkoutIcons.HIKING
    6L -> WorkoutIcons.BIKE
    308L -> WorkoutIcons.PEDAL_BIKE
    7L, 25L -> WorkoutIcons.POOL
    187L -> WorkoutIcons.ROWING
    16L, 18L, 36L -> WorkoutIcons.FITNESS
    17L -> WorkoutIcons.GYMNASTICS
    19L, 28L -> WorkoutIcons.YOGA
    29L, 188L -> WorkoutIcons.DANCE
    30L -> WorkoutIcons.MMA
    33L -> WorkoutIcons.MARTIAL_ARTS
    31L, 32L -> WorkoutIcons.KABADDI
    12L, 13L, 14L, 15L -> WorkoutIcons.TENNIS
    21L -> WorkoutIcons.SOCCER
    20L -> WorkoutIcons.BASKETBALL
    24L -> WorkoutIcons.VOLLEYBALL
    192L -> WorkoutIcons.HANDBALL
    22L -> WorkoutIcons.FOOTBALL
    23L -> WorkoutIcons.RUGBY
    191L -> WorkoutIcons.BASEBALL
    193L, 194L -> WorkoutIcons.HOCKEY
    27L -> WorkoutIcons.GOLF
    34L -> WorkoutIcons.SKI
    35L -> WorkoutIcons.SNOWBOARD
    196L -> WorkoutIcons.ICE_SKATING
    4L -> WorkoutIcons.ROLLER_SKATING
    8L, 10L -> WorkoutIcons.SURFING
    9L -> WorkoutIcons.KITESURFING
    else -> WorkoutIcons.TERRAIN
}

/** Draws [p] white on transparent at w×h and encodes it like the Withings app (MonoIcon). */
private fun mono(p: Painter, w: Int, h: Int): ByteArray {
    val bmp = ImageBitmap(w, h)
    CanvasDrawScope().draw(Density(1f), LayoutDirection.Ltr, androidx.compose.ui.graphics.Canvas(bmp), Size(w.toFloat(), h.toFloat())) {
        with(p) { draw(size, colorFilter = ColorFilter.tint(Color.White)) }
    }
    val px = IntArray(w * h).also { bmp.readPixels(it) }
    return MonoIcon.encode(w, h) { x, y -> px[y * w + x] }
}

fun workoutMenuSummary(m: Session.WorkoutMenu?) =
    m?.let { if (it.ids.isEmpty()) "leer" else it.ids.joinToString(", ") { id -> Workouts.byId(id).name } } ?: "Trainings im Menü der Uhr"

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun WorkoutMenuSettings(wm: WatchManager, menu: Session.WorkoutMenu?, onChange: (Session.WorkoutMenu) -> Unit) {
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    var draft by remember(menu) { mutableStateOf(menu?.ids ?: emptyList()) }
    val painters = Workouts.ALL.map { it.id }.plus(menu?.ids ?: emptyList()).distinct()
        .associateWith { rememberVectorPainter(workoutIcon(it)) }
    fun reload() = scope.launch {
        busy = true
        err = try { onChange(withContext(Dispatchers.IO) { wm.withWatch("Aktivitätenmenü lesen") { it.getWorkoutMenu() } }); null }
        catch (e: Exception) { e.message }
        busy = false
    }
    LaunchedEffect(Unit) { if (menu == null) reload() }
    if (menu == null) { Text(err?.let { "Fehler: $it" } ?: "lese Menü …", style = MaterialTheme.typography.bodySmall); return }

    Text("Diese Trainings kannst du auf der Uhr über die Krone starten, in dieser Reihenfolge. Höchstens ${menu.max} Einträge.",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    draft.forEachIndexed { i, id ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Icon(workoutIcon(id), null, Modifier.size(24.dp))
            Spacer(Modifier.width(12.dp))
            Text(Workouts.byId(id).name, Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
            IconButton(onClick = { draft = draft.toMutableList().apply { add(i - 1, removeAt(i)) } }, enabled = !busy && i > 0) {
                Icon(Icons.Filled.KeyboardArrowUp, "nach oben") }
            IconButton(onClick = { draft = draft.toMutableList().apply { add(i + 1, removeAt(i)) } }, enabled = !busy && i < draft.lastIndex) {
                Icon(Icons.Filled.KeyboardArrowDown, "nach unten") }
            IconButton(onClick = { draft = draft - id }, enabled = !busy && draft.size > 1) { Icon(Icons.Filled.Close, "entfernen") }
        }
    }
    if (draft != menu.ids) Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        Button(enabled = !busy, onClick = {
            val formats = menu.images.map { Triple(it.int("type"), it.int("width"), it.int("height")) }
            val entries = draft.map { id ->
                val t = Workouts.byId(id)
                Session.WorkoutEntry(id, t.name, t.faceMode, formats.map { f -> f to mono(painters.getValue(id), f.second, f.third) })
            }
            scope.launch {
                busy = true
                err = try {
                    onChange(withContext(Dispatchers.IO) { wm.withWatch("Aktivitätenmenü") { s -> s.setWorkoutMenu(entries); s.getWorkoutMenu() } }); null
                } catch (e: Exception) { e.message }
                busy = false
            }
        }) { Text(if (busy) "Sende …" else "Auf der Uhr speichern") }
        TextButton(enabled = !busy, onClick = { draft = menu.ids }) { Text("Verwerfen") }
    }
    if (draft.size < menu.max) {
        Text("Hinzufügen", style = MaterialTheme.typography.bodyLarge)
        FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Workouts.ALL.filter { it.id !in draft }.forEach { w ->
                FilterChip(selected = false, enabled = !busy, onClick = { draft = draft + w.id }, label = { Text(w.name) },
                    leadingIcon = { Icon(workoutIcon(w.id), null, Modifier.size(18.dp)) })
            }
        }
    }
    err?.let { Text("Fehler: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}
