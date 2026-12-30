package space.stecher.scanwatch.wpp

import android.util.Log
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeout
import java.security.SecureRandom
import java.util.concurrent.CopyOnWriteArrayList

/** Byte pipe to the watch (BLE in the app, a fake in tests). */
interface WppLink {
    val incoming: ReceiveChannel<ByteArray>
    suspend fun send(raw: ByteArray)
    fun close()
}

class AuthRequiredException : Exception(
    "Die Uhr verlangt eine Anmeldung, aber für sie sind keine Schlüssel gespeichert. " +
        "Schlüssel importieren oder Uhr zurücksetzen und neu koppeln.")

data class ProbeResult(val reply: Obj, val challenged: Boolean, val watchVerified: Boolean, val mac: String)

/** Request/response handling and the WPP conversations (PROTOCOL.md §4–9). */
class Session(val wpp: Wpp, private val link: WppLink, scope: CoroutineScope, private val log: (String) -> Unit = {}) {
    private val spec = wpp.spec
    private class Waiter(val cmds: Set<Int>, val q: Channel<Message> = Channel(Channel.UNLIMITED))
    private val waiters = CopyOnWriteArrayList<Waiter>()
    val unsolicited = CopyOnWriteArrayList<Message>()
    /** Messages the watch sends on its own, e.g. CMD_SYNC_REQUEST. */
    @Volatile var onUnsolicited: ((Message) -> Unit)? = null

    private val pump: Job = scope.launch {
        // The link closes `incoming` with an exception when the watch drops the connection (e.g. status 19); that ends
        // the session – the waiting requests get the error – and must never escape into the scope (it crashed the app).
        var cause: Throwable? = null
        try {
            for (raw in link.incoming) {
                val msg = try { wpp.decode(raw) } catch (e: WppException) { log("undecodable ${raw.toHex()}: $e"); continue }
                log("<- ${wpp.describe(msg)}")
                var delivered = false
                for (w in waiters) if (msg.command in w.cmds || msg.command == Wpp.CMD_ERROR_REPLY) {
                    w.q.trySend(msg); delivered = true
                }
                if (!delivered) { unsolicited += msg; onUnsolicited?.invoke(msg) }
            }
        } catch (e: kotlinx.coroutines.CancellationException) { throw e
        } catch (e: Exception) { cause = e; log("Verbindung beendet: ${e.message}") }
        waiters.forEach { it.q.close(cause) }
    }

    fun close() { pump.cancel(); link.close() }

    suspend fun request(cmd: Int, objs: List<Obj> = emptyList(), expect: Set<Int> = setOf(cmd),
                        stream: Boolean = false, timeoutMs: Long = 20_000): List<Message> {
        val w = Waiter(expect)
        waiters += w
        try {
            for (part in wpp.split(Message(cmd, objs))) {
                log("-> ${wpp.describe(part)}")
                link.send(wpp.encode(part))
            }
            val replies = ArrayList<Message>()
            while (true) {
                val msg = try { withTimeout(timeoutMs) { w.q.receive() } } catch (e: Exception) {
                    throw WppException("${spec.cmdName(cmd)}: keine ${if (stream) "vollständige " else ""}Antwort (${replies.size} Nachrichten) – ${e.message}")
                }
                val err = msg.find(spec.type("Cmderror"))
                if (msg.command == Wpp.CMD_ERROR_REPLY && err != null) {
                    if (err.int("cmd") and Wpp.CMD_MASK == cmd) throw DeviceException(cmd, err.int("err"), spec.cmdName(cmd))
                    continue
                }
                replies += msg
                if (!stream || msg.isStreamEnd) return replies
            }
        } finally { waiters -= w }
    }

    /** Send without waiting for a reply (answers to watch-initiated requests). */
    suspend fun send(cmd: Int, objs: List<Obj>) {
        for (part in wpp.split(Message(cmd, objs))) { log("-> ${wpp.describe(part)}"); link.send(wpp.encode(part)) }
    }

    /**
     * Answer to the watch's CMD_NOTIFICATION_GET (app `hwi.b`): app id in 64-byte pieces,
     * ImageMetadata, 1-bit icon as 64-byte ImageData pieces, Null.
     */
    fun notificationAppReply(appId: String, width: Int, height: Int, icon: ByteArray?): List<Obj> {
        val out = ArrayList<Obj>()
        appId.toByteArray().toList().chunked(64).forEach { out += wpp.obj("NotificationAppId", "id" to String(it.toByteArray())) }
        val w = if (icon == null) 0 else width; val h = if (icon == null) 0 else height
        out += wpp.obj("ImageMetadata", "type" to 0, "width" to w, "height" to h)
        (icon ?: ByteArray(0)).toList().chunked(64).forEach { out += wpp.obj("ImageData", "data" to it.toByteArray()) }
        out += wpp.nullObj()
        return out
    }

    suspend fun command(name: String, vararg objs: Obj, timeoutMs: Long = 20_000): Message =
        request(spec.cmd(name), objs.toList(), timeoutMs = timeoutMs).first()

    private fun t(name: String) = spec.type(name)

    // --- probe / auth --------------------------------------------------------
    suspend fun probe(keys: PairingKeys?): ProbeResult {
        val probe = spec.cmd("CMD_PROBE"); val chCmd = spec.cmd("CMD_PROBE_CHALLENGE")
        val reply = request(probe, listOf(
            wpp.obj("AppProbe", "os" to 1, "app" to 1, "version" to APP_VERSION),
            wpp.obj("AppProbeOsVersion", "osVersion" to android.os.Build.VERSION.SDK_INT.coerceAtLeast(1))),
            expect = setOf(probe, chCmd)).first()
        if (reply.command == probe) {
            val pr = reply.find(t("ProbeReply")) ?: throw WppException("Probe ohne ProbeReply")
            return ProbeResult(pr, false, false, pr.str("mac"))
        }
        val ch = reply.find(t("ProbeChallenge")) ?: throw WppException("Challenge ohne ProbeChallenge")
        val mac = ch.str("mac")
        if (keys == null || !keys.mac.equals(mac, ignoreCase = true)) throw AuthRequiredException()
        val ours = ByteArray(16).also { SecureRandom().nextBytes(it) }
        val reply2 = request(chCmd, listOf(
            wpp.obj("ProbeChallengeResponse", "answer" to Auth.challengeAnswer(ch.bytes("challenge"), mac, keys.klSecret)),
            wpp.obj("ProbeChallenge", "mac" to mac, "challenge" to ours)), expect = setOf(probe)).first()
        val pr = reply2.find(t("ProbeReply")) ?: throw WppException("Anmeldung abgelehnt")
        val theirs = reply2.find(t("ProbeChallengeResponse"))
        val ok = theirs != null && theirs.bytes("answer").contentEquals(Auth.challengeAnswer(ours, mac, keys.klSecret))
        return ProbeResult(pr, true, ok, mac)
    }

    // --- setup ---------------------------------------------------------------
    suspend fun setTime() {
        val tz = java.util.TimeZone.getDefault()
        val now = System.currentTimeMillis()
        val off = tz.getOffset(now) / 1000
        command("CMD_TIME_SET", wpp.obj("TimeSet", "utc" to now / 1000, "gmtOffset" to off,
            "dstChangeTime" to 0L, "nextGmtOffset" to off))
    }

    suspend fun pair(keys: PairingKeys, user: UserProfile) {
        setTime()
        command("CMD_ASSOCIATION_KEYS_SET",
            wpp.obj("AccountKey", "id" to keys.accountId, "secret" to keys.klSecret),
            wpp.obj("AdvKey", "secret" to keys.advKey))
        command("CMD_TRACKER_USER_SET",
            wpp.obj("TrackerUser", "id" to keys.accountId, "weight" to (user.weightKg * 1000).toLong(),
                "height" to user.heightCm.toLong(), "gender" to user.gender, "birth" to user.birthUnix,
                "firstName" to user.firstName),
            wpp.obj("UserSecret", "userSecret" to keys.klSecret))
        command("CMD_SETUP_OK")
    }

    suspend fun battery(): Obj? = command("CMD_BATTERY_STATUS").find(t("BatteryStatus"))

    suspend fun unlockFeatures(tags: List<space.stecher.scanwatch.data.HealthFeatures.Tag>, accountId: Long) {
        val objs = ArrayList<Obj>()
        for (owner in listOf(0L, accountId)) {
            objs += wpp.obj("Id", "value" to owner)
            tags.forEach { objs += wpp.obj("FeatureTagsDeprecated", "id" to it.id, "startTime" to it.start, "endTime" to it.end) }
        }
        objs += wpp.nullObj()
        request(spec.cmd("CMD_FEATURE_TAGS_SET_DEPRECATED_V2"), objs)
    }

    /**
     * High/low resting-HR alerts: CMD_THRESHOLDS_SET [Id{userId}, Threshold high, Threshold low, Null]
     * (app: SetHrThresholdsConversation; Threshold id 1 = high, 2 = low, value in bpm, exponent 0).
     */
    suspend fun setHrThresholds(accountId: Long, enabled: Boolean, high: Int, low: Int) {
        fun th(id: Int, v: Int) = wpp.obj("Threshold", "id" to id, "enabled" to if (enabled) 1 else 0, "exponent" to 0, "value" to v)
        command("CMD_THRESHOLDS_SET", wpp.obj("Id", "value" to accountId), th(1, high), th(2, low), wpp.nullObj())
    }

    /** CMD_LOCAL_NOTIFICATIONS_CONFIG_GET → LocalNotification{id u32, status u8}* (app: GetLocalNotificationsConversation). */
    suspend fun getLocalNotifications(): Map<Long, Int> =
        command("CMD_LOCAL_NOTIFICATIONS_CONFIG_GET").findAll(t("LocalNotification")).associate { it.long("id") to it.int("status") }

    /** CMD_LOCAL_NOTIFICATIONS_CONFIG_SET [LocalNotification…, Null]; id 4 = activity reminder (app: `g4p` → `yzn` → `pe9`). */
    suspend fun setLocalNotification(id: Long, on: Boolean) {
        command("CMD_LOCAL_NOTIFICATIONS_CONFIG_SET", wpp.obj("LocalNotification", "id" to id, "status" to if (on) 1 else 0), wpp.nullObj())
    }

    /** CMD_INACTIVITY_CFG_GET → InactivityCfg{fromHour, fromMinute, toHour, toMinute, wday}. The Withings app never sends this. */
    suspend fun getInactivity(): Obj? = command("CMD_INACTIVITY_CFG_GET").find(t("InactivityCfg"))

    suspend fun setInactivity(fromHour: Int, fromMinute: Int, toHour: Int, toMinute: Int, wday: Int) {
        command("CMD_INACTIVITY_CFG_SET", wpp.obj("InactivityCfg", "fromHour" to fromHour, "fromMinute" to fromMinute,
            "toHour" to toHour, "toMinute" to toMinute, "wday" to wday))
    }

    /** Watch workout menu (app: WorkoutScreenGetConversation): max entries, screen ids in order, icon formats. */
    data class WorkoutMenu(val max: Int, val ids: List<Long>, val images: List<Obj>)

    suspend fun getWorkoutMenu(): WorkoutMenu {
        val max = runCatching { command("CMD_WORKOUT_SETTINGS_GET").find(t("WorkoutMaxNumber"))?.int("value") }.getOrNull() ?: 6
        val m = command("CMD_WORKOUT_SCREEN_LIST_GET")
        @Suppress("UNCHECKED_CAST")
        val ids = (m.find(t("WorkoutScreenList"))?.fields?.get("screenNb") as? List<Number>)?.map { it.toLong() }?.filter { it != 0L }
            ?: emptyList()
        return WorkoutMenu(max, ids, m.findAll(t("ImageMetadata")))
    }

    /** One menu entry; [icons] = (ImageMetadata.type, width, height, 1-bit data) per format the watch reported. */
    data class WorkoutEntry(val id: Long, val name: String, val faceMode: Int, val icons: List<Pair<Triple<Int, Int, Int>, ByteArray>>)

    /**
     * CMD_WORKOUT_SCREEN_SET: per entry WorkoutScreenMetadata{id, version 0, name, faceMode, flag}, then per icon
     * ImageMetadata + 64-byte ImageData pieces; Null. Replaces the whole menu (app: WorkoutScreenSetConversation.N).
     * flag = 1 means "do not wake the phone for connected GPS" – we have no GPS, so always 1.
     */
    suspend fun setWorkoutMenu(entries: List<WorkoutEntry>) {
        val objs = ArrayList<Obj>()
        for (e in entries) {
            objs += wpp.obj("WorkoutScreenMetadata", "id" to e.id, "version" to 0, "name" to e.name, "faceMode" to e.faceMode, "flag" to 1)
            for ((fmt, data) in e.icons) {
                objs += wpp.obj("ImageMetadata", "type" to fmt.first, "width" to fmt.second, "height" to fmt.third)
                data.toList().chunked(64).forEach { objs += wpp.obj("ImageData", "data" to it.toByteArray()) }
            }
        }
        objs += wpp.nullObj()
        request(spec.cmd("CMD_WORKOUT_SCREEN_SET"), objs, timeoutMs = 30_000)
    }

    /** CMD_SCREEN_SETTINGS_GET → Version{1} + Uint32 = max number of screens (app: GetScreenSettingsConversation). */
    suspend fun getMaxScreens(): Int {
        val m = command("CMD_SCREEN_SETTINGS_GET")
        return if (m.find(t("Version"))?.int("value") == 1) m.find(t("Uint32"))?.long("val")?.toInt() ?: 0 else 0
    }

    /**
     * CMD_SCREEN_LIST_SET: ScreenList{id, userid, startTs, endTs, embeddedId, source}* + Null, in display order
     * (app: SendDeviceScreensConversation). Built-in firmware screens use source 1; id is the Withings server id,
     * which the watch does not need for those, so we pass the embedded id. There is no GET for the list.
     */
    suspend fun setScreens(accountId: Long, embeddedIds: List<Int>) {
        val objs = embeddedIds.map { e ->
            wpp.obj("ScreenList", "id" to e.toLong(), "userid" to accountId, "startTs" to 0L, "endTs" to 0L, "embeddedId" to e, "source" to 1)
        } + wpp.nullObj()
        request(spec.cmd("CMD_SCREEN_LIST_SET"), objs)
    }

    /**
     * Hand calibration (app: handcalibration/v2/HandsCalibrationConversation): CMD_HANDS_CAL_START drives all hands to the
     * reference (12:00, activity hand 100 %), CMD_HANDS_MOVE{hand, nbSteps} nudges one hand, CMD_HAND_UNBLOCK_TRACKER frees
     * a stuck activity hand, CMD_HANDS_CAL_STOP leaves calibration and shows the time again.
     * ScanWatch 2 hands (`wae.r()`): 1 = hour, 0 = minute, 2 = activity.
     */
    suspend fun handsCalStart() { command("CMD_HANDS_CAL_START", timeoutMs = 25_000) }
    suspend fun handsMove(hand: Int, steps: Int) { command("CMD_HANDS_MOVE", wpp.obj("HandsMove", "hand" to hand, "nbSteps" to steps)) }
    suspend fun handUnblock() { command("CMD_HAND_UNBLOCK_TRACKER") }
    suspend fun handsCalStop() { command("CMD_HANDS_CAL_STOP", timeoutMs = 25_000) }

    /** CMD_REMOTE_NOTIFICATIONS_CONFIG_SET with AncsStatus{status} – 1 = on (app: `ga8`). */
    suspend fun setRemoteNotifications(on: Boolean) {
        command("CMD_REMOTE_NOTIFICATIONS_CONFIG_SET", wpp.obj("AncsStatus", "status" to if (on) 1 else 0))
    }

    /** CMD_TRACKER_GOAL_SET with TrackerGoal{goalType = 0 (steps), value} – app `SendStepGoalConversation`. */
    suspend fun setStepGoal(steps: Int) {
        command("CMD_TRACKER_GOAL_SET", wpp.obj("TrackerGoal", "goalType" to 0, "value" to steps))
    }

    /**
     * Action for a long press on the crown (`SetShortcutConversation`: ShortcutAction + Null).
     * Values from the Withings app: 1 ECG, 2 SpO2, 4 workout, 5 breathe, 6 stopwatch, 7 timer, 8 do not disturb, 9 quicklook.
     */
    suspend fun setShortcut(action: Int) {
        command("CMD_SHORTCUT_SET", wpp.obj("ShortcutAction", "value" to action), wpp.obj("Null"))
    }

    suspend fun getShortcut(): Int? = command("CMD_SHORTCUT_GET").find(t("ShortcutAction"))?.int("value")

    // ---- display / wearing settings (Withings: Gerät → ScanWatch 2) ----------------------------------------------

    /** Quicklook: wake the screen by raising the wrist (`Set/GetGlanceSettingConversation`). */
    suspend fun getQuicklook(): Boolean? = command("CMD_GLANCE_GET").find(t("GlanceStatus"))?.int("status")?.let { it != 0 }
    suspend fun setQuicklook(on: Boolean) { command("CMD_GLANCE_SET", wpp.obj("GlanceStatus", "status" to if (on) 1 else 0)) }

    /** Hands jump to 10:10 when the crown is pressed (`SetMoveHandsConversation`). */
    suspend fun getMoveHands(): Boolean? = command("CMD_TRACKER_MOVE_HANDS_GET").find(t("MoveHands"))?.int("value")?.let { it != 0 }
    suspend fun setMoveHands(on: Boolean) { command("CMD_TRACKER_MOVE_HANDS_SET", wpp.obj("MoveHands", "value" to if (on) 1 else 0)) }

    /** Keep the display on during a workout (`SetWorkoutAlwaysOnStatusConversation`). */
    suspend fun getWorkoutAlwaysOn(): Boolean? = command("CMD_WORKOUT_ALWAYS_ON_GET").find(t("Boolean"))?.int("value")?.let { it != 0 }
    suspend fun setWorkoutAlwaysOn(on: Boolean) { command("CMD_WORKOUT_ALWAYS_ON_SET", wpp.obj("Boolean", "value" to if (on) 1 else 0)) }

    /** Display brightness: mode + level (`DeviceBrightnessConversation`). */
    suspend fun getLuminosity(): Pair<Int, Int>? = command("CMD_GET_LUMINOSITY_LEVEL").find(t("LuminosityLevel"))?.let { it.int("mode") to it.int("level") }
    suspend fun setLuminosity(mode: Int, level: Int) {
        command("CMD_SET_LUMINOSITY_LEVEL", wpp.obj("LuminosityLevel", "mode" to mode, "level" to level))
    }

    /** Wrist the watch is worn on – needed for the ECG polarity. Watch values: right = 3, left = 2 (`SetTrackerPositionConversation`). */
    suspend fun getWearPosition(): Int? = command("CMD_GET_TRACKER_WEAR_POS").find(t("TrackerWearPos"))?.int("value")
    suspend fun setWearPosition(value: Int) { command("CMD_SET_TRACKER_WEAR_POS", wpp.obj("TrackerWearPos", "value" to value)) }

    suspend fun getLocale(): String? = command("CMD_LOCALE_GET").find(t("LocaleSet"))?.str("locale")
    suspend fun setLocale(lang: String) { command("CMD_LOCALE_SET", wpp.obj("LocaleSet", "locale" to lang)) }

    // --- alarms --------------------------------------------------------------
    suspend fun getAlarms(): List<Alarm> =
        command("CMD_GET_ALARM").findAll(t("Alarm")).map { Alarm.from(it) }

    suspend fun setAlarms(alarms: List<Alarm>) {
        request(spec.cmd("CMD_SET_ALARM"), alarms.map { it.toObj(wpp) })
        // The app only ever sends state=1; per-alarm on/off is wday bit 7.
        command("CMD_SET_ALARM_ENABLED", wpp.obj("AlarmEnabled", "state" to 1))
    }

    // --- data ----------------------------------------------------------------
    data class Epoch(val utc: Long, val objs: MutableList<Obj> = ArrayList())

    suspend fun vasistas(category: Category, sinceUtc: Long): List<Epoch> {
        val objs = mutableListOf(wpp.obj("WamVasistasGet", "utcStart" to sinceUtc, "max" to 0))
        when {
            category == Category.MOTION -> objs += wpp.obj("Version", "value" to 3)
            category.vasistasType != null -> objs += wpp.obj("VasistasType", "value" to category.vasistasType)
        }
        val msgs = request(spec.cmd(category.command), objs, stream = true, timeoutMs = 30_000)
        val epochs = ArrayList<Epoch>()
        val head = t("WamVasistasHead")
        for (m in msgs) for (o in m.objs) when {
            o.type == head -> epochs += Epoch(o.long("utc"))
            o.type == Wpp.TYPE_NULL -> {}
            epochs.isEmpty() -> epochs += Epoch(0, mutableListOf(o))
            else -> epochs.last().objs += o
        }
        return epochs
    }

    data class StoredMeasure(val meta: Obj, val data: MutableList<Obj> = ArrayList(),
                             val extra: MutableList<Obj> = ArrayList(), var signalMeta: Obj? = null,
                             var samples: ByteArray = ByteArray(0)) {
        val time: Long get() = meta.long("time")
        /** (Withings measure type, value · 10^exponent) */
        fun values(): List<Pair<Int, Double>> =
            data.map { it.int("type") to it.int("value") * Math.pow(10.0, it.int("exponent").toDouble()) }
    }

    /** CMD_STORED_MEASURE_SIGNAL_GET per signal type (DeviceWithSignalSyncConversation). */
    suspend fun storedSignals(signalType: Int): List<StoredMeasure> {
        val sig = wpp.obj("StoredSignalMeta", "type" to signalType, "samplingFreq" to 0, "format" to 0,
            "size" to 0, "resolution" to 0, "channel" to 0)
        val msgs = request(spec.cmd("CMD_STORED_MEASURE_SIGNAL_GET"), listOf(sig), stream = true, timeoutMs = 60_000)
        val out = ArrayList<StoredMeasure>()
        for (m in msgs) for (o in m.objs) when {
            o.type == t("StoredMeasureMeta") -> out += StoredMeasure(o)
            out.isEmpty() || o.type == Wpp.TYPE_NULL -> {}
            o.type == t("StoredMeasureData") -> out.last().data += o
            o.type == t("StoredSignalMeta") -> out.last().signalMeta = o
            o.type == t("StoredSignalData") -> out.last().samples += o.bytes("samples")
            else -> out.last().extra += o
        }
        return out
    }

    suspend fun syncOk() { command("CMD_SYNC_OK") }

    companion object {
        const val APP_VERSION = 202610080L    // Withings app 26.42.0 – the watch may gate features on this
        /** Signal types the app requests for HWA09/10 (o8e.R()). */
        val SIGNAL_TYPES = listOf(1, 4, 5)
    }
}

enum class Category(val command: String, val vasistasType: Int?) {
    MOTION("CMD_WAM_VASISTAS_GET", null),
    BODY("CMD_BODY_VASISTAS_GET", null),
    SPO2("CMD_VASISTAS_GET", 8),
    CORE_TEMPERATURE("CMD_VASISTAS_GET", 10),
    HRV("CMD_VASISTAS_GET", 11),
    RESPIRATORY_RATE("CMD_VASISTAS_GET", 12),
    AHI("CMD_VASISTAS_GET", 9),               // breathing disturbances at night (VasistasAhi)
}

data class UserProfile(val heightCm: Int, val weightKg: Double, val birthUnix: Long, val gender: Int, val firstName: String)

/** Alarm.wday: bit 0 = Sunday … bit 6 = Saturday, bit 7 = enabled. span = smart-wake window (min). */
data class Alarm(val hour: Int, val minute: Int, val days: Int = 0x7F, val smartMin: Int = 0, val enabled: Boolean = true) {
    fun toObj(wpp: Wpp) = wpp.obj("Alarm", "hour" to hour, "minute" to minute,
        "wday" to ((days and 0x7F) or (if (enabled) 0x80 else 0)), "mday" to 0, "month" to 0, "year" to 0,
        "span" to smartMin)

    companion object {
        const val WEEKDAYS = 0b0111110
        const val WEEKEND = 0b1000001
        fun from(o: Obj) = Alarm(o.int("hour"), o.int("minute"), o.int("wday") and 0x7F, o.int("span"),
            o.int("wday") and 0x80 != 0)
    }
}
