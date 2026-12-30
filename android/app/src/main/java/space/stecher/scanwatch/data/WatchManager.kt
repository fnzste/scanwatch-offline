package space.stecher.scanwatch.data

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothManager
import android.bluetooth.le.ScanCallback
import android.bluetooth.le.ScanFilter
import android.bluetooth.le.ScanResult
import android.bluetooth.le.ScanSettings
import android.content.Context
import android.os.ParcelUuid
import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import space.stecher.scanwatch.ble.WppGatt
import space.stecher.scanwatch.wpp.Category
import space.stecher.scanwatch.wpp.PairingKeys
import space.stecher.scanwatch.wpp.Session
import space.stecher.scanwatch.wpp.UserProfile
import space.stecher.scanwatch.wpp.Wpp
import space.stecher.scanwatch.wpp.WppSpec
import kotlin.coroutines.resume

/** Single entry point for everything that talks to the watch. One connection at a time. */
@SuppressLint("MissingPermission")
class WatchManager private constructor(private val ctx: Context) {
    companion object {
        private const val TAG = "WatchManager"
        /** CMD_CHANNEL_SLAVE_REQUEST: bit 14 marks watch-initiated requests and the app's replies to them. */
        const val SLAVE_REPLY = 0x4000
        /** Liveness check of the permanent connection: every 2 min, 15 s for the answer. */
        /** Connection check: every 10 min; "Erweiterte Datenerfassung" restores the former 2 min. */
        const val HEARTBEAT_MS = 600_000L
        const val HEARTBEAT_FAST_MS = 120_000L
        const val HEARTBEAT_TIMEOUT_MS = 15_000L
        private const val BATTERY_EVERY_S = 30 * 60L
        /** 16-bit service UUID the ScanWatch 2 advertises. */
        private val ADV_UUID = ParcelUuid.fromString("0000fd77-0000-1000-8000-00805f9b34fb")

        @Volatile private var instance: WatchManager? = null
        fun get(ctx: Context) = instance ?: synchronized(this) {
            instance ?: WatchManager(ctx.applicationContext).also { instance = it }
        }
    }

    val wpp = Wpp(WppSpec(ctx.assets.open("wpp_spec.json").bufferedReader().readText()))
    val store = Store(ctx, wpp)
    val prefs = Prefs(ctx)
    val backups = BackupManager(ctx, store, prefs)
    private val lock = Mutex()
    val ancs = space.stecher.scanwatch.ancs.AncsServer(ctx) { prefs.lastAddress }.also { it.log = { m -> note(m) } }

    private class Held(val link: WppGatt, val session: Session, val dev: BluetoothDevice)
    /** Call state across PHONE_STATE broadcasts (the receiver is recreated for every one). */
    val calls = space.stecher.scanwatch.ancs.CallTracker()
    @Volatile private var held: Held? = null
    val connected: Boolean get() = held?.link?.isOpen == true
    // Last line of defence: a failing background job is logged, never allowed to kill the app.
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO +
        kotlinx.coroutines.CoroutineExceptionHandler { _, e -> Log.w(TAG, "background job failed", e) })

    private val _status = MutableStateFlow("bereit")
    val status: StateFlow<String> = _status
    private val _log = MutableStateFlow<List<String>>(emptyList())
    val log: StateFlow<List<String>> = _log

    private fun note(full: String) {
        val s = if (full.length > 300) full.take(300) + " …" else full   // sample chunks are long
        Log.i(TAG, s)
        _log.value = (_log.value + s).takeLast(200)
    }

    /**
     * Find the watch. 1) hardware filter on the last known address (works with the screen off),
     * 2) unfiltered scan matched in software – the Pixel's offloaded filter does not see the
     * FD77 service UUID of the ScanWatch (it is not in the primary advertising packet).
     */
    private suspend fun scan(timeoutMs: Long = 30_000): BluetoothDevice {
        val adapter = ctx.getSystemService(BluetoothManager::class.java).adapter
        val scanner = adapter.bluetoothLeScanner ?: error("Bluetooth ist aus")
        _status.value = "suche Uhr …"
        val settings = ScanSettings.Builder().setScanMode(ScanSettings.SCAN_MODE_LOW_LATENCY).build()
        suspend fun run(filters: List<ScanFilter>?, ms: Long, match: (ScanResult) -> Boolean): BluetoothDevice? =
            kotlinx.coroutines.withTimeoutOrNull(ms) {
                suspendCancellableCoroutine { cont ->
                    val cb = object : ScanCallback() {
                        override fun onScanResult(type: Int, r: ScanResult) {
                            if (!match(r)) return
                            scanner.stopScan(this)
                            if (cont.isActive) cont.resume(r.device)
                        }
                        override fun onScanFailed(errorCode: Int) {
                            if (cont.isActive) cont.cancel(IllegalStateException("Scan fehlgeschlagen ($errorCode)"))
                        }
                    }
                    scanner.startScan(filters, settings, cb)
                    cont.invokeOnCancellation { scanner.stopScan(cb) }
                }
            }
        prefs.lastAddress?.let { addr ->
            run(listOf(ScanFilter.Builder().setDeviceAddress(addr).build()), timeoutMs / 2) { true }
                ?.let { return it }
        }
        return run(null, timeoutMs) { r ->
            val name = r.scanRecord?.deviceName ?: r.device.name ?: ""
            name.startsWith("ScanWatch") || r.scanRecord?.serviceUuids?.contains(ADV_UUID) == true
        } ?: throw java.io.IOException("Uhr nicht gefunden – in der Nähe und wach? (Krone drücken)")
    }

    /** Connect, log in with the stored keys and run [block]. */
    suspend fun <T> withWatch(label: String, login: Boolean = true, block: suspend (Session) -> T): T =
        withWatchDevice(label, login) { s, _ -> block(s) }

    suspend fun <T> withWatchDevice(label: String, login: Boolean = true, block: suspend (Session, BluetoothDevice) -> T): T = lock.withLock {
        // Reuse the permanent connection if the notification service holds one.
        held?.takeIf { it.link.isOpen && login }?.let { h ->
            _status.value = "$label …"
            return@withLock try {
                block(h.session, h.dev).also { _status.value = "$label: fertig" }
            } catch (e: Exception) { _status.value = "$label: Fehler – ${e.message}"; throw e }
        }
        val dev = scan()
        _status.value = "$label: verbinde …"
        val link = try { WppGatt.connect(ctx, dev) } catch (e: Exception) {
            _status.value = "$label: Fehler – ${e.message}"; note("$label: ${e.message}"); throw e
        }
        val session = Session(wpp, link, scope) { note(it) }
        try {
            if (login) {
                val r = session.probe(prefs.keys)
                note("Angemeldet bei ${r.reply.str("name")} FW ${r.reply.long("softVersion")}, Gegenprüfung ${if (r.watchVerified) "OK" else "–"}")
                runCatching { prefs.firmware = r.reply.long("softVersion") }
            }
            _status.value = "$label …"
            block(session, dev).also {
                prefs.lastAddress = dev.address
                _status.value = "$label: fertig"
            }
        } catch (e: Exception) {
            _status.value = "$label: Fehler – ${e.message}"
            throw e
        } finally { session.close() }
    }

    /**
     * Connect, log in, switch on notifications on the watch and keep the link until it drops.
     * Used by [space.stecher.scanwatch.sync.WatchConnectionService]. Returns when disconnected.
     */
    suspend fun holdConnection(onConnected: () -> Unit = {}, onSyncRequest: () -> Unit) {
        ancs.start()                           // must exist before the watch discovers our services
        val h = lock.withLock {
            val dev = scan()
            _status.value = "Dauerverbindung: verbinde …"
            val link = WppGatt.connect(ctx, dev)
            val session = Session(wpp, link, scope) { note(it) }
            try {
                session.probe(prefs.keys).also { r -> runCatching { prefs.firmware = r.reply.long("softVersion") } }
                prefs.lastAddress = dev.address
                session.setTime()
                session.setRemoteNotifications(true)
                if (prefs.migrateBatteryDefaults()) runCatching { sendFeatureTags(session) }.onFailure { note("Feature-Tags: ${it.message}") }
            } catch (e: Exception) { session.close(); _status.value = "Dauerverbindung: Fehler – ${e.message}"; throw e }
            session.onUnsolicited = { m ->
                when (m.command) {
                    wpp.spec.cmd("CMD_SYNC_REQUEST") -> onSyncRequest()
                    wpp.spec.cmd("CMD_NOTIFICATION_GET") -> scope.launch { answerNotificationGet(session, m) }
                }
            }
            Held(link, session, dev).also { held = it }
        }
        note("Dauerverbindung steht (Kanal ${h.link.channel})")
        _status.value = "verbunden"
        onConnected()
        // Android does not always report a dropped link (e.g. Bluetooth switched off, watch out of range),
        // so ask the watch regularly and close the link when it no longer answers.
        val heartbeat = scope.launch {
            while (isActive && h.link.isOpen) {
                delay(if (prefs.fastHeartbeat) HEARTBEAT_FAST_MS else HEARTBEAT_MS)
                if (!lock.tryLock()) continue            // a sync is running – that proves the link works
                try {
                    val b = withTimeout(HEARTBEAT_TIMEOUT_MS) { h.session.battery() }
                    if (b != null) saveBatteryThrottled(b)
                } catch (e: Exception) {
                    note("Uhr antwortet nicht (${e.message}) – trenne Dauerverbindung")
                    h.session.close()
                } finally { lock.unlock() }
            }
        }
        try { h.link.closedSignal.await() } finally {
            heartbeat.cancel()
            held = null
            h.session.close()
            _status.value = "Verbindung getrennt"
            note("Dauerverbindung getrennt")
        }
    }

    fun dropConnection() { held?.session?.close() }

    /** The watch asks for app id + icon of a notification it just received. */
    private suspend fun answerNotificationGet(s: Session, m: space.stecher.scanwatch.wpp.Message) {
        val ids = m.findAll(wpp.spec.type("NotificationAppId")).joinToString("") { it.str("id") }
        val meta = m.find(wpp.spec.type("ImageMetadata"))
        val w = meta?.int("width")?.takeIf { it > 0 } ?: 34
        val h = meta?.int("height")?.takeIf { it > 0 } ?: 34
        val icon = ancs.icon(ids)?.let { runCatching { space.stecher.scanwatch.ancs.MonoIcon.fromDrawable(it, w, h) }.getOrNull() }
        // Replies to watch-initiated requests carry CMD_CHANNEL_SLAVE_REQUEST (0x4000), like `n3s.a`.
        try { s.send(wpp.spec.cmd("CMD_NOTIFICATION_GET") or SLAVE_REPLY, s.notificationAppReply(ids, w, h, icon)) }
        catch (e: Exception) { note("Icon-Antwort fehlgeschlagen: ${e.message}") }
    }

    suspend fun importKeys(json: String) { prefs.keys = PairingKeys.fromJson(json) }

    /** BLE bond state of the last used address (BOND_NONE / BOND_BONDING / BOND_BONDED). */
    fun bondState(): Int? = prefs.lastAddress?.let {
        ctx.getSystemService(BluetoothManager::class.java).adapter.getRemoteDevice(it).bondState
    }

    /**
     * BLE bonding like the Withings app (SetupBleBondConversation): connected and logged in,
     * then createBond() and wait up to 30 s for ACTION_BOND_STATE_CHANGED.
     */
    suspend fun bond(): Boolean = withWatchDevice("Bonding") { _, dev ->
        if (dev.bondState == BluetoothDevice.BOND_BONDED) { note("Bereits gebondet"); return@withWatchDevice true }
        val result = kotlinx.coroutines.CompletableDeferred<Int>()
        val rx = object : android.content.BroadcastReceiver() {
            override fun onReceive(c: Context, i: android.content.Intent) {
                val d = androidx.core.content.IntentCompat.getParcelableExtra(i, BluetoothDevice.EXTRA_DEVICE, BluetoothDevice::class.java)
                if (d?.address != dev.address) return
                val st = i.getIntExtra(BluetoothDevice.EXTRA_BOND_STATE, BluetoothDevice.ERROR)
                val prev = i.getIntExtra(BluetoothDevice.EXTRA_PREVIOUS_BOND_STATE, BluetoothDevice.ERROR)
                note("Bond-Status $prev → $st")
                if (st == BluetoothDevice.BOND_BONDED || (st == BluetoothDevice.BOND_NONE && prev == BluetoothDevice.BOND_BONDING))
                    result.complete(st)
            }
        }
        androidx.core.content.ContextCompat.registerReceiver(ctx, rx,
            android.content.IntentFilter(BluetoothDevice.ACTION_BOND_STATE_CHANGED), androidx.core.content.ContextCompat.RECEIVER_EXPORTED)
        try {
            kotlinx.coroutines.delay(1000)   // the app waits a moment before bonding, too
            if (!dev.createBond()) { note("createBond() abgelehnt"); return@withWatchDevice false }
            _status.value = "Bonding: Code von der Uhr im Android-Dialog eingeben …"
            // The watch shows a passkey that has to be typed into Android's pairing dialog.
            val st = kotlinx.coroutines.withTimeoutOrNull(90_000) { result.await() }
            note("Bonding-Ergebnis: ${when (st) { BluetoothDevice.BOND_BONDED -> "gebondet"; BluetoothDevice.BOND_NONE -> "abgelehnt"; else -> "Zeitüberschreitung" }}")
            st == BluetoothDevice.BOND_BONDED
        } finally { ctx.unregisterReceiver(rx) }
    }

    /** Backup/restore share the watch lock so they never run during a sync. */
    suspend fun backup(): String = lock.withLock {
        _status.value = "Backup …"
        try { backups.create().also { _status.value = "Backup gespeichert: $it"; note("Backup $it") } }
        catch (e: Exception) { _status.value = "Backup fehlgeschlagen – ${e.message}"; throw e }
    }

    suspend fun restore(uri: android.net.Uri): BackupManager.RestoreInfo = lock.withLock {
        _status.value = "Wiederherstellen …"
        try { backups.restore(uri).also { _status.value = "Backup wiederhergestellt"; note("Backup wiederhergestellt") } }
        catch (e: Exception) { _status.value = "Wiederherstellen fehlgeschlagen – ${e.message}"; throw e }
    }

    /** New pairing (watch must be factory-reset). */
    suspend fun pair(user: UserProfile) = withWatch("Koppeln", login = false) { s ->
        val r = s.probe(null)
        val keys = PairingKeys.generate(r.mac)
        s.pair(keys, user)
        prefs.keys = keys
        prefs.profile = user
        prefs.health.let { h ->
            s.unlockFeatures(h.planned(System.currentTimeMillis() / 1000).tags(), keys.accountId)
            runCatching { s.setHrThresholds(keys.accountId, h.restingHrAlerts, h.restingHrHigh, h.restingHrLow) }
        }
        s.setStepGoal(prefs.stepGoal)
    }

    /** Sends the feature-tag list and the resting-HR limits; stores [h] only once the watch accepted it. */
    suspend fun applyHealth(h: HealthFeatures) = withWatch("Gesundheitsfunktionen") { s ->
        val p = h.planned(System.currentTimeMillis() / 1000); sendHealth(s, p); prefs.health = p
    }

    /** Sends the feature tags; for an automatic respiratory scan the planned night is moved on first. */
    private suspend fun sendFeatureTags(s: Session) {
        val h = prefs.health.planned(System.currentTimeMillis() / 1000)
        if (h != prefs.health) prefs.health = h
        s.unlockFeatures(h.tags(), prefs.keys!!.accountId)
    }

    private suspend fun sendHealth(s: Session, h: HealthFeatures) {
        val id = prefs.keys!!.accountId
        s.unlockFeatures(h.planned(System.currentTimeMillis() / 1000).tags(), id)
        s.setHrThresholds(id, h.restingHrAlerts, h.restingHrHigh, h.restingHrLow)
    }

    sealed interface HandAction {
        data class Move(val hand: Int, val steps: Int) : HandAction
        data object Unblock : HandAction
        data object Done : HandAction
    }
    enum class HandStep { AUTO, CHECK, STOPPING, DONE }

    /**
     * Whole calibration in one session, like the Withings app: set time, CAL_START, then the user's actions
     * (moves / unblock) until Done; CAL_STOP always runs at the end, also on cancel or error.
     */
    suspend fun calibrateHands(actions: kotlinx.coroutines.channels.ReceiveChannel<HandAction>, onStep: (HandStep) -> Unit) =
        withWatch("Zeiger einstellen") { s ->
            s.setTime()
            onStep(HandStep.AUTO)
            try {
                s.handsCalStart()
                onStep(HandStep.CHECK)
                // the watch leaves calibration on its own after ~2 min without commands (app: 120 s session timeout),
                // so we finish after 100 s without input
                while (true) {
                    val a = kotlinx.coroutines.withTimeoutOrNull(100_000) { actions.receiveCatching().getOrNull() } ?: break
                    when (a) {
                        is HandAction.Move -> s.handsMove(a.hand, a.steps)
                        HandAction.Unblock -> s.handUnblock()
                        HandAction.Done -> break
                    }
                }
            } finally {
                onStep(HandStep.STOPPING)
                kotlinx.coroutines.withContext(kotlinx.coroutines.NonCancellable) { runCatching { s.handsCalStop() } }
                onStep(HandStep.DONE)
            }
        }

    data class SyncResult(val samples: Int, val measures: Int)

    /** Heartbeat readings are stored at most every 30 min; syncs always store one. */
    private fun saveBatteryThrottled(b: space.stecher.scanwatch.wpp.Obj) {
        val now = System.currentTimeMillis() / 1000
        val last = store.batteryReadings(now - BATTERY_EVERY_S).lastOrNull()
        if (last == null) store.saveBattery(Battery.Reading(now, b.int("batteryPercent"), b.int("batteryState"), b.long("batteryMv")))
    }

    /** Stores the current battery level; failures are logged and never stop a sync. */
    private suspend fun readBattery(s: Session) {
        try {
            s.battery()?.let { b ->
                val r = Battery.Reading(System.currentTimeMillis() / 1000, b.int("batteryPercent"), b.int("batteryState"),
                    b.long("batteryMv"))
                store.saveBattery(r)
                note("Akku ${r.percent} % (Zustand ${r.state}, ${r.mv} mV)")
            }
        } catch (e: Exception) { note("Akku: ${e.message}") }
    }

    suspend fun sync(): SyncResult = withWatch("Sync") { s ->
        s.setTime()
        readBattery(s)
        var samples = 0
        for (c in Category.entries) {
            try {
                val since = store.lastUtc(c).let { if (it == 0L) System.currentTimeMillis() / 1000 - 7 * 86400 else it + 1 }
                samples += store.saveEpochs(c, s.vasistas(c, since))
            } catch (e: space.stecher.scanwatch.wpp.DeviceException) { note("${c.name}: ${e.message}") }
        }
        var measures = 0
        for (t in Session.SIGNAL_TYPES) {
            try { s.storedSignals(t).forEach { store.saveMeasure(it); measures++ } }
            catch (e: space.stecher.scanwatch.wpp.DeviceException) { note("Signaltyp $t: ${e.message}") }
        }
        // like the Withings app (FeatureTagsConversation in every sync): current tags incl. the planned scan night
        runCatching { sendFeatureTags(s) }.onFailure { note("Feature-Tags: ${it.message}") }
        s.syncOk()
        prefs.lastSync = System.currentTimeMillis()
        SyncResult(samples, measures)
    }
}
