import hashlib
import struct


from scanwatch import auth, wpp
from scanwatch.wpp import Message, Obj


def test_command_ids_match_protocol_doc():
    assert wpp.CMD["CMD_PROBE"] == 0x0101
    assert wpp.CMD["CMD_PROBE_CHALLENGE"] == 0x0128
    assert wpp.CMD["CMD_ASSOCIATION_KEYS_SET"] == 0x0134
    assert wpp.CMD["CMD_VASISTAS_GET"] == 0x0978
    assert wpp.CMD["CMD_WAM_VASISTAS_GET"] == 0x0506


def test_encode_probe_message():
    msg = Message(wpp.CMD["CMD_PROBE"], [Obj.make("AppProbe", os=1, app=1, version=202610080)])
    raw = wpp.encode_message(msg)
    # header: kind, cmd, payload len (4 TLV header + 6 data)
    assert raw[:5] == bytes([0x01, 0x01, 0x01, 0x00, 0x0A])
    # object: type 0x012A, len 6, os, app, version
    assert raw[5:] == bytes([0x01, 0x2A, 0x00, 0x06, 0x01, 0x01]) + struct.pack(">I", 202610080)


def test_roundtrip_probe_reply():
    reply = Obj.make(
        "ProbeReply", vid=1, pid=2, name="ScanWatch 2", mac="00:24:e4:aa:bb:cc", secret="",
        hardVersion=3, mfgId="X", blVersion=4, softVersion=5, rescueVersion=6,
    )
    raw = wpp.encode_message(Message(0x0101, [reply]))
    back = wpp.decode_message(raw)
    assert back.command == 0x0101
    assert back.objs[0].fields == reply.fields
    assert back.objs[0].name == "ProbeReply"


def test_unknown_and_truncated_objects_stay_raw():
    payload = struct.pack(">HH", 0x7FFF, 2) + b"\xAB\xCD"          # unknown type
    payload += struct.pack(">HH", wpp.OBJ_TYPE["VasistasSpo2"], 2) + b"\x00\x62"  # too short
    raw = struct.pack(">BHH", 1, 0x0978, len(payload)) + payload
    msg = wpp.decode_message(raw)
    assert msg.objs[0].raw == b"\xAB\xCD"
    assert msg.objs[1].raw == b"\x00\x62"


def test_extra_trailing_bytes_are_kept():
    data = struct.pack(">HHH", 97, 1, 0) + b"\xEE"
    payload = struct.pack(">HH", wpp.OBJ_TYPE["VasistasSpo2"], len(data)) + data
    msg = wpp.decode_message(struct.pack(">BHH", 1, 0x0978, len(payload)) + payload)
    obj = msg.objs[0]
    assert obj.fields["spo2"] == 97 and obj.fields["_extra"] == b"\xEE"


def test_stream_end_and_error_detection():
    end = Message(0x0978, [Obj(wpp.TYPE_NULL, {})])
    assert end.is_stream_end
    err = wpp.decode_message(wpp.encode_message(
        Message(wpp.CMD_ERROR_REPLY, [Obj.make("Cmderror", cmd=0x0978, err=-3)])))
    assert err.find("Cmderror").fields == {"cmd": 0x0978, "err": -3}


def test_reassembler_handles_split_and_joined_chunks():
    a = wpp.encode_message(Message(0x0101, [Obj.make("AppProbe", os=1, app=1, version=7)]))
    b = wpp.encode_message(Message(0x0115, []))
    r = wpp.Reassembler()
    stream = a + b
    out = []
    for i in range(0, len(stream), 3):
        out += r.feed(stream[i:i + 3])
    assert out == [a, b]


def test_flags_are_masked():
    msg = Message(0x4000 | 0x0978)
    assert msg.command == 0x0978 and msg.flags == 1


def test_challenge_answer_matches_app_formula():
    challenge = bytes(range(16))
    mac = "00:24:E4:AA:BB:CC"
    secret = "abc"
    expected = hashlib.sha1(challenge + mac.encode() + secret.encode()).digest()
    assert auth.challenge_answer(challenge, mac, secret) == expected


def test_secrets_are_masked_in_logs():
    o = Obj.make("AccountKey", id=1, secret="topsecret")
    assert "topsecret" not in repr(o)
    assert o.to_json()["fields"]["secret"] == "***"
    assert wpp.decode_message(wpp.encode_message(Message(0x0134, [o]))).objs[0].fields["secret"] == "topsecret"


def test_split_message_like_app():
    objs = [Obj.make("FeatureTagsDeprecated", id=i, startTime=0, endTime=0) for i in range(30)]
    parts = wpp.split_message(Message(0x0987, objs))
    assert len(parts) > 1
    assert all(len(wpp.encode_message(p)) <= 200 for p in parts)
    assert [o for p in parts for o in p.objs] == objs
    assert wpp.split_message(Message(0x0101, objs[:2])) == [Message(0x0101, objs[:2])]


def test_alarm_encoding_matches_app():
    from scanwatch.session import AlarmSpec, parse_days
    assert parse_days("werktags") == 0b0111110          # Mo..Fr = bits 1..5
    assert parse_days("so,sa") == 0b1000001
    a = AlarmSpec(6, 45, parse_days("mo,mi"), smart_min=20)
    o = a.to_obj()
    assert o.fields == {"hour": 6, "minute": 45, "wday": 0x80 | 0b0001010, "mday": 0, "month": 0,
                        "year": 0, "span": 20}
    assert AlarmSpec.from_obj(o) == a
