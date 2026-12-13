package com.questionbank.app

import android.content.Context
import android.net.Uri
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.backup.BackupInspector
import com.questionbank.app.data.backup.BackupPrefs
import com.questionbank.app.data.backup.BackupService
import com.questionbank.app.data.backup.PrepareResult
import com.questionbank.app.data.local.QuestionBankDatabase
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T7-2 (plan v3.45, step P5b): a backup from a NEWER app (database version 5+; version 4 is the current schema since 0.2.132) and a damaged file must be refused with a message,
 * and the file the owner picked must stay byte-for-byte untouched (SHA-256 compared before and after). Goes through the real
 * BackupService.prepareRestore, so the version dispatch and the inspector are both covered.
 */
@RunWith(AndroidJUnit4::class)
class BackupFutureAndCorruptRejectedTest {
    private val liveName = "backup_future_live_test.db"
    private val templateName = "backup_future_template_test.db"
    private lateinit var context: Context
    private lateinit var live: QuestionBankDatabase
    private lateinit var service: BackupService
    private val files = mutableListOf<File>()

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        live = TestDb.open(context, liveName)
        service = BackupService(context, { live }, {}, BackupPrefs(context))
    }

    @After fun tearDown() {
        runCatching { service.discardCandidate() }
        runCatching { live.close() }
        listOf(liveName, templateName).forEach { context.deleteDatabase(it) }
        files.forEach { file -> file.delete(); BackupInspector.deleteSidecars(file) }
    }

    /** A valid current-schema database file, rolled back to a single file (no WAL sidecar), with the given user_version. */
    private fun databaseFileWithVersion(name: String, version: Int): File {
        val template = TestDb.open(context, templateName)
        runBlocking { template.chapterCqDataDao().chapterExists("warm-up") } // forces the file to be created and migrated
        template.close()
        val target = File(context.cacheDir, name).also { files += it }
        context.getDatabasePath(templateName).copyTo(target, overwrite = true)
        BackupInspector.deleteSidecars(target)
        val connection = BundledSQLiteDriver().open(target.absolutePath)
        try {
            connection.execSQL("PRAGMA wal_checkpoint(TRUNCATE)")
            connection.execSQL("PRAGMA journal_mode = DELETE")
            connection.execSQL("PRAGMA user_version = $version")
        } finally {
            connection.close()
        }
        BackupInspector.deleteSidecars(target)
        return target
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        file.inputStream().use { input ->
            val buffer = ByteArray(32 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    private fun assertRejectedAndUntouched(file: File): String {
        val before = sha256(file)
        val result = runBlocking { service.prepareRestore(Uri.fromFile(file)) }
        assertTrue("Expected Rejected for ${file.name} but was $result", result is PrepareResult.Rejected)
        assertEquals("The picked file must stay byte-for-byte untouched", before, sha256(file))
        return (result as PrepareResult.Rejected).why
    }

    @Test fun aSchemaVersion5BackupFromANewerAppIsRejectedWithAMessage() {
        val file = databaseFileWithVersion("future-backup-v5.db", 5)
        val why = assertRejectedAndUntouched(file)
        assertTrue("The message must be readable and not blank: '$why'", why.isNotBlank())
    }

    @Test fun aVeryHighSchemaVersionBackupIsRejectedToo() {
        assertRejectedAndUntouched(databaseFileWithVersion("future-backup-v99.db", 99))
    }

    @Test fun aSchemaVersionZeroFileIsRejected() {
        assertRejectedAndUntouched(databaseFileWithVersion("future-backup-v0.db", 0))
    }

    @Test fun aFileOfRandomBytesIsRejected() {
        val file = File(context.cacheDir, "corrupt-random.db").also { files += it }
        file.writeBytes(ByteArray(8192) { index -> ((index * 31 + 7) % 251).toByte() })
        assertRejectedAndUntouched(file)
    }

    @Test fun aTextFileIsRejected() {
        val file = File(context.cacheDir, "corrupt-text.db").also { files += it }
        file.writeText("এটি কোনো ব্যাকআপ নয়। ".repeat(100))
        assertRejectedAndUntouched(file)
    }

    @Test fun anEmptyFileIsRejected() {
        val file = File(context.cacheDir, "corrupt-empty.db").also { files += it }
        file.writeBytes(ByteArray(0))
        assertRejectedAndUntouched(file)
    }

    @Test fun aTruncatedDatabaseFileIsRejected() {
        val whole = databaseFileWithVersion("truncated-source.db", 4)
        val cut = File(context.cacheDir, "corrupt-truncated.db").also { files += it }
        val bytes = whole.readBytes()
        assertTrue("template database must be larger than the cut", bytes.size > 4096)
        cut.writeBytes(bytes.copyOf(bytes.size / 2))
        assertRejectedAndUntouched(cut)
    }

    @Test fun aDatabaseWithDamagedPagesIsRejected() {
        val whole = databaseFileWithVersion("damaged-source.db", 4)
        val damaged = File(context.cacheDir, "corrupt-damaged.db").also { files += it }
        val bytes = whole.readBytes()
        assertTrue(bytes.size > 8192)
        // keep the 100-byte SQLite header (so it still looks like a database) and wreck a later page
        for (i in 4096 until minOf(bytes.size, 4096 + 2048)) bytes[i] = 0x5A
        damaged.writeBytes(bytes)
        assertRejectedAndUntouched(damaged)
    }

    @Test fun aValidCurrentVersionBackupIsStillAccepted() {
        // Guard against the tests above passing only because EVERY file is rejected.
        val file = databaseFileWithVersion("current-backup-v4.db", 4)
        val before = sha256(file)
        val result = runBlocking { service.prepareRestore(Uri.fromFile(file)) }
        assertTrue("A valid v4 backup must be accepted but was $result", result is PrepareResult.Ready)
        assertEquals(before, sha256(file))
    }
}
