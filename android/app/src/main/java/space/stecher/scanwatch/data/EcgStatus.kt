package space.stecher.scanwatch.data

/**
 * Result of the watch's ECG classification (measure type 130), as the Withings app maps it outside the US
 * (`tzl` / `p9m`): 9 = sinus rhythm, 11/12 = atrial fibrillation, … Texts in our own words.
 */
enum class EcgStatus(val title: String, val short: String, val description: String, val level: Level) {
    SINUS("Sinusrhythmus", "Normal",
        "Ein Sinusrhythmus bedeutet: Das Herz schlägt regelmäßig mit 50 bis 99 Schlägen pro Minute.", Level.GOOD),
    HIGH_HR_NO_AFIB("Hohe Herzfrequenz", "Hohe HF",
        "Die Herzfrequenz lag zwischen 100 und 150 Schlägen pro Minute, ohne Anzeichen von Vorhofflimmern. " +
            "Das kann z. B. nach Bewegung, bei Stress oder durch Koffein vorkommen.", Level.WARN),
    AFIB("Vorhofflimmern", "Zeichen von VHF",
        "Das Herz schlug unregelmäßig mit 50 bis 99 Schlägen pro Minute – ein Muster, das zu Vorhofflimmern passt.", Level.BAD),
    AFIB_HIGH_HR("Vorhofflimmern – hohe Herzfrequenz", "Zeichen von VHF",
        "Das Herz schlug unregelmäßig mit 100 bis 150 Schlägen pro Minute – ein Muster, das zu Vorhofflimmern passt.", Level.BAD),
    LOW_HR("Niedrige Herzfrequenz", "Niedrige HF",
        "Die Herzfrequenz lag unter 50 Schlägen pro Minute. Dann kann die Aufnahme nicht eingestuft werden.", Level.WARN),
    HIGH_HR("Hohe Herzfrequenz", "Hohe HF",
        "Die Herzfrequenz lag über 150 Schlägen pro Minute. Dann kann die Aufnahme nicht eingestuft werden.", Level.WARN),
    INCONCLUSIVE("Nicht eindeutig", "Nicht eindeutig",
        "Die Aufnahme war gut, passt aber weder zu Sinusrhythmus noch zu Vorhofflimmern (andere Rhythmusstörung möglich).", Level.WARN),
    NOISE("Schlechte Aufnahme", "Nicht eindeutig",
        "Die Aufnahme war gestört und kann nicht eingestuft werden. Arm ruhig auf einer Unterlage ablegen und erneut messen.", Level.NEUTRAL),
    NOT_CLASSIFIED("Nicht eingestuft", "Nicht eingestuft", "Diese Aufnahme konnte nicht eingestuft werden.", Level.NEUTRAL);

    enum class Level { GOOD, WARN, BAD, NEUTRAL }

    companion object {
        fun of(code: Int?): EcgStatus = when (code) {
            2 -> INCONCLUSIVE; 5 -> NOISE; 6 -> LOW_HR; 7 -> HIGH_HR; 9 -> SINUS; 10 -> HIGH_HR_NO_AFIB
            11 -> AFIB; 12 -> AFIB_HIGH_HR; else -> NOT_CLASSIFIED
        }
        const val DISCLAIMER = "Die Uhr erkennt keine Herzinfarkte. Nur zur persönlichen Information – keine Diagnose. " +
            "Bei Beschwerden ärztlich abklären lassen."
    }
}
