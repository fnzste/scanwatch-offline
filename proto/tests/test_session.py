"""Session logic against a simulated watch (no Bluetooth)."""
import asyncio

import pytest

from scanwatch import auth, wpp
from scanwatch.session import Session
from scanwatch.wpp import CMD, Message, Obj

MAC = "00:24:E4:12:34:56"


def probe_reply() -> Obj:
    return Obj.make("ProbeReply", vid=0, pid=0, name="ScanWatch 2", mac=MAC, secret="",
                    hardVersion=1, mfgId="m", blVersion=2, softVersion=3, rescueVersion=4)


class FakeWatch:
    """Implements just enough of the watch side; replies go through the real codec."""

    def __init__(self, session: Session, kl_secret: str | None = None, chunk: int = 7):
        self.session = session
        self.kl_secret = kl_secret
        self.chunk = chunk
        self.reasm = wpp.Reassembler()
        self.sent: list[Message] = []
        self.challenge = bytes(range(16))

    async def send(self, msg: Message) -> None:
        raw = wpp.encode_message(msg)
        msg = wpp.decode_message(raw)          # what the watch would see
        self.sent.append(msg)
        for reply in self.respond(msg):
            data = wpp.encode_message(reply)
            for i in range(0, len(data), self.chunk):  # deliver in BLE-sized chunks
                for m in self.reasm.feed(data[i:i + self.chunk]):
                    asyncio.get_running_loop().call_soon(self.session.on_message, wpp.decode_message(m))

    def respond(self, msg: Message):
        c = msg.command
        if c == CMD["CMD_PROBE"]:
            if self.kl_secret is None:
                yield Message(c, [probe_reply()])
            else:
                yield Message(CMD["CMD_PROBE_CHALLENGE"],
                              [Obj.make("ProbeChallenge", mac=MAC, challenge=self.challenge)])
        elif c == CMD["CMD_PROBE_CHALLENGE"]:
            got = msg.find("ProbeChallengeResponse").get("answer")
            if got != auth.challenge_answer(self.challenge, MAC, self.kl_secret):
                yield Message(wpp.CMD_ERROR_REPLY, [Obj.make("Cmderror", cmd=c, err=-8)])
                return
            theirs = msg.find("ProbeChallenge").get("challenge")
            yield Message(CMD["CMD_PROBE"], [
                probe_reply(),
                Obj.make("ProbeChallengeResponse", answer=auth.challenge_answer(theirs, MAC, self.kl_secret))])
        elif c == CMD["CMD_VASISTAS_GET"]:
            vtype = msg.find("VasistasType").get("value")
            if vtype != 8:
                yield Message(wpp.CMD_ERROR_REPLY, [Obj.make("Cmderror", cmd=c, err=-3)])
                return
            yield Message(c, [Obj.make("WamVasistasHead", utc=1000), Obj.make("VasistasSpo2", spo2=97, quality=1, error=0)])
            yield Message(c, [Obj.make("WamVasistasHead", utc=1060), Obj.make("VasistasSpo2", spo2=96, quality=1, error=0)])
            yield Message(c, [Obj(wpp.TYPE_NULL, {})])
        else:
            yield Message(c, [])


def make(kl_secret=None) -> tuple[Session, FakeWatch]:
    s = Session()
    w = FakeWatch(s, kl_secret)
    s.attach(w)
    return s, w


def keys(secret: str) -> auth.PairingKeys:
    return auth.PairingKeys("AA", MAC, 42, secret, "adv")


def test_probe_unpaired_watch():
    s, w = make()
    res = asyncio.run(s.probe(None))
    assert not res.challenged and res.reply.get("mac") == MAC
    assert w.sent[0].find("AppProbe").fields == {"os": 1, "app": 1, "version": 202610080}


def test_probe_challenge_with_correct_secret():
    s, _ = make("geheim")
    res = asyncio.run(s.probe(keys("geheim")))
    assert res.challenged and res.authenticated and res.watch_verified


def test_probe_challenge_wrong_secret_raises_device_error():
    s, _ = make("geheim")
    with pytest.raises(wpp.DeviceError):
        asyncio.run(s.probe(keys("falsch")))


def test_probe_challenge_without_keys_explains_reset():
    s, _ = make("geheim")
    with pytest.raises(PermissionError, match="Werkseinstellungen"):
        asyncio.run(s.probe(None))


def test_vasistas_stream_is_grouped_by_epoch():
    s, w = make()
    epochs = asyncio.run(s.vasistas("spo2", 900))
    assert [e.utc for e in epochs] == [1000, 1060]
    assert epochs[0].objs[0].get("spo2") == 97
    req = w.sent[0]
    assert req.find("WamVasistasGet").fields == {"utcStart": 900, "max": 0}


def test_unsupported_category_raises():
    s, _ = make()
    with pytest.raises(wpp.DeviceError) as e:
        asyncio.run(s.vasistas("hrv", 0))
    assert e.value.err == -3


def test_keys_roundtrip(tmp_path, monkeypatch):
    monkeypatch.setattr(auth, "SECRETS_DIR", tmp_path)
    k = auth.PairingKeys.generate("AA:BB", MAC)
    assert len(k.kl_secret) == 32 and 0 < k.account_id < 2**31
    path = k.save()
    assert oct(path.stat().st_mode)[-3:] == "600"
    assert auth.PairingKeys.load("AA:BB") == k
