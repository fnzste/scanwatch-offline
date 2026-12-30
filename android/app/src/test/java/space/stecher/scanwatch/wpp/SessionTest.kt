package space.stecher.scanwatch.wpp

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** Session logic against a simulated watch (no Bluetooth); mirrors proto/tests/test_session.py. */
class SessionTest {
    private val wpp = Wpp(WppSpec(File("../../docs/generated/wpp_spec.json").readText()))
    private val spec = wpp.spec
    private val mac = "a4:7e:fa:12:34:56"

    private inner class FakeWatch(val klSecret: String?) : WppLink {
        override val incoming = Channel<ByteArray>(Channel.UNLIMITED)
        val sent = ArrayList<Message>()
        private val challenge = ByteArray(16) { it.toByte() }

        private fun probeReply() = wpp.obj("ProbeReply", "vid" to 0, "pid" to 0, "name" to "ScanWatch 2",
            "mac" to mac, "secret" to "", "hardVersion" to 1L, "mfgId" to "m", "blVersion" to 2L,
            "softVersion" to 3411L, "rescueVersion" to 4L)

        override suspend fun send(raw: ByteArray) {
            val msg = wpp.decode(raw); sent += msg
            val replies = when (msg.command) {
                spec.cmd("CMD_PROBE") -> listOf(
                    if (klSecret == null) Message(msg.command, listOf(probeReply()))
                    else Message(spec.cmd("CMD_PROBE_CHALLENGE"),
                        listOf(wpp.obj("ProbeChallenge", "mac" to mac, "challenge" to challenge))))
                spec.cmd("CMD_PROBE_CHALLENGE") -> {
                    val got = msg.find(spec.type("ProbeChallengeResponse"))!!.bytes("answer")
                    if (!got.contentEquals(Auth.challengeAnswer(challenge, mac, klSecret!!)))
                        listOf(Message(Wpp.CMD_ERROR_REPLY, listOf(wpp.obj("Cmderror", "cmd" to msg.command, "err" to -8))))
                    else {
                        val theirs = msg.find(spec.type("ProbeChallenge"))!!.bytes("challenge")
                        listOf(Message(spec.cmd("CMD_PROBE"), listOf(probeReply(),
                            wpp.obj("ProbeChallengeResponse", "answer" to Auth.challengeAnswer(theirs, mac, klSecret)))))
                    }
                }
                spec.cmd("CMD_VASISTAS_GET") -> if (msg.find(spec.type("VasistasType"))!!.int("value") != 8)
                    listOf(Message(Wpp.CMD_ERROR_REPLY, listOf(wpp.obj("Cmderror", "cmd" to msg.command, "err" to -3))))
                else listOf(
                    Message(msg.command, listOf(wpp.obj("WamVasistasHead", "utc" to 1000L),
                        wpp.obj("VasistasSpo2", "spo2" to 97, "quality" to 1, "error" to 0))),
                    Message(msg.command, listOf(wpp.obj("WamVasistasHead", "utc" to 1060L),
                        wpp.obj("VasistasSpo2", "spo2" to 96, "quality" to 1, "error" to 0))),
                    Message(msg.command, listOf(wpp.nullObj())))
                else -> listOf(Message(msg.command, listOf(wpp.nullObj())))
            }
            // deliver in BLE-sized chunks through a reassembler, like the GATT layer does
            val r = Reassembler()
            for (rep in replies) {
                val data = wpp.encode(rep)
                for (i in data.indices step 7) r.feed(data.copyOfRange(i, minOf(i + 7, data.size))).forEach { incoming.send(it) }
            }
        }
        override fun close() { incoming.close() }
    }

    private fun <T> withSession(secret: String?, block: suspend (Session, FakeWatch) -> T): T = runBlocking {
        val w = FakeWatch(secret)
        val s = Session(wpp, w, CoroutineScope(SupervisorJob() + Dispatchers.Default))
        try { block(s, w) } finally { s.close() }
    }

    private fun keys(secret: String) = PairingKeys(mac, 42, secret, "adv")

    @Test fun probeUnpaired() = withSession(null) { s, w ->
        val r = s.probe(null)
        assertFalse(r.challenged); assertEquals(mac, r.mac)
        assertEquals(202610080L, w.sent[0].find(spec.type("AppProbe"))!!.long("version"))
    }

    @Test fun probeChallengeCorrect() = withSession("geheim") { s, _ ->
        val r = s.probe(keys("geheim"))
        assertTrue(r.challenged && r.watchVerified)
    }

    @Test(expected = DeviceException::class)
    fun probeChallengeWrongSecret(): Unit = withSession("geheim") { s, _ -> s.probe(keys("falsch")) }

    @Test(expected = AuthRequiredException::class)
    fun probeChallengeWithoutKeys(): Unit = withSession("geheim") { s, _ -> s.probe(null) }

    @Test fun vasistasGroupedByEpoch() = withSession(null) { s, w ->
        val e = s.vasistas(Category.SPO2, 900)
        assertEquals(listOf(1000L, 1060L), e.map { it.utc })
        assertEquals(97, e[0].objs[0].int("spo2"))
        assertEquals(900L, w.sent[0].find(spec.type("WamVasistasGet"))!!.long("utcStart"))
    }

    @Test fun unsupportedCategory() = withSession(null) { s, _ ->
        val e = runCatching { s.vasistas(Category.HRV, 0) }.exceptionOrNull()
        assertTrue(e is DeviceException && e.err == -3)
    }

    @Test fun alarmEncoding() {
        val a = Alarm(6, 45, 0b0001010, 20)
        val o = a.toObj(wpp)
        assertEquals(0x80 or 0b0001010, o.int("wday"))
        assertEquals(a, Alarm.from(o))
    }
}
