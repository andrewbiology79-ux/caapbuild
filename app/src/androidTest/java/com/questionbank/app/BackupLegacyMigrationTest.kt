package com.questionbank.app

import android.content.Context
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.backup.BackupInspector
import com.questionbank.app.data.backup.BackupService
import com.questionbank.app.data.backup.DatabaseSnapshot
import com.questionbank.app.data.local.QuestionBankDatabase
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** E2 release gate: legacy backup migrations must update a private copy, never the source backup. */
@RunWith(AndroidJUnit4::class)
class BackupLegacyMigrationTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<QuestionBankDatabase>()
    private val files = mutableListOf<File>()

    @After
    fun tearDown() {
        opened.forEach { runCatching { it.close() } }
        listOf("legacy_backup_v1.db", "legacy_backup_v2.db", "legacy_backup_hash_baseline.db").forEach {
            context.deleteDatabase(it)
        }
        files.forEach { file -> file.delete(); BackupInspector.deleteSidecars(file) }
    }

    private fun createLegacyDatabase(name: String, version: Int): File {
        context.deleteDatabase(name)
        val file = context.getDatabasePath(name)
        file.parentFile?.mkdirs()
        val schema = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.questionbank.app.data.local.QuestionBankDatabase/$version.json")
            .bufferedReader().use { it.readText() }
        val database = JSONObject(schema).getJSONObject("database")
        assertEquals(version, database.getInt("version"))
        val connection = BundledSQLiteDriver().open(file.absolutePath)
        try {
            val entities = database.getJSONArray("entities")
            for (index in 0 until entities.length()) {
                val entity = entities.getJSONObject(index)
                val table = entity.getString("tableName")
                connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) for (i in 0 until indices.length()) {
                    connection.execSQL(indices.getJSONObject(i).getString("createSql").replace("\${TABLE_NAME}", table))
                }
            }
            val setup = database.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) connection.execSQL(setup.getString(i))
            connection.execSQL(
                "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('legacy-subject', 'পুরোনো বিষয়', 0, 1, 1)",
            )
            connection.execSQL("PRAGMA user_version = $version")
        } finally {
            connection.close()
        }
        return file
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

    @Test
    fun v1AndV2BackupCopiesMigrateToCurrentSchemaWithoutChangingOriginalFiles() = runBlocking {
        val baseline = TestDb.open(context, "legacy_backup_hash_baseline.db").also { opened += it }
        val currentHash = DatabaseSnapshot.liveIdentityHash(baseline)

        for (version in 1..2) {
            val source = createLegacyDatabase("legacy_backup_v$version.db", version)
            val originalHash = sha256(source)
            val candidate = File(context.cacheDir, "legacy-backup-candidate-v$version.db").also { files += it }
            source.copyTo(candidate, overwrite = true)

            BackupService.migrateLegacyDatabaseCopy(context, candidate)

            assertEquals("The selected v$version backup file must be byte-for-byte untouched", originalHash, sha256(source))
            val migrated = BackupInspector.inspect(candidate, expectedHash = currentHash)
            assertTrue("v$version migration failed: ${migrated.problem}", migrated.ok)
            assertEquals(3, migrated.databaseVersion)
            assertEquals(1L, migrated.counts?.subjects)
            assertFalse("The migrated TRUNCATE-mode copy must not leave a WAL sidecar", File(candidate.absolutePath + "-wal").exists())
            assertFalse("The migrated TRUNCATE-mode copy must not leave a SHM sidecar", File(candidate.absolutePath + "-shm").exists())
        }
    }
}
