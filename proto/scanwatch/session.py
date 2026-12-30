"""Request/response handling and the WPP conversations (PROTOCOL.md §4–6)."""
from __future__ import annotations

import asyncio
import logging
import os
import time
from dataclasses import dataclass, field

from . import auth, wpp
from .wpp import CMD, Message, Obj

log = logging.getLogger(__name__)

APP_VERSION = 202610080   # Withings app 26.42.0 – the watch may gate features on this

# Platform feature IDs (PlatformFeatureHelper); sent to the watch as feature tags.
FEATURES: dict[int, str] = {
    1: "onboarding-1 (Bedeutung unklar)",
    2: "onboarding-2 (Bedeutung unklar)",
    3: "SpO2 freigeschaltet",
    4: "EKG",
    5: "SpO2 automatisch im Schlaf",
    9: "Atem-Scan an",
    10: "Atem-Scan aktiviert",
    11: "Atem-Scan Modus Auto",
    13: "Unregelmäßiger Herzschlag",
    14: "Vorhofflimmern (AFib)",
    15: "SpO2 freigeschaltet (neu)",
    17: "Rhythmus-Überwachung an",
}
# 12 = "ECG activated but first measurement missing (US)" is a restriction – never set.
DEFAULT_FEATURES = sorted(FEATURES)

# Vasistas categories (VasistasSyncConversation.N/P)
CATEGORIES: dict[str, tuple[str, int | None]] = {
    "motion": ("CMD_WAM_VASISTAS_GET", None),   # + Version=3
    "body": ("CMD_BODY_VASISTAS_GET", None),
    "swim": ("CMD_VASISTAS_GET", 5),
    "pause": ("CMD_VASISTAS_GET", 6),
    "spo2": ("CMD_VASISTAS_GET", 8),
    "ahi": ("CMD_VASISTAS_GET", 9),
    "core_temperature": ("CMD_VASISTAS_GET", 10),
    "hrv": ("CMD_VASISTAS_GET", 11),
    "respiratory_rate": ("CMD_VASISTAS_GET", 12),
}


@dataclass
class ProbeResult:
    reply: Obj
    authenticated: bool          # a challenge was answered with our secret
    watch_verified: bool         # the watch answered our counter-challenge correctly
    challenged: bool


@dataclass
class Epoch:
    utc: int
    objs: list[Obj] = field(default_factory=list)


class Session:
    def __init__(self) -> None:
        self.transport = None   # set by attach()
        self._waiters: list[tuple[set[int], asyncio.Queue]] = []
        self.unsolicited: list[Message] = []

    def attach(self, transport) -> None:
        self.transport = transport

    # Called by the transport for every complete message.
    def on_message(self, msg: Message) -> None:
        delivered = False
        for cmds, q in self._waiters:
            if msg.command in cmds or msg.command == wpp.CMD_ERROR_REPLY:
                q.put_nowait(msg)
                delivered = True
        if not delivered:
            log.info("unsolicited: %r", msg)
            self.unsolicited.append(msg)

    async def request(self, cmd: str | int, objs: list[Obj] | None = None, *,
                      expect: set[int] | None = None, stream: bool = False,
                      timeout: float = 20.0) -> list[Message]:
        """Send a command and collect the reply.

        stream=False: return the first reply whose command is in `expect`.
        stream=True:  collect replies until one contains a Null object.
        """
        code = CMD[cmd] if isinstance(cmd, str) else cmd
        expect = expect or {code}
        q: asyncio.Queue = asyncio.Queue()
        waiter = (expect, q)
        self._waiters.append(waiter)
        replies: list[Message] = []
        try:
            assert self.transport is not None
            for part in wpp.split_message(Message(code, objs or [])):
                await self.transport.send(part)
            deadline = time.monotonic() + timeout
            while True:
                remaining = deadline - time.monotonic()
                if remaining <= 0:
                    raise TimeoutError(f"{wpp.cmd_name(code)}: no {'end of stream' if stream else 'reply'} "
                                       f"after {timeout:.0f}s ({len(replies)} messages)")
                msg: Message = await asyncio.wait_for(q.get(), remaining)
                err = msg.find("Cmderror")
                if msg.command == wpp.CMD_ERROR_REPLY and err is not None:
                    if err.get("cmd") & wpp.CMD_MASK == code:
                        raise wpp.DeviceError(code, err.get("err"))
                    continue
                replies.append(msg)
                if not stream or msg.is_stream_end:
                    return replies
                deadline = time.monotonic() + timeout   # streams: timeout between messages
        finally:
            self._waiters.remove(waiter)

    async def command(self, cmd: str, *objs: Obj, timeout: float = 20.0) -> Message:
        return (await self.request(cmd, list(objs), timeout=timeout))[0]

    # -- conversations ----------------------------------------------------------
    async def probe(self, keys: auth.PairingKeys | None) -> ProbeResult:
        objs = [Obj.make("AppProbe", os=1, app=1, version=APP_VERSION),
                Obj.make("AppProbeOsVersion", osVersion=34)]
        reply = (await self.request("CMD_PROBE", objs,
                                    expect={CMD["CMD_PROBE"], CMD["CMD_PROBE_CHALLENGE"]}))[0]
        if reply.command == CMD["CMD_PROBE"]:
            pr = reply.find("ProbeReply")
            if pr is None:
                raise wpp.WppError(f"probe reply without ProbeReply: {reply!r}")
            return ProbeResult(pr, authenticated=False, watch_verified=False, challenged=False)

        ch = reply.find("ProbeChallenge")
        if ch is None:
            raise wpp.WppError(f"challenge without ProbeChallenge: {reply!r}")
        if keys is None:
            raise PermissionError(
                "Die Uhr verlangt eine Anmeldung (sie ist noch mit einer anderen App gekoppelt). "
                "Uhr auf Werkseinstellungen zurücksetzen oder gespeicherte Schlüssel verwenden.")
        mac = ch.get("mac")
        answer = auth.challenge_answer(ch.get("challenge"), mac, keys.kl_secret)
        ours = os.urandom(16)
        reply2 = (await self.request(
            "CMD_PROBE_CHALLENGE",
            [Obj.make("ProbeChallengeResponse", answer=answer),
             Obj.make("ProbeChallenge", mac=mac, challenge=ours)],
            expect={CMD["CMD_PROBE"]}))[0]
        pr = reply2.find("ProbeReply")
        if pr is None:
            raise PermissionError(f"Anmeldung abgelehnt: {reply2!r}")
        theirs = reply2.find("ProbeChallengeResponse")
        verified = theirs is not None and theirs.get("answer") == auth.challenge_answer(ours, mac, keys.kl_secret)
        return ProbeResult(pr, authenticated=True, watch_verified=verified, challenged=True)

    async def set_time(self) -> Message:
        now = time.time()
        offset = -time.altzone if time.localtime(now).tm_isdst > 0 else -time.timezone
        # Next DST transition is not computed here; repeat the current offset.
        return await self.command("CMD_TIME_SET", Obj.make(
            "TimeSet", utc=int(now), gmtOffset=offset, dstChangeTime=0, nextGmtOffset=offset))

    async def set_association_keys(self, keys: auth.PairingKeys) -> Message:
        return await self.command(
            "CMD_ASSOCIATION_KEYS_SET",
            Obj.make("AccountKey", id=keys.account_id, secret=keys.kl_secret),
            Obj.make("AdvKey", secret=keys.adv_key))

    async def set_user(self, keys: auth.PairingKeys, *, height_cm: int, weight_kg: float,
                       birth_unix: int, gender: int, first_name: str) -> Message:
        user = Obj.make("TrackerUser", id=keys.account_id, weight=int(weight_kg * 1000),
                        height=int(height_cm), gender=gender, birth=birth_unix, firstName=first_name)
        return await self.command("CMD_TRACKER_USER_SET", user,
                                  Obj.make("UserSecret", userSecret=keys.kl_secret))

    async def battery(self) -> Obj | None:
        return (await self.command("CMD_BATTERY_STATUS")).find("BatteryStatus")

    async def vasistas(self, category: str, since_utc: int) -> list[Epoch]:
        cmd, vtype = CATEGORIES[category]
        objs = [Obj.make("WamVasistasGet", utcStart=since_utc, max=0)]
        if category == "motion":
            objs.append(Obj.make("Version", value=3))
        elif vtype is not None:
            objs.append(Obj.make("VasistasType", value=vtype))
        msgs = await self.request(cmd, objs, stream=True, timeout=30.0)
        epochs: list[Epoch] = []
        for m in msgs:
            for o in m.objs:
                if o.name == "WamVasistasHead":
                    epochs.append(Epoch(o.get("utc")))
                elif o.type == wpp.TYPE_NULL:
                    continue
                elif epochs:
                    epochs[-1].objs.append(o)
                else:
                    epochs.append(Epoch(0, [o]))   # data before any head – keep it
        return epochs

    async def sleep_summary(self, since_utc: int) -> list[Obj]:
        """Experimental: the Withings app never sends this command (no caller found).

        Sleep for HWA09/10 comes from the motion vasistas (WamVasistasSleep.level).
        """
        msgs = await self.request("CMD_SLEEP_ACTIVITY_GET",
                                  [Obj.make("SleepActivityGet", fromUtc=since_utc)], timeout=10.0)
        return [o for m in msgs for o in m.find_all("SleepActivity")]

    async def set_feature_tags(self, feature_ids: list[int], owner_ids: list[int]) -> Message:
        """What FeatureTagsConversation sends: per owner (0 = device) an Id followed by
        one FeatureTagsDeprecated per enabled feature (no start/end date), then Null."""
        objs: list[Obj] = []
        for owner in owner_ids:
            objs.append(Obj.make("Id", value=owner))
            objs += [Obj.make("FeatureTagsDeprecated", id=f, startTime=0, endTime=0) for f in feature_ids]
        objs.append(Obj(wpp.TYPE_NULL, {}))
        return await self.command("CMD_FEATURE_TAGS_SET_DEPRECATED_V2", *objs)


# Withings measure types seen in StoredMeasureData (value * 10**exponent)
MEASURE_TYPES = {11: "Puls (bpm)", 54: "SpO2 (%)", 89: "Typ 89 (unbekannt)",
                 130: "EKG-Code (Bedeutung offen)",
                 135: "QRS (ms)", 136: "PR (ms)", 137: "QT (ms)", 138: "QTc (ms)"}


# Signal types the app requests for HWA09/10 (o8e.R())
SIGNAL_TYPES = (1, 4, 5)


@dataclass
class StoredMeasure:
    meta: Obj
    data: list[Obj] = field(default_factory=list)
    extra: list[Obj] = field(default_factory=list)
    signal_meta: Obj | None = None
    samples: bytes = b""

    @property
    def uid(self) -> int:
        return self.meta.get("uid")

    def values(self) -> list[tuple[int, float]]:
        return [(d.get("type"), d.get("value") * 10 ** d.get("exponent")) for d in self.data]


def group_stored_measures(objs: list[Obj]) -> list[StoredMeasure]:
    """StoredMeasureMeta starts a measurement; data, signal meta and sample chunks follow
    (GetHeartSignalMeasurementsConversation.Z)."""
    out: list[StoredMeasure] = []
    for o in objs:
        if o.name == "StoredMeasureMeta":
            out.append(StoredMeasure(o))
        elif not out or o.type == wpp.TYPE_NULL:
            continue
        elif o.name == "StoredMeasureData":
            out[-1].data.append(o)
        elif o.name == "StoredSignalMeta":
            out[-1].signal_meta = o
        elif o.name == "StoredSignalData":
            out[-1].samples += o.get("samples") or b""
        else:
            out[-1].extra.append(o)
    return out


async def stored_signals(self: "Session", signal_type: int) -> list[StoredMeasure]:
    sig = Obj.make("StoredSignalMeta", type=signal_type, samplingFreq=0, format=0, size=0,
                   resolution=0, channel=0)
    msgs = await self.request("CMD_STORED_MEASURE_SIGNAL_GET", [sig], stream=True, timeout=60.0)
    return group_stored_measures([o for m in msgs for o in m.objs])


async def delete_stored_signal(self: "Session", m: StoredMeasure) -> None:
    await self.request("CMD_STORED_MEASURE_SIGNAL_DEL", [Obj.make("Id", value=m.uid), m.signal_meta],
                       timeout=10.0)


Session.stored_signals = stored_signals
Session.delete_stored_signal = delete_stored_signal


async def get_locale(self: "Session") -> str | None:
    """CMD_LOCALE_GET → LocaleSet{locale}, an ISO 639-1 language code such as "de"."""
    ls = (await self.request("CMD_LOCALE_GET", [])) [0].find("LocaleSet")
    return ls.get("locale") if ls else None


async def set_locale(self: "Session", language: str) -> None:
    await self.request("CMD_LOCALE_SET", [Obj.make("LocaleSet", locale=language)])


Session.get_locale = get_locale
Session.set_locale = set_locale


# --- alarms (TrackerSetAlarmsConversation / hkx.h) ----------------------------
# Alarm.wday: bit 0 = Sunday … bit 6 = Saturday (AlarmRepeatView), bit 7 = alarm enabled.
# Alarm.span: smart-wake window in minutes. mday/month/year (year-2000): only for one-shot alarms.
WEEKDAYS = ["so", "mo", "di", "mi", "do", "fr", "sa"]
ALARM_ENABLED_BIT = 0x80


@dataclass
class AlarmSpec:
    hour: int
    minute: int
    days: int = 0x7F          # weekday bitmask, all days by default
    smart_min: int = 0
    enabled: bool = True
    once: bool = False

    def to_obj(self) -> Obj:
        wday = (self.days & 0x7F) | (ALARM_ENABLED_BIT if self.enabled else 0)
        mday = month = year = 0
        if self.once:
            import datetime as _dt
            now = _dt.datetime.now()
            at = now.replace(hour=self.hour, minute=self.minute, second=0, microsecond=0)
            if at <= now:
                at += _dt.timedelta(days=1)
            mday, month, year = at.day, at.month, at.year - 2000
        return Obj.make("Alarm", hour=self.hour, minute=self.minute, wday=wday,
                        mday=mday, month=month, year=year, span=self.smart_min)

    @classmethod
    def from_obj(cls, o: Obj) -> "AlarmSpec":
        w = o.get("wday")
        return cls(o.get("hour"), o.get("minute"), w & 0x7F, o.get("span"),
                   bool(w & ALARM_ENABLED_BIT), bool(o.get("mday")))

    def describe(self) -> str:
        d = self.days & 0x7F
        if d == 0x7F:
            days = "täglich"
        elif d == 0b0111110:
            days = "Mo–Fr"
        elif d == 0b1000001:
            days = "Sa+So"
        else:
            days = ",".join(n for i, n in enumerate(WEEKDAYS) if d & (1 << i)) or "nie"
        extra = (f", Smart Wake {self.smart_min} min" if self.smart_min else "") + (", einmalig" if self.once else "")
        return f"{self.hour:02d}:{self.minute:02d}  {days}{extra}  [{'an' if self.enabled else 'aus'}]"


def parse_days(spec: str) -> int:
    spec = spec.lower()
    presets = {"all": 0x7F, "täglich": 0x7F, "werktags": 0b0111110, "weekdays": 0b0111110,
               "wochenende": 0b1000001, "weekend": 0b1000001}
    if spec in presets:
        return presets[spec]
    mask = 0
    for part in spec.split(","):
        part = part.strip()[:2]
        alias = {"su": "so", "tu": "di", "we": "mi", "th": "do", "fr": "fr", "sa": "sa", "mo": "mo"}
        part = alias.get(part, part)
        if part not in WEEKDAYS:
            raise ValueError(f"unbekannter Tag: {part!r} (so,mo,di,mi,do,fr,sa | werktags | wochenende | all)")
        mask |= 1 << WEEKDAYS.index(part)
    return mask


async def get_alarms(self: "Session") -> tuple[list[AlarmSpec], bool | None]:
    alarms = [AlarmSpec.from_obj(o) for o in (await self.request("CMD_GET_ALARM", []))[0].find_all("Alarm")]
    try:
        en = (await self.request("CMD_GET_ALARM_ENABLED", []))[0].find("AlarmEnabled")
        enabled = bool(en.get("state")) if en else None
    except wpp.DeviceError:
        enabled = None
    return alarms, enabled


async def set_alarms(self: "Session", alarms: list[AlarmSpec]) -> None:
    await self.request("CMD_SET_ALARM", [a.to_obj() for a in alarms])
    # The app only ever sends state=1 (lnr, fmv); per-alarm on/off lives in wday bit 7.
    await self.request("CMD_SET_ALARM_ENABLED", [Obj.make("AlarmEnabled", state=1)])


Session.get_alarms = get_alarms
Session.set_alarms = set_alarms
