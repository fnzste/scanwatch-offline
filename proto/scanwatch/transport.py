"""BLE transport for WPP (PROTOCOL.md §1).

The WPP GATT service is the one whose UUID contains "5749-5448" ("WITH").
Characteristic number = 8th character of its UUID.

Variant A (channel 3/4): write + notifications on the same characteristic.
  The ScanWatch app switches to channel 4 after BLE bonding.
  Channel 5 carries a TLS tunnel to Withings servers and is never used here.
Variant B (channel 1/2): write to 1; a notification on 1 means "data ready",
  then the data is read from characteristic 2 (one read per notification).
"""
from __future__ import annotations

import asyncio
import json
import logging
import time
from pathlib import Path
from typing import Awaitable, Callable

from bleak import BleakClient
from bleak.backends.characteristic import BleakGATTCharacteristic

from . import wpp

log = logging.getLogger(__name__)

WPP_SERVICE_MARK = "5749-5448"
# Observed on a ScanWatch 2 (2026-11-04):
#   3 = WPP, works without BLE bonding
#   4 = WPP; subscribing without bonding makes the watch drop the link
#   5 = NOT WPP: TLS tunnel from the watch to hwa10-bswpp.withings.net – never use
PREFERRED_NOTIFY_CHANNELS = (3, 4)
TLS_TUNNEL_CHANNEL = 5


def channel_id(uuid: str) -> int:
    """Characteristic number as the Withings app computes it (`e4x.i`)."""
    u = uuid.upper()
    try:
        if "494E4753" in u:
            return int(u[4:8], 16)
        return int(u[7])
    except ValueError:
        return -1


class Capture:
    """Append-only JSONL log of every chunk and message (captures/ is gitignored)."""

    def __init__(self, path: Path | None):
        self.f = None
        if path:
            path.parent.mkdir(exist_ok=True)
            self.f = open(path, "a", buffering=1)

    def write(self, **entry) -> None:
        if self.f:
            entry["t"] = round(time.time(), 3)
            self.f.write(json.dumps(entry) + "\n")

    def close(self) -> None:
        if self.f:
            self.f.close()


class WppTransport:
    def __init__(self, client: BleakClient, capture: Capture,
                 on_message: Callable[[wpp.Message], Awaitable[None] | None],
                 channels: tuple[int, ...] = PREFERRED_NOTIFY_CHANNELS):
        self.channels = channels
        self.client = client
        self.capture = capture
        self.on_message = on_message
        self.reasm = wpp.Reassembler()
        self.chars: dict[int, BleakGATTCharacteristic] = {}
        self.variant = "?"
        self.write_char: BleakGATTCharacteristic | None = None
        self.read_char: BleakGATTCharacteristic | None = None
        self.notify_char: BleakGATTCharacteristic | None = None
        self._read_lock = asyncio.Lock()
        self._loop = asyncio.get_running_loop()

    # -- discovery ------------------------------------------------------------
    def describe_gatt(self) -> list[str]:
        lines = []
        for svc in self.client.services:
            mark = "  <- WPP" if WPP_SERVICE_MARK in svc.uuid.upper() else ""
            lines.append(f"service {svc.uuid}{mark}")
            for ch in svc.characteristics:
                lines.append(f"  char {ch.uuid}  id={channel_id(ch.uuid)}  [{','.join(ch.properties)}]")
        return lines

    def discover(self) -> None:
        svc = next((s for s in self.client.services if WPP_SERVICE_MARK in s.uuid.upper()), None)
        if svc is None:
            raise wpp.WppError("no WPP service (UUID containing 5749-5448) found")
        self.chars = {channel_id(c.uuid): c for c in svc.characteristics}
        self.capture.write(ev="gatt", service=svc.uuid,
                           chars={i: [c.uuid, c.properties] for i, c in self.chars.items()})

        for cid in self.channels:
            ch = self.chars.get(cid)
            if ch and ("notify" in ch.properties or "indicate" in ch.properties):
                self.variant = f"A/{cid}"
                self.write_char = self.notify_char = ch
                return
        if 1 in self.chars and 2 in self.chars:
            self.variant = "B/1+2"
            self.write_char = self.notify_char = self.chars[1]
            self.read_char = self.chars[2]
            return
        raise wpp.WppError(f"unknown WPP characteristic layout: ids {sorted(self.chars)}")

    async def start(self) -> None:
        self.discover()
        log.info("WPP transport variant %s", self.variant)
        assert self.notify_char is not None
        # BlueZ: AcquireNotify (fd passing) breaks with dbus-fast 5.x on Python 3.14
        # (EOFError in the unmarshaller); classic StartNotify works everywhere.
        await self.client.start_notify(self.notify_char, self._on_notify,
                                       bluez={"use_start_notify": True})

    async def stop(self) -> None:
        if self.notify_char is not None and self.client.is_connected:
            try:
                await self.client.stop_notify(self.notify_char)
            except Exception as e:  # noqa: BLE001 - best effort on teardown
                log.debug("stop_notify failed: %s", e)

    # -- receive --------------------------------------------------------------
    def _on_notify(self, char: BleakGATTCharacteristic, data: bytearray) -> None:
        self.capture.write(ev="notify", ch=channel_id(char.uuid), hex=bytes(data).hex())
        if self.read_char is not None:
            # Variant B: notification only signals data; fetch it from channel 2.
            self._loop.create_task(self._read_pending())
        else:
            self._feed(bytes(data))

    async def _read_pending(self) -> None:
        async with self._read_lock:
            assert self.read_char is not None
            data = bytes(await self.client.read_gatt_char(self.read_char))
            self.capture.write(ev="read", ch=2, hex=data.hex())
            self._feed(data)

    def _feed(self, chunk: bytes) -> None:
        for raw in self.reasm.feed(chunk):
            try:
                msg = wpp.decode_message(raw)
            except wpp.WppError as e:
                log.warning("undecodable message %s: %s", raw.hex(), e)
                self.capture.write(ev="rx_bad", hex=raw.hex(), err=str(e))
                continue
            self.capture.write(ev="rx", cmd=wpp.cmd_name(msg.cmd), flags=msg.flags,
                               objs=[o.to_json() for o in msg.objs])
            log.debug("<- %r", msg)
            res = self.on_message(msg)
            if asyncio.iscoroutine(res):
                self._loop.create_task(res)

    # -- send -----------------------------------------------------------------
    async def send(self, msg: wpp.Message) -> None:
        assert self.write_char is not None
        raw = wpp.encode_message(msg)
        masked = any(o.name in wpp.SECRET_OBJECTS for o in msg.objs)
        self.capture.write(ev="tx", cmd=wpp.cmd_name(msg.cmd), objs=[o.to_json() for o in msg.objs],
                           hex=None if masked else raw.hex())
        log.debug("-> %r", msg)
        chunk = max(20, (self.client.mtu_size or 23) - 3)
        for i in range(0, len(raw), chunk):
            await self.client.write_gatt_char(self.write_char, raw[i:i + chunk], response=False)
