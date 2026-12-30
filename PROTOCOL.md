# WPP-Protokoll der ScanWatch 2 (HWA10)

Quelle: statische Analyse der Withings-App 26.42.0 (versionCode 202610080).
Nichts davon ist bisher an der Uhr beobachtet. Abweichungen im Test hier nachtragen.
Evidence und offene Punkte: `FINDINGS.md`. Vollständige ID-Tabellen: `docs/generated/`.

Gerätename intern: **HWA10** (ScanWatch 2), Code geteilt mit HWA09 (ScanWatch).

## 1. Bluetooth LE

### Service
- Der WPP-Service ist der GATT-Service, dessen UUID **`5749-5448`** („WITH“) enthält.
  **Beobachtet an der ScanWatch 2 (FW unbekannt, 2026-11-04):** `00000000-0000-5749-5448-494e47530000` („WITHINGS“),
  Characteristics `0000000N-0000-5749-5448-494e47530000` mit N = 3 (write-nr, notify), 4 (write, notify),
  5 (write, notify, indicate), 6/7/8 (read). Advertising: Name „ScanWatch 2 XX“, Service-UUID `FD77`.
- Advertising-/Scan-UUIDs, die in der App vorkommen (Geräteerkennung, nicht der Daten-Service):
  `00000001-E1BA-DFB7-C7F0-DA2B149DE289`, `00009999-0000-1000-8000-00805F9B34FB` u. a.

### Characteristics
- Nummer = 8. Zeichen der UUID (`uuid[7]`, dezimal).
  Ausnahme: UUIDs mit `494E4753` („INGS“) → Nummer = `uuid[4:8]` hexadezimal.
- CCCD für Notifications: `00002902-0000-1000-8000-00805f9b34fb`.

### Transport (wird zur Laufzeit gewählt, je nachdem welche Characteristic existiert)

| Variante | Schreiben | Empfangen |
|---|---|---|
| A (Kanal 3, 4 oder 5) | Characteristic N, Write Without Response | Notifications auf derselben Characteristic N |
| B (Standard, Kanal 1/2) | Characteristic 1 | Notification auf 1 = „Daten bereit“, dann **Read** von Characteristic 2 (je Notification ein Read) |

Die ScanWatch 2 bietet die Kanäle 3/4/5 an → Variante A. **Beobachtet (2026-11-04):**
- Kanal 3: WPP, funktioniert ohne Bonding (Probe beantwortet).
- Kanal 4: Abonnieren ohne Bonding → die Uhr trennt sofort die Verbindung.
- Kanal 5: **kein WPP**, sondern ein TLS-Tunnel der Uhr zum Server `hwa10-bswpp.withings.net`
  (Rahmen `03 03 03 …`, darin TLS-Records `16 03 03`). Die Uhr meldet sich darauf unaufgefordert. Nie benutzen.
- Bluetooth-Adresse ist zufällig-statisch (`F1:CD:…`); die echte MAC (`a4:7e:fa:…`) steht in `ProbeChallenge.mac`.

Laut Code: Bei HWA09/10 gehört **BLE-Bonding** zur Einrichtung
(`n8e.d` → `SetupBleBondConversation`); danach schaltet die App fest auf Kanal 4 (`jg3`).

### Fragmentierung
- Senden: WPP-Nachricht in Stücke zu `MTU − 3` Byte; nach jedem Stück auf den Write-Callback warten (Timeout 5 s, 3 Versuche).
- Empfangen: Stücke aneinanderhängen, bis `5 + Länge` (aus dem Header) Bytes da sind.
- Die App teilt große Nachrichten zusätzlich: über 200 Byte → mehrere WPP-Nachrichten mit demselben Befehl.

## 2. Nachrichtenformat (Big-Endian)

```
Nachricht:  [u8 0x01] [u16 Befehl] [u16 Länge der Nutzdaten] [Objekt]*
Objekt:     [u16 Typ] [u16 Länge] [Daten]
```

- Im Befehlsfeld sind nur die unteren 14 Bit der Befehl (`& 0x3FFF`). Bit 14 = `CMD_CHANNEL_SLAVE_REQUEST` (0x4000):
  gesetzt bei Anfragen, die von der Uhr ausgehen (z. B. `CMD_SYNC_REQUEST`, `CMD_NOTIFICATION_GET`), **und bei den Antworten
  der App darauf** (`n3s.a`: `cmd | 0x4000`). Ohne das Bit antwortet die Uhr mit `Cmderror -3`.
- Arrays und Strings in Objekten: 1 Byte Anzahl bzw. Länge vorweg, Strings als UTF-8.
- **Antwort-Streams:** mehrere Nachrichten mit demselben Befehl, am Ende ein Objekt `Null` (Typ 0x0100).
- **Fehler:** Antwort mit Befehl 0x0100 und Objekt `Cmderror{cmd, err}`.
  - `err = -2`: busy
  - `-3`: Befehl nicht unterstützt
  - `-8`: ungültige Argumente
  - `-9`: Argumente nicht gesetzt

## 3. Wichtige Befehle

| Befehl | ID | Zweck |
|---|---|---|
| CMD_PROBE | 0x0101 | Verbindungsaufbau, Geräteinfo |
| CMD_PROBE_CHALLENGE | 0x0128 | Challenge-Response-Anmeldung |
| CMD_ASSOCIATION_KEYS_SET | 0x0134 | Kopplungsschlüssel setzen |
| CMD_SETUP_OK | 0x0113 | Einrichtung abgeschlossen |
| CMD_SYNC_OK | 0x0115 | Sync abgeschlossen |
| CMD_CLOSE | 0x012F | Verbindung beenden |
| CMD_MTU_EXCH | 0x0155 | MTU aushandeln |
| CMD_TIME_SET | 0x0501 | Uhrzeit setzen |
| CMD_TRACKER_USER_SET | 0x0502 | Benutzer + Secret setzen |
| CMD_WAM_VASISTAS_GET | 0x0506 | Datenreihe „Motion“ (Schritte, Puls, Schlafstufen) |
| CMD_BODY_VASISTAS_GET | 0x0928 | Datenreihe „Body“ |
| CMD_VASISTAS_GET | 0x0978 | übrige Datenreihen (Typ als Parameter) |
| CMD_SLEEP_ACTIVITY_GET | 0x0957 | fertige Schlafzusammenfassung |
| CMD_GET_HR / CMD_GET_LIVE_HR | 0x0927 / 0x0948 | Puls abfragen / live |
| CMD_EVENTS_GET_V2 | 0x0993 | Ereignisse |

Vollständige Liste: `docs/generated/commands.tsv` (338 Befehle).

## 4. Anmeldung und Kopplung

### Probe
App → Uhr: `CMD_PROBE` mit
- `AppProbe` (0x012A): `os=1` (u8), `app=1` (u8), `version=202610080` (u32)
- optional `AppProbeOsVersion` (Android-SDK-Level)

Die Uhr antwortet auf eine von zwei Arten:
- **`CMD_PROBE` + `ProbeReply` (0x0101):** Die Uhr ist nicht gekoppelt bzw. zurückgesetzt, eine Anmeldung ist nicht nötig.
- **`CMD_PROBE_CHALLENGE` + `ProbeChallenge` (0x0122) `{mac: string, challenge: bytes}`:** Die Uhr ist gekoppelt und verlangt die Anmeldung (nächster Abschnitt).

### Challenge-Response
```
answer = SHA1(challenge ‖ mac_ascii ‖ klSecret_ascii)
```
App → Uhr: `CMD_PROBE_CHALLENGE` mit `ProbeChallengeResponse{answer}` und einer eigenen 16-Byte-Gegen-Challenge (`ProbeChallenge{challenge, mac}`).
Die Uhr antwortet mit `ProbeReply` und `ProbeChallengeResponse` auf die Gegen-Challenge. Die App prüft diese Antwort; je nach Firmware führt ein Fehler nur zu einem Log-Eintrag.

### Kopplung (eigene Schlüssel)
`CMD_ASSOCIATION_KEYS_SET` mit
- `AccountKey` (0x0135): `id` (u32), `secret` (String) = **klSecret**
- `AdvKey`: `secret` (String) = Advertising-Key

`CMD_TRACKER_USER_SET` mit `TrackerUser` (0x0503) `{id u32, weight u32 (g), height u32 (cm), gender u8, birth i32 (Unix-s), firstName str}`
und `UserSecret` (0x0513) `{userSecret = klSecret}`.

Format von `klSecret` und `AdvKey`: liefert normalerweise der Withings-Server (JSON `kl`, `advertise_key`), Format unbekannt.
Der Prototyp erzeugt 32 Hex-Zeichen (`--secret-len`).

Eine eigene App erzeugt `klSecret` und `AdvKey` selbst und speichert sie lokal.

## 5. Einrichtung (HWA09/10, Reihenfolge laut `Hwa0910InitConversation`)

1. UDI abfragen, Trageposition abfragen
2. Zeit setzen (`CMD_TIME_SET`, `TimeSet{utc u32, gmtOffset i32, dstChangeTime u32, nextGmtOffset i32}`), Uhrmodus setzen
3. Kopplungsschlüssel setzen, `TrackerUser` + `UserSecret` setzen
4. Schrittziel, Distanz-Einheit
5. Wecker, Sprache, EKG-Klassifizierungsregion, Temperatur-Einheit und -Kalibrierung
6. Bildschirme, Glance, Workout-Einstellungen, lokale Benachrichtigungen
7. Puls-Schwellen, Zeiger-Einstellungen, Deltas

Für den Prototyp reichen voraussichtlich die Schritte 2 und 3 plus `CMD_SETUP_OK`.

## 6. Sync (Reihenfolge laut `Hwa0910SyncConversation`)

Probe/Anmeldung → Batterie → Init (siehe 5.) → Datenreihen nacheinander → `CMD_SYNC_OK` → Ereignisse.

### Datenreihen („Vasistas“) abfragen

| Kategorie | Befehl | Parameter |
|---|---|---|
| Motion | 0x0506 | `WamVasistasGet{utcStart}` + `Version=3` |
| Body | 0x0928 | `WamVasistasGet{utcStart}` |
| Swim | 0x0978 | `WamVasistasGet` + `VasistasType=5` |
| Pause | 0x0978 | `VasistasType=6` |
| **SpO2** | 0x0978 | `VasistasType=8` |
| AHI | 0x0978 | `VasistasType=9` |
| Körpertemperatur | 0x0978 | `VasistasType=10` |
| HRV | 0x0978 | `VasistasType=11` |
| Atemfrequenz | 0x0978 | `VasistasType=12` |

- `WamVasistasGet` (0x0506): `utcStart` (u32, Sekunden), `max` (u16, nicht gesetzt = 0)
- `VasistasType` (0x0515): `value` (i32)
- `utcStart` = letzter gespeicherter Zeitstempel + 1 s
- Timeout pro Anfrage: 30 s

### Antwort
Ein Stream von Nachrichten. Jede Epoche beginnt mit `WamVasistasHead` (0x0601) `{utc u32}`, danach folgen die Datenobjekte der Epoche. Das Ende markiert `Null`.

Wichtige Datenobjekte:

| Objekt | Typ | Felder |
|---|---|---|
| WamVasistasDuration | 0x0602 | duration u16 |
| WamVasistasSleep | 0x0607 | level u16 |
| VasistasHeartrate | 0x0929 | heartrate u8, quality u8, temperature u16 |
| VasistasWristHr | 0x0931 | heartrate u8, quality u8 |
| Steps | 0x0956 | value i32 |
| VasistasSpo2 | 0x0995 | spo2 u16, quality u16, error u16 |
| VasistasHrv | 0x09D8 | hr u8, sdnn u16, rmssd u16, quality u8 |
| VasistasFlags | 0x099D | enabledFlags u16, supportedFlags u16 |

Skalierung (beobachtet):
- `VasistasCbt.temperature`: 1/1000 °C
- `VasistasSpo2.spo2`: Promille (980 = 98,0 %). Gültig nur bei `error = 0`; `error = 4` + `quality = 0` = keine Messung
  (Wert 1000 als Platzhalter), `error = 3` = unsicher. Kommt bei aktivierter Funktion 5 ca. alle 10 min in der Nacht.
- `VasistasHeartrate.heartrate`: bpm; `quality` meist 0, daher nicht als Filter brauchbar
- `VasistasRr.rr`: Atemzüge/min; `VasistasHrv.rmssd`/`sdnn`: ms

### Schlaf
Bei HWA09/10 kommen die Schlafstufen aus der Motion-Reihe: `WamVasistasSleep.level` pro Epoche.
Eine Epoche mit `WamVasistasSleep` gilt als SLEEP (`VasistasSyncConversation`), sonst DAY.

`level` (`com.withings.vasistas.model.SleepLevel`, Konstruktor `(ordinal, vasistasType, barHeight, …)` aus Smali):

| level | Phase | barHeight |
|---|---|---|
| 0 | Wach | 4 |
| 1 | Leicht | 2 |
| 2 | Tief | 1 |
| 3 | REM | 3 |
| 4 | Manuell | 1 |
| 5 | Unbestimmt | 2 |

**Nächte werden lokal in der App gebildet** (`e35`, LogCategory `SleepTrackComputation`), nicht vom Server:
- Epochendauer = `WamVasistasDuration.duration` (s), sonst 60 s
- neue Nacht, wenn die Epoche > 2 h nach dem Ende der laufenden Nacht beginnt
- Summen je Phase; Wach vor dem ersten Schlaf = Einschlafdauer, Wach am Ende = Aufstehdauer
- Aufwachzähler +1, wenn nach Schlafbeginn auf Wach wieder Schlaf folgt
- Nächte < 8 min werden verworfen
- **Beobachtet (Nacht 4./5.11., FW 3411):** 33 Epochen 00:56–07:53, lückenlos aneinander, variable Länge
  (1–52 min, gleiche Phasen werden zusammengefasst), alle Level 0–3. Ergebnis: 6 h 10 Schlaf, Tief 3 h 27,
  Leicht 57 min, REM 1 h 46, Wach 46 min, 2× aufgewacht.
- Der Schlaf-Score kommt aus `libsleepscore.so` (Eingabe: Phasensummen, Bettzeiten, Nacht-HR/HRV …) – nicht übernommen.

Weitere Skalierungen in der Motion-Reihe: `WamVasistasAwake.distance/ascent/descent` ÷ 100, `WamVasistasMetCal*.calories` ÷ 100,
`met` ÷ 100 + 1. `CMD_WAM_AUTO_SLEEP` wird nur für WAM-Tracker benutzt, die ScanWatch erkennt Schlaf selbst.

### Schlafzusammenfassung (unbenutzt)
**Die App sendet diesen Befehl nirgends.** `CMD_SLEEP_ACTIVITY_GET` mit `SleepActivityGet{fromUtc i32}` liefert `SleepActivity` (0x0949):
`startdate, enddate, awake, sleepLight, sleepDeep, sleepRem, wakeupcount, durationtosleep, completed` (je i32).
**Beobachtet:** FW 3411 antwortet mit `Cmderror -3` (nicht unterstützt).

## 7. Funktionen freischalten (Feature-Tags)

Die Original-App holt pro Benutzer eine Feature-Liste vom Server und reicht sie bei jedem Sync weiter
(`FeatureTagsConversation`). Ohne diese Tags verlangt die Uhr z. B. für SpO2 „erst Tutorial in der App“.

`CMD_FEATURE_TAGS_SET_DEPRECATED_V2` (0x0987):
```
[Id{owner=0}] [FeatureTagsDeprecated{id u16, startTime u32, endTime u32}]*   ← Gerät
[Id{owner=userId}] [FeatureTagsDeprecated …]*                                  ← je Benutzer
[Null]
```
Aufgeteilt in Nachrichten ≤ 200 Byte; die Uhr antwortet einmal mit `Null`. **Beobachtet: akzeptiert (FW 3411).**

Feature-IDs (`PlatformFeatureHelper`): 3/15 SpO2, 5 SpO2 im Schlaf, 4 EKG, 12 EKG-Sperre „erste Messung fehlt (US)“,
13 unregelmäßiger Herzschlag, 14 AFib, 17 Rhythmus-Überwachung, 9/10/11 Atem-Scan (10 aktiviert, 9 an, 11 Auto),
1/2 Onboarding (unklar), 6/7/8/16 im Code nicht referenziert, 22 hoher/niedriger Ruhepuls.

**Atmungs-Scan „Automatisch“ (Akku!):** Die Withings-App bekommt vom Server für Tag 9 einen Zeitraum (Owner-Start/Ende)
für die geplanten Scan-Nächte, einige Male pro Quartal (`m1m`: nächster Scan aus Start-/Enddatum). Diese Zeiten gehen
als `startTime`/`endTime` an die Uhr. Tag 9 **ohne** Zeitraum bedeutet: Scan jede Nacht, die LED leuchtet die ganze
Nacht. Beobachtet: so etwa 500 `VasistasAhi` pro Nacht und rund 14 % Akku pro Tag. Unsere App plant selbst
(18:00 bis 12:00 der geplanten Nacht, alle 21 Tage) und sendet die Tags wie Withings bei jedem Sync.

**Es gibt kein GET:** Die Liste ersetzt jedes Mal den kompletten Stand auf der Uhr. Wer einen Tag weglässt, schaltet die
Funktion ab. Unsere App sendet deshalb immer die volle Liste aus `HealthFeatures.tags()`.

Einstellungen wie auf der Geräteseite der Withings-App (`PlatformFeatureHelper.get*State`):

| Einstellung | Tags |
|---|---|
| Sauerstoffsättigung „Bei Bedarf“ / „Im Schlaf überwachen“ | 3 oder 15 aktiv; mit 5 = zusätzlich alle 30 min im Schlaf |
| Atmungs-Scan Aus / Automatisch / Immer an | 10; 10+9+11; 10+9 |
| Zeichen von VHF An / Aus | 13/14 mit bzw. ohne 17 |
| Hoher/Niedriger Ruhepuls | 22 + `CMD_THRESHOLDS_SET` (s. u.) |

`CMD_THRESHOLDS_SET` (2446), aus `SetHrThresholdsConversation`:
`[Id{userId}] [Threshold{id=1 hoch, enabled u8, exponent i8 = 0, value i32 bpm}] [Threshold{id=2 niedrig …}] [Null]`.
Withings-Standard ohne eigene Werte: hoch 140, niedrig 35, beide an. **Beobachtet: beide Befehle mit `Null` bestätigt
(FW 3411).**

## 8. Einzelmessungen und Signale (SpO2, EKG)

`CMD_STORED_MEASURE` (Waagen/Blutdruck) → bei der ScanWatch 2 `Cmderror -3`. Stattdessen pro Signaltyp
(HWA09/10: **1, 4, 5**, `o8e.R()`):

`CMD_STORED_MEASURE_SIGNAL_GET` (0x0147) mit `StoredSignalMeta{type, 0, 0, 0, 0, 0}` → Stream bis `Null`:
```
StoredMeasureMeta{uid, userIdCnt, userId[], attrib, time}
StoredMeasureData{value i32, type u16, exponent i16}   → Wert = value · 10^exponent
AlgorithmVersion, FirmwareVersion, AlgoParam …
StoredSignalMeta{type, samplingFreq, format, size, resolution, channel}
StoredSignalMetaExtend{duration, totalSize, filterBank}
UnitConversionParameters{offset, gain, qfix}
TrackerWearPos
StoredSignalData{samples}*        → aneinanderhängen bis totalSize
```
Löschen: `CMD_STORED_MEASURE_SIGNAL_DEL` mit `Id{uid}` + `StoredSignalMeta`. **`uid` ist bei FW 3411 immer 0.**

**Beobachtet (FW 3411):**

| Signaltyp | Messung | Werte | Signal |
|---|---|---|---|
| 1 | EKG | Typ 130 = 9 (Einstufung der Uhr, s. u.: 9 = Sinusrhythmus), Typ 11 = Puls 53 | Typ 13, 300 Hz, int16 LE, 2 Kanäle verschachtelt, 30 s, 36 000 Byte; `offset −8192, gain 1610` |

**EKG-Einstufung (Messtyp 130)**, wie die App sie außerhalb der USA anzeigt (`tzl`, `p9m`, `dnt`):
2 nicht eindeutig (andere Rhythmusstörung), 5 schlechte Aufnahme, 6 niedrige HF (< 50), 7 hohe HF (> 150),
9 Sinusrhythmus (50 bis 99, regelmäßig), 10 hohe HF ohne VHF-Zeichen (100 bis 150), 11 Vorhofflimmern (50 bis 99),
12 Vorhofflimmern mit hoher HF (100 bis 150), sonst „nicht eingestuft“. Kanal 2 der Aufnahme ist die gefilterte Kurve,
die die App zeigt; Kanal 1 ist das Rohsignal.
| 4 | SpO2 | Typ 54 = 1000·10⁻¹ = 100,0 %, Typ 89 = −4 (unbekannt) | Typ 4, 25 Hz, `totalSize 1` (keine Rohkurve) |
| 5 | – | leer | |

EKG-Umrechnung (Inferenz): Kanal 1 `mV = (raw + offset) / gain`, Kanal 2 (gefiltert, nullzentriert) `mV = raw / gain`.
Gegenprobe: 26 R-Zacken in 30 s → 52,6/min (Uhr: 53). Die App rechnet nicht selbst um, sondern lädt Rohdaten +
Parameter hoch.

## 8b. BLE-Bonding (beobachtet 2026-11-05, Pixel 6 / FW 3411)

- Ablauf wie in der App (`SetupBleBondConversation`): verbunden und angemeldet (Kanal 3), dann `createBond()`,
  Warten auf `ACTION_BOND_STATE_CHANGED`.
- Die Uhr verlangt **Passkey-Eingabe**: Sie zeigt einen Code an, der im Android-Dialog eingegeben wird
  (App-Text `hwa09Setup_detectedMessage`). Deshalb scheiterte BlueZ ohne Agent mit `AuthenticationFailed`.
- Nach dem Bonding meldet die Uhr bei **jeder** Verbindung `onServiceChanged`. Das erste Aktivieren der Notification
  auf Kanal 4 schlägt dann mit GATT 133 fehl → Services neu suchen, erneut aktivieren → funktioniert.
- Danach WPP über **Kanal 4** (wie `jg3` in der App).
- Zweck: Voraussetzung für Benachrichtigungen. Die App stellt dafür einen eigenen GATT-Server bereit
  (`ue0` „AncsBleServer“, Service `10000057-5749-5448-0037-000000000000`, Characteristics `…59` Write,
  `…59` und `…5a` Notify).

## 8c. Benachrichtigungen (beobachtet 2026-11-05, Pixel 6 / FW 3411)

Voraussetzung: BLE-Bonding (§8b) und eine **gehaltene Verbindung**. Ablauf:
1. Handy öffnet einen GATT-Server (wie `ue0` „AncsBleServer“), Service `10000057-5749-5448-0037-000000000000`:
   `…59` Notification Source (notify), `…58` Control Point (write), `…5a` Data Source (notify).
2. WPP: `CMD_REMOTE_NOTIFICATIONS_CONFIG_SET` mit `AncsStatus{status=1}`. Die Uhr abonniert danach sofort `…59`.
3. Neue Benachrichtigung → `…59`: `[EventID 0=neu/2=weg][0x02][Kategorie][Anzahl][UID u32 BE]`.
   Kategorien wie `rzr.T`: call 1, msg/social 4, reminder/alarm/event 5, email 6, promo/recommendation 7, sonst 0.
4. Die Uhr fragt per WPP `CMD_NOTIFICATION_GET` (Flag 0x4000) `{NotificationAppId, ImageMetadata 34×34}` nach dem App-Icon.
   Antwort (Flag 0x4000): `NotificationAppId` (64-Byte-Stücke), `ImageMetadata{0, w, h}`, `ImageData` (64-Byte-Stücke), `Null`.
   Icon: 1 Bit, spaltenweise, ⌈h/8⌉ Byte pro Spalte, Bit `y % 8`; Pixel an, wenn Luminanz × Alpha > 115,2 (`gi0.a`).
5. Die Uhr schreibt auf `…58` `GetNotificationAttributes` (`[0][UID BE][AttrID (+maxLen u16 BE)]…`), zuerst App-ID,
   dann Titel/Untertitel/Text. Antwort auf `…5a`: `[0][UID LE][AttrID][len u16 LE][UTF-8]…`, in MTU−3-Stücken,
   Fortsetzung nach `onNotificationSent`. Zu lange Texte werden auf `maxLen` mit „...“ gekürzt.

### Anrufe (beobachtet 2026-11-05, ohne SIM per Test-Anruf)

- Withings (`PhoneCallReceiver`): `PHONE_STATE`-Broadcast statt der Benachrichtigung der Telefon-App.
  RINGING → ANCS-Kategorie 1, AppId `dialerApp-ringing`, Titel = Kontaktname/Nummer;
  OFFHOOK nach RINGING oder Auflegen → entfernen; RINGING → IDLE → entfernen + Kategorie 2 „verpasst“ (`dialerApp-missed`).
  Bei „Nicht stören“ (Priorität/Alarme/Keine) unterdrückt (`ve0.e`). Annehmen/Ablehnen implementiert Withings nicht.
- Eigene App: gleiches Schema (`ancs/CallTracker.kt`, `ancs/CallReceiver.kt`), AppIds `space.stecher.scanwatch-call`
  und `…-missedcall`. Die Uhr holt für beide per `CMD_NOTIFICATION_GET` ein 34×34-Icon (beobachtet).

### Atemaussetzer (AHI)

- `CMD_VASISTAS_GET` mit `VasistasType=9` → pro Minute in der Nacht `VasistasAhi{ahi Short, bdProba Short}`
  (beobachtet 2026-11-05: `ahi` immer 0, `bdProba` etwa −7…30; erster Eintrag mit `duration` 17388 s).
- Die Withings-App rechnet damit lokal nichts, sie speichert beide Werte roh (`VasistasSyncConversation`: `G`=ahi, `L`=bdProba)
  und lädt sie hoch – die Auswertung „Atemaussetzer“ entsteht in der Cloud. Die eigene App speichert die Rohwerte
  (Kategorie `AHI`), zeigt sie aber nicht an, solange die Bedeutung unbelegt ist.

### Messungen von der App starten (Versuch 2026-11-05, offen)

- Die Withings-App schickt `CMD_MEASURE_START` (0x0973) **nie selbst**; sie beantwortet ihn nur, wenn die Uhr eine
  Messung beginnt (`r8h`/`s7h`: Uhr → App mit `MeasureCategory`, `MeasureLiveMeta`, `StoredSignalMeta(+Extend)`,
  `UnitConversionParameters`; Antwort `MeasureCategory` + `MeasureLiveAppStatus{appLiveScreenDisplayed}`), danach
  Live-Daten per `CMD_MEASURE_LIVE_DATA` (`MeasureLiveEcg`, `LiveHr`).
- Versuch App → Uhr (Prototyp, Kanal 3):
  - ohne Parameter → Fehler −1
  - `MeasureCategory=1` → **angenommen**, Antwort `MeasureLiveMeta{timeWindow=166}`, `StoredSignalMeta{type=7, 300 Hz,
    size 2, resolution 14, channel 1}`, `StoredSignalMetaExtend{duration=30, totalSize=18000}`,
    `UnitConversionParameters{offset=−8192, gain=1610}`, `TrackerWearPos{0}` → sieht nach EKG (30 s) aus
  - zweiter Durchlauf: Kategorie 1, 2, 4–8 → −1; Kategorie 3 → leere Antwort; `CMD_MEASURE_STOP` ohne Parameter → −8
  - keine Live-Daten empfangen. Was die Uhr dabei anzeigt, ist noch nicht beobachtet.
- `CMD_GET_LIVE_HR` → −3 (nicht unterstützt), `CMD_HR_MEASURE` ohne Parameter → −8.
- Nachtest mit Blick auf die Uhr: `CMD_MEASURE_STOP{MeasureCategory=1}` → `Null` (beendet die hängende Messung),
  danach `CMD_MEASURE_START{MeasureCategory=1}` wieder angenommen – **kein EKG-Bildschirm** auf der Uhr, keine Live-Daten.
  Ergebnis: Eine Messung lässt sich von der App aus nicht starten.

### Kurzbefehl „Krone lang drücken“ (beobachtet 2026-11-05)

- `CMD_SHORTCUT_SET` (0x0989) mit `ShortcutAction{value u8}` + `Null` (`SetShortcutConversation`), Antwort `Null`;
  `CMD_SHORTCUT_GET` (0x0992) → `ShortcutAction` + `Null`. Werkszustand: 0 (keine Aktion).
- Werte laut Withings-App: 1 EKG, 2 SpO2, 4 Training, 5 Atemübung, 6 Stoppuhr, 7 Timer, 8 Nicht stören, 9 Quicklook
  (3 nicht zugeordnet, vermutlich „Handy finden“). Gesetzt 2 → zurückgelesen 2.

### Temperatur-Status „Erhöht“ (lokal in der Withings-App)

- Pro Nacht (`aqi.a`, Kotlin): Mittel aller CBT-Werte; „Nacht-Maximum“ = Mittel der Werte der ersten 2 h nach Nachtbeginn,
  die ≥ ihrem 90-%-Quantil sind (alle Werte, wenn die ersten 2 h leer sind); „Tief“ = Mittel zwischen 10- und 30-%-Quantil.
- Status (`libvitality.so`, `compute_night_temperature_max_status` @0x109b54, REA-Evidence
  `ev_b25dc004029ff4250da2b59a6eb8dcd2f841fc085e7463851d0c20d394832998`): 16 Nacht-Maxima (heute + 15 Vornächte,
  `nativeConstantNightTemperatureDays` = 0x10), −1 = keine Daten. Heute fehlt → 0. Basislinie = Mittel der Vornächte
  (nur bei ≥ 3). CUSUM von alt nach neu: `acc = max(0, acc + (v − Basis) − 0,2)`. **Erhöht (2)**, wenn heute > 37,8 °C,
  |heute − Basis| > 0,3 °C und acc > 0,4; sonst gewöhnlich (1). Umgesetzt in `data/Temperature.kt`.

### Herzfrequenz-Auswertung (Withings-App, lokal)

- Zonen (`ljd`): Maximalpuls = 220 − Alter (gender 0) bzw. 200 − Alter; Leicht < floor(0,5·max), Mäßig < floor(0,7·max),
  Intensiv < floor(0,9·max), sonst Spitze. Zeit pro Zone (`ops.c`): zwischen zwei Werten linear an den Grenzen aufgeteilt,
  nach einer Lücke zählt nur die Messdauer des Werts. Umgesetzt in `data/HeartRate.kt`.
- Ruhepuls-Warnungen stellt die App an der Uhr mit `CMD_THRESHOLDS_SET` (0x098E: `Id`, 2× `Threshold{id, enabled,
  exponent, value}` hoch/tief, `Null`; `SetHrThresholdsConversation`) ein. Wie die Ereignisse zurückkommen, ist offen;
  die eigene App leitet sie aus Puls + Schritten ab (Ruhe = wach, 10 min ohne Schritte; Schwellen 130 / 35 bpm).

### Aktivität / Schritte (Withings-App, lokal; Ansicht per adb in der Original-App geprüft)

- Tageswerte (`vpe` → Tabelle `aggregatewam`): Schritte, Distanz, aktive Kalorien = Summen der Bewegungs-Epochen.
- MET je Epoche = `met`/100 + 1, Zeit eingeteilt (`v75`, `a0` Fälle 18/19): leicht 1 ≤ MET < 3, mäßig 3 ≤ MET ≤ 6,
  intensiv > 6. „Aktive Minuten“ = mäßig + intensiv (`v2`: `bs.p + bs.q`).
- Grundumsatz (`jmx.h`, Mifflin-St Jeor): 10·kg + 625·m − 5·Alter + 5 (Mann) / −161 (Frau); Ruhekalorien des Tages
  (`jmx.j`) = (Minuten seit Mitternacht − alle MET-Minuten) × BMR/1440. Gesamtkalorien = aktiv + Ruhe.
- Monat (`v2` → `t3i`): Summen über die Tage mit Aggregat; „Täglicher Durchschnitt“ = Summe ÷ Anzahl dieser Tage
  (beobachtet: 11 Schritte, 3 Tage → 4; 8 m → 3 m).
- Original-Ansicht: Tag (Balken je Epoche, gepunktete Grundlinie), Woche (Linie mit Punkten, Ziellinie mit Stern,
  Hilfslinie Ziel/2, „x/7 ☆“), Monat (Kalender, „x/31 ☆“, Täglicher Durchschnitt). Umgesetzt in `data/Activity.kt`.

## 9. Einstellungen

- **Sprache:** `CMD_LOCALE_GET` (0x0144) → `LocaleSet{locale str}`; `CMD_LOCALE_SET` (0x011A) mit `LocaleSet`.
  Wert = ISO-639-1-Code (`Locale.getDefault().getLanguage()`). **Beobachtet:** `en` → `de` gesetzt und zurückgelesen.
- **Temperatur:** Datenreihe Körpertemperatur (`VasistasType=10`) liefert `VasistasCbt{algo u8, attrib u8, temperature i32}`
  in 1/1000 °C, etwa jede Minute beim Tragen (beobachtet 37,328 °C; `attrib` 5 beim ersten Wert, sonst 1 – Bedeutung offen).

- **Wecker** (`TrackerSetAlarmsConversation`, `hkx.h`):
  - Lesen: `CMD_GET_ALARM` (0x0125) → `Alarm`*; `CMD_GET_ALARM_ENABLED` (0x091A) → `AlarmEnabled{state}`
  - Setzen: `CMD_SET_ALARM` (0x0124) mit der **kompletten Liste** `Alarm{hour, minute, wday, mday, month, year, span}`
    (alle u8), danach `CMD_SET_ALARM_ENABLED` (0x091B) mit `state=1` (die App sendet nie 0)
  - `wday`: Bit 0 = Sonntag … Bit 6 = Samstag (`AlarmRepeatView`: Wochenende = Bit 0 + 6), **Bit 7 = Wecker aktiv**
  - `span`: Smart-Wake-Fenster in Minuten; `mday/month/year(−2000)` nur bei einmaligem Wecker
  - **Beobachtet:** 06:30 Mo–Fr Smart 20 (`wday=190`) gesetzt, identisch zurückgelesen, wieder gelöscht.

### Aktivitätserinnerung (beobachtet 2026-11-06, FW 3411)

- An/Aus: `CMD_LOCAL_NOTIFICATIONS_CONFIG_SET` (2448) `[LocalNotification{id u32, status u8}…, Null]`, **id 4**
  (Withings: `device_settings_activity_reminder` → `yzn` „ReminderNotification“). Nur die gesendeten IDs ändern sich.
  Lesen: `CMD_LOCAL_NOTIFICATIONS_CONFIG_GET` (2449) → id 1–5. Werkszustand: alle 0. id 1 setzt die App beim
  AFib-Onboarding, 2/3 zusammen (`mqd`), 5 unbekannt.
- Zeitraum: `CMD_INACTIVITY_CFG_SET/GET` (2457/2458) `InactivityCfg{fromHour, fromMinute, toHour, toMinute, wday}`.
  Die Withings-App sendet ihn nie. Werkszustand 9:00–20:00, `wday=127`. Wir nehmen dieselben Wochentag-Bits wie beim
  Wecker an (Bit 0 = So … Bit 6 = Sa); das ist **noch nicht** am Vibrieren überprüft. SET wird bestätigt und identisch
  zurückgelesen.

### Uhren-Aktivitätenmenü

- Lesen (`WorkoutScreenGetConversation`): `CMD_WORKOUT_SETTINGS_GET` (2477) → `WorkoutMaxNumber{value}` (Fallback 6),
  danach `CMD_WORKOUT_SCREEN_LIST_GET` (315) → `WorkoutScreenList{screenNb u32[]}` (Kategorie-IDs in Menü-Reihenfolge,
  0 = leer) plus `ImageMetadata{type, width, height}` je Icon-Format, das die Uhr erwartet.
- Setzen: `CMD_WORKOUT_SCREEN_SET` (316). Das ersetzt das ganze Menü. Pro Eintrag
  `WorkoutScreenMetadata{id, version=0, name, faceMode, flag}`, dann pro Format `ImageMetadata` + `ImageData`
  (64-Byte-Stücke, 1-Bit wie bei Benachrichtigungs-Icons), am Ende `Null`.
  - `faceMode`: 2 = Pace (Kategorie hat `pace`, z. B. Gehen/Laufen), 3 = Speed, sonst 1.
  - `flag`: 0 nur bei `wake_smartphone_up` (verbundenes GPS über das Handy), sonst 1. Wir senden immer 1.
  - Name englisch, wenn die Uhr die Sprache nicht kann, sonst lokalisiert.
- Kategorie-IDs: wie in der Withings-API, bestätigt durch die Health-Connect-Zuordnung der App (`cyc`):
  1 Gehen, 2 Laufen, 3 Wandern, 4 Inlineskaten, 6 Rad, 7 Schwimmen, 8–10 Surfen, 12–15 Schlägersport, 16 Kraft,
  17 Gymnastik, 18 Crosstrainer, 19 Pilates, 20–25 Ballsport, 26 Reiten, 27 Golf, 28 Yoga, 29 Tanzen, 30–33 Kampfsport,
  34/35 Ski/Snowboard, 36 Sonstiges, 187 Rudern, 188 Zumba, 191–196, 306–308 Indoor. Dazu kommen neuere 57x–59x.

### An der Uhr gestartete Trainings

Die Uhr kennzeichnet jede Minute eines Trainings in den MOTION-Daten mit
`VasistasActivityType{activitySubcategory u16, level u16}`; `activitySubcategory` ist die Trainings-ID
(dieselben IDs wie im Aktivitätenmenü, 37 = Schlaf). Dazu kommt `VasistasActivityStatus{status}`
(`VasistasSyncConversation`). Aufeinanderfolgende Minuten mit derselben ID ergeben ein Training (`WorkoutLog.kt`).
Noch nicht an echten Daten beobachtet.

### Automatische Aktivitätserkennung (keine Uhr-Einstellung)

Die Uhr erkennt keine Trainings. Sie liefert pro aktiver Minute `VasistasActiRecoV1V2{recoV1 u16, recoV2 u16}`
(Kategorie MOTION) zusätzlich zu Schritten und MET. Die Withings-App klassifiziert das in `libactirec.so`
(`ActivityRecognitionAlgorithm.classify`): Eingabe sind Zeitpunkt, Dauer, Schritte, Typ, recoV1 als float und recoV2.
Das Modell (`qclf_*`-Bins/Indizes/Werte, Unterkategorien) lädt sie pro Benutzer vom Server
(`userid`, `actirecver`, `actirecfmt`). Es steckt nicht in der APK.
Die Schalter pro Trainingsart (`ActirecCategoryDetection{userId, workoutCategory, enabled}`) filtern nur das Ergebnis
in der App. **Offline nicht nachbaubar**; unsere App nutzt eigene Regeln (`AutoDetect.kt`).

### Bildschirme der Uhr (beobachtet 2026-11-06, FW 3411)

- `CMD_SCREEN_SETTINGS_GET` (1293) → `Version{1}` + `Uint32{24}` = höchstens 24 Bildschirme. Ein GET für die Liste gibt es nicht.
- `CMD_SCREEN_LIST_SET` (1292): `ScreenList{id u32, userid u32, startTs u32, endTs u32, embeddedId u8, source u8}`*
  + `Null`, in Anzeigereihenfolge (`SendDeviceScreensConversation`). Eingebaute Bildschirme: `source = 1`, `id` = Server-ID
  (wir senden die embeddedId, die Uhr akzeptiert das). Unbekannte Nummern werden still ignoriert. Die Uhrzeit steht immer vorne.
- Den Katalog lädt die Withings-App vom Server. Die embeddedIds haben wir auf der Uhr ermittelt: Listen gesendet und
  die Anzeige per Video abgelesen.

| embeddedId | Bildschirm | embeddedId | Bildschirm |
|---|---|---|---|
| 1 | Schritte | 12 | Etagen |
| 2 | Distanz | 16 | Uhr (Wecker/Stoppuhr/Timer) |
| 3 | Kalorien | 17 | Einstellungen |
| 4 | Herzfrequenz | 18 | Atmen |
| 9 | EKG | 20 | Körpertemperatur |
| 10 | SpO2 | 21 | Zyklusverfolgung |
| 11 | Workout | 22 | Schlaf |

5–8, 13–15, 19, 23, 24 zeigen nichts. Withings-Standard: 4, 20, 1, 2, 11, 9, 10, 18, 16, 17, 22.

### Zeiger einstellen (beobachtet 2026-11-10, FW 3411)

Ablauf wie `handcalibration/v2/HandsCalibrationConversation`, alles in **einer** Sitzung:
`CMD_SET_TIME` → `CMD_HANDS_CAL_START` (2 bis 20 s; alle Zeiger fahren auf 12:00, Aktivitätszeiger auf 100 %) →
beliebig oft `CMD_HANDS_MOVE` (284) `HandsMove{hand u8, nbSteps i16}` bzw. `CMD_HAND_UNBLOCK_TRACKER` (2418) →
`CMD_HANDS_CAL_STOP` (287): Die Uhr zeigt wieder die Uhrzeit. Alle Antworten `Null`.
- Zeiger der ScanWatch 2 (`wae.r()`): 1 = Stunde, 0 = Minute, 2 = Aktivität (nur dieser lässt sich „lösen“).
- 10 Schritte ≈ eine Minuten-Markierung (6°), also etwa 0,6° pro Schritt; das Vorzeichen gibt die Richtung an.
- Ohne Befehle verlässt die Uhr den Modus nach etwa 2 min von selbst (die App setzt 120 s Sitzungs-Timeout).

## 9b. Akku

- `CMD_BATTERY_STATUS` (0x0504), ohne Parameter → `BatteryStatus{batteryPercent u8, batteryState u8, batteryMv u32, reserved u32}`
  (Withings: `GetAndStoreBatteryConversation`, bei jedem Sync).
- **Beobachtet 2026-11-05:** `batteryPercent=100, batteryState=2, batteryMv=4250`.
- Bedeutung von `batteryState` unklar. Die Withings-App schickt die Low-Battery-Meldung nur bei `percent < 25 && state != 0`
  (`Wam01SyncConversation`) → 0 vermutlich „lädt“. Noch an der Uhr zu bestätigen (Sync auf und neben dem Ladegerät).
- Die Uhr liefert keinen Verlauf; die App speichert eine Messung pro Sync (Tabelle `battery`) und schätzt daraus
  Verbrauch und Restlaufzeit (`data/Battery.kt`). `BatteryStatusSamples` (0x0982) ist ungenutzt.

### Anzeige- und Trage-Einstellungen (beobachtet 2026-11-05)

| Einstellung | Befehle | Objekt | beobachtet |
|---|---|---|---|
| Quicklook (Handgelenk heben) | `CMD_GLANCE_GET/SET` 0x097B/0x0971 | `GlanceStatus{status}` | 0 → gesetzt 1 → gelesen 1 |
| Zeiger auf 10:10 beim Drücken | `CMD_TRACKER_MOVE_HANDS_GET/SET` 0x09AC/0x09AB | `MoveHands{value}` | 1 |
| Display bei Aktivität an | `CMD_WORKOUT_ALWAYS_ON_GET/SET` 0x0996/0x0995 | `Boolean{value}` | 0 |
| Helligkeit | `CMD_GET/SET_LUMINOSITY_LEVEL` 0x0942/0x0941 | `LuminosityLevel{mode, level}` | mode 0, level 100 (0–100) |
| Handgelenk (EKG) | `CMD_GET/SET_TRACKER_WEAR_POS` 0x0150/0x014F | `TrackerWearPos{value}` | 0 = nicht gesetzt; rechts = 3, links = 2 (`SetTrackerPositionConversation`) |

Bedeutung von `LuminosityLevel.mode` (automatisch?) noch nicht bestätigt.

## 10. Offen
- Bedeutung der Flag-Bits im Befehlsfeld
- Welche Transport-Variante die ScanWatch 2 tatsächlich nutzt
- Skalierung der Messwerte
- Ob `DeviceChallenge`/`CertDer` bei der ScanWatch 2 verwendet wird
