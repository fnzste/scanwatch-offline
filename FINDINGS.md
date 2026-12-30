# Withings ScanWatch 2 – Offline-Protokoll (Befund-Ledger)

Ziel: Withings-App ersetzen, komplett offline. HR, SpO2, Schlaf müssen funktionieren.

Artefakt: `extracted/com.withings.wiscale2.apk`, Version 26.42.0 (versionCode 202610080),
SHA-256 `1b9e68050a71a6341eed7b8f3eeff412b39b063f237be48e9d8339bbb43cb31e`.
Statische Analyse (REA + JADX 0.7.1); nichts davon ist am Gerät beobachtet.

## Antworten

| # | Frage | Status | Befund | Evidence |
|---|---|---|---|---|
| 1 | Braucht das Koppeln den Withings-Server? | beantwortet (statisch) | Nein, nicht für das Protokoll selbst. Siehe unten. | ev_ac9f8ca4…, ev_7bbcf318…, ev_045e20d2… |
| 2 | Challenge-Antwort | beantwortet | `SHA1(challenge ‖ mac(ASCII) ‖ klSecret(ASCII))` | ev_045e20d2… (`n6w.f`) |
| 3 | Protokoll-Name / Nachrichten | beantwortet | „WPP“; 338 Befehle, 368 Objektklassen → `docs/generated/` (Skript `tools/extract_ids.py`) | ev_44a7ff00…, ev_559f2eac…, `d4v.java` |
| 4 | BLE-GATT, Transport | beantwortet (Variante offen) | Service mit „5749-5448“; Characteristic-Nummer = `uuid[7]`; Transport A (Kanal 3/4/5, Notify) oder B (Kanal 1 Notify + Read Kanal 2), Auswahl je nach vorhandener Characteristic | `q32.i`, `e4x.i`, `v42`, `r42`, `p42`, `jg3.h` |
| 5 | Framing | beantwortet | `[0x01][u16 cmd][u16 len][TLV…]`, TLV `[u16 type][u16 len][data]`, BE; Stücke `MTU−3`; Stream-Ende = `Null` (0x0100); Fehler = cmd 0x0100 + `Cmderror` | `s5v.s`, `s5v.n`, `iy9`, `t9g`, `yqx.k`, `p42.e` |
| 6 | ScanWatch-2-Kennung | beantwortet | HWA10, Code geteilt mit HWA09 (`com.withings.wiscale2.device.hwa09`) | `strings.xml` (`_SHOP_HWA10_URL_`) |
| 7 | Einrichtungsablauf | beantwortet | siehe PROTOCOL.md §5 | `Hwa0910InitConversation` |
| 8 | Sync-Ablauf HR/SpO2/Schlaf | beantwortet | Kategorie → Befehl/Typ, siehe PROTOCOL.md §6 | `Hwa0910SyncConversation`, `VasistasSyncConversation.N/P`, `nus` |
| 9 | Wer berechnet Schlaf? | korrigiert | Stufen pro Epoche kommen von der Uhr (`WamVasistasSleep.level` in der Motion-Reihe). `CMD_SLEEP_ACTIVITY_GET`/`SleepActivity` wird von der App **nie** gesendet – frühere Aussage „Uhr liefert fertige Zusammenfassung“ war voreilig. | grep ohne Treffer außerhalb `generated/` |
| 10 | Echtheitsprüfung (DeviceChallenge) | beantwortet (Inferenz) | App-initiiert, Server ↔ Uhr; die Uhr beweist ihre Echtheit gegenüber Withings. Kein Hindernis für eine eigene App. | `mlj.java` ~Z. 1813 |
| 11 | Skalierung der Messwerte, Flag-Bits im Befehl | offen | nur im Test klärbar | |
| 12 | GATT der echten Uhr | **beobachtet** | `00000000-0000-5749-5448-494e47530000`, Kanäle 3/4/5 (notify), 6/7/8 (read); Advertising „ScanWatch 2 B0“, `FD77` | `captures/20261104-223328-gatt.jsonl` (lokal) |
| 13 | BLE-Bonding bei HWA09/10 | beantwortet (statisch) | Setup bondet, danach Transport fest auf Kanal 4 | `n8e.d`, `SetupBleBondConversation` |
| 15 | Kanäle der echten Uhr | **beobachtet** | 3 = WPP ohne Bonding; 4 = Abbruch ohne Bonding; 5 = TLS-Tunnel zu `hwa10-bswpp.withings.net` | `captures/20261104-2246*-probe.jsonl` (lokal) |
| 16 | Kopplungszustand der Uhr | **beobachtet** | Uhr antwortet auf Probe mit Challenge (MAC `a4:7e:fa:22:fa:b0`) → hat noch Withings-Schlüssel, Werksreset nötig | dto. |
| 17 | Kopplung ohne Withings | **beobachtet** | Nach Werksreset: Probe ohne Challenge (`FactoryState=1`) → TIME_SET → ASSOCIATION_KEYS_SET (eigene 32-Hex-Schlüssel) → TRACKER_USER_SET → SETUP_OK, alles mit `Null` bestätigt. Danach Probe mit Challenge, unsere Antwort akzeptiert, Gegenprüfung der Uhr korrekt. | `captures/20261104-225527-pair.jsonl`, `…225555-probe.jsonl` |
| 18 | Sync | **beobachtet** | Alle Kategorien antworten mit Stream + `Null`; erste Daten: `VasistasCbt.temperature=37000` → 1/1000 °C | `captures/20261104-225636-sync.jsonl` |
| 19 | CMD_SLEEP_ACTIVITY_GET | **beobachtet** | `Cmderror -3` (nicht unterstützt) bei FW 3411 | dto. |
| 20 | Flag-Bits | teilweise beobachtet | Uhr sendet `CMD_SYNC_REQUEST` mit Flag 1 (Bit 14) unaufgefordert → vermutlich „vom Gerät initiiert“ | `…225555-probe.jsonl` |
| 21 | BLE-Bonding | **beobachtet: funktioniert** | Passkey vom Uhr-Display im Android-Dialog; danach `onServiceChanged` bei jeder Verbindung → neu suchen → Kanal 4. BlueZ scheiterte mangels Agent. | Logcat Pixel 6, `SetupBleBondConversation`, `n8e.c` |
| 22 | Funktions-Sperre („Tutorial in der App“) | **beobachtet** | Feature-Tags vom Server, per `CMD_FEATURE_TAGS_SET_DEPRECATED_V2` gesendet; eigene Tags (1–5, 9–11, 13–15, 17) akzeptiert | `FeatureTagsConversation`, `PlatformFeatureHelper`, `captures/20261104-230103-unlock.jsonl` |
| 23 | Einzelmessungen | **beobachtet** | `CMD_STORED_MEASURE` → -3; `CMD_STORED_MEASURE_SIGNAL_GET` pro Signaltyp 1/4/5 liefert EKG und SpO2; uid immer 0 | `DeviceWithSignalSyncConversation`, `o8e.R`, `captures/*-sync.jsonl` |
| 24 | EKG-Signal | **beobachtet** + Inferenz | 300 Hz, int16 LE, 2 Kanäle; R-Zacken-Zählung 52,6/min ≙ Uhr 53; mV-Skalierung geschlossen aus offset/gain | `vjd`, `data/ecg/*.csv` (lokal) |
| 25 | EKG-Code 130=9, Typ 89 | offen | nicht in `AfibStatus` (−2…7); evtl. Auswertung in `libecgw2-lib.so`/Server | |
| 26 | Schlafstufen | beantwortet (Smali) | level 0 Wach, 1 Leicht, 2 Tief, 3 REM, 4 Manuell, 5 Unbestimmt | `SleepLevel.<clinit>` (ev_34b13810…) |
| 27 | Wer bildet Nächte? | beantwortet (statisch) | App lokal aus SLEEP-Epochen (2-h-Lücke, 8-min-Minimum); Score via `libsleepscore.so` | `e35` ~Z. 700–860, `SleepScoreRecomputer` |
| 28 | Schlaf an echter Uhr | **beobachtet** | Epochen lückenlos, variable Länge, Level 0–3; Algorithmus liefert plausible Nacht (Tiefschlaf-Anteil 56 % auffällig hoch – Eigenschaft der Uhr, nicht geprüft) | App-DB am Handy |
| 29 | SpO2-Datenreihe | **beobachtet** | Promille, gültig nur `error = 0`; nachts ~alle 10 min | dto. |
| 14 | Schreib-Layouts | korrigiert | `AppProbe.os/app` u8; `AccountKey.id` u32; `ProbeChallenge` = mac, challenge | `toByteArray` der Objekte |

## Probe/Auth-Ablauf (`j4v.h`)

1. App → Uhr: `CMD_PROBE` (0x0101) mit `AppProbe{os=1, app=1, version=202610080}` (+ `AppProbeOsVersion`).
2. Uhr antwortet entweder
   - `0x0101` mit `ProbeReply` → keine Authentifizierung (nicht gekoppelte bzw. zurückgesetzte Uhr), oder
   - `CMD_PROBE_CHALLENGE` (0x0128) mit `ProbeChallenge{challenge, mac}`.
3. Bei Challenge: App schickt `CMD_PROBE_CHALLENGE` mit `ProbeChallengeResponse{SHA1(challenge‖mac‖klSecret)}`
   plus eigener 16-Byte-Gegen-Challenge; Uhr antwortet mit `ProbeReply` + eigener Response.
   Prüfung der Gegen-Antwort ist je nach Firmware optional (nur Log).
4. Kopplung: `CMD_ASSOCIATION_KEYS_SET` mit `AccountKey{id(long), secret(String)}` + `AdvKey{secret}`
   (`SendAssociationKeysConversation.H`). Werte kommen in der Original-App aus dem `Device`-Objekt
   (`getKlSecret`, `getAdvertiseKey`). Eine eigene App kann eigene Zufallswerte setzen.

**Folgerung (Inferenz):** Mit einer zurückgesetzten Uhr kann eine eigene App eigene Schlüssel setzen und sich danach
per Challenge-Response anmelden. Kein Server nötig. Noch nicht am Gerät bestätigt.

## Offene Risiken
- Alles oben ist statisch. Erst der Prototyp (Phase 2) bestätigt es.
- Schlaf-Score (eine Zahl) wird vermutlich in `libsleepscore.so` berechnet und nicht von der Uhr geliefert; die Phasen selbst kommen von der Uhr.
- Transport-Variante der ScanWatch 2 und Skalierung der Werte unbekannt.
