# Projekt: ScanWatch 2 offline – Vorgehen

Stand: 2026-11-04

## Ziel

Die Withings ScanWatch 2 ohne Withings-App und ohne Withings-Cloud weiter nutzen.
Gesundheitsdaten bleiben ausschließlich lokal.

**Muss funktionieren:** Herzfrequenz, SpO2, Schlaf-Tracking.
**Nicht nötig:** alle Cloud-Funktionen (Konto, Online-Auswertungen, Abo-Features).
**Nice to have:** Schritte, Uhrzeit setzen, Wecker, Benachrichtigungen.

## Grundlage

- Withings-App 26.42.0 (XAPK von APKPure) unter `Withings_26.42.0_APKPure.xapk`
- Entpackt nach `extracted/` (Basis-APK + `config.arm64_v8a.apk` mit nativen Bibliotheken)
- Dekompilierter Java-Code unter `src/` (jadx über `tools/Decompile.java`)
- Werkzeuge: REA-MCP (JADX 0.7.1, Ghidra 12.1.2) in Claude Code
- Befunde mit Evidence-IDs: `FINDINGS.md`

## Phasen

### Phase 1 – Protokoll verstehen (statisch) · *erledigt*
Aus dem dekompilierten Code herausarbeiten:
1. Probe/Auth-Ablauf · **erledigt** (siehe FINDINGS.md)
2. BLE-GATT-Services und -Characteristics (UUIDs)
3. WPP-Framing: Header, Längen, Typ-IDs, Fragmentierung, MTU
4. Werte der Befehlskonstanten (`d4v`) und Typ-IDs der Nachrichten-Objekte
5. Einrichtungsablauf: welche Befehle in welcher Reihenfolge (Probe → Keys → Zeit → User → Setup OK)
6. Sync-Ablauf: wie HR, SpO2 und Schlaf abgeholt werden (`CMD_VASISTAS_GET`, `CMD_WAM_VASISTAS_GET`, `CMD_SLEEP_ACTIVITY_GET` …)
7. Datenformate: `VasistasHeartrate`, `VasistasSpo2`, `WamVasistasSleep` usw. → Einheiten, Zeitstempel
8. Klären, was die Uhr fertig berechnet und was erst auf dem Handy (`libsleepscore.so`, `libvitality.so`) oder in der Cloud passiert
9. Risiko prüfen: `DeviceChallenge`, `CertDer`, `SecureFwupdate*` – gibt es eine Echtheitsprüfung der App?

**Ergebnis:** Protokollbeschreibung in `PROTOCOL.md`.

### Phase 2 – Prototyp am Linux-Rechner
- Python-Skript mit `bleak`
- Uhr auf Werkseinstellungen zurücksetzen (vorher Firmware über die Withings-App aktualisieren)
- Schritte: verbinden → Probe → eigene Schlüssel setzen → einrichten → Daten abholen
- Rohdaten als JSON/SQLite speichern
- Abgleich mit Bluetooth-HCI-Mitschnitten, falls nötig

**Ergebnis:** Skript, das HR, SpO2 und Schlaf zuverlässig ausliest.

### Phase 3 – Android-App
Entscheidung nach Phase 2:
- **Option A:** Treiber für Gadgetbridge (Basis: vorhandener Withings-Steel-HR-Code). Fertige Diagramme, Datenbank, Export, Benachrichtigungen; Beitrag an das Projekt möglich.
- **Option B:** eigene, schlanke Kotlin-App (BLE-Service, Room-Datenbank, einfache Diagramme, optional Export nach Health Connect).

**Ergebnis:** App auf dem Handy, die regelmäßig synchronisiert. Kein Internet-Zugriff (`INTERNET`-Berechtigung fehlt bewusst).

## Regeln

- Keine Netzwerkverbindung zu Withings, auch nicht für Tests.
- Statische Befunde (Code gelesen) getrennt von beobachteten (an der Uhr getestet) dokumentieren.
- Keine Withings-Binärdateien, Schlüssel oder dekompilierten Code veröffentlichen. Eigener Code wird von Grund auf neu geschrieben.
- Rechtlicher Rahmen: Reverse Engineering zur Herstellung von Interoperabilität (EU-Software-Richtlinie Art. 6).

## Bekannte Einschränkungen

- Firmware-Updates gibt es nur über die Withings-App.
- EKG ist medizinisch zertifiziert; eigene Auswertung nur zur persönlichen Information.
- Schlaf-Score und andere Auswertungen der Original-App lassen sich möglicherweise nicht exakt nachbilden.

## Status

| Phase | Status |
|---|---|
| 1 Protokoll verstehen | statisch abgeschlossen – siehe PROTOCOL.md; offen: Skalierung, Transport-Variante (nur im Test) |
| 2 Prototyp | weitgehend erledigt – Kopplung, Sync, SpO2, EKG, Temperatur, Sprache, Wecker funktionieren; **zurückgestellt:** Schlafauswertung (Stufen/Skalierung), BLE-Bonding |
| 3 Android-App | gestartet 2026-11-04 |
