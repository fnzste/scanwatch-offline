package space.stecher.scanwatch.wpp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Test
import space.stecher.scanwatch.ancs.AncsServer
import java.nio.ByteBuffer
import java.nio.ByteOrder

class AncsTest {
    private val note = AncsServer.Note(0x01020304, "k", 4, "org.example.chat-msg", "Anna", "Chat", "Hallo Franz, wie geht's?")

    @Test fun eventPacketLikeApp() {
        assertArrayEquals(byteArrayOf(0, 2, 4, 1, 1, 2, 3, 4), AncsServer.eventPacket(AncsServer.EVENT_ADDED, 4, 1, 0x01020304))
        assertArrayEquals(byteArrayOf(2, 2, 4, 0, 1, 2, 3, 4), AncsServer.eventPacket(AncsServer.EVENT_REMOVED, 4, 0, 0x01020304))
    }

    @Test fun getAttributesResponse() {
        // [0][uid BE] [0] [1 max 32] [3 max 10]
        val cmd = ByteBuffer.allocate(12).put(0).putInt(0x01020304).put(0).put(1).putShort(32).put(3).putShort(10).array()
        val r = ByteBuffer.wrap(AncsServer.attributesResponse(cmd) { if (it == note.uid) note else null }).order(ByteOrder.LITTLE_ENDIAN)
        assertEquals(0, r.get().toInt()); assertEquals(0x01020304, r.int)
        fun attr(): Pair<Int, String> { val id = r.get().toInt(); val n = r.short.toInt(); return id to String(ByteArray(n).also { r.get(it) }) }
        assertEquals(0 to "org.example.chat-msg", attr())
        assertEquals(1 to "Anna", attr())
        assertEquals(3 to "Hallo F...", attr())          // 10 bytes incl. "..."
        assertEquals(0, r.remaining())
    }

    @Test fun unknownUid() {
        val cmd = ByteBuffer.allocate(6).put(0).putInt(7).put(1).array()
        assertArrayEquals(byteArrayOf(0xA2.toByte()), AncsServer.attributesResponse(cmd) { null })
    }

    @Test fun truncateKeepsUtf8Intact() {
        val b = "Grüße".toByteArray()                     // ü and ß are 2 bytes each
        val t = AncsServer.truncate(b, 6)
        assertEquals("Gr...", String(t))
        assertEquals(b.toList(), AncsServer.truncate(b, 0).toList())
    }
}

class MonoIconTest {
    @Test fun columnMajorBits() {
        // 2×10 icon: pixel (0,0), (0,9) and (1,3) white, rest transparent
        val on = setOf(0 to 0, 0 to 9, 1 to 3)
        val b = space.stecher.scanwatch.ancs.MonoIcon.encode(2, 10) { x, y -> if ((x to y) in on) -1 else 0 }
        // 2 bytes per column (ceil(10/8)); column 0: bit0 of byte0, bit1 of byte1; column 1: bit3 of byte2
        org.junit.Assert.assertArrayEquals(byteArrayOf(0x01, 0x02, 0x08, 0x00), b)
    }

    @Test fun dimPixelsStayOff() {
        val b = space.stecher.scanwatch.ancs.MonoIcon.encode(1, 1) { _, _ -> 0x80FFFFFF.toInt() }  // white at 50 % alpha
        org.junit.Assert.assertArrayEquals(byteArrayOf(0x01), b)                              // 255*0.5=127.5 > 115.2
        val c = space.stecher.scanwatch.ancs.MonoIcon.encode(1, 1) { _, _ -> 0x40FFFFFF }     // 25 % → off
        org.junit.Assert.assertArrayEquals(byteArrayOf(0x00), c)
    }
}
