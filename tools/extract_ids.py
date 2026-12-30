#!/usr/bin/env python3
"""Extract WPP command IDs and object type IDs from the jadx output.

Usage: extract_ids.py <jadx sources dir> <out dir>

Writes:
  commands.tsv  – name, decimal, hex          (from the command constant class)
  types.tsv     – type id, hex, class name    (from the WPP decoder switch)
  objects.md    – per object: type id, fields and read order (from initWithBytes)
"""
import re
import sys
from pathlib import Path

src = Path(sys.argv[1])
out = Path(sys.argv[2])
out.mkdir(parents=True, exist_ok=True)
dp = src / "defpackage"
objdir = src / "com/withings/comm/wpp/generated/object"

# --- commands -------------------------------------------------------------
cmd_file = next(p for p in dp.glob("*.java")
                if "CMD_ASSOCIATION_KEYS_SET =" in p.read_text(errors="ignore"))
cmds = re.findall(r"public static final short (CMD_\w+) = (-?\d+);", cmd_file.read_text())
cmds = sorted(((n, int(v)) for n, v in cmds), key=lambda x: x[1] & 0xFFFF)
with open(out / "commands.tsv", "w") as f:
    f.write("name\tdec\thex\n")
    for n, v in cmds:
        f.write(f"{n}\t{v & 0xFFFF}\t0x{v & 0xFFFF:04X}\n")
cmd_by_val = {v & 0xFFFF: n for n, v in cmds}

# --- object types (from each generated class's getType) ---------------------
types = {}
for p in sorted(objdir.glob("*.java")):
    t = p.read_text(errors="ignore")
    m = re.search(r"short getType\(\) \{\s*return ([^;]+);", t)
    if not m:
        continue
    expr = m.group(1).strip()
    val = None
    num = re.fullmatch(r"(?:\(short\)\s*)?(-?\d+)", expr)
    if num:
        val = int(num.group(1)) & 0xFFFF
    else:
        cm = re.search(r"(CMD_\w+)", expr)
        if cm:
            val = next((v & 0xFFFF for n, v in cmds if n == cm.group(1)), None)
    types[p.stem] = (val, expr, t)

with open(out / "types.tsv", "w") as f:
    f.write("type_dec\ttype_hex\tclass\n")
    for name, (val, expr, _) in sorted(types.items(), key=lambda x: (x[1][0] is None, x[1][0] or 0)):
        f.write(f"{'' if val is None else val}\t{'' if val is None else f'0x{val:04X}'}\t{name}\n")

# --- object layouts ---------------------------------------------------------
READ = re.compile(r"(?:this\.)?(\w+)\s*=\s*(?:\([\w\[\]]+\)\s*)?(read\w+)\(byteBuffer\)")
with open(out / "objects.md", "w") as f:
    f.write("# WPP-Objekte (automatisch extrahiert)\n\n")
    f.write("Feldreihenfolge = Lesereihenfolge in `initWithBytes`. Alle Werte Big-Endian.\n")
    f.write("Arrays/Strings: 1 Byte Anzahl bzw. Länge vorweg.\n\n")
    for name, (val, expr, t) in sorted(types.items()):
        body = re.search(r"void initWithBytes\(ByteBuffer byteBuffer\) \{(.*?)\n    \}", t, re.S)
        reads = READ.findall(body.group(1)) if body else []
        tid = "?" if val is None else f"{val} (0x{val:04X})"
        f.write(f"## {name} — Typ {tid}\n\n")
        if reads:
            for fld, fn in reads:
                f.write(f"- `{fld}`: {fn.replace('read', '')}\n")
        elif body:
            f.write("- (komplexes Layout, Quelle prüfen)\n")
        else:
            f.write("- (kein initWithBytes – nur senden)\n")
        f.write("\n")

# --- machine-readable spec for the prototype --------------------------------
import json

KIND = {
    "Byte": "i8", "UnsignedByte": "u8", "Short": "i16", "UnsignedShort": "u16",
    "Int": "i32", "UnsignedInt": "u32", "Long": "i64", "UnsignedLong": "u64",
    "String": "str", "ByteArray": "bytes",
    "UnsignedByteArray": "u8[]", "ShortArray": "i16[]", "UnsignedShortArray": "u16[]",
    "IntArray": "i32[]", "UnsignedIntArray": "u32[]",
}
spec = {"commands": {n: v & 0xFFFF for n, v in cmds}, "objects": {}}
for name, (val, expr, t) in types.items():
    if val is None:
        continue
    body = re.search(r"void initWithBytes\(ByteBuffer byteBuffer\) \{(.*?)\n    \}", t, re.S)
    reads = READ.findall(body.group(1)) if body else []
    fields = [[fld, KIND.get(fn.replace("read", ""), "?" + fn)] for fld, fn in reads]
    spec["objects"][str(val)] = {"name": name, "fields": fields, "decodable": body is not None}
with open(out / "wpp_spec.json", "w") as f:
    json.dump(spec, f, indent=1, sort_keys=True)

print(f"{len(cmds)} commands, {len(types)} object classes -> {out}")
