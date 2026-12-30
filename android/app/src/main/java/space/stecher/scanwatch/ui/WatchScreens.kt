package space.stecher.scanwatch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material3.Button
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Screens
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.data.WatchScreen

/** "Persönliche Display-Einstellungen" like the Withings app: active screens in order, plus the others to add. */
@Composable
fun WatchScreensSettings(wm: WatchManager, saved: List<Int>, onSaved: (List<Int>) -> Unit) {
    val scope = rememberCoroutineScope()
    var draft by remember(saved) { mutableStateOf(saved) }
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    @Composable fun hint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    @Composable fun row(s: WatchScreen, trailing: @Composable () -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(s.name, style = MaterialTheme.typography.bodyLarge)
                s.note?.let { hint(it) }
            }
            trailing()
        }
    }
    hint("Reihenfolge beim Drehen der Krone. Die Uhrzeit kommt immer zuerst. Die Uhr kann die Liste nicht zurückmelden; " +
        "angezeigt wird, was diese App zuletzt gesendet hat (anfangs die Withings-Einstellung).")
    Text("Enthaltene Bildschirme", style = MaterialTheme.typography.titleSmall)
    draft.forEachIndexed { i, id ->
        row(Screens.byId(id)) {
            IconButton(onClick = { draft = draft.toMutableList().apply { add(i - 1, removeAt(i)) } }, enabled = !busy && i > 0) {
                Icon(Icons.Filled.KeyboardArrowUp, "nach oben") }
            IconButton(onClick = { draft = draft.toMutableList().apply { add(i + 1, removeAt(i)) } }, enabled = !busy && i < draft.lastIndex) {
                Icon(Icons.Filled.KeyboardArrowDown, "nach unten") }
            IconButton(onClick = { draft = draft - id }, enabled = !busy && draft.size > 1) { Icon(Icons.Filled.Close, "entfernen") }
        }
    }
    if (draft != saved) Row(horizontalArrangement = Arrangement.spacedBy(androidx.compose.ui.unit.Dp(8f))) {
        Button(enabled = !busy, onClick = {
            val send = draft
            scope.launch {
                busy = true
                err = try {
                    withContext(Dispatchers.IO) { wm.withWatch("Bildschirme") { it.setScreens(wm.prefs.keys!!.accountId, send) } }
                    wm.prefs.screens = send; onSaved(send); null
                } catch (e: Exception) { e.message }
                busy = false
            }
        }) { Text(if (busy) "Sende …" else "Auf der Uhr speichern") }
        TextButton(enabled = !busy, onClick = { draft = saved }) { Text("Verwerfen") }
    }
    val others = Screens.ALL.filter { it.id !in draft }
    if (others.isNotEmpty()) {
        Text("Weitere Bildschirme", style = MaterialTheme.typography.titleSmall)
        others.forEach { s -> row(s) { IconButton(onClick = { draft = draft + s.id }, enabled = !busy) { Icon(Icons.Filled.Add, "hinzufügen") } } }
    }
    if (draft != Screens.DEFAULT) TextButton(enabled = !busy, onClick = { draft = Screens.DEFAULT }) { Text("Withings-Standard") }
    err?.let { Text("Fehler: $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

