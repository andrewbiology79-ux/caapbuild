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

/** MIGRATION_5_6 only creates the ক and খ tables; old rows stay and the new tables accept rows. */
@RunWith(AndroidJUnit4::class)
class RoomMigration5To6Test {
    private val dbName = "migration_5_to_6_test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var room: QuestionBankDatabase? = null

    @After
    fun tearDown() {
        runCatching { room?.close() }
        context.deleteDatabase(dbName)
    }

    private fun createVersion5Database(rows: List<String>) {
        context.deleteDatabase(dbName)
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val json = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.questionbank.app.data.local.QuestionBankDatabase/5.json").bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        check(database.getInt("version") == 5) { "5.json must be schema version 5" }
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
            connection.execSQL("PRAGMA user_version = 5")
        } finally {
            connection.close()
        }
    }

    private fun openWithMigration(): QuestionBankDatabase =
        Room.databaseBuilder(context, QuestionBankDatabase::class.java, dbName)
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(QuestionBankDatabase.MIGRATION_5_6, QuestionBankDatabase.MIGRATION_6_7)
            .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
            .build()
            .also { room = it }

    @Test
    fun v5DataStaysAndShortQuestionTablesWork() = runBlocking {
        createVersion5Database(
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
            assertEquals(14L, c.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%\\_short\\_%' ESCAPE '\\'"))
            c.exec("INSERT INTO type_cq_short_cards(card_id, topic_id, kind, rating, sort_order, created_at, updated_at) VALUES('k1', 't1', 'KA', 2, 0, 1, 1)")
            c.exec("INSERT INTO type_cq_short_questions(question_id, card_id, position, question_text, created_at, updated_at) VALUES('q1', 'k1', 0, 'প্রশ্ন', 1, 1)")
            assertTrue(runCatching { c.exec("UPDATE type_cq_short_cards SET kind='GA' WHERE card_id='k1'") }.isFailure)
            c.exec("DELETE FROM type_cq_short_cards WHERE card_id='k1'")
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM type_cq_short_questions"))
        }
    }
}
