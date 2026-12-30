package space.stecher.scanwatch.wpp

import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Same cases as proto/tests/test_wpp.py so both implementations stay in step. */
class WppTest {
    private val spec = WppSpec(File("../../docs/generated/wpp_spec.json").readText())
    private val wpp = Wpp(spec)

    @Test fun commandIds() {
        assertEquals(0x0101, spec.cmd("CMD_PROBE"))
        assertEquals(0x0128, spec.cmd("CMD_PROBE_CHALLENGE"))
        assertEquals(0x0134, spec.cmd("CMD_ASSOCIATION_KEYS_SET"))
        assertEquals(0x0978, spec.cmd("CMD_VASISTAS_GET"))
    }

    @Test fun encodeProbe() {
        val raw = wpp.encode(Message(0x0101, listOf(wpp.obj("AppProbe", "os" to 1, "app" to 1, "version" to 202610080L))))
        val expected = byteArrayOf(0x01, 0x01, 0x01, 0x00, 0x0A, 0x01, 0x2A, 0x00, 0x06, 0x01, 0x01) +
            java.nio.ByteBuffer.allocate(4).putInt(202610080).array()
        assertArrayEquals(expected, raw)
    }

    @Test fun roundtripProbeReply() {
        val reply = wpp.obj("ProbeReply", "vid" to 1, "pid" to 2, "name" to "ScanWatch 2", "mac" to "a4:7e:fa:22:fa:b0",
            "secret" to "", "hardVersion" to 3L, "mfgId" to "X", "blVersion" to 4L, "softVersion" to 5L, "rescueVersion" to 6L)
        val back = wpp.decode(wpp.encode(Message(0x0101, listOf(reply))))
        assertEquals("ScanWatch 2", back.objs[0].str("name"))
        assertEquals(5L, back.objs[0].long("softVersion"))
    }

    @Test fun unknownAndTruncatedStayRaw() {
        val spo2 = spec.type("VasistasSpo2")
        val payload = byteArrayOf(0x7F, 0xFF.toByte(), 0, 2, 0xAB.toByte(), 0xCD.toByte(),
            (spo2 shr 8).toByte(), spo2.toByte(), 0, 2, 0, 0x62)
        val raw = byteArrayOf(1, 0x09, 0x78, 0, payload.size.toByte()) + payload
        val msg = wpp.decode(raw)
        assertArrayEquals(byteArrayOf(0xAB.toByte(), 0xCD.toByte()), msg.objs[0].raw)
        assertArrayEquals(byteArrayOf(0, 0x62), msg.objs[1].raw)
    }

    @Test fun streamEndAndError() {
        assertTrue(Message(0x0978, listOf(wpp.nullObj())).isStreamEnd)
        val err = wpp.decode(wpp.encode(Message(Wpp.CMD_ERROR_REPLY, listOf(wpp.obj("Cmderror", "cmd" to 0x0978, "err" to -3)))))
        assertEquals(-3, err.objs[0].int("err"))
    }

    @Test fun reassembler() {
        val a = wpp.encode(Message(0x0101, listOf(wpp.obj("AppProbe", "os" to 1, "app" to 1, "version" to 7L))))
        val b = wpp.encode(Message(0x0115))
        val r = Reassembler()
        val stream = a + b
        val out = (stream.indices step 3).flatMap { r.feed(stream.copyOfRange(it, minOf(it + 3, stream.size))) }
        assertEquals(2, out.size)
        assertArrayEquals(a, out[0]); assertArrayEquals(b, out[1])
    }

    @Test fun flagsMasked() {
        val m = Message(0x4000 or 0x0978)
        assertEquals(0x0978, m.command); assertEquals(1, m.flags)
    }

    @Test fun splitLikeApp() {
        val objs = (0 until 30).map { wpp.obj("FeatureTagsDeprecated", "id" to it, "startTime" to 0L, "endTime" to 0L) }
        val parts = wpp.split(Message(0x0987, objs))
        assertTrue(parts.size > 1)
        assertTrue(parts.all { wpp.encode(it).size <= 200 })
        assertEquals(objs, parts.flatMap { it.objs })
    }

    @Test fun secretsMaskedInDescribe() {
        val s = wpp.describe(Message(0x0134, listOf(wpp.obj("AccountKey", "id" to 1L, "secret" to "topsecret"))))
        assertTrue("topsecret" !in s)
    }

    @Test fun challengeAnswer() {
        val ch = ByteArray(16) { it.toByte() }
        val expected = MessageDigest.getInstance("SHA-1").digest(ch + "00:24:E4:AA:BB:CC".toByteArray() + "abc".toByteArray())
        assertArrayEquals(expected, Auth.challengeAnswer(ch, "00:24:E4:AA:BB:CC", "abc"))
    }
}
