# ScanWatch Offline

Eigene Android-App für die Withings ScanWatch 2 – **ohne Withings-App und ohne Withings-Cloud**.
Die App spricht per Bluetooth direkt mit der Uhr (Kopplung, Sync von Puls, HRV, SpO2, Atemfrequenz,
Temperatur, Schritten und Schlaf, EKG, Wecker, Benachrichtigungen). Sie hat keine Internet-Berechtigung;
alle Daten bleiben auf dem Handy.

- Vorgehen und Stand: [`PLAN.md`](PLAN.md)
- Protokoll der Uhr: [`PROTOCOL.md`](PROTOCOL.md), Belege: [`FINDINGS.md`](FINDINGS.md)
- App-Quellcode: [`android/`](android/), Python-Prototyp: [`proto/`](proto/)
- Lizenz: [MIT](LICENSE)
- Entwickelt per Reverse Engineering zur Herstellung von Interoperabilität (eigener Code, keine
  Withings-Binärdateien oder dekompilierter Code im Repo)

Haupt-Repo ist [GitHub](https://github.com/fnzste/scanwatch-offline), ein Mirror liegt zusätzlich auf
[Gitea](https://gitea.stecher.space/franz.stecher/scanwatch-offline).

## Installation mit Obtainium

Jeder Push auf `main` mit einem `feat`/`fix`/…-Commit baut automatisch ein signiertes Release
(siehe [Releases](https://github.com/fnzste/scanwatch-offline/releases)).
[Obtainium](https://github.com/ImranR98/Obtainium) holt die APK von dort und meldet Updates.

### App in Obtainium hinzufügen

Das Repo ist öffentlich, es wird **kein Zugriffstoken** benötigt.

Auf dem Handy diesen Link öffnen – er startet Obtainium mit vorausgefüllter URL:

[obtainium://add/https://github.com/fnzste/scanwatch-offline](obtainium://add/https://github.com/fnzste/scanwatch-offline)

Oder in Obtainium **„App hinzufügen“** und die App-Quell-URL `https://github.com/fnzste/scanwatch-offline`
eintragen – Obtainium erkennt GitHub automatisch, eine Quelle muss nicht manuell gewählt werden.

| Feld | Wert |
|---|---|
| App-Quell-URL | `https://github.com/fnzste/scanwatch-offline` |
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

### Alternative: Installation über den Gitea-Mirror

Der Gitea-Mirror ist privat, dort braucht Obtainium ein Zugriffstoken:

1. Gitea → **Einstellungen → Anwendungen → Neuen Token erstellen**, Name z. B. `obtainium`,
   Berechtigung **repository: Lesen** (`read:repository`), sonst nichts
2. In Obtainium **„App hinzufügen“**, App-Quell-URL `https://gitea.stecher.space/franz.stecher/scanwatch-offline`,
   Quelle überschreiben auf **Forgejo (Codeberg)** (Gitea spricht dieselbe API), dort das Token aus Schritt 1
   eintragen (Feld erscheint erst nach Auswahl von „Forgejo (Codeberg)“). Voraussetzung: **Obtainium 1.7.4+**.

## Versionen

Die Version ergibt sich aus den Conventional Commits seit dem letzten Tag
([`.gitea/scripts/next-version.sh`](.gitea/scripts/next-version.sh)):
`fix`/`ci` → Patch, `feat`/`build`/`perf`/`refactor` → Minor, `!` oder `BREAKING CHANGE` → Major.
Nur `docs`/`chore`/`test` → kein Release. Die installierte Version steht unten auf der Geräteseite der App.
