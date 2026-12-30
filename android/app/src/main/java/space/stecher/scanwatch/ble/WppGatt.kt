package space.stecher.scanwatch.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withTimeout
import space.stecher.scanwatch.wpp.Reassembler
import space.stecher.scanwatch.wpp.WppLink
import java.io.IOException
import java.util.UUID

/**
 * BLE transport for WPP (PROTOCOL.md §1).
 *
 * The WPP service is the GATT service whose UUID contains "5749-5448" ("WITH").
 * Channel 3 = WPP without bonding (write + notify on the same characteristic).
 * Channel 5 is a TLS tunnel to Withings servers and is never touched.
 *
 * Android GATT allows one outstanding operation at a time, so every operation goes
 * through [op] and waits for its callback.
 */
@SuppressLint("MissingPermission") // callers check BLUETOOTH_CONNECT
class WppGatt private constructor(private val context: Context, private val device: BluetoothDevice) : WppLink {

    companion object {
        private const val TAG = "WppGatt"
        const val WPP_SERVICE_MARK = "5749-5448"
        const val WPP_CHANNEL = 3
        const val BONDED_CHANNEL = 4
        const val TLS_TUNNEL_CHANNEL = 5
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        private const val OP_TIMEOUT_MS = 10_000L

        /** Characteristic number as the Withings app computes it (`e4x.i`). */
        fun channelId(uuid: UUID): Int {
            val u = uuid.toString().uppercase()
            return try {
                if ("494E4753" in u) u.substring(4, 8).toInt(16) else u[7].digitToInt()
            } catch (e: Exception) { -1 }
        }

        /** Opens the link; on any failure the GATT connection is closed again (otherwise the
         *  watch stays connected to the phone and stops advertising). */
        suspend fun connect(context: Context, device: BluetoothDevice): WppGatt {
            val g = WppGatt(context, device)
            try {
                withTimeout(60_000) { g.open() }
                return g
            } catch (e: Throwable) {
                g.close()
                throw if (e is kotlinx.coroutines.TimeoutCancellationException) IOException("Verbindungsaufbau: Zeitüberschreitung") else e
            }
        }
    }

    /** Raw reassembled WPP messages from the watch. */
    override val incoming = Channel<ByteArray>(Channel.UNLIMITED)
    var mtu = 23; private set
    var channel = WPP_CHANNEL; private set

    private lateinit var gatt: BluetoothGatt
    private lateinit var wppChar: BluetoothGattCharacteristic
    private val mutex = Mutex()
    private var pending: CompletableDeferred<Int>? = null
    private val connected = CompletableDeferred<Unit>()
    @Volatile private var closed = false
    /** Completes when the link is gone (disconnect or close). */
    val closedSignal = CompletableDeferred<Unit>()
    val isOpen: Boolean get() = !closed
    private val reasm = Reassembler()
    @Volatile private var serviceChanged = false

    private val callback = object : BluetoothGattCallback() {
        override fun onConnectionStateChange(g: BluetoothGatt, status: Int, newState: Int) {
            Log.d(TAG, "state=$newState status=$status")
            if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                connected.complete(Unit)
            } else if (newState == BluetoothProfile.STATE_DISCONNECTED) {
                val e = IOException("Verbindung getrennt (status $status)")
                connected.completeExceptionally(e)
                pending?.completeExceptionally(e)
                incoming.close(e)
                closed = true
                closedSignal.complete(Unit)
                g.close()
            }
        }
        override fun onMtuChanged(g: BluetoothGatt, mtu: Int, status: Int) {
            if (status == BluetoothGatt.GATT_SUCCESS) this@WppGatt.mtu = mtu
            pending?.complete(status)
        }
        override fun onServicesDiscovered(g: BluetoothGatt, status: Int) { pending?.complete(status) }
        override fun onServiceChanged(g: BluetoothGatt) {
            // After bonding the watch announces a changed GATT database; cached handles are stale.
            Log.i(TAG, "onServiceChanged")
            serviceChanged = true
        }
        override fun onDescriptorWrite(g: BluetoothGatt, d: BluetoothGattDescriptor, status: Int) { pending?.complete(status) }
        override fun onCharacteristicWrite(g: BluetoothGatt, c: BluetoothGattCharacteristic, status: Int) { pending?.complete(status) }

        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic, value: ByteArray) {
            if (channelId(c.uuid) != channel) return
            reasm.feed(value).forEach { incoming.trySend(it) }
        }
        @Deprecated("pre-API-33 callback")
        override fun onCharacteristicChanged(g: BluetoothGatt, c: BluetoothGattCharacteristic) {
            @Suppress("DEPRECATION") onCharacteristicChanged(g, c, c.value ?: return)
        }
    }

    private suspend fun op(name: String, start: () -> Boolean): Int = mutex.withLock {
        if (closed) throw IOException("Verbindung geschlossen")
        val d = CompletableDeferred<Int>()
        pending = d
        if (!start()) { pending = null; throw IOException("$name konnte nicht gestartet werden") }
        try { withTimeout(OP_TIMEOUT_MS) { d.await() } } finally { pending = null }
    }

    private suspend fun open() {
        gatt = device.connectGatt(context, false, callback, BluetoothDevice.TRANSPORT_LE)
        withTimeout(30_000) { connected.await() }
        op("requestMtu") { gatt.requestMtu(247) }      // larger MTU = fewer chunks; failure is fine
        val bonded = device.bondState == BluetoothDevice.BOND_BONDED
        // The Withings app switches to channel 4 once bonded (jg3); unbonded only channel 3 works.
        val candidates = if (bonded) listOf(BONDED_CHANNEL, WPP_CHANNEL) else listOf(WPP_CHANNEL)
        var lastError: Exception? = null
        for (ch in candidates) {
            for (attempt in 1..2) {
                try {
                    enable(ch)
                    Log.i(TAG, "WPP bereit: Kanal $channel, MTU $mtu, gebondet=$bonded")
                    return
                } catch (e: Exception) {
                    lastError = e
                    Log.w(TAG, "Kanal $ch, Versuch $attempt: ${e.message} (serviceChanged=$serviceChanged)")
                    if (closed) throw e
                    if (!serviceChanged && attempt == 1) break     // nothing to refresh – try the next channel
                    serviceChanged = false
                }
            }
        }
        throw IOException("Kein WPP-Kanal nutzbar: ${lastError?.message}")
    }

    /** (Re)discover services and enable notifications on WPP channel [ch]. */
    private suspend fun enable(ch: Int) {
        val st = op("discoverServices") { gatt.discoverServices() }
        if (st != BluetoothGatt.GATT_SUCCESS) throw IOException("Service-Suche fehlgeschlagen ($st)")
        val svc = gatt.services.firstOrNull { WPP_SERVICE_MARK in it.uuid.toString().uppercase() }
            ?: throw IOException("Kein WPP-Service gefunden – ist das eine ScanWatch?")
        val c = svc.characteristics.firstOrNull { channelId(it.uuid) == ch } ?: throw IOException("Kanal $ch fehlt")
        check(ch != TLS_TUNNEL_CHANNEL)
        gatt.setCharacteristicNotification(c, true)
        val cccd = c.getDescriptor(CCCD) ?: throw IOException("CCCD fehlt")
        Log.d(TAG, "enableNotify Kanal $ch …")
        val ds = try {
            op("enableNotify") {
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    gatt.writeDescriptor(cccd, BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE) == 0
                else @Suppress("DEPRECATION") run {
                    cccd.value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE; gatt.writeDescriptor(cccd)
                }
            }
        } catch (e: kotlinx.coroutines.TimeoutCancellationException) {
            throw IOException("keine Antwort beim Aktivieren der Notification")
        }
        if (ds != BluetoothGatt.GATT_SUCCESS) throw IOException("Notification nicht aktivierbar ($ds)")
        wppChar = c
        channel = ch
    }

    override suspend fun send(raw: ByteArray) {
        val chunk = maxOf(20, mtu - 3)
        var i = 0
        while (i < raw.size) {
            val part = raw.copyOfRange(i, minOf(i + chunk, raw.size))
            val st = op("write") {
                if (android.os.Build.VERSION.SDK_INT >= 33)
                    gatt.writeCharacteristic(wppChar, part, BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE) == 0
                else @Suppress("DEPRECATION") run {
                    wppChar.writeType = BluetoothGattCharacteristic.WRITE_TYPE_NO_RESPONSE
                    wppChar.value = part; gatt.writeCharacteristic(wppChar)
                }
            }
            if (st != BluetoothGatt.GATT_SUCCESS) throw IOException("Schreiben fehlgeschlagen ($st)")
            i += chunk
        }
    }

    override fun close() {
        closedSignal.complete(Unit)
        if (closed) return
        closed = true
        incoming.close()
        try { gatt.disconnect(); gatt.close() } catch (_: Exception) {}
    }
}
