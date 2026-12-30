package space.stecher.scanwatch.ui

import androidx.compose.material.icons.filled.Share
import androidx.compose.foundation.layout.navigationBarsPadding
import android.Manifest
import androidx.activity.compose.BackHandler
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.ArrowBack
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Info
import androidx.compose.material.icons.filled.Lock
import androidx.compose.material.icons.filled.Notifications
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.KeyboardArrowRight
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.NavigationBarItemDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.TextButton
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import android.content.pm.PackageManager
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import space.stecher.scanwatch.data.Store
import space.stecher.scanwatch.data.AutoDetect
import space.stecher.scanwatch.data.HealthFeatures
import space.stecher.scanwatch.data.Screens
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.sync.SyncWorker
import space.stecher.scanwatch.wpp.Alarm
import space.stecher.scanwatch.wpp.Session
import space.stecher.scanwatch.wpp.UserProfile
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        SyncWorker.schedule(this)
        space.stecher.scanwatch.sync.WatchConnectionService.update(this)
        setContent { ScanWatchTheme { App() } }
    }
}

private val PERMS = arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT,
    Manifest.permission.POST_NOTIFICATIONS)
private val fmt = SimpleDateFormat(\"dd.MM. HH:mm\", Locale.GERMANY)
private fun time(utc: Long) = fmt.format(Date(utc * 1000))

/** Runs a watch action off the main thread and reports errors in the status line. */
private fun CoroutineScope.watchAction(onDone: () -> Unit = {}, block: suspend () -> Unit) = launch {
    try { withContext(Dispatchers.IO) { block() } } catch (_: Exception) { /* shown via status */ }
    onDone()
}

@Composable
private fun App() {
    val ctx = LocalContext.current
    val wm = remember { WatchManager.get(ctx) }
    var granted by remember {
        mutableStateOf(PERMS.take(2).all { ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED })
    }
    val req = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        granted = PERMS.take(2).all { r[it] == true || ContextCompat.checkSelfPermission(ctx, it) == PackageManager.PERMISSION_GRANTED }
    }
    LaunchedEffect(Unit) { if (!granted) req.launch(PERMS) }
    var tab by remember { mutableIntStateOf(0) }
    var refresh by remember { mutableIntStateOf(0) }
    var metric by remember { mutableStateOf<Metric?>(null) }
    var sleepOpen by remember { mutableStateOf(false) }
    var appFilterOpen by remember { mutableStateOf(false) }
    var deviceOpen by remember { mutableStateOf(false) }
    var focusEdit by remember { mutableStateOf(false) }
    var category by remember { mutableStateOf<HealthCategory?>(null) }
    var ecgOpen by remember { mutableStateOf<Long?>(null) }
    var workouts by remember { mutableStateOf<Long?>(null) }      // null = closed, 0 = list, else start of the training
    var syncing by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val status by wm.status.collectAsState()
    // pages on top of a tab, closed in this order by \"back\"
    val overlay = metric != null || sleepOpen || appFilterOpen || deviceOpen || focusEdit || category != null || ecgOpen != null || workouts != null
    BackHandler(enabled = overlay) {
        when {
            appFilterOpen -> appFilterOpen = false
            metric != null || sleepOpen || ecgOpen != null || workouts != null -> { metric = null; sleepOpen = false; ecgOpen = null; workouts = null }
            else -> { deviceOpen = false; focusEdit = false; category = null }
        }
    }
    val onNav: (HomeNav) -> Unit = { n ->
        when (n) {
            is HomeNav.Open -> metric = n.m
            HomeNav.Sleep -> sleepOpen = true
            is HomeNav.Ecg -> ecgOpen = n.utc
            HomeNav.Workouts -> workouts = 0L
            is HomeNav.Workout -> workouts = n.start
        }
    }

    Scaffold(containerColor = MaterialTheme.colorScheme.background, bottomBar = {
        if (!overlay) FloatingNav(tab) { tab = it }
    }) { pad ->
        Box(Modifier.padding(pad).fillMaxSize()) {
            if (!granted) {
                Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    PageTitle(\"Willkommen\")
                    Text(\"Die App braucht Bluetooth, um mit der Uhr zu sprechen. Daten verlassen das Handy nie.\")
                    Button(onClick = { req.launch(PERMS) }) { Text(\"Bluetooth erlauben\") }
                }
                return@Box
            }
            val m = metric
            when {
                m == Metric.TEMPERATURE -> TemperatureScreen(wm) { metric = null }
                m == Metric.HEART_RATE -> HeartRateScreen(wm) { metric = null }
                m == Metric.SPO2 -> Spo2Screen(wm) { metric = null }
                m?.isSum == true -> ActivityScreen(wm) { metric = null }
                m != null -> MetricDetail(wm, m) { metric = null }
                sleepOpen -> SleepDetail(wm, { sleepOpen = false }) { sleepOpen = false; metric = Metric.HEART_RATE }
                ecgOpen != null -> EcgScreen(wm, ecgOpen!!) { ecgOpen = null }
                workouts != null -> WorkoutsScreen(wm, workouts!!.takeIf { it != 0L }) { workouts = null }
                appFilterOpen -> AppFilterScreen(wm) { appFilterOpen = false }
                deviceOpen -> Column {
                    Row(Modifier.padding(start = 4.dp, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onClick = { deviceOpen = false }) { Icon(Icons.Filled.ArrowBack, \"Zur\u00fcck\") }
                    }
                    DeviceScreen(wm, status, onOpenAppFilter = { appFilterOpen = true })
                }
                focusEdit -> FocusEditor(wm) { focusEdit = false; refresh++ }
                category != null -> CategoryScreen(category!!, rememberHomeData(wm, refresh), wm.prefs.stepGoal, { category = null }, onNav)
                tab == 0 -> HomeScreen(wm, refresh, syncing = syncing, onNav = onNav, onCategory = { category = it },
                    onDevice = { deviceOpen = true }, onEditFocus = { focusEdit = true }, onSync = {
                        syncing = true; scope.watchAction({ syncing = false; refresh++ }) { wm.sync() }
                    })
                tab == 1 -> Measurements(wm, refresh)
                else -> ShareScreen(wm)
            }
        }
    }
}

/** Floating bottom bar like the Withings app (Home | Erreichen | Teilen), with our tabs. */
@Composable
private fun FloatingNav(tab: Int, onTab: (Int) -> Unit) {
    Box(Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 20.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
        Surface(shape = androidx.compose.foundation.shape.RoundedCornerShape(32.dp), color = MaterialTheme.colorScheme.surfaceContainerHigh,
            shadowElevation = 6.dp) {
            Row(Modifier.padding(6.dp)) {
                listOf(\"Home\", \"Messungen\", \"Teilen\").forEachIndexed { i, l ->
                    val sel = tab == i
                    Column(Modifier.clip(androidx.compose.foundation.shape.RoundedCornerShape(26.dp))
                        .background(if (sel) MaterialTheme.colorScheme.secondaryContainer else androidx.compose.ui.graphics.Color.Transparent)
                        .clickable { onTab(i) }.padding(horizontal = 26.dp, vertical = 8.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                        when (i) {
                            0 -> Icon(Icons.Filled.Home, null, Modifier.size(24.dp))
                            1 -> GlyphIcon(Glyph.ECG, LocalContentColor.current, 24.dp)
                            else -> Icon(Icons.Filled.Share, null, Modifier.size(24.dp))
                        }
                        Text(l, style = MaterialTheme.typography.labelMedium)
                    }
                }
            }
        }
    }
}

/** \"Teilen\": everything that takes data off the watch app \u2013 all local, nothing goes to a server. */
@Composable
private fun ShareScreen(wm: WatchManager) {
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PageTitle(\"Teilen\")
        PageTitle(\"Teilen\", \"Deine Daten bleiben auf dem Handy\")
        SectionCard(\"Datensicherung\") {
            Column(Modifier.padding(horizontal = 16.dp, vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) { BackupCard(wm) {} }
        }
        SectionCard(\"Geplant\") {
            Text(\"\u2022 Export nach Health Connect (Puls, HRV, SpO2, Atemfrequenz, Temperatur, Schritte, Schlaf)\\n\u2022 Export als CSV/JSON\",
                Modifier.padding(horizontal = 16.dp, vertical = 8.dp), style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        Spacer(Modifier.height(16.dp))
    }
}

private val TYPES = mapOf(54 to \"SpO2\", 11 to \"Puls\", 130 to \"EKG-Code\", 89 to \"Typ 89\")

@Composable
private fun Measurements(wm: WatchManager, refresh: Int) {
    var openEcg by remember { mutableStateOf<Store.Measurement?>(null) }
    val list = remember(refresh) { wm.store.measurements() }
    BackHandler(enabled = openEcg != null) { openEcg = null }
    openEcg?.let { EcgScreen(wm, it.utc) { openEcg = null }; return }
    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp)) {
        PageTitle(\"Messungen\", \"EKG und SpO2 von der Uhr\")
        if (list.isEmpty()) SectionCard {
            Text(\"Noch keine Einzelmessungen. SpO2 oder EKG an der Uhr messen und synchronisieren.\", Modifier.padding(16.dp))
        } else SectionCard {
            list.forEachIndexed { i, m ->
                if (i > 0) HorizontalDivider(Modifier.padding(start = 72.dp), color = MaterialTheme.colorScheme.outlineVariant)
                val isEcg = m.hasEcg
                val cat = if (isEcg) HealthCategory.HEART else HealthCategory.RESPIRATORY
                Row(Modifier.fillMaxWidth().clickable(enabled = isEcg) { openEcg = m }.padding(horizontal = 16.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    GlyphBadge(if (isEcg) Glyph.ECG else Glyph.DROP, categoryColors(cat))
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(if (isEcg) \"EKG\" else if (54 in m.values) \"Sauerstoffs\u00e4ttigung\" else \"Messung\",
                            style = MaterialTheme.typography.titleSmall)
                        Text(time(m.utc) + if (isEcg) \" \u00b7 \" + space.stecher.scanwatch.data.EcgStatus.of(m.values[130]?.toInt()).title else \"\",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    val (v, u) = when {
                        isEcg && 11 in m.values -> \"%.0f\".format(m.values[11]) to \"bpm\"
                        54 in m.values -> \"%.0f\".format(m.values[54]) to \"%\"
                        else -> \"\u2013\" to \"\"
                    }
                    Text(v, style = MaterialTheme.typography.headlineMedium)
                    Spacer(Modifier.width(4.dp))
                    Text(u, style = MaterialTheme.typography.labelLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (isEcg) Icon(Icons.Filled.KeyboardArrowRight, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        Spacer(Modifier.height(16.dp))
    }
}

@Composable
private fun DeviceScreen(wm: WatchManager, status: String, onOpenAppFilter: () -> Unit = {}) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var keysSet by remember { mutableStateOf(wm.prefs.keys != null) }
    var alarms by remember { mutableStateOf<List<Alarm>?>(null) }
    var lang by remember { mutableStateOf<String?>(null) }
    var shortcut by remember { mutableStateOf<Int?>(null) }
    val log by wm.log.collectAsState()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            withContext(Dispatchers.IO) {
                ctx.contentResolver.openInputStream(uri)?.bufferedReader()?.readText()?.let { wm.importKeys(it) }
            }
            keysSet = wm.prefs.keys != null
        }
    }

    Column(Modifier.verticalScroll(rememberScrollState()).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        PageTitle(\"Ger\u00e4t\")
        // Device header
        Surface(Modifier.fillMaxWidth(), shape = MaterialTheme.shapes.large, color = MaterialTheme.colorScheme.surface) {
            Row(Modifier.padding(20.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(64.dp).clip(CircleShape).background(MaterialTheme.colorScheme.surfaceVariant),
                    contentAlignment = Alignment.Center) { GlyphIcon(Glyph.WATCH, MaterialTheme.colorScheme.onSurface, 36.dp) }
                Spacer(Modifier.width(16.dp))
                Column {
                    Text(\"ScanWatch 2\", style = MaterialTheme.typography.titleLarge)
                    Text(wm.prefs.keys?.mac?.uppercase() ?: \"nicht gekoppelt\", style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                    Text(status, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    if (wm.prefs.firmware > 0) Text(\"Software-Version ${wm.prefs.firmware}\", style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
        if (keysSet) {
            val battery = remember(status, log.size) {
                space.stecher.scanwatch.data.Battery.analyze(wm.store.batteryReadings(System.currentTimeMillis() / 1000 - 60 * 86400L))
            }
            BatteryCard(battery)
        }
        if (keysSet) SectionCard(\"Uhr\") {
            ExpandableRow(\"Wecker\", alarms?.let { l -> if (l.isEmpty()) \"keine\" else l.joinToString { describe(it) } } ?: \"antippen zum Laden\",
                icon = Icons.Filled.Notifications) {
                LaunchedEffect(Unit) { if (alarms == null) scope.watchAction { alarms = wm.withWatch(\"Wecker lesen\") { it.getAlarms() } } }
                alarms?.let { list ->
                    list.forEach { a ->
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Text(describe(a), Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
                            TextButton(onClick = { scope.watchAction {
                                val rest = list - a
                                wm.withWatch(\"Wecker l\u00f6schen\") { it.setAlarms(rest); alarms = it.getAlarms() } } }) { Text(\"L\u00f6schen\") }
                        }
                    }
                    AlarmForm { a -> scope.watchAction {
                        val rest = list.filterNot { it.hour == a.hour && it.minute == a.minute }
                        wm.withWatch(\"Wecker setzen\") { it.setAlarms(rest + a); alarms = it.getAlarms() } } }
                } ?: Text(\"Lade von der Uhr \u2026\", style = MaterialTheme.typography.bodySmall)
            }
            ExpandableRow(\"Benachrichtigungen\", if (wm.prefs.notificationsEnabled) \"an\" else \"aus\", icon = Icons.Filled.Notifications) {
                NotificationSettings(wm, onOpenAppFilter)
            }
            ExpandableRow(\"Schrittziel\", \"%,d Schritte\".format(Locale.GERMANY, wm.prefs.stepGoal), glyph = Glyph.STEPS,
                cat = HealthCategory.ACTIVITY) {
                StepGoalSettings(wm)
            }
            var workoutMenu by remember { mutableStateOf<Session.WorkoutMenu?>(null) }
            ExpandableRow(\"Uhren-Aktivit\u00e4tenmen\u00fc\", workoutMenuSummary(workoutMenu), glyph = Glyph.STEPS, cat = HealthCategory.ACTIVITY) {
                WorkoutMenuSettings(wm, workoutMenu) { workoutMenu = it }
            }
            var autoDetect by remember { mutableStateOf(wm.prefs.autoDetect) }
            ExpandableRow(\"Automatische Aktivit\u00e4tserkennung\", autoDetectSummary(autoDetect), glyph = Glyph.STEPS, cat = HealthCategory.ACTIVITY) {
                AutoDetectSettings(autoDetect) { autoDetect = it; wm.prefs.autoDetect = it }
            }
            var reminder by remember { mutableStateOf<Reminder?>(null) }
            ExpandableRow(\"Aktivit\u00e4tserinnerung\", reminderSummary(reminder), glyph = Glyph.STEPS, cat = HealthCategory.ACTIVITY) {
                ActivityReminderSettings(wm, reminder) { reminder = it }
            }
            ExpandableRow(\"Sprache der Uhr\", lang ?: \"de, en, fr, es, it\", icon = Icons.Filled.Settings) {
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(\"de\", \"en\", \"fr\", \"es\", \"it\").forEach { l ->
                        FilterChip(selected = lang == l, label = { Text(l) }, onClick = {
                            scope.watchAction { wm.withWatch(\"Sprache\") { s -> s.setLocale(l); lang = s.getLocale() } }
                        })
                    }
                }
            }
            var screens by remember { mutableStateOf(wm.prefs.screens) }
            ExpandableRow(\"Bildschirme der Uhr\", screens.joinToString(\", \") { Screens.byId(it).name }, icon = Icons.Filled.Settings) {
                WatchScreensSettings(wm, screens) { screens = it }
            }
            ExpandableRow(\"Zeiger einstellen\", \"Stunden-, Minuten- und Aktivit\u00e4tszeiger ausrichten\", icon = Icons.Filled.Settings) {
                HandCalibration(wm)
            }
            ExpandableRow(\"Anzeige & Tragen\", \"Quicklook, Helligkeit, Uhrzeiger, Handgelenk\", icon = Icons.Filled.Settings) {
                DisplaySettings(wm)
            }
            ExpandableRow(\"Krone lang dr\u00fccken\", shortcut?.let { v -> SHORTCUTS.firstOrNull { it.first == v }?.second ?: \"Aktion $v\" }
                ?: \"antippen zum Laden\", icon = Icons.Filled.PlayArrow) {
                LaunchedEffect(Unit) { if (shortcut == null) scope.watchAction { shortcut = wm.withWatch(\"Kurzbefehl lesen\") { it.getShortcut() } } }
                Text(\"Die App kann keine Messung auf der Uhr starten \u2013 die Uhr erlaubt das nicht. \" +
                    \"Mit diesem Kurzbefehl startest du EKG oder SpO2 direkt durch langes Dr\u00fccken der Krone.\",
                    style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SHORTCUTS.forEach { (v, label) ->
                        FilterChip(selected = shortcut == v, label = { Text(label) }, onClick = {
                            scope.watchAction { wm.withWatch(\"Kurzbefehl\") { s -> s.setShortcut(v); shortcut = s.getShortcut() } }
                        })
                    }
                }
            }
            var health by remember { mutableStateOf(wm.prefs.health) }
            ExpandableRow(\"Gesundheitsfunktionen\", healthSummary(health), Glyph.HEART, HealthCategory.HEART) {
                HealthSettings(wm, health) { health = it }
            }
            var fastHb by remember { mutableStateOf(wm.prefs.fastHeartbeat) }
            ExpandableRow(\"Erweiterte Datenerfassung\", extendedSummary(health, fastHb), icon = Icons.Filled.Settings, divider = false) {
                ExtendedCapture(wm, health, fastHb, { health = it }) { fastHb = it; wm.prefs.fastHeartbeat = it }
            }
        }
        SectionCard(\"App\") {
            ExpandableRow(\"Datensicherung\", wm.backups.folderLabel()?.let { \"Ordner: $it\" } ?: \"kein Ordner gew\u00e4hlt\", icon = Icons.Filled.Refresh) {
                BackupCard(wm) { keysSet = wm.prefs.keys != null }
            }
            ExpandableRow(\"Kopplung\", wm.prefs.keys?.let { \"gekoppelt\" } ?: \"nicht gekoppelt\", icon = Icons.Filled.Lock, initiallyOpen = !keysSet) {
                OutlinedButton(onClick = { pick.launch(arrayOf(\"application/json\", \"*/*\")) }) { Text(\"Schl\u00fcssel importieren\") }
                if (!keysSet) PairForm(wm) { keysSet = wm.prefs.keys != null }
                if (keysSet) {
                    var bond by remember { mutableStateOf(wm.bondState()) }
                    Text(\"Bluetooth-Bonding: \" + when (bond) {
                        android.bluetooth.BluetoothDevice.BOND_BONDED -> \"gebondet (Kanal 4)\"
                        android.bluetooth.BluetoothDevice.BOND_BONDING -> \"l\u00e4uft \u2026\"
                        else -> \"nicht gebondet (Kanal 3)\" }, style = MaterialTheme.typography.bodySmall)
                    if (bond != android.bluetooth.BluetoothDevice.BOND_BONDED) {
                        Text(\"Die Uhr zeigt gleich einen Code. Diesen im Android-Dialog \u201eMit ScanWatch koppeln?\u201c eingeben und mit OK best\u00e4tigen.\",
                            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                        OutlinedButton(onClick = { scope.watchAction({ bond = wm.bondState() }) { wm.bond() } }) { Text(\"Bonding starten\") }
                    }
                }
            }
            ExpandableRow(\"Protokoll\", \"letzte Verbindungen\", icon = Icons.Filled.Info, divider = false) {
                log.takeLast(30).reversed().forEach { Text(it, style = MaterialTheme.typography.labelSmall) }
            }
        }
        val version = remember { ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName ?: \"?\" }
        Text(\"ScanWatch Offline $version\\nKeine Internetverbindung \u00b7 alle Daten bleiben auf diesem Handy\",
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 16.dp))
    }
}

/** Settings of the Withings device page \"Anzeigeoptionen\" / \"Aktivit\u00e4t\" / EKG wrist, loaded in one connection. */
private class DisplayState(val quicklook: Boolean?, val moveHands: Boolean?, val alwaysOn: Boolean?, val lum: Pair<Int, Int>?, val wear: Int?)

@Composable
private fun DisplaySettings(wm: WatchManager) {
    val scope = rememberCoroutineScope()
    var st by remember { mutableStateOf<DisplayState?>(null) }
    var err by remember { mutableStateOf<String?>(null) }
    fun reload() = scope.launch {
        err = null
        st = try { withContext(Dispatchers.IO) { wm.withWatch(\"Einstellungen lesen\") { s ->
            DisplayState(runCatching { s.getQuicklook() }.getOrNull(), runCatching { s.getMoveHands() }.getOrNull(),
                runCatching { s.getWorkoutAlwaysOn() }.getOrNull(), runCatching { s.getLuminosity() }.getOrNull(),
                runCatching { s.getWearPosition() }.getOrNull())
        } } } catch (e: Exception) { err = e.message; null }
    }
    LaunchedEffect(Unit) { if (st == null) reload() }
    fun apply(label: String, block: suspend (space.stecher.scanwatch.wpp.Session) -> Unit) = scope.launch {
        err = try { withContext(Dispatchers.IO) { wm.withWatch(label) { block(it) } }; null } catch (e: Exception) { e.message }
        reload()
    }
    val s = st
    if (s == null) { Text(err?.let { \"Fehler: $it\" } ?: \"lese Einstellungen \u2026\", style = MaterialTheme.typography.bodySmall); return }
    @Composable fun toggle(title: String, desc: String, value: Boolean?, set: suspend (space.stecher.scanwatch.wpp.Session, Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            if (value == null) Text(\"\u2013\") else androidx.compose.material3.Switch(value, { v -> apply(title) { set(it, v) } })
        }
    }
    toggle(\"Quicklook\", \"Bildschirm durch Anheben des Handgelenks aufwecken\", s.quicklook) { x, v -> x.setQuicklook(v) }
    toggle(\"Uhrzeiger auf 10:10\", \"Beim Dr\u00fccken der Krone springen die Zeiger zur Seite, damit das Display frei ist\", s.moveHands) { x, v -> x.setMoveHands(v) }
    toggle(\"Display bleibt bei Aktivit\u00e4t an\", \"W\u00e4hrend eines Trainings \u2013 kostet Akku\", s.alwaysOn) { x, v -> x.setWorkoutAlwaysOn(v) }
    s.lum?.let { (mode, level) ->
        toggle(\"Automatische Helligkeit\", \"Helligkeit an das Umgebungslicht anpassen\", mode != 0) { x, v -> x.setLuminosity(if (v) 1 else 0, level) }
        Text(\"Helligkeit: $level %\", style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(25, 50, 75, 100).forEach { l ->
                FilterChip(selected = level == l, label = { Text(\"$l %\") }, onClick = { apply(\"Helligkeit\") { it.setLuminosity(mode, l) } })
            }
        }
    }
    Text(\"EKG: getragen am\", style = MaterialTheme.typography.bodyLarge)
    Text(\"N\u00f6tig, damit die EKG-Kurve richtig herum angezeigt wird.\" + if (s.wear == 0) \" Noch nicht festgelegt.\" else \"\", style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(2 to \"Links\", 3 to \"Rechts\").forEach { (v, l) ->
            FilterChip(selected = s.wear == v, label = { Text(l) }, onClick = { apply(\"Handgelenk\") { it.setWearPosition(v) } })
        }
    }
    err?.let { Text(\"Fehler: $it\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

private fun extendedSummary(h: HealthFeatures, fast: Boolean): String {
    val on = listOfNotNull(\"Atmungs-Scan jede Nacht\".takeIf { h.respiratoryScan == HealthFeatures.RespiratoryScan.ALWAYS },
        \"SpO2 im Schlaf\".takeIf { h.spo2Sleep }, \"Verbindungscheck 2 min\".takeIf { fast })
    return if (on.isEmpty()) \"Aus \u2013 sparsam\" else \"An: \" + on.joinToString(\", \")
}

/**
 * \"Erweiterte Datenerfassung\": the measurements that cost noticeable battery, for when more detailed data is needed.
 * Off = the battery-saving defaults (planned respiratory scan, SpO2 on demand, connection check every 10 min).
 */
@Composable
private fun ExtendedCapture(wm: WatchManager, h: HealthFeatures, fast: Boolean, onHealth: (HealthFeatures) -> Unit, onFast: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    fun apply(n: HealthFeatures) = scope.launch {
        busy = true
        err = try { withContext(Dispatchers.IO) { wm.applyHealth(n) }; onHealth(wm.prefs.health); null } catch (e: Exception) { e.message }
        busy = false
    }
    @Composable fun row(title: String, desc: String, value: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = MaterialTheme.typography.bodyLarge)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            androidx.compose.material3.Switch(value, set, enabled = !busy)
        }
    }
    Text(\"Genauere Daten auf Kosten der Akkulaufzeit. Alles aus ist der sparsame Standard. Mit allen drei eingeschaltet \" +
        \"hielt deine Uhr nur etwa 7 Tage (rund 14 % pro Tag, gemessen 6.\u201310.11.).\",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    row(\"Atmungs-Scan jede Nacht\", \"Bewertet jede Nacht die Atemqualit\u00e4t (Atemaussetzer, Atemfrequenz, dichte Puls- und HRV-Werte). \" +
        \"Die LED leuchtet die ganze Nacht \u2013 der gr\u00f6\u00dfte Akkuverbraucher. Aus = automatisch etwa alle ${HealthFeatures.SCAN_INTERVAL_DAYS} Tage.\",
        h.respiratoryScan == HealthFeatures.RespiratoryScan.ALWAYS) {
        apply(h.copy(respiratoryScan = if (it) HealthFeatures.RespiratoryScan.ALWAYS else HealthFeatures.RespiratoryScan.AUTO))
    }
    row(\"SpO2 im Schlaf\", \"Misst die Sauerstoffs\u00e4ttigung alle 30 Minuten im Schlaf (gut 25 Messungen pro Nacht). Kostet merklich Akku.\",
        h.spo2Sleep) { apply(h.copy(spo2Sleep = it)) }
    row(\"Verbindungscheck alle 2 Minuten\", \"Statt alle 10 Minuten. Eine abgerissene Verbindung wird schneller erkannt und der Akkustand \" +
        \"\u00f6fter gespeichert; kostet etwas Akku an Uhr und Handy. Wirkt ab der n\u00e4chsten Verbindung.\", fast, onFast)
    err?.let { Text(\"Fehler: $it\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

private fun healthSummary(h: HealthFeatures) = \"SpO2 ${h.spo2Label} \u00b7 Atmungs-Scan ${h.respiratoryScan.label} \u00b7 \" +
    \"VHF ${if (h.afibMonitoring) \"an\" else \"aus\"} \u00b7 Ruhepuls ${if (h.restingHrAlerts) \"an\" else \"aus\"}\"

/** Health settings like the Withings device page: SpO2, respiratory scan, AFib signs, high/low resting HR. */
@Composable
private fun HealthSettings(wm: WatchManager, h: HealthFeatures, onChange: (HealthFeatures) -> Unit) {
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var err by remember { mutableStateOf<String?>(null) }
    fun apply(n: HealthFeatures) = scope.launch {
        busy = true
        err = try { withContext(Dispatchers.IO) { wm.applyHealth(n) }; onChange(n); null } catch (e: Exception) { e.message }
        busy = false
    }
    @Composable fun hint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    @Composable fun switchRow(title: String, desc: String, value: Boolean, set: (Boolean) -> Unit) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) { Text(title, style = MaterialTheme.typography.bodyLarge); hint(desc) }
            androidx.compose.material3.Switch(value, set, enabled = !busy)
        }
    }

    Text(\"Sauerstoffs\u00e4ttigung\", style = MaterialTheme.typography.bodyLarge)
    hint(if (h.spo2Sleep) \"Bei Bedarf und zus\u00e4tzlich alle 30 Minuten im Schlaf (eingeschaltet unter \u201eErweiterte Datenerfassung\u201c).\"
        else \"Bei Bedarf: Du startest die Messung an der Uhr. Automatische Messungen im Schlaf gibt es unter \u201eErweiterte Datenerfassung\u201c.\")

    Text(\"Atmungs-Scan\", style = MaterialTheme.typography.bodyLarge)
    hint(h.respiratoryScan.description + \" Braucht mindestens 10 % Akku.\")
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(HealthFeatures.RespiratoryScan.OFF, HealthFeatures.RespiratoryScan.AUTO).forEach { m ->
            FilterChip(selected = h.respiratoryScan == m, enabled = !busy, label = { Text(m.label.replaceFirstChar { it.uppercase() }) },
                onClick = { if (h.respiratoryScan != m) apply(h.copy(respiratoryScan = m)) })
        }
        if (h.respiratoryScan == HealthFeatures.RespiratoryScan.ALWAYS)
            FilterChip(selected = true, enabled = false, label = { Text(\"Jede Nacht\") }, onClick = {})
    }
    if (h.respiratoryScan == HealthFeatures.RespiratoryScan.AUTO) h.scanNight?.let { night ->
        val today = space.stecher.scanwatch.data.Days.start(0, System.currentTimeMillis() / 1000)
        Text(\"N\u00e4chster Scan: \" + (if (night == today) \"heute Nacht\" else \"Nacht auf \" +
            java.text.SimpleDateFormat(\"EE, d. MMM\", Locale.GERMANY).format(java.util.Date(space.stecher.scanwatch.data.Days.next(night) * 1000))),
            style = MaterialTheme.typography.bodyMedium)
        Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            if (night != today) OutlinedButton(onClick = { apply(h.copy(scanNight = today)) }, enabled = !busy) { Text(\"Heute Nacht scannen\") }
            OutlinedButton(onClick = { apply(h.copy(scanNight = space.stecher.scanwatch.data.Days.start(HealthFeatures.SCAN_INTERVAL_DAYS, night))) },
                enabled = !busy) { Text(\"\u00dcberspringen\") }
        }
    }

    switchRow(\"Zeichen von VHF\", \"Die Uhr \u00fcberwacht den Herzrhythmus im Hintergrund und meldet Hinweise auf Vorhofflimmern.\",
        h.afibMonitoring) { apply(h.copy(afibMonitoring = it)) }

    switchRow(\"Hoher/Niedriger Ruhepuls\", \"Die Uhr benachrichtigt dich, wenn dein Ruhepuls \u00fcber oder unter den Grenzwerten liegt.\",
        h.restingHrAlerts) { apply(h.copy(restingHrAlerts = it)) }
    if (h.restingHrAlerts) {
        @Composable fun limit(label: String, value: Int, range: IntRange, set: (Int) -> HealthFeatures) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { apply(set((value - 5).coerceIn(range))) }, enabled = !busy && value > range.first) { Text(\"\u22125\") }
                Text(\"$value bpm\", Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = { apply(set((value + 5).coerceIn(range))) }, enabled = !busy && value < range.last) { Text(\"+5\") }
            }
        }
        limit(\"Obergrenze\", h.restingHrHigh, HealthFeatures.HIGH_RANGE) { h.copy(restingHrHigh = it) }
        limit(\"Untergrenze\", h.restingHrLow, HealthFeatures.LOW_RANGE) { h.copy(restingHrLow = it) }
        if (h.restingHrHigh != HealthFeatures.DEFAULT_HIGH || h.restingHrLow != HealthFeatures.DEFAULT_LOW)
            TextButton(onClick = { apply(h.copy(restingHrHigh = HealthFeatures.DEFAULT_HIGH, restingHrLow = HealthFeatures.DEFAULT_LOW)) }, enabled = !busy) {
                Text(\"Standard (${HealthFeatures.DEFAULT_HIGH} / ${HealthFeatures.DEFAULT_LOW} bpm)\")
            }
    }
    hint(\"EKG und SpO2-Messungen auf der Uhr bleiben immer freigeschaltet.\")
    OutlinedButton(onClick = { apply(h) }, enabled = !busy) { Text(if (busy) \"Sende \u2026\" else \"Erneut an die Uhr senden\") }
    err?.let { Text(\"Fehler: $it\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

/** Activity reminder: LocalNotification id 4 (Withings switch) + InactivityCfg window (watch only, not in the Withings app). */
private data class Reminder(val on: Boolean, val fromHour: Int, val fromMinute: Int, val toHour: Int, val toMinute: Int, val days: Int)

private fun dayText(days: Int) = when (days and 0x7F) {
    0x7F -> \"t\u00e4glich\"; Alarm.WEEKDAYS -> \"Mo\u2013Fr\"; Alarm.WEEKEND -> \"Sa+So\"; 0 -> \"an keinem Tag\"
    else -> WEEK_ORDER.filter { days and (1 shl it) != 0 }.joinToString(\", \") { DAY_NAMES[it] }
}
/** Bit 0 = Sunday (like Alarm.wday); shown Monday first. */
private val DAY_NAMES = listOf(\"So\", \"Mo\", \"Di\", \"Mi\", \"Do\", \"Fr\", \"Sa\")
private val WEEK_ORDER = listOf(1, 2, 3, 4, 5, 6, 0)

private fun reminderSummary(r: Reminder?) = when {
    r == null -> \"Vibration bei langem Sitzen\"
    !r.on -> \"Aus\"
    else -> \"An \u00b7 %d:%02d\u2013%d:%02d Uhr \u00b7 %s\".format(r.fromHour, r.fromMinute, r.toHour, r.toMinute, dayText(r.days))
}

@Composable
private fun ActivityReminderSettings(wm: WatchManager, r: Reminder?, onChange: (Reminder?) -> Unit) {
    val scope = rememberCoroutineScope()
    var err by remember { mutableStateOf<String?>(null) }
    var busy by remember { mutableStateOf(false) }
    fun run(label: String, block: suspend (space.stecher.scanwatch.wpp.Session) -> Unit) = scope.launch {
        busy = true
        err = try {
            withContext(Dispatchers.IO) { wm.withWatch(label) { s ->
                block(s)
                val on = s.getLocalNotifications()[REMINDER_ID] == 1
                val c = s.getInactivity()
                onChange(Reminder(on, c?.int(\"fromHour\") ?: 9, c?.int(\"fromMinute\") ?: 0, c?.int(\"toHour\") ?: 20,
                    c?.int(\"toMinute\") ?: 0, c?.int(\"wday\") ?: 0x7F))
            } }; null
        } catch (e: Exception) { e.message }
        busy = false
    }
    LaunchedEffect(Unit) { if (r == null) run(\"Erinnerung lesen\") {} }
    if (r == null) { Text(err?.let { \"Fehler: $it\" } ?: \"lese Einstellungen \u2026\", style = MaterialTheme.typography.bodySmall); return }
    fun window(n: Reminder) = run(\"Erinnerungszeitraum\") { it.setInactivity(n.fromHour, n.fromMinute, n.toHour, n.toMinute, n.days) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(\"Aktivit\u00e4tserinnerung\", style = MaterialTheme.typography.bodyLarge)
            Text(\"Die Uhr vibriert, wenn sie l\u00e4ngere Zeit ohne Bewegung erkennt, damit du aktiv bleibst.\",
                style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        androidx.compose.material3.Switch(r.on, { v -> run(\"Aktivit\u00e4tserinnerung\") { it.setLocalNotification(REMINDER_ID, v) } }, enabled = !busy)
    }
    if (r.on) {
        Text(\"Aktiv zwischen\", style = MaterialTheme.typography.bodyLarge)
        Text(\"Nur in diesem Zeitraum erinnert die Uhr. Diese Einstellung gibt es in der Withings-App nicht.\",
            style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        @Composable fun hour(label: String, h: Int, min: Int, max: Int, set: (Int) -> Reminder) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
                OutlinedButton(onClick = { window(set(h - 1)) }, enabled = !busy && h > min) { Text(\"\u22121 h\") }
                Text(\"%d:00\".format(h), Modifier.padding(horizontal = 10.dp), style = MaterialTheme.typography.bodyLarge)
                OutlinedButton(onClick = { window(set(h + 1)) }, enabled = !busy && h < max) { Text(\"+1 h\") }
            }
        }
        hour(\"Von\", r.fromHour, 0, r.toHour - 1) { r.copy(fromHour = it, fromMinute = 0) }
        hour(\"Bis\", r.toHour, r.fromHour + 1, 23) { r.copy(toHour = it, toMinute = 0) }
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            WEEK_ORDER.forEach { i ->
                FilterChip(selected = r.days and (1 shl i) != 0, enabled = !busy, label = { Text(DAY_NAMES[i]) },
                    onClick = { window(r.copy(days = r.days xor (1 shl i))) })
            }
        }
    }
    err?.let { Text(\"Fehler: $it\", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.error) }
}

private const val REMINDER_ID = 4L

private fun autoDetectSummary(s: AutoDetect.Settings) =
    if (!s.enabled || s.kinds.isEmpty()) \"Aus\" else \"An \u00b7 \" + AutoDetect.Kind.entries.filter { it in s.kinds }.joinToString(\", \") { it.label } + \" \u00b7 ab ${s.minMinutes} min\"

/** Settings for our own detection; works on the phone, nothing is sent to the watch. */
@Composable
private fun AutoDetectSettings(s: AutoDetect.Settings, onChange: (AutoDetect.Settings) -> Unit) {
    @Composable fun hint(t: String) = Text(t, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(\"Automatische Erkennung\", style = MaterialTheme.typography.bodyLarge)
            hint(\"Erkennt Trainings im Tagesverlauf und zeigt sie unter Aktivit\u00e4t an.\")
        }
        androidx.compose.material3.Switch(s.enabled, { onChange(s.copy(enabled = it)) })
    }
    if (!s.enabled) return
    Text(\"Erkennen\", style = MaterialTheme.typography.bodyLarge)
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        AutoDetect.Kind.entries.forEach { k ->
            FilterChip(selected = k in s.kinds, label = { Text(k.label) },
                onClick = { onChange(s.copy(kinds = if (k in s.kinds) s.kinds - k else s.kinds + k)) })
        }
    }
    Text(\"Mindestdauer\", style = MaterialTheme.typography.bodyLarge)
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(5, 10, 15, 30).forEach { m -> FilterChip(selected = s.minMinutes == m, label = { Text(\"$m min\") }, onClick = { onChange(s.copy(minMinutes = m)) }) }
    }
    hint(\"Eigene Regeln, weil die Withings-App daf\u00fcr ein Modell vom Withings-Server l\u00e4dt: Gehen ab ${AutoDetect.WALK_CADENCE.toInt()} Schritten/min, \" +
        \"Laufen ab ${AutoDetect.RUN_CADENCE.toInt()} Schritten/min, sonstiges Training ab ${AutoDetect.OTHER_MET.toInt()} MET ohne Schritte \" +
        \"(z. B. Radfahren). Pausen bis 2 min werden \u00fcberbr\u00fcckt. Gilt auch r\u00fcckwirkend f\u00fcr alle gespeicherten Daten.\")
}

/** Long-press actions of the crown (values from the Withings app, see Session.setShortcut). */
private val SHORTCUTS = listOf(1 to \"EKG\", 2 to \"SpO2\", 5 to \"Atem\u00fcbung\", 6 to \"Stoppuhr\", 7 to \"Timer\",
    8 to \"Nicht st\u00f6ren\", 9 to \"Quicklook\")

@Composable
private fun StepGoalSettings(wm: WatchManager) {
    val scope = rememberCoroutineScope()
    var goal by remember { mutableStateOf(wm.prefs.stepGoal.toString()) }
    var msg by remember { mutableStateOf<String?>(null) }
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        listOf(5_000, 7_500, 8_000, 10_000, 12_500, 15_000).forEach { v ->
            FilterChip(selected = goal == v.toString(), label = { Text(\"%,d\".format(Locale.GERMANY, v)) }, onClick = { goal = v.toString() })
        }
    }
    OutlinedTextField(goal, { goal = it.filter(Char::isDigit).take(6) }, label = { Text(\"Schritte pro Tag\") },
        modifier = Modifier.width(200.dp), singleLine = true)
    Button(enabled = (goal.toIntOrNull() ?: 0) in 1000..100_000, onClick = {
        val v = goal.toInt()
        scope.launch {
            msg = try {
                withContext(Dispatchers.IO) { wm.withWatch(\"Schrittziel\") { it.setStepGoal(v) } }
                wm.prefs.stepGoal = v
                \"Ziel auf der Uhr gespeichert\"
            } catch (e: Exception) { \"Fehler: ${e.message}\" }
        }
    }) { Text(\"An die Uhr senden\") }
    msg?.let { Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
}

/** Calls to the watch: switch plus the three optional permissions (state, number, contact name). */
@Composable
private fun CallSettings(wm: WatchManager, tick: Int) {
    val ctx = LocalContext.current
    val perms = arrayOf(android.Manifest.permission.READ_PHONE_STATE, android.Manifest.permission.READ_CALL_LOG,
        android.Manifest.permission.READ_CONTACTS)
    fun granted(p: String) = ctx.checkSelfPermission(p) == android.content.pm.PackageManager.PERMISSION_GRANTED
    var enabled by remember { mutableStateOf(wm.prefs.callsEnabled) }
    var refresh by remember { mutableIntStateOf(0) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { r ->
        refresh++
        if (r[android.Manifest.permission.READ_PHONE_STATE] != true) { enabled = false; wm.prefs.callsEnabled = false }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(\"Anrufe an die Uhr\", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.Switch(enabled, { v ->
            enabled = v; wm.prefs.callsEnabled = v
            if (v && perms.any { !granted(it) }) ask.launch(perms)
        })
    }
    Text(\"Eingehende Anrufe mit Name oder Nummer, danach \u201eVerpasster Anruf\u201c. Bei \u201eNicht st\u00f6ren\u201c bleibt die Uhr still. \" +
        \"Annehmen oder Ablehnen an der Uhr ist nicht m\u00f6glich.\",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    if (enabled) {
        val s = remember(tick, refresh) { perms.map { granted(it) } }
        fun line(ok: Boolean, text: String) = \"${if (ok) \"\u2713\" else \"\u2717\"} $text\"
        Text(line(s[0], \"Telefonstatus\"), style = MaterialTheme.typography.bodyMedium)
        Text(line(s[1], \"Nummer (Anrufliste)\"), style = MaterialTheme.typography.bodyMedium)
        Text(line(s[2], \"Namen (Kontakte)\"), style = MaterialTheme.typography.bodyMedium)
        if (s.any { !it }) OutlinedButton(onClick = { ask.launch(perms) }) { Text(\"Berechtigungen erteilen \u2026\") }
    }
}

@Composable
private fun NotificationSettings(wm: WatchManager, onOpenAppFilter: () -> Unit) {
    val ctx = LocalContext.current
    var enabled by remember { mutableStateOf(wm.prefs.notificationsEnabled) }
    var tick by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { kotlinx.coroutines.delay(2000); tick++ } }   // refresh live status
    val access = remember(tick) {
        androidx.core.app.NotificationManagerCompat.getEnabledListenerPackages(ctx).contains(ctx.packageName)
    }
    val connected = remember(tick) { wm.connected }
    val subscribed = remember(tick) { wm.ancs.watchSubscribed }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(\"An die Uhr senden\", Modifier.weight(1f), style = MaterialTheme.typography.bodyLarge)
        androidx.compose.material3.Switch(enabled, { v ->
            enabled = v; wm.prefs.notificationsEnabled = v
            space.stecher.scanwatch.sync.WatchConnectionService.update(ctx)
        })
    }
    Text(\"H\u00e4lt eine Dauerverbindung zur Uhr. Die Inhalte gehen nur an die Uhr, nie ins Internet.\",
        style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
    fun line(ok: Boolean, text: String) = \"${if (ok) \"\u2713\" else \"\u2717\"} $text\"
    OutlinedButton(onClick = onOpenAppFilter) {
        Text(\"Apps ausw\u00e4hlen\" + if (wm.prefs.notificationDefaultOn) \" (${wm.prefs.notificationMutedApps.size} aus)\"
            else \" (${wm.prefs.notificationAllowedApps.size} an)\")
    }
    Text(line(access, \"Zugriff auf Benachrichtigungen\"), style = MaterialTheme.typography.bodyMedium)
    if (!access) OutlinedButton(onClick = {
        ctx.startActivity(android.content.Intent(android.provider.Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS))
    }) { Text(\"Zugriff erlauben \u2026\") }
    Text(line(wm.bondState() == android.bluetooth.BluetoothDevice.BOND_BONDED, \"Uhr gebondet\"), style = MaterialTheme.typography.bodyMedium)
    Text(line(connected, \"Uhr verbunden\"), style = MaterialTheme.typography.bodyMedium)
    Text(line(subscribed, \"Uhr empf\u00e4ngt Benachrichtigungen\"), style = MaterialTheme.typography.bodyMedium)
    CallSettings(wm, tick)
    if (subscribed) OutlinedButton(onClick = {
        wm.ancs.post(\"scanwatch-test-${System.currentTimeMillis()}\", 4, \"space.stecher.scanwatch-msg\",
            \"ScanWatch Offline\", \"Test\", \"Benachrichtigungen funktionieren \ud83d\udc4b\")
    }) { Text(\"Test-Benachrichtigung senden\") }
    if (subscribed && wm.prefs.callsEnabled) {
        val scope = rememberCoroutineScope()
        OutlinedButton(onClick = {
            // Same path as a real call: ringing for 8 s, then not answered \u2192 missed call.
            scope.launch {
                val t = space.stecher.scanwatch.ancs.CallTracker()
                val r = space.stecher.scanwatch.ancs.CallReceiver
                r.apply(ctx, t.onState(space.stecher.scanwatch.ancs.CallTracker.State.RINGING, \"Test-Anruf\"))
                kotlinx.coroutines.delay(8000)
                r.apply(ctx, t.onState(space.stecher.scanwatch.ancs.CallTracker.State.IDLE, null))
            }
        }) { Text(\"Test-Anruf (8 s, dann verpasst)\") }
    }
}

@Composable
private fun BackupCard(wm: WatchManager, onRestored: () -> Unit) {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    val prefs = wm.prefs
    var folder by remember { mutableStateOf(wm.backups.folderLabel()) }
    var interval by remember { mutableIntStateOf(prefs.backupIntervalDays) }
    var keep by remember { mutableStateOf(prefs.backupKeep.toString()) }
    var withKeys by remember { mutableStateOf(prefs.backupIncludeKeys) }
    var lastBackup by remember { mutableStateOf(prefs.lastBackup) }
    var pendingRestore by remember { mutableStateOf<Pair<android.net.Uri, space.stecher.scanwatch.data.BackupManager.RestoreInfo>?>(null) }
    var message by remember { mutableStateOf<String?>(null) }

    val pickFolder = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocumentTree()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        val flags = android.content.Intent.FLAG_GRANT_READ_URI_PERMISSION or android.content.Intent.FLAG_GRANT_WRITE_URI_PERMISSION
        // Release a previously chosen folder so permissions do not pile up.
        prefs.backupTree?.let { old -> runCatching { ctx.contentResolver.releasePersistableUriPermission(android.net.Uri.parse(old), flags) } }
        ctx.contentResolver.takePersistableUriPermission(uri, flags)
        prefs.backupTree = uri.toString()
        folder = wm.backups.folderLabel()
    }
    val pickBackup = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        uri ?: return@rememberLauncherForActivityResult
        scope.launch {
            try { pendingRestore = uri to withContext(Dispatchers.IO) { wm.backups.inspect(uri) } }
            catch (e: Exception) { message = \"Kein g\u00fcltiges Backup: ${e.message}\" }
        }
    }

    run {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(\"Ordner: \" + (folder ?: \"nicht gew\u00e4hlt\"))
            Text(\"Letztes Backup: \" + if (lastBackup > 0) time(lastBackup / 1000) else \"noch keins\",
                style = MaterialTheme.typography.labelSmall)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = { pickFolder.launch(null) }) { Text(\"Ordner w\u00e4hlen\") }
                Button(enabled = folder != null, onClick = {
                    scope.launch {
                        message = try { \"Gespeichert: \" + withContext(Dispatchers.IO) { wm.backup() } }
                        catch (e: Exception) { \"Fehler: ${e.message}\" }
                        lastBackup = prefs.lastBackup
                    }
                }) { Text(\"Jetzt sichern\") }
            }
            Text(\"Automatisch\", style = MaterialTheme.typography.labelMedium)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                listOf(0 to \"aus\", 1 to \"t\u00e4glich\", 7 to \"w\u00f6chentlich\").forEach { (d, l) ->
                    FilterChip(selected = interval == d, enabled = folder != null || d == 0, label = { Text(l) }, onClick = {
                        interval = d; prefs.backupIntervalDays = d
                        space.stecher.scanwatch.sync.BackupWorker.schedule(ctx, d)
                    })
                }
            }
            OutlinedTextField(keep, { v -> keep = v.filter { it.isDigit() }.take(3)
                keep.toIntOrNull()?.takeIf { it > 0 }?.let { prefs.backupKeep = it } },
                label = { Text(\"Anzahl behalten\") }, modifier = Modifier.width(180.dp))
            Row(Modifier.fillMaxWidth().toggleable(value = withKeys, role = androidx.compose.ui.semantics.Role.Checkbox,
                onValueChange = { withKeys = it; prefs.backupIncludeKeys = it }),
                verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                Checkbox(withKeys, null)   // the whole row toggles
                Text(\"Kopplungsschl\u00fcssel mitsichern\")
            }
            if (withKeys) Text(\"Achtung: Wer die Backup-Datei hat, kann sich damit an deiner Uhr anmelden. \" +
                \"Ordner nicht mit anderen teilen.\", style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.error)
            OutlinedButton(onClick = { pickBackup.launch(arrayOf(\"application/zip\", \"application/octet-stream\", \"*/*\")) }) {
                Text(\"Backup importieren \u2026\")
            }
            message?.let { Text(it, style = MaterialTheme.typography.labelSmall) }
        }
    }

    pendingRestore?.let { (uri, info) ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { pendingRestore = null },
            title = { Text(\"Backup wiederherstellen?\") },
            text = { Text(\"Backup vom ${time(info.created / 1000)}. Alle Daten in der App werden durch das Backup ersetzt.\" +
                if (info.hadKeys) \" Die Kopplungsschl\u00fcssel werden ebenfalls \u00fcbernommen.\" else
                    \" Das Backup enth\u00e4lt keine Kopplungsschl\u00fcssel \u2013 die aktuelle Kopplung bleibt bestehen.\") },
            confirmButton = { Button(onClick = {
                pendingRestore = null
                scope.launch {
                    message = try { withContext(Dispatchers.IO) { wm.restore(uri) }; \"Wiederhergestellt.\" }
                    catch (e: Exception) { \"Fehler: ${e.message}\" }
                    interval = prefs.backupIntervalDays; keep = prefs.backupKeep.toString()
                    withKeys = prefs.backupIncludeKeys; lastBackup = prefs.lastBackup
                    space.stecher.scanwatch.sync.BackupWorker.schedule(ctx, interval)
                    onRestored()
                }
            }) { Text(\"Ersetzen\") } },
            dismissButton = { OutlinedButton(onClick = { pendingRestore = null }) { Text(\"Abbrechen\") } },
        )
    }
}

private fun describe(a: Alarm): String {
    val days = when (a.days) {
        0x7F -> \"t\u00e4glich\"; Alarm.WEEKDAYS -> \"Mo\u2013Fr\"; Alarm.WEEKEND -> \"Sa+So\"
        else -> listOf(\"So\", \"Mo\", \"Di\", \"Mi\", \"Do\", \"Fr\", \"Sa\").filterIndexed { i, _ -> a.days and (1 shl i) != 0 }.joinToString(\",\")
    }
    return \"%02d:%02d  %s%s%s\".format(a.hour, a.minute, days, if (a.smartMin > 0) \", Smart ${a.smartMin} min\" else \"\",
        if (a.enabled) \"\" else \" (aus)\")
}

@Composable
private fun AlarmForm(onAdd: (Alarm) -> Unit) {
    var t by remember { mutableStateOf(\"07:00\") }
    var smart by remember { mutableStateOf(\"30\") }
    var days by remember { mutableIntStateOf(Alarm.WEEKDAYS) }
    Column {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(t, { t = it }, label = { Text(\"Zeit\") }, modifier = Modifier.width(110.dp))
            OutlinedTextField(smart, { smart = it }, label = { Text(\"Smart (min)\") }, modifier = Modifier.width(130.dp))
        }
        Row(Modifier.horizontalScroll(rememberScrollState())) {
            listOf(\"So\", \"Mo\", \"Di\", \"Mi\", \"Do\", \"Fr\", \"Sa\").forEachIndexed { i, d ->
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(days and (1 shl i) != 0, { days = days xor (1 shl i) }); Text(d)
                }
            }
        }
        Button(onClick = {
            val (h, m) = t.split(\":\").map { it.trim().toInt() }
            onAdd(Alarm(h, m, days, (smart.toIntOrNull() ?: 0).coerceIn(0, 60)))
        }) { Text(\"Wecker setzen\") }
    }
}

@Composable
private fun PairForm(wm: WatchManager, onDone: () -> Unit) {
    val scope = rememberCoroutineScope()
    var height by remember { mutableStateOf(\"\") }
    var weight by remember { mutableStateOf(\"\") }
    var birth by remember { mutableStateOf(\"\") }
    var male by remember { mutableStateOf(true) }
    var name by remember { mutableStateOf(\"\") }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(\"Neu koppeln (Uhr vorher auf Werkseinstellungen zur\u00fccksetzen)\", style = MaterialTheme.typography.labelMedium)
        OutlinedTextField(height, { height = it }, label = { Text(\"Gr\u00f6\u00dfe (cm)\") })
        OutlinedTextField(weight, { weight = it }, label = { Text(\"Gewicht (kg)\") })
        OutlinedTextField(birth, { birth = it }, label = { Text(\"Geburtsdatum (JJJJ-MM-TT)\") })
        OutlinedTextField(name, { name = it }, label = { Text(\"Vorname\") })
        Row { FilterChip(male, { male = true }, { Text(\"m\") }); Spacer(Modifier.width(8.dp)); FilterChip(!male, { male = false }, { Text(\"w\") }) }
        Button(onClick = {
            val b = java.time.LocalDate.parse(birth.trim()).atStartOfDay(java.time.ZoneOffset.UTC).toEpochSecond()
            val p = UserProfile(height.trim().toInt(), weight.trim().replace(',', '.').toDouble(), b, if (male) 0 else 1,
                name.ifBlank { \"User\" })
            scope.watchAction(onDone) { wm.pair(p) }
        }) { Text(\"Koppeln\") }
    }
}
