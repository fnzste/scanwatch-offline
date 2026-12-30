"""WPP message codec (see PROTOCOL.md §2).

Message:  [u8 0x01] [u16 cmd] [u16 payload length] [object]*
Object:   [u16 type] [u16 length] [data]
All integers big-endian. Strings and byte arrays: 1-byte length prefix.

Object layouts come from docs/generated/wpp_spec.json (extracted from the
Withings app by tools/extract_ids.py). Unknown or undecodable objects are kept
as raw bytes so nothing gets lost.
"""
from __future__ import annotations

import json
import struct
from dataclasses import dataclass, field
from pathlib import Path
from typing import Any

SPEC_PATH = Path(__file__).resolve().parents[2] / "docs" / "generated" / "wpp_spec.json"
_SPEC = json.loads(SPEC_PATH.read_text())

CMD: dict[str, int] = _SPEC["commands"]
CMD_NAME: dict[int, str] = {}
for _n, _v in sorted(CMD.items()):
    CMD_NAME.setdefault(_v, _n)

OBJ_BY_TYPE: dict[int, dict] = {int(k): v for k, v in _SPEC["objects"].items()}
OBJ_TYPE: dict[str, int] = {v["name"]: t for t, v in OBJ_BY_TYPE.items()}

CMD_ERROR_REPLY = 0x0100   # replies carrying a Cmderror object use this command
TYPE_NULL = 0x0100         # end-of-stream marker object
CMD_MASK = 0x3FFF          # upper two bits of the command field are flags

# Never written to logs/captures: our pairing secret and values derived from it.
SECRET_OBJECTS = {"AccountKey", "AdvKey", "UserSecret", "ProbeChallengeResponse"}
SECRET_FIELDS = {"secret", "userSecret", "answer"}

_SCALAR = {
    "i8": ">b", "u8": ">B", "i16": ">h", "u16": ">H",
    "i32": ">i", "u32": ">I", "i64": ">q", "u64": ">Q",
}


class WppError(Exception):
    pass


class DeviceError(WppError):
    """The watch answered with Cmderror."""

    NAMES = {-2: "busy", -3: "unsupported", -8: "invalid arguments", -9: "arguments not set"}

    def __init__(self, cmd: int, err: int):
        self.cmd, self.err = cmd, err
        super().__init__(f"{cmd_name(cmd)}: device error {err} ({self.NAMES.get(err, '?')})")


def cmd_name(cmd: int) -> str:
    return CMD_NAME.get(cmd & CMD_MASK, f"0x{cmd:04X}")


@dataclass
class Obj:
    type: int
    fields: dict[str, Any] = field(default_factory=dict)
    raw: bytes | None = None      # set when the object could not be decoded

    @property
    def name(self) -> str:
        spec = OBJ_BY_TYPE.get(self.type)
        return spec["name"] if spec else f"0x{self.type:04X}"

    @classmethod
    def make(cls, obj_name: str, /, **values: Any) -> "Obj":
        t = OBJ_TYPE[obj_name]
        spec_fields = [f for f, _ in OBJ_BY_TYPE[t]["fields"]]
        unknown = set(values) - set(spec_fields)
        if unknown:
            raise KeyError(f"{obj_name} has no field(s) {sorted(unknown)}; fields: {spec_fields}")
        missing = [f for f in spec_fields if f not in values]
        if missing:
            raise KeyError(f"{obj_name} missing field(s) {missing}")
        return cls(t, dict(values))

    def get(self, key: str, default: Any = None) -> Any:
        return self.fields.get(key, default)

    def _shown(self, k: str, v: Any) -> Any:
        if k in SECRET_FIELDS and self.name in SECRET_OBJECTS:
            return "***"
        return v.hex() if isinstance(v, bytes) else v

    def to_json(self) -> dict:
        """JSON for logs, captures and the database – pairing secrets are masked."""
        d: dict[str, Any] = {"type": self.type, "name": self.name}
        if self.raw is not None:
            d["raw"] = self.raw.hex()
        else:
            d["fields"] = {k: self._shown(k, v) for k, v in self.fields.items()}
        return d

    def __repr__(self) -> str:
        if self.raw is not None:
            return f"{self.name}(raw={self.raw.hex()})"
        inner = ", ".join(f"{k}={self._shown(k, v)!r}" for k, v in self.fields.items())
        return f"{self.name}({inner})"


@dataclass
class Message:
    cmd: int
    objs: list[Obj] = field(default_factory=list)
    kind: int = 0x01

    @property
    def command(self) -> int:
        return self.cmd & CMD_MASK

    @property
    def flags(self) -> int:
        return self.cmd >> 14

    def find(self, name: str) -> Obj | None:
        t = OBJ_TYPE[name]
        return next((o for o in self.objs if o.type == t), None)

    def find_all(self, name: str) -> list[Obj]:
        t = OBJ_TYPE[name]
        return [o for o in self.objs if o.type == t]

    @property
    def is_stream_end(self) -> bool:
        return any(o.type == TYPE_NULL for o in self.objs)

    def __repr__(self) -> str:
        flags = f" flags={self.flags}" if self.flags else ""
        return f"<{cmd_name(self.cmd)}{flags} {self.objs}>"


# --- field codec -------------------------------------------------------------

def _encode_field(kind: str, value: Any) -> bytes:
    if kind in _SCALAR:
        return struct.pack(_SCALAR[kind], value)
    if kind == "str":
        data = value.encode("utf-8")
        return struct.pack(">B", len(data)) + data
    if kind == "bytes":
        return struct.pack(">B", len(value)) + bytes(value)
    if kind.endswith("[]"):
        item = kind[:-2]
        return struct.pack(">B", len(value)) + b"".join(_encode_field(item, v) for v in value)
    raise WppError(f"cannot encode field kind {kind}")


def _decode_field(kind: str, buf: bytes, pos: int) -> tuple[Any, int]:
    if kind in _SCALAR:
        fmt = _SCALAR[kind]
        size = struct.calcsize(fmt)
        if pos + size > len(buf):
            raise WppError("truncated")
        return struct.unpack_from(fmt, buf, pos)[0], pos + size
    if kind in ("str", "bytes"):
        n = buf[pos]
        data = buf[pos + 1:pos + 1 + n]
        if len(data) != n:
            raise WppError("truncated")
        return (data.decode("utf-8", "replace") if kind == "str" else bytes(data)), pos + 1 + n
    if kind.endswith("[]"):
        n = buf[pos]
        pos += 1
        out = []
        for _ in range(n):
            v, pos = _decode_field(kind[:-2], buf, pos)
            out.append(v)
        return out, pos
    raise WppError(f"cannot decode field kind {kind}")


def encode_obj(obj: Obj) -> bytes:
    if obj.raw is not None:
        data = obj.raw
    else:
        spec = OBJ_BY_TYPE[obj.type]
        data = b"".join(_encode_field(kind, obj.fields[name]) for name, kind in spec["fields"])
    return struct.pack(">HH", obj.type, len(data)) + data


def decode_obj(t: int, data: bytes) -> Obj:
    spec = OBJ_BY_TYPE.get(t)
    if spec is None or not spec.get("decodable"):
        return Obj(t, raw=data)
    values: dict[str, Any] = {}
    pos = 0
    try:
        for name, kind in spec["fields"]:
            values[name], pos = _decode_field(kind, data, pos)
    except (WppError, IndexError):
        return Obj(t, raw=data)
    obj = Obj(t, values)
    if pos != len(data):
        # Newer firmware may append fields; keep the tail so nothing is lost.
        obj.fields["_extra"] = data[pos:]
    return obj


def encode_message(msg: Message) -> bytes:
    payload = b"".join(encode_obj(o) for o in msg.objs)
    return struct.pack(">BHH", msg.kind, msg.cmd, len(payload)) + payload


def decode_message(buf: bytes) -> Message:
    if len(buf) < 5:
        raise WppError("message shorter than header")
    kind, cmd, length = struct.unpack_from(">BHH", buf, 0)
    payload = buf[5:5 + length]
    if len(payload) != length:
        raise WppError(f"payload truncated: {len(payload)}/{length}")
    objs: list[Obj] = []
    pos = 0
    while pos + 4 <= len(payload):
        t, n = struct.unpack_from(">HH", payload, pos)
        data = payload[pos + 4:pos + 4 + n]
        if len(data) != n:
            raise WppError(f"object 0x{t:04X} truncated")
        objs.append(decode_obj(t, data))
        pos += 4 + n
    return Message(cmd, objs, kind)


def split_message(msg: Message, limit: int = 200) -> list[Message]:
    """Split like the app does (`yqx.k`): at most `limit` bytes per WPP message,
    objects are never cut; every part repeats the command."""
    if 5 + sum(4 + len(encode_obj(o)) - 4 for o in msg.objs) <= limit:
        return [msg]
    parts: list[Message] = []
    cur: list[Obj] = []
    size = 5
    for o in msg.objs:
        n = len(encode_obj(o))
        if cur and size + n > limit:
            parts.append(Message(msg.cmd, cur, msg.kind))
            cur, size = [], 5
        cur.append(o)
        size += n
    parts.append(Message(msg.cmd, cur, msg.kind))
    return parts


class Reassembler:
    """Joins BLE chunks into complete WPP messages using the header length."""

    def __init__(self) -> None:
        self.buf = bytearray()

    def feed(self, chunk: bytes) -> list[bytes]:
        self.buf += chunk
        out = []
        while len(self.buf) >= 5:
            length = struct.unpack_from(">H", self.buf, 3)[0]
            total = 5 + length
            if len(self.buf) < total:
                break
            out.append(bytes(self.buf[:total]))
            del self.buf[:total]
        return out
