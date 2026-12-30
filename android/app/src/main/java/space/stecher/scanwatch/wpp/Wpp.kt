package space.stecher.scanwatch.wpp

import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder

/**
 * WPP message codec (PROTOCOL.md §2), port of proto/scanwatch/wpp.py.
 *
 * Message: [u8 0x01] [u16 cmd] [u16 payload length] [object]*
 * Object:  [u16 type] [u16 length] [data]
 * Big-endian. Strings and byte arrays: 1-byte length prefix.
 */
class WppSpec(json: String) {
    data class ObjSpec(val name: String, val fields: List<Pair<String, String>>, val decodable: Boolean)

    val commands: Map<String, Int>
    val commandNames: Map<Int, String>
    val objects: Map<Int, ObjSpec>
    val objectTypes: Map<String, Int>

    init {
        val root = JSONObject(json)
        val cmds = root.getJSONObject("commands")
        commands = cmds.keys().asSequence().associateWith { cmds.getInt(it) }
        commandNames = commands.entries.sortedBy { it.key }.groupBy({ it.value }, { it.key })
            .mapValues { it.value.first() }
        val objs = root.getJSONObject("objects")
        objects = objs.keys().asSequence().associate { key ->
            val o = objs.getJSONObject(key)
            val f = o.getJSONArray("fields")
            key.toInt() to ObjSpec(
                o.getString("name"),
                (0 until f.length()).map { f.getJSONArray(it).let { p -> p.getString(0) to p.getString(1) } },
                o.optBoolean("decodable", true),
            )
        }
        objectTypes = objects.entries.associate { it.value.name to it.key }
    }

    fun cmd(name: String): Int = commands[name] ?: error("unknown command $name")
    fun type(name: String): Int = objectTypes[name] ?: error("unknown object $name")
    fun cmdName(cmd: Int): String = commandNames[cmd and Wpp.CMD_MASK] ?: "0x%04X".format(cmd)
}

/** One WPP object. `raw` is set when it could not be decoded (kept so nothing is lost). */
data class Obj(val type: Int, val fields: Map<String, Any> = emptyMap(), val raw: ByteArray? = null) {
    fun int(key: String): Int = (fields[key] as Number).toInt()
    fun long(key: String): Long = (fields[key] as Number).toLong()
    fun str(key: String): String = fields[key] as String
    fun bytes(key: String): ByteArray = fields[key] as ByteArray

    override fun equals(other: Any?): Boolean =
        other is Obj && type == other.type && raw.contentEqualsOrNull(other.raw) &&
            fields.keys == other.fields.keys && fields.all { (k, v) -> valueEquals(v, other.fields[k]) }

    override fun hashCode(): Int = type

    private fun ByteArray?.contentEqualsOrNull(o: ByteArray?) =
        if (this == null) o == null else o != null && contentEquals(o)

    private fun valueEquals(a: Any?, b: Any?) =
        if (a is ByteArray && b is ByteArray) a.contentEquals(b) else a == b
}

data class Message(val cmd: Int, val objs: List<Obj> = emptyList(), val kind: Int = 0x01) {
    val command: Int get() = cmd and Wpp.CMD_MASK
    val flags: Int get() = cmd shr 14
    val isStreamEnd: Boolean get() = objs.any { it.type == Wpp.TYPE_NULL }
    fun find(type: Int): Obj? = objs.firstOrNull { it.type == type }
    fun findAll(type: Int): List<Obj> = objs.filter { it.type == type }
}

class WppException(msg: String) : Exception(msg)

class DeviceException(val cmd: Int, val err: Int, name: String) :
    Exception("$name: device error $err (${NAMES[err] ?: "?"})") {
    companion object {
        val NAMES = mapOf(-2 to "busy", -3 to "unsupported", -8 to "invalid arguments", -9 to "arguments not set")
    }
}

class Wpp(val spec: WppSpec) {
    companion object {
        const val CMD_ERROR_REPLY = 0x0100
        const val TYPE_NULL = 0x0100
        const val CMD_MASK = 0x3FFF
        const val SPLIT_LIMIT = 200

        /** Never written to logs: our pairing secret and values derived from it. */
        val SECRET_OBJECTS = setOf("AccountKey", "AdvKey", "UserSecret", "ProbeChallengeResponse")
    }

    fun obj(name: String, vararg values: Pair<String, Any>): Obj {
        val t = spec.type(name)
        val fields = spec.objects.getValue(t).fields.map { it.first }
        val given = values.toMap()
        require(given.keys == fields.toSet()) { "$name expects fields $fields, got ${given.keys}" }
        return Obj(t, given)
    }

    fun nullObj() = Obj(TYPE_NULL)
    fun name(o: Obj): String = spec.objects[o.type]?.name ?: "0x%04X".format(o.type)

    // --- fields ---------------------------------------------------------------
    private fun encodeField(out: ByteBuffer, kind: String, v: Any) {
        when (kind) {
            "i8", "u8" -> out.put((v as Number).toInt().toByte())
            "i16", "u16" -> out.putShort((v as Number).toInt().toShort())
            "i32", "u32" -> out.putInt((v as Number).toLong().toInt())
            "i64", "u64" -> out.putLong((v as Number).toLong())
            "str" -> (v as String).toByteArray(Charsets.UTF_8).let { out.put(it.size.toByte()); out.put(it) }
            "bytes" -> (v as ByteArray).let { out.put(it.size.toByte()); out.put(it) }
            else -> if (kind.endsWith("[]")) {
                val items = v as List<*>
                out.put(items.size.toByte())
                items.forEach { encodeField(out, kind.dropLast(2), it!!) }
            } else throw WppException("cannot encode $kind")
        }
    }

    private fun decodeField(buf: ByteBuffer, kind: String): Any = when (kind) {
        "i8" -> buf.get().toInt()
        "u8" -> buf.get().toInt() and 0xFF
        "i16" -> buf.short.toInt()
        "u16" -> buf.short.toInt() and 0xFFFF
        "i32" -> buf.int
        "u32" -> buf.int.toLong() and 0xFFFFFFFFL
        "i64", "u64" -> buf.long
        "str", "bytes" -> {
            val n = buf.get().toInt() and 0xFF
            val b = ByteArray(n).also { buf.get(it) }
            if (kind == "str") String(b, Charsets.UTF_8) else b
        }
        else -> if (kind.endsWith("[]")) {
            val n = buf.get().toInt() and 0xFF
            List(n) { decodeField(buf, kind.dropLast(2)) }
        } else throw WppException("cannot decode $kind")
    }

    fun encodeObj(o: Obj): ByteArray {
        val data = o.raw ?: run {
            val spec = spec.objects[o.type] ?: throw WppException("unknown object type ${o.type}")
            val buf = ByteBuffer.allocate(4096).order(ByteOrder.BIG_ENDIAN)
            spec.fields.forEach { (n, k) -> encodeField(buf, k, o.fields.getValue(n)) }
            buf.array().copyOf(buf.position())
        }
        return ByteBuffer.allocate(4 + data.size).putShort(o.type.toShort()).putShort(data.size.toShort())
            .put(data).array()
    }

    fun decodeObj(t: Int, data: ByteArray): Obj {
        val s = spec.objects[t]
        if (s == null || !s.decodable) return Obj(t, raw = data)
        val buf = ByteBuffer.wrap(data).order(ByteOrder.BIG_ENDIAN)
        return try {
            val values = LinkedHashMap<String, Any>()
            s.fields.forEach { (n, k) -> values[n] = decodeField(buf, k) }
            if (buf.hasRemaining()) values["_extra"] = ByteArray(buf.remaining()).also { buf.get(it) }
            Obj(t, values)
        } catch (e: java.nio.BufferUnderflowException) {
            Obj(t, raw = data)
        }
    }

    fun encode(msg: Message): ByteArray {
        val payload = ByteArrayOutputStream().apply { msg.objs.forEach { write(encodeObj(it)) } }.toByteArray()
        return ByteBuffer.allocate(5 + payload.size).put(msg.kind.toByte()).putShort(msg.cmd.toShort())
            .putShort(payload.size.toShort()).put(payload).array()
    }

    fun decode(raw: ByteArray): Message {
        if (raw.size < 5) throw WppException("message shorter than header")
        val buf = ByteBuffer.wrap(raw).order(ByteOrder.BIG_ENDIAN)
        val kind = buf.get().toInt() and 0xFF
        val cmd = buf.short.toInt() and 0xFFFF
        val len = buf.short.toInt() and 0xFFFF
        if (raw.size < 5 + len) throw WppException("payload truncated: ${raw.size - 5}/$len")
        val objs = ArrayList<Obj>()
        var pos = 5
        while (pos + 4 <= 5 + len) {
            val t = ((raw[pos].toInt() and 0xFF) shl 8) or (raw[pos + 1].toInt() and 0xFF)
            val n = ((raw[pos + 2].toInt() and 0xFF) shl 8) or (raw[pos + 3].toInt() and 0xFF)
            if (pos + 4 + n > 5 + len) throw WppException("object 0x%04X truncated".format(t))
            objs += decodeObj(t, raw.copyOfRange(pos + 4, pos + 4 + n))
            pos += 4 + n
        }
        return Message(cmd, objs, kind)
    }

    /** Split like the app (`yqx.k`): ≤ 200 bytes per message, objects never cut. */
    fun split(msg: Message, limit: Int = SPLIT_LIMIT): List<Message> {
        val sizes = msg.objs.map { encodeObj(it).size }
        if (5 + sizes.sum() <= limit) return listOf(msg)
        val parts = ArrayList<Message>()
        var cur = ArrayList<Obj>()
        var size = 5
        msg.objs.forEachIndexed { i, o ->
            if (cur.isNotEmpty() && size + sizes[i] > limit) {
                parts += Message(msg.cmd, cur, msg.kind); cur = ArrayList(); size = 5
            }
            cur += o; size += sizes[i]
        }
        parts += Message(msg.cmd, cur, msg.kind)
        return parts
    }

    /** Human-readable form with secrets masked. */
    fun describe(msg: Message): String = buildString {
        append(spec.cmdName(msg.cmd)); if (msg.flags != 0) append(" flags=${msg.flags}")
        msg.objs.forEach { o ->
            val n = name(o)
            append(" ").append(n).append('(')
            if (o.raw != null) append("raw=").append(o.raw.toHex())
            else append(o.fields.entries.joinToString { (k, v) ->
                val shown = if (n in SECRET_OBJECTS && k in setOf("secret", "userSecret", "answer")) "***"
                else if (v is ByteArray) v.toHex() else v.toString()
                "$k=$shown"
            })
            append(')')
        }
    }
}

/** Joins BLE chunks into complete WPP messages using the header length. */
class Reassembler {
    private var buf = ByteArray(0)

    fun feed(chunk: ByteArray): List<ByteArray> {
        buf += chunk
        val out = ArrayList<ByteArray>()
        while (buf.size >= 5) {
            val len = ((buf[3].toInt() and 0xFF) shl 8) or (buf[4].toInt() and 0xFF)
            if (buf.size < 5 + len) break
            out += buf.copyOfRange(0, 5 + len)
            buf = buf.copyOfRange(5 + len, buf.size)
        }
        return out
    }
}

fun ByteArray.toHex(): String = joinToString("") { "%02x".format(it) }
