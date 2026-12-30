"""ScanWatch 2 offline prototype.

    python -m scanwatch scan                 # find the watch
    python -m scanwatch gatt  ADDR           # list GATT services (no WPP traffic)
    python -m scanwatch probe ADDR           # read device info (changes nothing)
    python -m scanwatch pair  ADDR --height 180 --weight 75 --birth 1985-06-01 --gender m --name Franz
    python -m scanwatch sync  ADDR           # fetch HR, SpO2, sleep, ... into data/scanwatch.sqlite
    python -m scanwatch show  ADDR           # print what is stored

Every session is logged to captures/<time>-<cmd>.jsonl (raw bytes + decoded).
"""
from __future__ import annotations

import argparse
import asyncio
import contextlib
import datetime as dt
import json
import logging
import sys
import time
from pathlib import Path

from bleak import BleakClient, BleakScanner
from bleak.exc import BleakError

from . import auth, wpp
from .session import AlarmSpec, parse_days, CATEGORIES, DEFAULT_FEATURES, FEATURES, MEASURE_TYPES, SIGNAL_TYPES, Session
from .store import Store
from .transport import PREFERRED_NOTIFY_CHANNELS, Capture, WppTransport

ROOT = Path(__file__).resolve().parents[2]
log = logging.getLogger("scanwatch")

DEFAULT_SYNC = ["motion", "spo2", "hrv", "respiratory_rate", "core_temperature", "body"]


@contextlib.asynccontextmanager
async def connect(address: str, command: str, *, bond: bool = False, start_wpp: bool = True,
                  channel: int | None = None):
    stamp = time.strftime("%Y%m%d-%H%M%S")
    capture = Capture(ROOT / "captures" / f"{stamp}-{command}.jsonl")
    capture.write(ev="session", cmd=command, address=address)
    print(f"Suche {address} …")
    # The watch advertises slowly (esp. right after a connection) and may rotate its
    # address, so wait long and fall back to the advertised name.
    device = await BleakScanner.find_device_by_filter(
        lambda d, adv: d.address.upper() == address.upper()
        or (adv.local_name or "").startswith("ScanWatch"),
        timeout=45.0)
    if device is not None and device.address.upper() != address.upper():
        print(f"  Uhr meldet sich jetzt unter {device.address} ({device.name})")
    if device is None:
        raise wpp.WppError(f"{address} nicht gefunden – Uhr in der Nähe und wach? (Krone drücken)")
    client = BleakClient(device, timeout=30.0)
    session = Session()
    transport = WppTransport(client, capture, session.on_message,
                             (channel,) if channel else PREFERRED_NOTIFY_CHANNELS)
    session.attach(transport)
    print(f"Verbinde mit {address} …")
    await client.connect()
    try:
        if bond:
            print("BLE-Bonding …")
            await client.pair()
            capture.write(ev="bonded")
        if start_wpp:
            await transport.start()
            print(f"WPP-Transport: Variante {transport.variant}, MTU {client.mtu_size}")
        yield client, transport, session
    finally:
        with contextlib.suppress(Exception):
            if start_wpp and client.is_connected:
                await transport.stop()
        await client.disconnect()
        capture.write(ev="end", unsolicited=[repr(m) for m in session.unsolicited])
        capture.close()
        print(f"Mitschnitt: {capture.f.name if capture.f else '-'}")


def print_probe(res) -> None:
    r = res.reply
    print(f"  Name:       {r.get('name')}")
    print(f"  MAC:        {r.get('mac')}")
    print(f"  Firmware:   {r.get('softVersion')} (Bootloader {r.get('blVersion')}, HW {r.get('hardVersion')})")
    print(f"  VID/PID:    {r.get('vid')}/{r.get('pid')}   mfgId {r.get('mfgId')}")
    if res.challenged:
        print(f"  Anmeldung:  per Challenge, Gegenprüfung der Uhr {'OK' if res.watch_verified else 'nicht bestätigt'}")
    else:
        print("  Anmeldung:  keine verlangt (Uhr ist nicht gekoppelt)")


# --- commands -----------------------------------------------------------------

async def cmd_scan(args) -> None:
    print(f"Suche {args.timeout:.0f} s …")
    found = await BleakScanner.discover(timeout=args.timeout, return_adv=True)
    for dev, adv in sorted(found.values(), key=lambda x: -x[1].rssi):
        name = adv.local_name or dev.name or ""
        uuids = [u for u in adv.service_uuids]
        withings = any("E1BA-DFB7" in u.upper() or u.upper().startswith("0000999") for u in uuids) \
            or any(k in name.lower() for k in ("scanwatch", "withings", "hwa"))
        if withings or args.all:
            print(f"{dev.address}  {adv.rssi:4d} dBm  {name!r}  {uuids}")


async def cmd_gatt(args) -> None:
    async with connect(args.address, "gatt", start_wpp=False) as (_c, transport, _s):
        print("\n".join(transport.describe_gatt()))


async def cmd_probe(args) -> None:
    keys = auth.PairingKeys.load(args.address)
    async with connect(args.address, "probe", channel=args.channel) as (_c, transport, session):
        print("\n".join(transport.describe_gatt()))
        res = await session.probe(keys)
        print("Probe:")
        print_probe(res)
        with contextlib.suppress(wpp.WppError, TimeoutError):
            bat = await session.battery()
            if bat:
                print(f"  Batterie:   {bat.get('batteryPercent')} % ({bat.get('batteryMv')} mV)")


async def cmd_pair(args) -> None:
    existing = auth.PairingKeys.load(args.address)
    if existing and not args.force:
        sys.exit("Für diese Uhr gibt es schon Schlüssel in secrets/. Mit --force neu koppeln.")
    birth = int(dt.datetime.fromisoformat(args.birth).replace(tzinfo=dt.timezone.utc).timestamp())
    async with connect(args.address, "pair", bond=not args.no_bond, channel=args.channel) as (_c, _t, session):
        res = await session.probe(None)
        print("Probe:")
        print_probe(res)
        keys = auth.PairingKeys.generate(args.address, res.reply.get("mac"),
                                         kl_len=args.secret_len, adv_len=args.secret_len)
        print("Setze Zeit …");            await session.set_time()
        print("Setze Schlüssel …");       await session.set_association_keys(keys)
        path = keys.save()                 # save right away: the watch now expects these keys
        print(f"  gespeichert in {path}")
        print("Setze Benutzer …")
        await session.set_user(keys, height_cm=args.height, weight_kg=args.weight, birth_unix=birth,
                               gender=0 if args.gender == "m" else 1, first_name=args.name)
        print("Setup OK …");              await session.command("CMD_SETUP_OK")
    print("Fertig. Test der Anmeldung mit: python -m scanwatch probe", args.address)


async def cmd_sync(args) -> None:
    keys = auth.PairingKeys.load(args.address)
    if keys is None:
        sys.exit("Keine Schlüssel für diese Uhr – zuerst 'pair' ausführen.")
    store = Store()
    since_override = int(time.time() - args.days * 86400) if args.days else None
    async with connect(args.address, "sync", channel=args.channel) as (_c, _t, session):
        res = await session.probe(keys)
        print_probe(res)
        await session.set_time()
        for cat in args.categories:
            since = since_override if since_override is not None else store.last_utc(args.address, cat)
            since = since + 1 if since else 0
            print(f"{cat:18s} seit {dt.datetime.fromtimestamp(since):%Y-%m-%d %H:%M} … ", end="", flush=True)
            try:
                epochs = await session.vasistas(cat, since)
            except wpp.DeviceError as e:
                print(f"nicht unterstützt ({e})")
                continue
            n = store.save_epochs(args.address, cat, epochs)
            print(f"{len(epochs)} Abschnitte, {n} Werte")
        # Spot measurements with signals (ECG, SpO2, ...) – DeviceWithSignalSyncConversation
        for stype in SIGNAL_TYPES:
            try:
                measures = await session.stored_signals(stype)
            except wpp.DeviceError as e:
                print(f"Signaltyp {stype}: nicht abrufbar ({e})")
                continue
            print(f"Signaltyp {stype}: {len(measures)} Messung(en)")
            for m in measures:
                when = dt.datetime.fromtimestamp(m.meta.get("time"))
                vals = ", ".join(f"{MEASURE_TYPES.get(ty, f'Typ {ty}')}={v:g}" for ty, v in m.values())
                sm = m.signal_meta
                sig = (f", Signal {sm.get('samplingFreq')} Hz, {len(m.samples)} Byte" if sm else "")
                print(f"  {when:%Y-%m-%d %H:%M}  uid {m.uid}: {vals}{sig}")
                store.save_measure(args.address, m)
                if sm is not None:
                    store.save_signal(args.address, m)
                if args.delete and sm is not None:
                    await session.delete_stored_signal(m)
                    print("    auf der Uhr gelöscht")
        if args.sleep_summary:
            with contextlib.suppress(wpp.WppError, TimeoutError):
                summ = await session.sleep_summary(int(time.time() - 3 * 86400))
                print(f"Schlafzusammenfassung (experimentell): {summ}")
                store.save_objects(args.address, "sleep_summary", int(time.time()), summ)
        await session.command("CMD_SYNC_OK")


async def cmd_unlock(args) -> None:
    keys = auth.PairingKeys.load(args.address)
    if keys is None:
        sys.exit("Keine Schlüssel für diese Uhr – zuerst 'pair' ausführen.")
    for f in args.ids:
        print(f"  {f:3d}  {FEATURES.get(f, '(unbekannt)')}")
    async with connect(args.address, "unlock", channel=args.channel) as (_c, _t, session):
        await session.probe(keys)
        await session.set_feature_tags(args.ids, [0, keys.account_id])
    print("Feature-Tags gesetzt.")


def cmd_show(args) -> None:
    store = Store()
    q = """SELECT category, utc, obj, fields FROM sample WHERE device=? AND utc >= ?
           ORDER BY utc"""
    since = int(time.time() - args.days * 86400)
    counts: dict[str, int] = {}
    for cat, utc, obj, fields in store.db.execute(q, (args.address, since)):
        counts[f"{cat}/{obj.split('#')[0]}"] = counts.get(f"{cat}/{obj.split('#')[0]}", 0) + 1
        if args.verbose:
            f = json.loads(fields).get("fields", {})
            print(f"{dt.datetime.fromtimestamp(utc):%Y-%m-%d %H:%M}  {cat:10s} {obj:22s} {f}")
    for k, v in sorted(counts.items()):
        print(f"{v:7d}  {k}")


async def cmd_alarm(args) -> None:
    keys = auth.PairingKeys.load(args.address)
    async with connect(args.address, "alarm", channel=args.channel) as (_c, _t, session):
        await session.probe(keys)
        current, enabled = await session.get_alarms()
        if args.action == "set":
            hh, mm = (int(x) for x in args.time.split(":"))
            new = AlarmSpec(hh, mm, parse_days(args.days), args.smart, True, args.once)
            alarms = ([] if args.replace else [a for a in current if (a.hour, a.minute) != (hh, mm)]) + [new]
            await session.set_alarms(alarms)
        elif args.action == "off":
            if args.time:
                hh, mm = (int(x) for x in args.time.split(":"))
                await session.set_alarms([a for a in current if (a.hour, a.minute) != (hh, mm)])
            else:
                await session.set_alarms([])
        if args.action != "list":
            current, enabled = await session.get_alarms()
        print(f"Wecker ({'global an' if enabled else 'global aus' if enabled is not None else '?'}):")
        for a in current:
            print("  " + a.describe())
        if not current:
            print("  keine")


async def cmd_lang(args) -> None:
    keys = auth.PairingKeys.load(args.address)
    async with connect(args.address, "lang", channel=args.channel) as (_c, _t, session):
        await session.probe(keys)
        print(f"Sprache der Uhr: {await session.get_locale()}")
        if args.language:
            await session.set_locale(args.language.lower())
            print(f"Gesetzt auf:     {await session.get_locale()}")


def cmd_ecg(args) -> None:
    """Export ECG recordings (signal type 13) as CSV in mV – conversion is an inference."""
    import struct
    store = Store()
    rows = store.db.execute("SELECT utc, meta, samples FROM signal2 WHERE device=? AND signal_type=13 "
                            "ORDER BY utc", (args.address,)).fetchall()
    if not rows:
        print("Keine EKG-Aufzeichnung gespeichert – zuerst 'sync'.")
        return
    out_dir = ROOT / "data" / "ecg"
    out_dir.mkdir(parents=True, exist_ok=True)
    for utc, meta_json, samples in rows:
        meta = {o["name"]: o.get("fields", {}) for o in json.loads(meta_json)}
        sm, uc = meta["StoredSignalMeta"], meta.get("UnitConversionParameters", {})
        ch, fs = sm["channel"], sm["samplingFreq"]
        offset, gain = uc.get("offset", 0), uc.get("gain", 1) or 1
        n = len(samples) // 2
        vals = struct.unpack(f"<{n}h", samples[:n * 2])
        path = out_dir / f"{dt.datetime.fromtimestamp(utc):%Y%m%d-%H%M%S}.csv"
        with open(path, "w") as f:
            f.write("t_s," + ",".join(f"ch{c + 1}_mV" for c in range(ch)) + "\n")
            for i in range(0, n - ch + 1, ch):
                frame = vals[i:i + ch]
                mv = [(frame[0] + offset) / gain] + [v / gain for v in frame[1:]]
                f.write(f"{i // ch / fs:.4f}," + ",".join(f"{v:.4f}" for v in mv) + "\n")
        print(f"{path}  ({n // ch / fs:.1f} s, {fs} Hz, {ch} Kanäle)")


def main() -> None:
    p = argparse.ArgumentParser(prog="scanwatch", description=__doc__,
                                formatter_class=argparse.RawDescriptionHelpFormatter)
    p.add_argument("-v", "--debug", action="store_true", help="WPP-Nachrichten ausgeben")
    sub = p.add_subparsers(dest="cmd", required=True)

    s = sub.add_parser("scan"); s.add_argument("--timeout", type=float, default=10.0)
    s.add_argument("--all", action="store_true", help="alle BLE-Geräte zeigen")
    sub.add_parser("gatt").add_argument("address")
    s = sub.add_parser("probe"); s.add_argument("address")

    s = sub.add_parser("pair")
    s.add_argument("address")
    s.add_argument("--height", type=int, required=True, help="Größe in cm")
    s.add_argument("--weight", type=float, required=True, help="Gewicht in kg")
    s.add_argument("--birth", required=True, help="Geburtsdatum YYYY-MM-DD")
    s.add_argument("--gender", choices=["m", "f"], required=True)
    s.add_argument("--name", default="User")
    s.add_argument("--no-bond", action="store_true", help="kein BLE-Bonding")
    s.add_argument("--secret-len", type=int, default=32, help="Länge der erzeugten Schlüssel (Hex-Zeichen)")
    s.add_argument("--force", action="store_true")

    s = sub.add_parser("sync")
    s.add_argument("address")
    s.add_argument("--categories", nargs="+", default=DEFAULT_SYNC, choices=list(CATEGORIES))
    s.add_argument("--days", type=float, help="Zeitraum erzwingen statt ab letztem Sync")
    s.add_argument("--sleep-summary", action="store_true", help="CMD_SLEEP_ACTIVITY_GET testen")
    s.add_argument("--delete", action="store_true", help="Einzelmessungen nach dem Speichern auf der Uhr löschen")

    s = sub.add_parser("unlock", help="Funktionen freischalten (Feature-Tags)")
    s.add_argument("address")
    s.add_argument("--ids", type=int, nargs="+", default=DEFAULT_FEATURES)

    s = sub.add_parser("alarm", help="Wecker anzeigen/setzen/löschen")
    s.add_argument("address")
    s.add_argument("action", choices=["list", "set", "off"])
    s.add_argument("time", nargs="?", help="HH:MM")
    s.add_argument("--days", default="all", help="all | werktags | wochenende | mo,di,mi,do,fr,sa,so")
    s.add_argument("--smart", type=int, default=0, help="Smart-Wake-Fenster in Minuten (z. B. 20)")
    s.add_argument("--once", action="store_true", help="nur einmal")
    s.add_argument("--replace", action="store_true", help="alle anderen Wecker entfernen")

    s = sub.add_parser("lang", help="Sprache der Uhr anzeigen/setzen (ISO 639-1, z. B. de, en, fr)")
    s.add_argument("address")
    s.add_argument("language", nargs="?")

    s = sub.add_parser("ecg", help="EKG-Aufzeichnungen als CSV exportieren")
    s.add_argument("address")

    s = sub.add_parser("show")
    s.add_argument("address")
    s.add_argument("--days", type=float, default=2)
    s.add_argument("--verbose", action="store_true")

    for name, sp in sub.choices.items():
        if name in ("probe", "pair", "sync", "unlock", "lang", "alarm"):
            sp.add_argument("--channel", type=int, choices=[3, 4], help="WPP-Kanal erzwingen (5 ist ein TLS-Tunnel zu Withings)")

    args = p.parse_args()
    logging.basicConfig(level=logging.DEBUG if args.debug else logging.INFO,
                        format="%(levelname)s %(name)s: %(message)s")
    if not args.debug:
        logging.getLogger("bleak").setLevel(logging.WARNING)

    if args.cmd in ("show", "ecg"):
        {"show": cmd_show, "ecg": cmd_ecg}[args.cmd](args)
        return
    handler = {"scan": cmd_scan, "gatt": cmd_gatt, "probe": cmd_probe,
               "pair": cmd_pair, "sync": cmd_sync, "unlock": cmd_unlock, "lang": cmd_lang, "alarm": cmd_alarm}[args.cmd]
    try:
        asyncio.run(handler(args))
    except (wpp.WppError, PermissionError, TimeoutError, BleakError) as e:
        sys.exit(f"Fehler: {type(e).__name__}: {e}")


if __name__ == "__main__":
    main()
