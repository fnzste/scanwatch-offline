# ScanWatch Offline

Eigene Android-App für die Withings ScanWatch 2 – **ohne Withings-App und ohne Withings-Cloud**.
Die App spricht per Bluetooth direkt mit der Uhr (Kopplung, Sync von Puls, HRV, SpO2, Atemfrequenz,
Temperatur, Schritten und Schlaf, EKG, Wecker, Benachrichtigungen). Sie hat keine Internet-Berechtigung;
alle Daten bleiben auf dem Handy.

- Vorgehen und Stand: [`PLAN.md`](PLAN.md)
- Protokoll der Uhr: [`PROTOCOL.md`](PROTOCOL.md), Belege: [`FINDINGS.md`](FINDINGS.md)
- App-Quellcode: [`android/`](android/), Python-Prototyp: [`proto/`](proto/)

## Installation mit Obtainium

Jeder Push auf `main` mit einem `feat`/`fix`/…-Commit baut automatisch ein signiertes Release
(siehe [Releases](https://gitea.stecher.space/franz.stecher/scanwatch-offline/releases)).
[Obtainium](https://github.com/ImranR98/Obtainium) holt die APK von dort und meldet Updates.

### 1. Zugriffstoken in Gitea anlegen

Das Repo ist privat, Obtainium braucht deshalb ein Token zum Lesen:

1. Gitea → **Einstellungen → Anwendungen → Neuen Token erstellen**
2. Name z. B. `obtainium`, Berechtigung **repository: Lesen** (`read:repository`), sonst nichts
3. Token kopieren (wird nur einmal angezeigt)

### 2. App in Obtainium hinzufügen

Auf dem Handy diesen Link öffnen – er startet Obtainium mit vorausgefüllter URL:

[obtainium://add/https://gitea.stecher.space/franz.stecher/scanwatch-offline](obtainium://add/https://gitea.stecher.space/franz.stecher/scanwatch-offline)

Oder in Obtainium **„App hinzufügen“** und die Felder so ausfüllen. Voraussetzung ist **Obtainium 1.7.4 oder neuer**
(ältere Versionen erkennen die URL selbst gehosteter Gitea/Forgejo-Server nicht richtig).

| Feld | Wert |
|---|---|
| App-Quell-URL | `https://gitea.stecher.space/franz.stecher/scanwatch-offline` |
| Quelle überschreiben | **Forgejo (Codeberg)** (Gitea spricht dieselbe API) |
| **ForgeJo-Zugangstoken** | das Token aus Schritt 1 – das Feld erscheint erst, *nachdem* „Forgejo (Codeberg)“ als Quelle gewählt ist (weiter unten im Formular) |
| Vorabversionen einbeziehen | aus |
| APK-Filter (Regex) | leer lassen (das Release enthält nur eine APK und die `.sha256`) |

Dann **Hinzufügen** und **Installieren**. Obtainium prüft danach regelmäßig auf neue Releases.

### Umstieg von einem selbst gebauten Debug-Build

Releases sind mit dem Release-Schlüssel signiert, lokale Debug-Builds mit dem Debug-Schlüssel.
Android installiert das eine nicht über das andere. Einmalig:

1. In der App: **Gerät → App → Datensicherung → Jetzt sichern** (enthält Messwerte und Kopplungsschlüssel)
2. Alte App deinstallieren, Release über Obtainium installieren
3. Backup-Ordner neu wählen, Sicherung wiederherstellen, Zugriff auf Benachrichtigungen neu erlauben
   (das Bluetooth-Bonding mit der Uhr bleibt erhalten)

Danach kommen alle weiteren Releases als normales Update ohne Datenverlust.

## Versionen

Die Version ergibt sich aus den Conventional Commits seit dem letzten Tag
([`.gitea/scripts/next-version.sh`](.gitea/scripts/next-version.sh)):
`fix`/`ci` → Patch, `feat`/`build`/`perf`/`refactor` → Minor, `!` oder `BREAKING CHANGE` → Major.
Nur `docs`/`chore`/`test` → kein Release. Die installierte Version steht unten auf der Geräteseite der App.
