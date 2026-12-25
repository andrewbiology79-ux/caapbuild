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

/**
 * T7-1 (plan v3.45, step P5b): the REAL Room 2 -> 3 migration on its own (RoomMigration1To3Test runs the 1 -> 2 -> 3 chain).
 * The version-2 database is built from the exported Room schema 2.json (tables, indices, room_master_table with the v2 identity
 * hash, user_version 2), filled with Type CQ and Chapter CQ rows, then opened by Room with MIGRATION_2_3 followed by MIGRATION_3_4, MIGRATION_4_5 and MIGRATION_5_6 (schema 8 is the current version). Room validates the
 * final tables / foreign keys / index names against the generated 4.json and throws on any difference.
 */
@RunWith(AndroidJUnit4::class)
class RoomMigration2To3Test {
    private val dbName = "migration_2_3_test.db"
    private val context: Context = ApplicationProvider.getApplicationContext()
    private var room: QuestionBankDatabase? = null

    @After
    fun tearDown() {
        runCatching { room?.close() }
        context.deleteDatabase(dbName)
    }

    private fun createVersion2Database(rows: List<String>) {
        context.deleteDatabase(dbName)
        val file = context.getDatabasePath(dbName)
        file.parentFile?.mkdirs()
        val json = InstrumentationRegistry.getInstrumentation().context.assets
            .open("com.questionbank.app.data.local.QuestionBankDatabase/2.json").bufferedReader().use { it.readText() }
        val database = JSONObject(json).getJSONObject("database")
        check(database.getInt("version") == 2) { "2.json must be schema version 2" }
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
            connection.execSQL("PRAGMA user_version = 2")
        } finally {
            connection.close()
        }
    }

    private fun openWithMigration(): QuestionBankDatabase =
        Room.databaseBuilder(context, QuestionBankDatabase::class.java, dbName)
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addMigrations(QuestionBankDatabase.MIGRATION_2_3, QuestionBankDatabase.MIGRATION_3_4, QuestionBankDatabase.MIGRATION_4_5, QuestionBankDatabase.MIGRATION_5_6, QuestionBankDatabase.MIGRATION_6_7, QuestionBankDatabase.MIGRATION_7_8)
            .build()
            .also { room = it }

    @Test
    fun v2DatabaseWithDataMigratesToV3KeepsEveryOldRowAndPassesRoomValidation() = runBlocking {
        createVersion2Database(
            listOf(
                "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s1', 'বিষয়', 0, 1, 1)",
                "INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c1', 's1', 'অধ্যায়', 0, 1, 1)",
                "INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t1', 'c1', 'টপিক', 0, 1, 1)",
                "INSERT INTO type_cq_question_types(question_type_id, code, label, sort_order, is_active) VALUES('qt1', 'GENERAL', 'সাধারণ', 0, 1)",
                "INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('st1', 't1', 'উদ্দীপক', NULL, '', 1, 1)",
                "INSERT INTO type_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('cat1', 'ক্যাটাগরি', '', '', '', 0, 0, 1, 1)",
                // a v2 Type stimulus link already exists in schema 2 and must survive untouched
                "INSERT INTO type_cq_stimulus_category_links(stimulus_id, category_id, assigned_at) VALUES('st1', 'cat1', 7)",
                "INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('cs1', 'Chapter বিষয়', 0, 1, 1)",
                "INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('cc1', 'cs1', 'Chapter অধ্যায়', 0, 1, 1)",
                "INSERT INTO chapter_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('ccat1', 'Chapter ক্যাটাগরি', '', '', '', 0, 0, 1, 1)",
                "INSERT INTO chapter_cq_stimuli(stimulus_id, chapter_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('cstim1', 'cc1', 'Chapter উদ্দীপক', NULL, '', 1, 1)",
                "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                    "VALUES('cq1', 1, 'cstim1', 'cc1', 'ক', 1.0, 'Chapter প্রশ্ন', 'উত্তর', NULL, 1, 1, 1)",
                "INSERT INTO chapter_cq_question_category_links(question_id, category_id, assigned_at) VALUES('cq1', 'ccat1', 5)",
                "INSERT INTO chapter_cq_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
                    "VALUES('cimg1', 'media/chapter_cq/cimg1.jpg', 'a.jpg', 'cimg1.jpg', 'image/jpeg', 10, 10, 100, '${"a".repeat(64)}', 'READY', 1, 1)",
                "INSERT INTO chapter_cq_stimulus_images(stimulus_id, image_id, position, placement) VALUES('cstim1', 'cimg1', 0, 'TOP')",
            ),
        )

        // Opening runs the real 2 -> 3 migration; Room validates the final schema and throws on any difference.
        val db = openWithMigration()
        db.useReaderConnection { c ->
            assertEquals(8L, c.scalarLong("PRAGMA user_version"))
            // old rows untouched
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM type_cq_stimulus_category_links WHERE stimulus_id='st1' AND category_id='cat1' AND assigned_at=7"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id='cs1'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id='cc1'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='cstim1' AND stimulus_text='Chapter উদ্দীপক'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='cq1' AND question_text='Chapter প্রশ্ন'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_question_category_links WHERE question_id='cq1' AND category_id='ccat1' AND assigned_at=5"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_images WHERE stimulus_id='cstim1' AND image_id='cimg1'"))
            // new table and its index
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name='chapter_cq_stimulus_category_links'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='index' AND name='index_chapter_cq_stimulus_category_links_category_id_stimulus_id'"))
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links"))
            assertEquals("ok", c.scalarText("PRAGMA integrity_check").lowercase())
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM pragma_foreign_key_check"))
        }
        // the new table works: stimulus link cascades, category delete is RESTRICTed while a link exists
        db.useWriterConnection { c ->
            c.exec("PRAGMA foreign_keys = ON")
            c.exec("INSERT INTO chapter_cq_stimulus_category_links(stimulus_id, category_id, assigned_at) VALUES('cstim1', 'ccat1', 11)")
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links WHERE stimulus_id='cstim1' AND category_id='ccat1'"))
            val restrictError = runCatching { c.exec("DELETE FROM chapter_cq_question_categories WHERE category_id='ccat1'") }.exceptionOrNull()
            assertTrue("Category deletion must be RESTRICTed while a stimulus link exists", restrictError != null)
            c.exec("DELETE FROM chapter_cq_questions WHERE question_id='cq1'")
            c.exec("DELETE FROM chapter_cq_stimuli WHERE stimulus_id='cstim1'")
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links"))
        }
    }
}
