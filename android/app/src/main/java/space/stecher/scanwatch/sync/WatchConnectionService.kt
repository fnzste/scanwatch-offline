package space.stecher.scanwatch.sync

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.os.IBinder
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import space.stecher.scanwatch.data.WatchManager
import space.stecher.scanwatch.ui.MainActivity

/**
 * Keeps the BLE link to the watch open so notifications arrive in real time, and syncs when the
 * watch asks for it (CMD_SYNC_REQUEST). Reconnects with growing back-off.
 *
 * Dead links are detected two ways: Bluetooth switched off (broadcast, immediate) and a heartbeat in
 * [WatchManager.holdConnection] (watch out of range or not answering, within ~2 min).
 */
class WatchConnectionService : Service() {
    companion object {
        private const val CHANNEL = "connection"
        private const val ID = 2

        fun update(ctx: Context) {
            val i = Intent(ctx, WatchConnectionService::class.java)
            if (WatchManager.get(ctx).prefs.notificationsEnabled) ctx.startForegroundService(i) else ctx.stopService(i)
        }
    }

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO +
        kotlinx.coroutines.CoroutineExceptionHandler { _, e -> android.util.Log.w("WatchConnection", "job failed", e) })
    private var loop: Job? = null
    private val btOn = MutableStateFlow(true)
    /** Set when Bluetooth comes back on, so a waiting back-off ends early. */
    private val wake = MutableStateFlow(0)

    private val btReceiver = object : BroadcastReceiver() {
        override fun onReceive(c: Context, i: Intent) {
            when (i.getIntExtra(BluetoothAdapter.EXTRA_STATE, -1)) {
                BluetoothAdapter.STATE_TURNING_OFF, BluetoothAdapter.STATE_OFF -> {
                    btOn.value = false
                    WatchManager.get(applicationContext).dropConnection()
                    show("Bluetooth ist aus – keine Verbindung zur Uhr")
                }
                BluetoothAdapter.STATE_ON -> { btOn.value = true; wake.value++ }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        btOn.value = getSystemService(BluetoothManager::class.java).adapter?.isEnabled == true
        registerReceiver(btReceiver, IntentFilter(BluetoothAdapter.ACTION_STATE_CHANGED))
    }

    override fun onBind(intent: Intent?): IBinder? = null

    private fun notification(text: String): Notification {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(NotificationChannel(CHANNEL, "Verbindung zur Uhr", NotificationManager.IMPORTANCE_MIN))
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return NotificationCompat.Builder(this, CHANNEL).setSmallIcon(space.stecher.scanwatch.R.drawable.ic_notification)
            .setContentTitle("ScanWatch").setContentText(text).setOngoing(true).setContentIntent(open)
            .setSilent(true).build()
    }

    private fun show(text: String) =
        getSystemService(NotificationManager::class.java).notify(ID, notification(text))

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        ServiceCompat.startForeground(this, ID, notification("Verbinde mit der Uhr …"),
            ServiceInfo.FOREGROUND_SERVICE_TYPE_CONNECTED_DEVICE)
        if (loop?.isActive != true) loop = scope.launch { run() }
        return START_STICKY
    }

    private suspend fun run() {
        val wm = WatchManager.get(applicationContext)
        var backoff = 15_000L
        while (scope.isActive && wm.prefs.notificationsEnabled && wm.prefs.keys != null) {
            if (!btOn.value) {
                show("Bluetooth ist aus – keine Verbindung zur Uhr")
                btOn.first { it }
                show("Bluetooth ist an – verbinde mit der Uhr …")
                backoff = 15_000L
            }
            try {
                wm.holdConnection(onConnected = { show("Mit der Uhr verbunden – Benachrichtigungen aktiv") }) {
                    scope.launch { runCatching { wm.sync() } }   // the watch asked for a sync
                }
                backoff = 15_000L                               // link was up – retry quickly
            } catch (e: Exception) {
                if (!btOn.value) continue
                show("Uhr nicht erreichbar – neuer Versuch in ${backoff / 1000} s")
                val w = wake.value
                withTimeoutOrNull(backoff) { wake.first { it != w } }
                backoff = (backoff * 2).coerceAtMost(10 * 60_000L)
                continue
            }
            if (!btOn.value) continue
            show("Verbindung getrennt – verbinde neu …")
            delay(5_000)
        }
        stopSelf()
    }

    override fun onDestroy() {
        runCatching { unregisterReceiver(btReceiver) }
        WatchManager.get(applicationContext).dropConnection()
        scope.cancel()
        super.onDestroy()
    }
}
