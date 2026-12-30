package space.stecher.scanwatch.wpp

import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import space.stecher.scanwatch.data.Backup
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import java.io.IOException
import java.util.Date

class BackupTest {
    private val db = "SQLite format 3\u0000".toByteArray() + ByteArray(100)
    private fun manifest(keys: Boolean = false) = JSONObject().put("app", "scanwatch-offline").put("format", 1)
        .put("created", 1L).put("includes_keys", keys)

    @Test fun roundtrip() {
        val out = ByteArrayOutputStream()
        Backup.write(out, Backup.Content(manifest(true), db, JSONObject().put("backup_keep", 5), "{\"k\":1}"))
        val back = Backup.read(ByteArrayInputStream(out.toByteArray()))
        assertTrue(back.db.contentEquals(db))
        assertEquals(5, back.settings.getInt("backup_keep"))
        assertEquals("{\"k\":1}", back.keys)
    }

    @Test fun withoutKeys() {
        val out = ByteArrayOutputStream()
        Backup.write(out, Backup.Content(manifest(), db, JSONObject(), null))
        assertNull(Backup.read(ByteArrayInputStream(out.toByteArray())).keys)
    }

    @Test(expected = IOException::class) fun rejectsForeignZip() {
        val out = ByteArrayOutputStream()
        Backup.write(out, Backup.Content(JSONObject().put("app", "other").put("format", 1), db, JSONObject(), null))
        Backup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test(expected = IOException::class) fun rejectsCorruptDb() {
        val out = ByteArrayOutputStream()
        Backup.write(out, Backup.Content(manifest(), ByteArray(50), JSONObject(), null))
        Backup.read(ByteArrayInputStream(out.toByteArray()))
    }

    @Test fun rotationOnlyTouchesOwnFilesOldestFirst() {
        val names = listOf("scanwatch-backup-20261101-080000.zip", "scanwatch-backup-20261103-080000.zip",
            "scanwatch-backup-20261102-080000.zip", "urlaub.jpg", "scanwatch-backup-20261101-080000 (1).zip")
        assertEquals(listOf("scanwatch-backup-20261101-080000.zip"), Backup.toDelete(names, 2))
        assertEquals(emptyList<String>(), Backup.toDelete(names, 10))
    }

    @Test fun fileNameFormat() {
        assertTrue(Regex("""scanwatch-backup-\d{8}-\d{6}\.zip""").matches(Backup.fileName(Date(0))))
    }
}
