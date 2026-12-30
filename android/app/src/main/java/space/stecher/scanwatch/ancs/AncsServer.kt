package space.stecher.scanwatch.ancs

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothGattServer
import android.bluetooth.BluetoothGattServerCallback
import android.bluetooth.BluetoothGattService
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.util.Log
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.UUID
import java.util.concurrent.ConcurrentHashMap

/**
 * Notification server for the watch – same layout and wire format as the Withings app's
 * "AncsBleServer" (`ue0`/`n42`), an ANCS variant:
 *
 *  service  10000057-5749-5448-0037-000000000000
 *    …59  Notification Source  notify   [EventID][0x02][Category][Count][UID u32 BE]
 *    …58  Control Point        write    [0][UID u32 BE] then AttrID (+ maxLen u16 BE for 1,2,3) …
 *    …5a  Data Source          notify   [0][UID u32 LE] then AttrID, len u16 LE, UTF-8 …  (chunked MTU-3)
 *
 *  AttrID: 0 app id ("package-category"), 1 title, 2 subtitle, 3 message. Unknown UID → 0xA2.
 *  Only our own bonded watch is served (the app does the same: "authenticated clients").
 */
@SuppressLint("MissingPermission")
class AncsServer(private val ctx: Context, private val allowed: () -> String?) {
    companion object {
        private const val TAG = "AncsServer"
        val SERVICE: UUID = UUID.fromString("10000057-5749-5448-0037-000000000000")
        val CONTROL_POINT: UUID = UUID.fromString("10000058-5749-5448-0037-000000000000")
        val NOTIFICATION_SOURCE: UUID = UUID.fromString("10000059-5749-5448-0037-000000000000")
        val DATA_SOURCE: UUID = UUID.fromString("1000005a-5749-5448-0037-000000000000")
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
        const val EVENT_ADDED = 0
        const val EVENT_REMOVED = 2
        private const val MAX_STORED = 64

        /** Event packet as the app builds it (`ue0.j`). */
        fun eventPacket(event: Int, category: Int, count: Int, uid: Int): ByteArray =
            ByteBuffer.allocate(8).put(event.toByte()).put(2).put(category.toByte()).put(count.toByte()).putInt(uid).array()

        /** Response to GetNotificationAttributes (`n42.onCharacteristicWriteRequest`, `i5q`). */
        fun attributesResponse(cmd: ByteArray, lookup: (Int) -> Note?): ByteArray {
            if (cmd.isEmpty() || cmd[0].toInt() != 0) return ByteArray(0)
            val req = ByteBuffer.wrap(cmd)
            req.get()
            val uid = req.int
            val n = lookup(uid) ?: return byteArrayOf(0xA2.toByte())
            val attrs = ArrayList<Pair<Int, ByteArray>>()
            while (req.hasRemaining()) {
                val id = req.get().toInt()
                val max = if (id in 1..3 && req.remaining() >= 2) req.short.toInt() and 0xFFFF else 0
                val text = when (id) { 0 -> n.appId; 1 -> n.title; 2 -> n.subtitle; 3 -> n.message; else -> null }
                attrs += id to truncate(text?.toByteArray(Charsets.UTF_8) ?: ByteArray(0), max)
            }
            val out = ByteBuffer.allocate(5 + attrs.sumOf { 3 + it.second.size }).order(ByteOrder.LITTLE_ENDIAN)
            out.put(0).putInt(uid)
            attrs.forEach { (id, b) -> out.put(id.toByte()).putShort(b.size.toShort()).put(b) }
            return out.array()
        }

        /** Cut to [max] bytes with "..." like the app; never splits a UTF-8 sequence. */
        fun truncate(b: ByteArray, max: Int): ByteArray {
            if (max == 0 || b.size <= max) return b
            val dots = "...".toByteArray()
            var end = (max - dots.size).coerceAtLeast(0)
            while (end > 0 && (b[end].toInt() and 0xC0) == 0x80) end--
            return if (max < dots.size) b.copyOf(max) else b.copyOf(end) + dots
        }
    }

    data class Note(val uid: Int, val key: String, val category: Int, val appId: String,
                    val title: String?, val subtitle: String?, val message: String?)

    private class Client(val device: BluetoothDevice) {
        @Volatile var subscribed = false
        @Volatile var mtu = 23
        var pending = ByteArray(0)
        var offset = 0
        var sending = false
    }

    private var server: BluetoothGattServer? = null
    private val clients = ConcurrentHashMap<String, Client>()
    private val notes = LinkedHashMap<Int, Note>()
    private val byKey = HashMap<String, Int>()
    /** Small notification icon per app id, sent when the watch asks via CMD_NOTIFICATION_GET. */
    private val icons = HashMap<String, android.graphics.drawable.Drawable>()

    @Synchronized fun icon(appId: String): android.graphics.drawable.Drawable? = icons[appId]
    var log: (String) -> Unit = { Log.i(TAG, it) }

    val watchSubscribed: Boolean get() = clients.values.any { it.subscribed }

    fun start() {
        if (server != null) return
        val bm = ctx.getSystemService(BluetoothManager::class.java)
        val s = bm.openGattServer(ctx, callback) ?: run { log("GATT-Server konnte nicht geöffnet werden"); return }
        val svc = BluetoothGattService(SERVICE, BluetoothGattService.SERVICE_TYPE_PRIMARY)
        svc.addCharacteristic(BluetoothGattCharacteristic(NOTIFICATION_SOURCE,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ).apply {
            addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_WRITE or BluetoothGattDescriptor.PERMISSION_READ))
        })
        svc.addCharacteristic(BluetoothGattCharacteristic(CONTROL_POINT,
            BluetoothGattCharacteristic.PROPERTY_WRITE, BluetoothGattCharacteristic.PERMISSION_WRITE))
        svc.addCharacteristic(BluetoothGattCharacteristic(DATA_SOURCE,
            BluetoothGattCharacteristic.PROPERTY_NOTIFY, BluetoothGattCharacteristic.PERMISSION_READ).apply {
            addDescriptor(BluetoothGattDescriptor(CCCD, BluetoothGattDescriptor.PERMISSION_WRITE or BluetoothGattDescriptor.PERMISSION_READ))
        })
        s.addService(svc)
        server = s
        log("Benachrichtigungs-Server gestartet")
    }

    fun stop() {
        server?.close(); server = null; clients.clear()
    }

    // --- from the notification listener ---------------------------------------
    @Synchronized fun post(key: String, category: Int, appId: String, title: String?, subtitle: String?, message: String?,
                           icon: android.graphics.drawable.Drawable? = null) {
        icon?.let { icons[appId] = it }
        byKey[key]?.let { notes.remove(it) }
        val uid = (System.nanoTime() xor key.hashCode().toLong()).toInt() and 0x7FFFFFFF
        val n = Note(uid, key, category, appId, title, subtitle, message)
        notes[uid] = n; byKey[key] = uid
        while (notes.size > MAX_STORED) notes.remove(notes.keys.first())?.let { byKey.remove(it.key) }
        send(eventPacket(EVENT_ADDED, category, 1, uid))
        log("Benachrichtigung an Uhr: Kategorie $category, ${appId.substringBefore('-')}")
    }

    @Synchronized fun remove(key: String) {
        val uid = byKey.remove(key) ?: return
        val n = notes.remove(uid) ?: return
        send(eventPacket(EVENT_REMOVED, n.category, 0, uid))
    }

    private fun send(packet: ByteArray) {
        val s = server ?: return
        val ch = s.getService(SERVICE)?.getCharacteristic(NOTIFICATION_SOURCE) ?: return
        clients.values.filter { it.subscribed }.forEach { c -> notify(s, c.device, ch, packet) }
    }

    private fun notify(s: BluetoothGattServer, d: BluetoothDevice, ch: BluetoothGattCharacteristic, v: ByteArray) {
        if (android.os.Build.VERSION.SDK_INT >= 33) s.notifyCharacteristicChanged(d, ch, false, v)
        else @Suppress("DEPRECATION") run { ch.value = v; s.notifyCharacteristicChanged(d, ch, false) }
    }

    /** Next Data Source chunk (MTU-3), continued from onNotificationSent. */
    private fun pump(c: Client) {
        val s = server ?: return
        val ch = s.getService(SERVICE)?.getCharacteristic(DATA_SOURCE) ?: return
        synchronized(c) {
            if (c.offset >= c.pending.size) { c.sending = false; return }
            val n = minOf(c.mtu - 3, c.pending.size - c.offset)
            val part = c.pending.copyOfRange(c.offset, c.offset + n)
            c.offset += n; c.sending = true
            notify(s, c.device, ch, part)
        }
    }

    private fun isOurWatch(d: BluetoothDevice) = d.address.equals(allowed(), ignoreCase = true)

    private val callback = object : BluetoothGattServerCallback() {
        override fun onConnectionStateChange(d: BluetoothDevice, status: Int, newState: Int) {
            if (newState == BluetoothProfile.STATE_CONNECTED && isOurWatch(d)) clients[d.address] = Client(d)
            else if (newState == BluetoothProfile.STATE_DISCONNECTED) clients.remove(d.address)?.let { log("Uhr vom Benachrichtigungs-Server getrennt") }
        }

        override fun onMtuChanged(d: BluetoothDevice, mtu: Int) { clients[d.address]?.mtu = mtu }

        private fun respond(d: BluetoothDevice, req: Int, ok: Boolean, offset: Int, v: ByteArray?) {
            server?.sendResponse(d, req, if (ok) BluetoothGatt.GATT_SUCCESS else BluetoothGatt.GATT_INSUFFICIENT_AUTHORIZATION, offset, v)
        }

        override fun onDescriptorWriteRequest(d: BluetoothDevice, req: Int, desc: BluetoothGattDescriptor, prepared: Boolean,
                                              needResponse: Boolean, offset: Int, value: ByteArray) {
            val c = clients[d.address]
            if (needResponse) respond(d, req, c != null, offset, value)
            if (c == null) { server?.cancelConnection(d); return }
            if (desc.characteristic.uuid == NOTIFICATION_SOURCE) {
                c.subscribed = value.isNotEmpty() && value[0].toInt() != 0
                log("Uhr hat Benachrichtigungen ${if (c.subscribed) "abonniert" else "abbestellt"}")
            }
        }

        override fun onDescriptorReadRequest(d: BluetoothDevice, req: Int, offset: Int, desc: BluetoothGattDescriptor) {
            val c = clients[d.address]
            val on = desc.characteristic.uuid == NOTIFICATION_SOURCE && c?.subscribed == true
            respond(d, req, c != null, offset, if (on) BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE else BluetoothGattDescriptor.DISABLE_NOTIFICATION_VALUE)
        }

        override fun onCharacteristicReadRequest(d: BluetoothDevice, req: Int, offset: Int, ch: BluetoothGattCharacteristic) =
            respond(d, req, clients[d.address] != null, offset, ByteArray(0))

        override fun onCharacteristicWriteRequest(d: BluetoothDevice, req: Int, ch: BluetoothGattCharacteristic, prepared: Boolean,
                                                  needResponse: Boolean, offset: Int, value: ByteArray) {
            val c = clients[d.address]
            if (needResponse) respond(d, req, c != null, offset, value)
            if (c == null || ch.uuid != CONTROL_POINT) return
            val resp = synchronized(this@AncsServer) { attributesResponse(value) { notes[it] } }
            if (resp.isEmpty()) { log("Unbekannter ANCS-Befehl ${value.firstOrNull()}"); return }
            log("Uhr fragt Details ab (${value.size} Byte) → Antwort ${resp.size} Byte")
            synchronized(c) { c.pending = resp; c.offset = 0 }
            pump(c)
        }

        override fun onNotificationSent(d: BluetoothDevice, status: Int) {
            clients[d.address]?.let { c -> if (c.sending) pump(c) }
        }
    }
}
