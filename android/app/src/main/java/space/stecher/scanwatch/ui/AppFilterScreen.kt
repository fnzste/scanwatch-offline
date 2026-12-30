package space.stecher.scanwatch.ui

import android.content.Intent
import android.graphics.drawable.Drawable
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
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
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.WatchManager

private data class AppEntry(val pkg: String, val label: String, val icon: Drawable?, val seen: Boolean)

/** Per-app notification filter, like the original app's app selection – kept on the phone only. */
@Composable
fun AppFilterScreen(wm: WatchManager, onBack: () -> Unit) {
    val ctx = LocalContext.current
    val prefs = wm.prefs
    var query by remember { mutableStateOf("") }
    var defaultOn by remember { mutableStateOf(prefs.notificationDefaultOn) }
    var version by remember { mutableIntStateOf(0) }            // bump to re-read toggles
    val apps by produceState<List<AppEntry>?>(null) {
        value = withContext(Dispatchers.IO) {
            val pm = ctx.packageManager
            val seen = prefs.notificationSeenApps
            val launcher = pm.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_LAUNCHER), 0)
                .map { it.activityInfo.packageName }
            (launcher + seen).distinct().filter { it != ctx.packageName }.mapNotNull { pkg ->
                runCatching {
                    val ai = pm.getApplicationInfo(pkg, 0)
                    AppEntry(pkg, pm.getApplicationLabel(ai).toString(), pm.getApplicationIcon(ai), pkg in seen)
                }.getOrNull()
            }.sortedWith(compareByDescending<AppEntry> { it.seen }.thenBy { it.label.lowercase() })
        }
    }
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.padding(start = 4.dp, end = 16.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onBack) { Icon(Icons.Filled.ArrowBack, "Zurück") }
            Text("Apps für Benachrichtigungen", style = MaterialTheme.typography.titleLarge)
        }
        Column(Modifier.padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth().clickable {
                defaultOn = !defaultOn; prefs.notificationDefaultOn = defaultOn; version++
            }, verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text("Neue Apps automatisch erlauben", style = MaterialTheme.typography.bodyLarge)
                    Text(if (defaultOn) "Alle Apps außer den ausgeschalteten" else "Nur die eingeschalteten Apps (wie in der Withings-App)",
                        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Switch(defaultOn, { defaultOn = it; prefs.notificationDefaultOn = it; version++ })
            }
            OutlinedTextField(query, { query = it }, Modifier.fillMaxWidth(), label = { Text("App suchen") }, singleLine = true)
        }
        val list = apps
        if (list == null) { Text("Lade Apps …", Modifier.padding(16.dp)); return@Column }
        val filtered = list.filter { query.isBlank() || it.label.contains(query, true) || it.pkg.contains(query, true) }
        LazyColumn(Modifier.fillMaxSize()) {
            var header: Boolean? = null
            items(filtered, key = { it.pkg }) { a ->
                if (header != a.seen) {
                    header = a.seen
                    Text(if (a.seen) "Haben Benachrichtigungen geschickt" else "Weitere Apps",
                        Modifier.padding(start = 16.dp, top = 16.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                val on = remember(version, a.pkg) { mutableStateOf(prefs.notificationAllowed(a.pkg)) }
                Row(Modifier.fillMaxWidth().clickable {
                    on.value = !on.value; prefs.setNotificationAllowed(a.pkg, on.value)
                }.padding(horizontal = 16.dp, vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    val bmp = remember(a.pkg) { runCatching { a.icon?.toBitmap(96, 96)?.asImageBitmap() }.getOrNull() }
                    if (bmp != null) Image(bmp, null, Modifier.size(36.dp)) else Spacer(Modifier.size(36.dp))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(a.label, style = MaterialTheme.typography.bodyLarge)
                        Text(a.pkg, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Switch(on.value, { on.value = it; prefs.setNotificationAllowed(a.pkg, it) })
                }
                HorizontalDivider(Modifier.padding(start = 66.dp), color = MaterialTheme.colorScheme.outlineVariant)
            }
        }
    }
}
