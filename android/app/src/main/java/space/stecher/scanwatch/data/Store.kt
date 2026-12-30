package space.stecher.scanwatch.data

import android.content.ContentValues
import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import org.json.JSONArray
import org.json.JSONObject
import space.stecher.scanwatch.wpp.Category
import space.stecher.scanwatch.wpp.Obj
import space.stecher.scanwatch.wpp.Session
import space.stecher.scanwatch.wpp.Wpp
import space.stecher.scanwatch.wpp.toHex

/** Local SQLite store, same layout as the prototype (proto/scanwatch/store.py). App-private only. */
class Store(context: Context, private val wpp: Wpp) :
    SQLiteOpenHelper(context, "scanwatch.db", null, 3) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL("""CREATE TABLE sample (category TEXT NOT NULL, utc INTEGER NOT NULL, obj TEXT NOT NULL,
            fields TEXT NOT NULL, PRIMARY KEY (category, utc, obj))""")
        db.execSQL("CREATE TABLE sync_state (category TEXT PRIMARY KEY, last_utc INTEGER NOT NULL)")
        // uid is 0 for every measurement on the ScanWatch 2, so the time is the key.
        db.execSQL("""CREATE TABLE measure (utc INTEGER NOT NULL, type INTEGER NOT NULL, value REAL NOT NULL,
            raw TEXT NOT NULL, PRIMARY KEY (utc, type))""")
        db.execSQL("""CREATE TABLE signal (utc INTEGER NOT NULL, signal_type INTEGER NOT NULL, meta TEXT NOT NULL,
            samples BLOB NOT NULL, PRIMARY KEY (utc, signal_type))""")
        createBattery(db)
        createIndexes(db)
    }

    // v3: the queries look up samples by object name and time; the primary key starts with the category.
    private fun createIndexes(db: SQLiteDatabase) = db.execSQL("CREATE INDEX IF NOT EXISTS sample_obj_utc ON sample (obj, utc)")

    // v2: battery readings (one per sync).
    private fun createBattery(db: SQLiteDatabase) = db.execSQL("""CREATE TABLE IF NOT EXISTS battery (utc INTEGER PRIMARY KEY,
        percent INTEGER NOT NULL, state INTEGER NOT NULL, mv INTEGER NOT NULL)""")

    override fun onUpgrade(db: SQLiteDatabase, old: Int, new: Int) {
        if (old < 2) createBattery(db)
        if (old < 3) createIndexes(db)
    }

    fun saveBattery(b: Battery.Reading) {
        writableDatabase.insertWithOnConflict("battery", null, ContentValues().apply {
            put("utc", b.utc); put("percent", b.percent); put("state", b.state); put("mv", b.mv)
        }, SQLiteDatabase.CONFLICT_REPLACE)
    }

    fun batteryReadings(since: Long): List<Battery.Reading> = readableDatabase.rawQuery(
        "SELECT utc, percent, state, mv FROM battery WHERE utc >= ? ORDER BY utc", arrayOf(since.toString())).use { c ->
        buildList { while (c.moveToNext()) add(Battery.Reading(c.getLong(0), c.getInt(1), c.getInt(2), c.getLong(3))) }
    }

    private fun objJson(o: Obj): JSONObject = JSONObject().put("type", o.type).put("name", wpp.name(o)).apply {
        if (o.raw != null) put("raw", o.raw.toHex())
        else put("fields", JSONObject().apply {
            o.fields.forEach { (k, v) -> put(k, if (v is ByteArray) v.toHex() else if (v is List<*>) JSONArray(v) else v) }
        })
    }

    fun lastUtc(c: Category): Long = readableDatabase.rawQuery(
        "SELECT last_utc FROM sync_state WHERE category=?", arrayOf(c.name)).use { if (it.moveToFirst()) it.getLong(0) else 0 }

    fun saveEpochs(c: Category, epochs: List<Session.Epoch>): Int {
        var rows = 0
        var last = lastUtc(c)
        writableDatabase.run {
            beginTransaction()
            try {
                for (ep in epochs) {
                    val seen = HashMap<String, Int>()
                    for (o in ep.objs) {
                        val n = wpp.name(o)
                        val i = seen.merge(n, 1, Int::plus)!! - 1
                        insertWithOnConflict("sample", null, ContentValues().apply {
                            put("category", c.name); put("utc", ep.utc)
                            put("obj", if (i == 0) n else "$n#$i"); put("fields", objJson(o).toString())
                        }, SQLiteDatabase.CONFLICT_REPLACE)
                        rows++
                    }
                    last = maxOf(last, ep.utc)
                }
                insertWithOnConflict("sync_state", null, ContentValues().apply {
                    put("category", c.name); put("last_utc", last) }, SQLiteDatabase.CONFLICT_REPLACE)
                setTransactionSuccessful()
            } finally { endTransaction() }
        }
        return rows
    }

    fun saveMeasure(m: Session.StoredMeasure) {
        val raw = JSONObject().put("meta", objJson(m.meta)).put("extra", JSONArray(m.extra.map { objJson(it) })).toString()
        writableDatabase.run {
            m.values().forEach { (type, value) ->
                insertWithOnConflict("measure", null, ContentValues().apply {
                    put("utc", m.time); put("type", type); put("value", value); put("raw", raw)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
            m.signalMeta?.let { sm ->
                val meta = JSONArray((listOf(sm) + m.extra).map { objJson(it) }).toString()
                insertWithOnConflict("signal", null, ContentValues().apply {
                    put("utc", m.time); put("signal_type", sm.int("type")); put("meta", meta); put("samples", m.samples)
                }, SQLiteDatabase.CONFLICT_REPLACE)
            }
        }
    }

    // --- queries for the UI ------------------------------------------------------
    data class Point(val utc: Long, val value: Double)

    companion object {
        /**
         * Numeric value of [field] inside the `"fields":{…}` part of a stored sample, without building a JSONObject
         * (the home screen reads thousands of rows). Null if the field is missing or not a number.
         */
        fun numberField(json: String, field: String): Double? {
            val base = json.indexOf("\"fields\":{").takeIf { it >= 0 } ?: return null
            val key = "\"$field\":"
            val k = json.indexOf(key, base).takeIf { it >= 0 } ?: return null
            var i = k + key.length
            while (i < json.length && json[i] == ' ') i++
            val s = i
            while (i < json.length && (json[i].isDigit() || json[i] in "-+.eE")) i++
            return if (i > s) json.substring(s, i).toDoubleOrNull() else null
        }
    }

    /** Latest value series of one field of one object type, e.g. VasistasCbt.temperature. */
    /** Like [series], limited to one sync category (WamVasistasDuration exists in every category). */
    fun seriesIn(category: Category, obj: String, field: String, sinceUtc: Long, scale: Double = 1.0): List<Point> =
        readableDatabase.rawQuery("SELECT utc, fields FROM sample WHERE category=? AND obj=? AND utc>=? ORDER BY utc",
            arrayOf(category.name, obj, sinceUtc.toString())).use { c ->
            buildList {
                while (c.moveToNext()) numberField(c.getString(1), field)?.let { add(Point(c.getLong(0), it * scale)) }
            }
        }

    fun series(obj: String, field: String, sinceUtc: Long, scale: Double = 1.0): List<Point> =
        readableDatabase.rawQuery("SELECT utc, fields FROM sample WHERE obj=? AND utc>=? ORDER BY utc",
            arrayOf(obj, sinceUtc.toString())).use { c ->
            buildList {
                while (c.moveToNext()) numberField(c.getString(1), field)?.let { add(Point(c.getLong(0), it * scale)) }
            }
        }

    fun sum(obj: String, field: String, sinceUtc: Long): Double = series(obj, field, sinceUtc).sumOf { it.value }

    /** Motion epochs that carry a sleep level (WamVasistasSleep) with their duration. */
    fun sleepEpochs(sinceUtc: Long): List<Sleep.Epoch> {
        val level = HashMap<Long, Int>(); val dur = HashMap<Long, Long>()
        readableDatabase.rawQuery(
            "SELECT utc, obj, fields FROM sample WHERE category='MOTION' AND utc>=? AND obj IN ('WamVasistasSleep','WamVasistasDuration')",
            arrayOf(sinceUtc.toString())).use { c ->
            while (c.moveToNext()) {
                val f = JSONObject(c.getString(2)).optJSONObject("fields") ?: continue
                when (c.getString(1)) {
                    "WamVasistasSleep" -> level[c.getLong(0)] = f.optInt("level")
                    "WamVasistasDuration" -> dur[c.getLong(0)] = f.optLong("duration")
                }
            }
        }
        return level.map { (utc, l) -> Sleep.Epoch(utc, dur[utc]?.takeIf { it > 0 } ?: 60, l) }.sortedBy { it.utc }
    }

    fun nights(sinceUtc: Long): List<Sleep.Night> = Sleep.nights(sleepEpochs(sinceUtc))

    /**
     * Continuous SpO2 from the watch (VasistasSpo2, mostly at night): value in per mille,
     * only `error == 0` is a valid reading (4 = no reading, value 1000 is a placeholder; 3 = poor).
     */
    fun spo2Series(sinceUtc: Long): List<Point> =
        readableDatabase.rawQuery("SELECT utc, fields FROM sample WHERE obj='VasistasSpo2' AND utc>=? ORDER BY utc",
            arrayOf(sinceUtc.toString())).use { c ->
            buildList {
                while (c.moveToNext()) {
                    val j = c.getString(1)
                    val v = numberField(j, "spo2")?.toInt() ?: continue
                    if (numberField(j, "error")?.toInt() == 0 && v in 500..1000) add(Point(c.getLong(0), v / 10.0))
                }
            }
        }

    /** Spot-measurement values of one Withings measure type, e.g. 54 = SpO2. */
    fun measureSeries(type: Int, sinceUtc: Long): List<Point> =
        readableDatabase.rawQuery("SELECT utc, value FROM measure WHERE type=? AND utc>=? ORDER BY utc",
            arrayOf(type.toString(), sinceUtc.toString())).use { c ->
            buildList { while (c.moveToNext()) add(Point(c.getLong(0), c.getDouble(1))) }
        }

    /** Daily sums (local days) of one field, e.g. steps. */
    fun dailySums(obj: String, field: String, sinceUtc: Long): List<Point> {
        val tz = java.util.TimeZone.getDefault()
        return series(obj, field, sinceUtc).groupBy { p ->
            val local = p.utc * 1000 + tz.getOffset(p.utc * 1000)
            (local / 86_400_000L)
        }.map { (day, pts) -> Point(day * 86400 - tz.getOffset(day * 86_400_000L) / 1000, pts.sumOf { it.value }) }
            .sortedBy { it.utc }
    }

    /** Steps per local day for the last [days] days, oldest first, today last; days without data are 0. */
    fun stepsLastDays(days: Int): List<Point> =
        stepsDays(Days.start(-(days - 1), System.currentTimeMillis() / 1000), days)

    /** Steps per local day for [days] days starting at the local midnight [firstDay]; days without data are 0. */
    fun stepsDays(firstDay: Long, days: Int): List<Point> = sumDays("WamVasistasAwake", "steps", 1.0, firstDay, days)

    /** Steps per hour of the local day starting at [dayStart] (24 buckets, 23/25 on DST days). */
    fun stepsHours(dayStart: Long): List<Point> = sumHours("WamVasistasAwake", "steps", 1.0, dayStart)

    /** Sum of [obj].[field]·[scale] per local day, [days] days from [firstDay]; days without data are 0. */
    fun sumDays(obj: String, field: String, scale: Double, firstDay: Long, days: Int): List<Point> =
        sumBuckets(obj, field, scale, firstDay, days, java.util.Calendar.DAY_OF_YEAR)

    /** Sum of [obj].[field]·[scale] per hour of the local day starting at [dayStart]. */
    fun sumHours(obj: String, field: String, scale: Double, dayStart: Long): List<Point> =
        sumBuckets(obj, field, scale, dayStart, ((Days.next(dayStart) - dayStart) / 3600).toInt(), java.util.Calendar.HOUR_OF_DAY)

    private fun sumBuckets(obj: String, field: String, scale: Double, first: Long, n: Int, unit: Int): List<Point> {
        val bounds = (0..n).map { i ->
            java.util.Calendar.getInstance().apply { timeInMillis = first * 1000; add(unit, i) }.timeInMillis / 1000
        }
        val pts = series(obj, field, first, scale).filter { it.utc < bounds.last() }
        return (0 until n).map { i ->
            Point(bounds[i], pts.filter { it.utc >= bounds[i] && it.utc < bounds[i + 1] }.sumOf { it.value })
        }
    }

    /** Time of the oldest stored sample (0 if none) – how far back the day navigation goes. Some objects carry no time (utc 0). */
    fun firstUtc(): Long = readableDatabase.rawQuery("SELECT MIN(utc) FROM sample WHERE utc > 1000000000", null)
        .use { if (it.moveToFirst() && !it.isNull(0)) it.getLong(0) else 0 }

    data class Measurement(val utc: Long, val values: Map<Int, Double>, val hasEcg: Boolean)

    fun measurements(): List<Measurement> {
        val ecg = readableDatabase.rawQuery("SELECT utc FROM signal WHERE signal_type=13", null)
            .use { c -> buildSet { while (c.moveToNext()) add(c.getLong(0)) } }
        return readableDatabase.rawQuery("SELECT utc, type, value FROM measure ORDER BY utc DESC", null).use { c ->
            val m = LinkedHashMap<Long, MutableMap<Int, Double>>()
            while (c.moveToNext()) m.getOrPut(c.getLong(0)) { HashMap() }[c.getInt(1)] = c.getDouble(2)
            m.map { (utc, v) -> Measurement(utc, v, utc in ecg) }
        }
    }

    data class Ecg(val utc: Long, val fs: Int, val channels: List<FloatArray>, val firmware: Long? = null, val algoVersion: Long? = null)

    /** ECG in mV. Conversion is an inference (PROTOCOL.md §8): ch1 (raw+offset)/gain, ch2 raw/gain. */
    fun ecg(utc: Long): Ecg? = readableDatabase.rawQuery(
        "SELECT meta, samples FROM signal WHERE utc=? AND signal_type=13", arrayOf(utc.toString())).use { c ->
        if (!c.moveToFirst()) return null
        val meta = JSONArray(c.getString(0))
        val byName = (0 until meta.length()).associate { meta.getJSONObject(it).let { o -> o.getString("name") to o.optJSONObject("fields") } }
        val sm = byName["StoredSignalMeta"] ?: return null
        val uc = byName["UnitConversionParameters"]
        val ch = sm.getInt("channel"); val fs = sm.getInt("samplingFreq")
        val offset = uc?.optInt("offset") ?: 0; val gain = (uc?.optInt("gain") ?: 1).takeIf { it != 0 } ?: 1
        val s = c.getBlob(1)
        val n = s.size / 2 / ch
        val out = List(ch) { FloatArray(n) }
        for (i in 0 until n) for (k in 0 until ch) {
            val p = (i * ch + k) * 2
            val raw = ((s[p].toInt() and 0xFF) or (s[p + 1].toInt() shl 8)).toShort().toInt()
            out[k][i] = (if (k == 0) raw + offset else raw).toFloat() / gain
        }
        Ecg(utc, fs, out, byName["FirmwareVersion"]?.optLong("version"), byName["AlgorithmVersion"]?.optLong("version"))
    }
}
