package com.questionbank.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.backup.BackupInspector
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.McqAttemptEntity
import com.questionbank.app.data.local.entity.McqQuestionEntity
import com.questionbank.app.data.local.entity.SavedQuestionEntity
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** The real v5 -> v6 -> v7 -> v8 chain preserves CQ/MCQ data, type classification, and Saved MCQ snapshots. */
@RunWith(AndroidJUnit4::class)
class McqMigration5To8Test {
    private val dbName = "mcq_migration_5_8_test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var room: QuestionBankDatabase? = null

    @After fun tearDown() {
        runCatching { room?.close() }
        context.deleteDatabase(dbName)
    }

    private fun createVersion5Database(): java.io.File {
        context.deleteDatabase(dbName)
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val json = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.questionbank.app.data.local.QuestionBankDatabase/5.json").bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        check(database.getInt("version") == 5)
        val connection = BundledSQLiteDriver().open(file.absolutePath)
        try {
            val entities = database.getJSONArray("entities")
            for (i in 0 until entities.length()) {
                val entity = entities.getJSONObject(i)
                val table = entity.getString("tableName")
                connection.execSQL(entity.getString("createSql").replace("\${TABLE_NAME}", table))
                val indices = entity.optJSONArray("indices")
                if (indices != null) {
                    for (j in 0 until indices.length()) {
                        connection.execSQL(indices.getJSONObject(j).getString("createSql").replace("\${TABLE_NAME}", table))
                    }
                }
            }
            val setup = database.getJSONArray("setupQueries")
            for (i in 0 until setup.length()) connection.execSQL(setup.getString(i))
            connection.execSQL("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('old-subject', 'পুরোনো বিষয়', 0, 1, 1)")
            connection.execSQL("PRAGMA user_version = 5")
        } finally {
            connection.close()
        }
        return file
    }

    @Test fun version5DataMigratesAndMcqTablesCanStoreQuestionsAndAttempts() = runBlocking<Unit> {
        val version5File = createVersion5Database()
        // Backup inspection must safely count legacy files before the new table exists.
        val legacyInspection = BackupInspector.inspect(version5File)
        assertTrue(legacyInspection.ok)
        assertEquals(5, legacyInspection.databaseVersion)
        assertEquals(0L, legacyInspection.counts!!.mcqQuestions)

        val db = Room.databaseBuilder(context, QuestionBankDatabase::class.java, dbName)
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(QuestionBankDatabase.MIGRATION_5_6, QuestionBankDatabase.MIGRATION_6_7, QuestionBankDatabase.MIGRATION_7_8)
            .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
            .build()
            .also { room = it }

        db.useReaderConnection { connection ->
            assertEquals(8L, connection.scalarLong("PRAGMA user_version"))
            assertEquals(1L, connection.scalarLong("SELECT COUNT(*) FROM type_cq_subjects WHERE subject_id='old-subject' AND name='পুরোনো বিষয়'"))
            assertEquals(0L, connection.scalarLong("SELECT COUNT(*) FROM mcq_questions"))
            assertEquals(0L, connection.scalarLong("SELECT COUNT(*) FROM mcq_attempts"))
            assertEquals(0L, connection.scalarLong("SELECT COUNT(*) FROM pragma_foreign_key_check"))
            assertEquals("ok", connection.scalarText("PRAGMA integrity_check").lowercase())
        }

        val dao = db.mcqDao()
        dao.saveQuestion(
            McqQuestionEntity(
                questionId = "mcq-1", subject = "পদার্থবিজ্ঞান", chapter = "গতি", questionText = "বেগের SI একক কী?",
                optionA = "মিটার", optionB = "মিটার/সেকেন্ড", optionC = "সেকেন্ড", optionD = "নিউটন",
                correctOption = 1, explanation = "বেগ = সরণ / সময়", createdAt = 10, updatedAt = 10, questionType = "একক",
            )
        )
        dao.saveQuestion(
            McqQuestionEntity(
                questionId = "mcq-2", subject = "রসায়ন", chapter = "পরমাণু", questionText = "প্রোটনের চার্জ কী?",
                optionA = "ধনাত্মক", optionB = "ঋণাত্মক", optionC = "নিরপেক্ষ", optionD = "পরিবর্তনশীল",
                correctOption = 0, explanation = "প্রোটনের চার্জ ধনাত্মক।", createdAt = 11, updatedAt = 11,
            )
        )
        dao.insertAttempt(McqAttemptEntity("attempt-1", 1, 1, 0, 0, 100.0, 12, 22))
        db.savedQuestionDao().upsert(
            SavedQuestionEntity(
                bookmarkId = "mcq:mcq-1:MCQ", sourceScope = "mcq", sourceQuestionId = "mcq-1",
                partLabel = "MCQ", questionText = "বেগের SI একক কী?", subjectName = "পদার্থবিজ্ঞান",
                chapterName = "গতি", typeName = "একক", optionA = "মিটার", optionB = "মিটার/সেকেন্ড",
                optionC = "সেকেন্ড", optionD = "নিউটন", correctOption = 1, explanation = "বেগ = সরণ / সময়", savedAt = 23,
            )
        )
        assertEquals("একক", dao.observeQuestions().first().first { it.questionId == "mcq-1" }.questionType)
        assertEquals("MCQ", db.savedQuestionDao().observeAll().first().single().partLabel)
        assertEquals("মিটার/সেকেন্ড", db.savedQuestionDao().observeAll().first().single().optionB)
        assertEquals(1, db.savedQuestionDao().observeAll().first().single().correctOption)
        assertEquals(2, dao.observeQuestions().first().size)
        assertTrue(dao.observeQuestions().first().any { it.questionId == "mcq-1" })
        assertEquals(1, dao.observeAttempts().first().size)
        // Two active MCQs and two distinct subject labels were inserted above.
        assertEquals(2, dao.observeQuestionCount().first())
        assertEquals(2, dao.observeSubjectCount().first())
        assertEquals(1, dao.randomQuestions(1).size)
        assertEquals(2, dao.allRandomQuestions().size)
        db.close()
        room = null
        val migratedInspection = BackupInspector.inspect(version5File)
        assertTrue(migratedInspection.ok)
        assertEquals(8, migratedInspection.databaseVersion)
        assertEquals(2L, migratedInspection.counts!!.mcqQuestions)

        // An intact SQLite file can still be an invalid Room backup when an expected table is missing.
        val damagedSchemaFile = java.io.File(context.cacheDir, "mcq-missing-attempts.db")
        damagedSchemaFile.delete()
        version5File.copyTo(damagedSchemaFile, overwrite = true)
        val damagedConnection = BundledSQLiteDriver().open(damagedSchemaFile.absolutePath)
        try {
            damagedConnection.execSQL("DROP TABLE mcq_attempts")
        } finally {
            damagedConnection.close()
        }
        assertFalse("Schema v8 backup without MCQ attempt table must be rejected", BackupInspector.inspect(damagedSchemaFile).ok)
        damagedSchemaFile.delete()

        val missingQuestionsFile = java.io.File(context.cacheDir, "mcq-missing-questions.db")
        missingQuestionsFile.delete()
        version5File.copyTo(missingQuestionsFile, overwrite = true)
        val missingQuestionsConnection = BundledSQLiteDriver().open(missingQuestionsFile.absolutePath)
        try {
            missingQuestionsConnection.execSQL("DROP TABLE mcq_questions")
        } finally {
            missingQuestionsConnection.close()
        }
        assertFalse("Schema v8 backup without MCQ questions table must be rejected", BackupInspector.inspect(missingQuestionsFile).ok)
        missingQuestionsFile.delete()

        val missingSavedFile = java.io.File(context.cacheDir, "mcq-missing-saved-questions.db")
        missingSavedFile.delete()
        version5File.copyTo(missingSavedFile, overwrite = true)
        val missingSavedConnection = BundledSQLiteDriver().open(missingSavedFile.absolutePath)
        try {
            missingSavedConnection.execSQL("DROP TABLE saved_questions")
        } finally {
            missingSavedConnection.close()
        }
        assertFalse("Schema v8 backup without Saved Questions table must be rejected", BackupInspector.inspect(missingSavedFile).ok)
        missingSavedFile.delete()
    }
}


/** Direct driver connections are SQLiteConnection (not Room's PooledConnection), so keep tiny query helpers local. */
private fun androidx.sqlite.SQLiteConnection.scalarLong(sql: String): Long {
    val statement = prepare(sql)
    return try {
        if (statement.step()) statement.getLong(0) else 0L
    } finally {
        statement.close()
    }
}

private fun androidx.sqlite.SQLiteConnection.scalarText(sql: String): String {
    val statement = prepare(sql)
    return try {
        if (statement.step() && !statement.isNull(0)) statement.getText(0) else ""
    } finally {
        statement.close()
    }
}
