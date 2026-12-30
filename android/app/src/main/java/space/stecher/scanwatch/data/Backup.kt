package space.stecher.scanwatch.data

import android.content.Context
import android.net.Uri
import androidx.documentfile.provider.DocumentFile
import org.json.JSONObject
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.zip.ZipEntry
import java.util.zip.ZipInputStream
import java.util.zip.ZipOutputStream

/**
 * Backup = one ZIP in a folder the user picked (Storage Access Framework):
 *   manifest.json   format version, creation time, app version, whether keys are included
 *   scanwatch.db    consistent SQLite snapshot (VACUUM INTO)
 *   settings.json   profile, last address, backup settings
 *   keys.json       pairing secret – only if the user opted in
 */
object Backup {
    const val FORMAT = 1
    const val PREFIX = "scanwatch-backup-"
    private val NAME = Regex("""^scanwatch-backup-\d{8}-\d{6}\.zip$""")

    fun fileName(now: Date = Date()): String =
        PREFIX + SimpleDateFormat("yyyyMMdd-HHmmss", Locale.ROOT).format(now) + ".zip"

    /** Backups that rotation may delete: only files this app created, oldest first. */
    fun toDelete(names: List<String>, keep: Int): List<String> =
        names.filter { NAME.matches(it) }.sorted().dropLast(keep.coerceAtLeast(1))

    data class Content(val manifest: JSONObject, val db: ByteArray, val settings: JSONObject, val keys: String?)

    fun write(out: OutputStream, c: Content) {
        ZipOutputStream(out).use { z ->
            fun put(name: String, bytes: ByteArray) { z.putNextEntry(ZipEntry(name)); z.write(bytes); z.closeEntry() }
            put("manifest.json", c.manifest.toString(2).toByteArray())
            put("scanwatch.db", c.db)
            put("settings.json", c.settings.toString(2).toByteArray())
            c.keys?.let { put("keys.json", it.toByteArray()) }
        }
    }

    fun read(input: InputStream): Content {
        val files = HashMap<String, ByteArray>()
        ZipInputStream(input).use { z ->
            while (true) {
                val e = z.nextEntry ?: break
                if (!e.isDirectory && e.name in setOf("manifest.json", "scanwatch.db", "settings.json", "keys.json"))
                    files[e.name] = z.readBytes()
            }
        }
        val manifest = files["manifest.json"]?.let { JSONObject(String(it)) } ?: throw IOException("Kein ScanWatch-Backup (manifest.json fehlt)")
        if (manifest.optString("app") != "scanwatch-offline") throw IOException("Kein ScanWatch-Backup")
        if (manifest.getInt("format") > FORMAT) throw IOException("Backup ist neuer als diese App (Format ${manifest.getInt("format")})")
        val db = files["scanwatch.db"] ?: throw IOException("Datenbank fehlt im Backup")
        if (db.size < 16 || String(db, 0, 15) != "SQLite format 3") throw IOException("Datenbank im Backup ist beschädigt")
        return Content(manifest, db, files["settings.json"]?.let { JSONObject(String(it)) } ?: JSONObject(),
            files["keys.json"]?.let { String(it) })
    }
}

/** Android side: snapshot, write to the chosen folder, rotate, restore. */
class BackupManager(private val ctx: Context, private val store: Store, private val prefs: Prefs) {

    fun folder(): DocumentFile? = prefs.backupTree?.let { DocumentFile.fromTreeUri(ctx, Uri.parse(it)) }
        ?.takeIf { it.canWrite() }

    fun folderLabel(): String? = folder()?.let { it.name ?: it.uri.toString() }

    private fun snapshot(): ByteArray {
        val tmp = File(ctx.cacheDir, "backup-snapshot.db").apply { delete() }
        store.writableDatabase.execSQL("VACUUM INTO ?", arrayOf(tmp.absolutePath))
        return tmp.readBytes().also { tmp.delete() }
    }

    /** Creates a backup in the chosen folder and returns its file name. */
    fun create(): String {
        val dir = folder() ?: throw IOException("Kein Backup-Ordner gewählt oder kein Schreibzugriff")
        val includeKeys = prefs.backupIncludeKeys
        val content = Backup.Content(
            manifest = JSONObject().put("app", "scanwatch-offline").put("format", Backup.FORMAT)
                .put("created", System.currentTimeMillis())
                .put("app_version", ctx.packageManager.getPackageInfo(ctx.packageName, 0).versionName)
                .put("includes_keys", includeKeys && prefs.keys != null),
            db = snapshot(),
            settings = prefs.exportSettings(),
            keys = if (includeKeys) prefs.keys?.toJson() else null,
        )
        val name = Backup.fileName()
        val file = dir.createFile("application/zip", name) ?: throw IOException("Datei konnte nicht angelegt werden")
        ctx.contentResolver.openOutputStream(file.uri)?.use { Backup.write(it, content) }
            ?: throw IOException("Datei konnte nicht geschrieben werden")
        // DocumentsProviders may append " (1)" etc.; rotation only touches exact names we produce.
        rotate(dir)
        prefs.lastBackup = System.currentTimeMillis()
        return file.name ?: name
    }

    private fun rotate(dir: DocumentFile) {
        val files = dir.listFiles().filter { it.isFile }
        val del = Backup.toDelete(files.mapNotNull { it.name }, prefs.backupKeep).toSet()
        files.filter { it.name in del }.forEach { it.delete() }
    }

    data class RestoreInfo(val created: Long, val hadKeys: Boolean)

    fun inspect(uri: Uri): RestoreInfo = ctx.contentResolver.openInputStream(uri)!!.use {
        Backup.read(it).let { c -> RestoreInfo(c.manifest.optLong("created"), c.keys != null) }
    }

    /** Replaces the database and settings. Keys are only replaced if the backup has them. */
    fun restore(uri: Uri): RestoreInfo {
        val c = ctx.contentResolver.openInputStream(uri)?.use { Backup.read(it) } ?: throw IOException("Datei nicht lesbar")
        val dbFile = ctx.getDatabasePath(store.databaseName)
        val tmp = File(dbFile.parentFile, "restore.tmp").apply { writeBytes(c.db) }
        store.close()
        listOf("-wal", "-shm", "-journal").forEach { File(dbFile.path + it).delete() }
        if (!tmp.renameTo(dbFile)) { tmp.copyTo(dbFile, overwrite = true); tmp.delete() }
        prefs.importSettings(c.settings)
        c.keys?.let { prefs.keys = space.stecher.scanwatch.wpp.PairingKeys.fromJson(it) }
        return RestoreInfo(c.manifest.optLong("created"), c.keys != null)
    }
}
