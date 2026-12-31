# AGENTS.md

ScanWatch Offline: die Withings ScanWatch 2 ohne Withings-App und -Cloud nutzen. Protokoll-Reverse-Engineering liegt in `proto/` (Python), die App in `android/` (Kotlin). Zuerst `PLAN.md` lesen, fuers Funkprotokoll `PROTOCOL.md`, fuer bisherige Erkenntnisse `FINDINGS.md`.

## Layout

```
android/            Kotlin-App, eigenes Gradle-Projekt
proto/               Python: Protokoll-Parsing, BLE-Client (bleak)
tools/                Hilfsskripte
docs/                 weitere Dokumentation
.gitea/scripts/       next-version.sh: SemVer aus Conventional Commits
mise-tasks/           von beiden CIs geteilte Build-Schritte (siehe unten)
```

## Zwei CIs, eine Build-Logik

Das Repo lebt kanonisch in Gitea (`gitea.stecher.space/franz.stecher/scanwatch-offline`, privat) und wird von Hand nach GitHub (`github.com/fnzste/scanwatch-offline`, oeffentlich, fuer Obtainium) uebertragen - kein automatischer Push-Mirror. `.gitea/workflows/android.yaml` und `.github/workflows/android.yaml` triggern beide auf Push nach `main` und rufen dieselben `mise run ...`-Tasks auf, statt die Build-Schritte doppelt als Bash in beiden YAML-Dateien zu pflegen.

Aendert sich etwas an der Build-Logik (SDK-Version, Signierung, Testbefehl), gehoert die Aenderung nach `mise.toml` / `mise-tasks/`, nicht in die Workflow-YAMLs - und muss von Hand in beide Repos uebertragen werden.

## Harte Regeln

1. Scripts im CI immer ueber `bash <script>` aufrufen, nie `./<script>` oder `./gradlew` direkt - bei der Uebertragung nach GitHub gehen Exec-Bits verloren.
2. Commits folgen Conventional Commits (`feat`, `fix`, `ci`, `docs`, `chore`, ...). `.gitea/scripts/next-version.sh` bestimmt daraus automatisch die naechste SemVer-Version und ob ein Release gebaut wird.
3. Vor Abschluss einer Android-Aenderung: `mise run android-build` (bzw. lokal `cd android && ./gradlew check`) muss gruen sein.
4. Keine kommerziellen Fonts oder Assets. Lizenz ist MIT (Forschungsprojekt, reverse engineered, kommerzielle Nutzung von Withings-Code koennen wir nicht ausschliessen).

## Befehle

```bash
mise install              # Java 21 + Python 3.12 holen
mise run version          # naechste Version anzeigen (dry-run, kein Push noetig)
mise run android-sdk      # Android SDK Command-line Tools installieren
mise run android-build    # Unit-Tests + signierte Release-APK
mise run install          # Python-venv fuer proto/-Tools
mise run test              # Python-Tests
```
