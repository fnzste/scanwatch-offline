package space.stecher.scanwatch.data

import android.content.Context
import org.json.JSONObject
import space.stecher.scanwatch.wpp.PairingKeys
import space.stecher.scanwatch.wpp.UserProfile

/** App-private settings. allowBackup=false keeps the pairing secret off cloud backups. */
class Prefs(ctx: Context) {
    private val sp = ctx.getSharedPreferences("scanwatch", Context.MODE_PRIVATE)

    var keys: PairingKeys?
        get() = sp.getString("keys", null)?.let { PairingKeys.fromJson(it) }
        set(v) { sp.edit().putString("keys", v?.toJson()).apply() }

    var profile: UserProfile?
        get() = sp.getString("profile", null)?.let { JSONObject(it) }?.let {
            UserProfile(it.getInt("height"), it.getDouble("weight"), it.getLong("birth"), it.getInt("gender"), it.getString("name"))
        }
        set(v) {
            sp.edit().putString("profile", v?.let {
                JSONObject().put("height", it.heightCm).put("weight", it.weightKg).put("birth", it.birthUnix)
                    .put("gender", it.gender).put("name", it.firstName).toString()
            }).apply()
        }

    var lastAddress: String?
        get() = sp.getString("last_address", null)
        set(v) { sp.edit().putString("last_address", v).apply() }

    // --- backup ----------------------------------------------------------------
    /** Tree URI of the folder the user picked (persisted permission). */
    var backupTree: String?
        get() = sp.getString("backup_tree", null)
        set(v) { sp.edit().putString("backup_tree", v).apply() }

    /** 0 = off, otherwise interval in days. */
    var backupIntervalDays: Int
        get() = sp.getInt("backup_interval_days", 0)
        set(v) { sp.edit().putInt("backup_interval_days", v).apply() }

    var backupKeep: Int
        get() = sp.getInt("backup_keep", 10)
        set(v) { sp.edit().putInt("backup_keep", v).apply() }

    var backupIncludeKeys: Boolean
        get() = sp.getBoolean("backup_include_keys", false)
        set(v) { sp.edit().putBoolean("backup_include_keys", v).apply() }

    var lastBackup: Long
        get() = sp.getLong("last_backup", 0)
        set(v) { sp.edit().putLong("last_backup", v).apply() }

    /** Everything except the pairing secret and device-local paths. */
    fun exportSettings(): JSONObject = JSONObject().apply {
        sp.getString("profile", null)?.let { put("profile", JSONObject(it)) }
        lastAddress?.let { put("last_address", it) }
        put("last_sync", lastSync)
        put("backup_interval_days", backupIntervalDays)
        put("backup_keep", backupKeep)
        put("backup_include_keys", backupIncludeKeys)
        put("step_goal", stepGoal)
        put("home_focus", homeFocus.joinToString(","))
        put("fast_heartbeat", fastHeartbeat)
        put("watch_screens", screens.joinToString(","))
        autoDetect.let { put("autodetect_enabled", it.enabled); put("autodetect_kinds", it.kinds.joinToString(",") { k -> k.name }); put("autodetect_min", it.minMinutes) }
        health.let { h ->
            put("health_spo2_sleep", h.spo2Sleep); put("health_resp_scan", h.respiratoryScan.name)
            put("health_afib", h.afibMonitoring); put("health_rhr_alerts", h.restingHrAlerts)
            put("health_rhr_high", h.restingHrHigh); put("health_rhr_low", h.restingHrLow)
        }
    }

    fun importSettings(j: JSONObject) {
        sp.edit().apply {
            j.optJSONObject("profile")?.let { putString("profile", it.toString()) }
            if (j.has("last_address")) putString("last_address", j.getString("last_address"))
            if (j.has("last_sync")) putLong("last_sync", j.getLong("last_sync"))
            if (j.has("backup_interval_days")) putInt("backup_interval_days", j.getInt("backup_interval_days"))
            if (j.has("backup_keep")) putInt("backup_keep", j.getInt("backup_keep"))
            if (j.has("backup_include_keys")) putBoolean("backup_include_keys", j.getBoolean("backup_include_keys"))
            if (j.has("step_goal")) putInt("step_goal", j.getInt("step_goal"))
            for (k in listOf("health_spo2_sleep", "health_afib", "health_rhr_alerts")) if (j.has(k)) putBoolean(k, j.getBoolean(k))
            for (k in listOf("health_rhr_high", "health_rhr_low")) if (j.has(k)) putInt(k, j.getInt(k))
            if (j.has("autodetect_enabled")) putBoolean("autodetect_enabled", j.getBoolean("autodetect_enabled"))
            if (j.has("autodetect_kinds")) putStringSet("autodetect_kinds", j.getString("autodetect_kinds").split(",").filter { it.isNotBlank() }.toSet())
            if (j.has("autodetect_min")) putInt("autodetect_min", j.getInt("autodetect_min"))
            if (j.has("watch_screens")) putString("watch_screens", j.getString("watch_screens"))
            if (j.has("fast_heartbeat")) putBoolean("fast_heartbeat", j.getBoolean("fast_heartbeat"))
            if (j.has("home_focus")) putString("home_focus", j.getString("home_focus"))
            if (j.has("health_resp_scan")) putString("health_resp_scan", j.getString("health_resp_scan"))
        }.apply()
    }

    /** Keep a permanent connection and forward phone notifications to the watch. */
    var notificationsEnabled: Boolean
        get() = sp.getBoolean("notifications_enabled", false)
        set(v) { sp.edit().putBoolean("notifications_enabled", v).apply() }

    /** Firmware ("Software-Version") reported by the watch at the last login. */
    var firmware: Long
        get() = sp.getLong("firmware", 0)
        set(v) { sp.edit().putLong("firmware", v).apply() }

    /** Incoming and missed calls to the watch (own PHONE_STATE receiver instead of the dialer's notifications). */
    var callsEnabled: Boolean
        get() = sp.getBoolean("calls_enabled", false)
        set(v) { sp.edit().putBoolean("calls_enabled", v).apply() }

    /** Default for apps without an explicit choice: false = only chosen apps (opt-in, default, like the Withings app), true = all except muted. */
    var notificationDefaultOn: Boolean
        get() = sp.getBoolean("notification_default_on", false)
        set(v) { sp.edit().putBoolean("notification_default_on", v).apply() }

    var notificationAllowedApps: Set<String>
        get() = sp.getStringSet("notification_allowed_apps", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("notification_allowed_apps", v).apply() }

    /** Packages that posted notifications recently (shown first in the app list). */
    var notificationSeenApps: Set<String>
        get() = sp.getStringSet("notification_seen_apps", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("notification_seen_apps", v).apply() }

    fun notificationAllowed(pkg: String): Boolean = when (pkg) {
        in notificationMutedApps -> false
        in notificationAllowedApps -> true
        else -> notificationDefaultOn
    }

    fun setNotificationAllowed(pkg: String, on: Boolean) {
        notificationAllowedApps = if (on) notificationAllowedApps + pkg else notificationAllowedApps - pkg
        notificationMutedApps = if (on) notificationMutedApps - pkg else notificationMutedApps + pkg
    }

    var notificationMutedApps: Set<String>
        get() = sp.getStringSet("notification_muted_apps", emptySet()) ?: emptySet()
        set(v) { sp.edit().putStringSet("notification_muted_apps", v).apply() }

    /** Daily step goal, sent to the watch with CMD_TRACKER_GOAL_SET (Withings default: 10 000). */
    var stepGoal: Int
        get() = sp.getInt("step_goal", 10_000)
        set(v) { sp.edit().putInt("step_goal", v).apply() }

    var lastSync: Long
        get() = sp.getLong("last_sync", 0)
        set(v) { sp.edit().putLong("last_sync", v).apply() }

    /** Health feature tags and resting-HR limits (see HealthFeatures). */
    var health: HealthFeatures
        get() = HealthFeatures(
            spo2Sleep = sp.getBoolean("health_spo2_sleep", false),
            respiratoryScan = runCatching { HealthFeatures.RespiratoryScan.valueOf(sp.getString("health_resp_scan", null)!!) }
                .getOrDefault(HealthFeatures.RespiratoryScan.AUTO),
            afibMonitoring = sp.getBoolean("health_afib", true),
            restingHrAlerts = sp.getBoolean("health_rhr_alerts", true),
            restingHrHigh = sp.getInt("health_rhr_high", HealthFeatures.DEFAULT_HIGH),
            restingHrLow = sp.getInt("health_rhr_low", HealthFeatures.DEFAULT_LOW),
            scanNight = sp.getLong("health_scan_night", 0L).takeIf { it > 0 })
        set(v) {
            sp.edit().putBoolean("health_spo2_sleep", v.spo2Sleep).putString("health_resp_scan", v.respiratoryScan.name)
                .putBoolean("health_afib", v.afibMonitoring).putBoolean("health_rhr_alerts", v.restingHrAlerts)
                .putInt("health_rhr_high", v.restingHrHigh).putInt("health_rhr_low", v.restingHrLow)
                .putLong("health_scan_night", v.scanNight ?: 0L).apply()
        }


    /** Automatic activity detection (own rules, see AutoDetect). */
    var autoDetect: AutoDetect.Settings
        get() = AutoDetect.Settings(sp.getBoolean("autodetect_enabled", true),
            (sp.getStringSet("autodetect_kinds", null) ?: AutoDetect.Kind.entries.map { it.name }.toSet())
                .mapNotNull { n -> AutoDetect.Kind.entries.firstOrNull { it.name == n } }.toSet(),
            sp.getInt("autodetect_min", 10))
        set(v) { sp.edit().putBoolean("autodetect_enabled", v.enabled).putStringSet("autodetect_kinds", v.kinds.map { it.name }.toSet())
            .putInt("autodetect_min", v.minMinutes).apply() }


    /** Screen list last sent to the watch (there is no GET); default = Withings configuration. */
    var screens: List<Int>
        get() = sp.getString("watch_screens", null)?.split(",")?.mapNotNull { it.toIntOrNull() } ?: Screens.DEFAULT
        set(v) { sp.edit().putString("watch_screens", v.joinToString(",")).apply() }


    /** Cards in "Mein Fokus" on the home page, in order (names of ui.HomeCard; Withings default: steps, sleep). */
    var homeFocus: List<String>
        get() = sp.getString("home_focus", null)?.split(",")?.filter { it.isNotBlank() } ?: listOf("STEPS", "SLEEP")
        set(v) { sp.edit().putString("home_focus", v.joinToString(",")).apply() }


    /** "Erweiterte Datenerfassung": connection check every 2 min instead of every 10 min. */
    var fastHeartbeat: Boolean
        get() = sp.getBoolean("fast_heartbeat", false)
        set(v) { sp.edit().putBoolean("fast_heartbeat", v).apply() }

    /**
     * One-time switch to the battery-saving defaults (2026-11-10): SpO2 on demand, respiratory scan planned
     * instead of every night. Returns true if it changed something (the watch then needs the new tags).
     */
    fun migrateBatteryDefaults(): Boolean {
        if (sp.getBoolean("battery_defaults_v1", false)) return false
        sp.edit().putBoolean("battery_defaults_v1", true).apply()
        val h = health
        val n = h.copy(spo2Sleep = false, respiratoryScan = if (h.respiratoryScan == HealthFeatures.RespiratoryScan.OFF) h.respiratoryScan
            else HealthFeatures.RespiratoryScan.AUTO)
        health = n
        return n != h
    }

}
