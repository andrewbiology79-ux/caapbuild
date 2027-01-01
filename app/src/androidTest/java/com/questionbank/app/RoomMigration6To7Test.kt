package com.questionbank.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.sqlite.execSQL
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.local.QuestionBankDatabase
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** MIGRATION_6_7 only creates the MCQ tables; old rows stay and the new tables accept rows. */
@RunWith(AndroidJUnit4::class)
class RoomMigration6To7Test {
    private val dbName = "migration_6_to_7_test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var room: QuestionBankDatabase? = null

    @After
    fun tearDown() {
        runCatching { room?.close() }
        context.deleteDatabase(dbName)
    }

    private fun createVersion6Database(rows: List<String>) {
        context.deleteDatabase(dbName)
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val json = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.questionbank.app.data.local.QuestionBankDatabase/6.json").bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        check(database.getInt("version") == 6) { "6.json must be schema version 6" }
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
            rows.forEach { connection.execSQL(it) }
            connection.execSQL("PRAGMA user_version = 6")
        } finally {
            connection.close()
        }
    }

    private fun openWithMigration(): QuestionBankDatabase =
        Room.databaseBuilder(context, QuestionBankDatabase::class.java, dbName)
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(QuestionBankDatabase.MIGRATION_6_7)
            .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
            .build()
            .also { room = it }

    @Test
    fun v6DataStaysAndMcqTablesWork() = runBlocking {
        createVersion6Database(
            listOf(
                "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)",
                "INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)",
                "INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t1', 'c1', 'টপিক', 0, 1, 1)",
            ),
        )
        val db = openWithMigration()
        db.useWriterConnection { c ->
            assertEquals(7L, c.scalarLong("PRAGMA user_version"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM type_cq_topics WHERE topic_id='t1'"))
            assertEquals(18L, c.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%\\_mcq\\_%' ESCAPE '\\'"))
            c.exec("INSERT INTO type_cq_mcq_cards(card_id, topic_id, rating, sort_order, created_at, updated_at) VALUES('m1', 't1', 2, 0, 1, 1)")
            val insert = "INSERT INTO type_cq_mcq_questions(question_id, card_id, position, question_text, correct_option, no_correct_answer, created_at, updated_at) VALUES"
            c.exec("$insert('q1', 'm1', 0, 'প্রশ্ন', 1, 0, 1, 1)")
            c.exec("$insert('q2', 'm1', 1, 'প্রশ্ন', NULL, 1, 1, 1)")
            assertTrue(runCatching { c.exec("$insert('q3', 'm1', 2, 'প্রশ্ন', NULL, 0, 1, 1)") }.isFailure)
            assertTrue(runCatching { c.exec("$insert('q4', 'm1', 3, 'প্রশ্ন', 4, 0, 1, 1)") }.isFailure)
            c.exec("INSERT INTO type_cq_mcq_options(question_id, position, option_text, image_id) VALUES('q1', 0, 'ক', NULL)")
            c.exec("DELETE FROM type_cq_mcq_cards WHERE card_id='m1'")
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM type_cq_mcq_questions"))
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM type_cq_mcq_options"))
        }
    }

}
