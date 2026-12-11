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
import com.questionbank.app.data.backup.BackupService
import com.questionbank.app.data.backup.DatabaseSnapshot
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SubQuestionInput
import kotlinx.coroutines.flow.first
import java.io.File
import java.security.MessageDigest
import kotlinx.coroutines.runBlocking
import org.json.JSONObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T7-3 (plan v3.45, step P5b): BackupLegacyMigrationTest proves a v1 / v2 backup COPY reaches schema 3 with one Type subject.
 * This test fills the legacy backup with CHAPTER CQ data (subject, chapter, category, stimulus, questions, category link, image,
 * stimulus image, solution part) and proves every row is still there, readable and a new card saved after the restore is searchable, that the
 * counts the owner sees in the restore preview are right, and that the picked file stays byte-for-byte untouched.
 */
@RunWith(AndroidJUnit4::class)
class BackupLegacyMigrationChapterDataTest {
    private val context: Context = ApplicationProvider.getApplicationContext()
    private val opened = mutableListOf<QuestionBankDatabase>()
    private val files = mutableListOf<File>()

    @After
    fun tearDown() {
        opened.forEach { runCatching { it.close() } }
        listOf("legacy_chapter_v1.db", "legacy_chapter_v2.db", "legacy_chapter_hash_baseline.db", "legacy_chapter_opened.db").forEach {
            context.deleteDatabase(it)
        }
        files.forEach { file -> file.delete(); BackupInspector.deleteSidecars(file) }
    }

    private fun chapterRows(version: Int): List<String> = listOf(
        "INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('cs1', 'পদার্থবিজ্ঞান', 0, 1, 1)",
        "INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('cc1', 'cs1', 'ভৌত জগৎ', 0, 1, 1)",
        "INSERT INTO chapter_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('ccat1', 'গাণিতিক', '', '', '', 0, 0, 1, 1)",
        "INSERT INTO chapter_cq_stimuli(stimulus_id, chapter_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('cstim1', 'cc1', 'ব্যাকআপ উদ্দীপক', 3, 'সূত্র', 1, 1)",
        "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES('cq1', 1, 'cstim1', 'cc1', 'ক', 1.0, 'ব্যাকআপ প্রথম প্রশ্ন', 'উত্তর ১', 4, 1, 1, 1)",
        "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES('cq2', 2, 'cstim1', 'cc1', 'খ', 2.0, 'ব্যাকআপ দ্বিতীয় প্রশ্ন', 'উত্তর ২', NULL, 2, 1, 1)",
        "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES('cq3', 3, NULL, 'cc1', 'ক', 1.0, 'একক প্রশ্ন', '', NULL, 3, 1, 1)",
        "INSERT INTO chapter_cq_question_category_links(question_id, category_id, assigned_at) VALUES('cq1', 'ccat1', 5)",
        "INSERT INTO chapter_cq_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
            "VALUES('cimg1', 'media/chapter_cq/cimg1.jpg', 'a.jpg', 'cimg1.jpg', 'image/jpeg', 640, 480, 100, '${"b".repeat(64)}', 'READY', 1, 1)",
        "INSERT INTO chapter_cq_stimulus_images(stimulus_id, image_id, position, placement) VALUES('cstim1', 'cimg1', 0, 'TOP')",
        "INSERT INTO chapter_cq_solution_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES('cpart1', 'cq1', 0, 'TEXT', 'সমাধানের ধাপ', NULL, 1)",
        // Type CQ data in the same backup must not be disturbed by the Chapter data, nor the other way round
        "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('ts1', 'Type বিষয়', 0, 1, 1)",
    )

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
            chapterRows(version).forEach { connection.execSQL(it) }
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
    fun v1AndV2BackupsKeepEveryChapterRowAfterMigrationToV3() = runBlocking {
        val baseline = TestDb.open(context, "legacy_chapter_hash_baseline.db").also { opened += it }
        val currentHash = DatabaseSnapshot.liveIdentityHash(baseline)

        for (version in 1..2) {
            val source = createLegacyDatabase("legacy_chapter_v$version.db", version)
            val originalHash = sha256(source)
            val candidate = File(context.cacheDir, "legacy-chapter-candidate-v$version.db").also { files += it }
            source.copyTo(candidate, overwrite = true)

            BackupService.migrateLegacyDatabaseCopy(context, candidate)

            assertEquals("The picked v$version backup must stay byte-for-byte untouched", originalHash, sha256(source))
            val migrated = BackupInspector.inspect(candidate, expectedHash = currentHash)
            assertTrue("v$version migration failed: ${migrated.problem}", migrated.ok)
            assertEquals(3, migrated.databaseVersion)
            val counts = migrated.counts!!
            // what the owner sees in the restore preview
            assertEquals(1L, counts.chapterSubjects)
            assertEquals(1L, counts.chapterChapters)
            assertEquals(1L, counts.chapterStimuli)
            assertEquals(3L, counts.chapterQuestions)
            assertEquals(1L, counts.subjects)
            assertEquals(0L, counts.questions)
        }
    }

    @Test
    fun chapterDataOfAMigratedV2BackupIsReadableThroughRoomAndTheStore() = runBlocking {
        val source = createLegacyDatabase("legacy_chapter_v2.db", 2)
        val candidate = File(context.cacheDir, "legacy-chapter-open-v2.db").also { files += it }
        source.copyTo(candidate, overwrite = true)
        BackupService.migrateLegacyDatabaseCopy(context, candidate)

        // Open the migrated copy the way the app does after a restore (production configuration, nothing deleted).
        context.deleteDatabase("legacy_chapter_opened.db")
        val target = context.getDatabasePath("legacy_chapter_opened.db")
        candidate.copyTo(target, overwrite = true)
        val db = Room.databaseBuilder(context, QuestionBankDatabase::class.java, "legacy_chapter_opened.db")
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
            .build()
            .also { opened += it }

        db.useReaderConnection { c ->
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='cq1' AND question_text='ব্যাকআপ প্রথম প্রশ্ন' AND rating=4"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_question_category_links WHERE question_id='cq1' AND category_id='ccat1' AND assigned_at=5"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_images WHERE stimulus_id='cstim1' AND image_id='cimg1' AND placement='TOP'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_images WHERE image_id='cimg1' AND width=640 AND height=480"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_solution_parts WHERE part_id='cpart1' AND text_content='সমাধানের ধাপ'"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='cstim1' AND reference_text='সূত্র' AND rating=3"))
            // the new v3 stimulus-category table exists (empty) and the Type data is intact
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links"))
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM type_cq_subjects WHERE subject_id='ts1'"))
            // the canonical full-text table and its triggers exist in the migrated copy
            assertEquals(1L, c.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE name='chapter_cq_question_fts'"))
            assertEquals("ok", c.scalarText("PRAGMA integrity_check").lowercase())
            assertEquals(0L, c.scalarLong("SELECT COUNT(*) FROM pragma_foreign_key_check"))
        }
        val dao = db.chapterCqDataDao()
        assertEquals(1, dao.chapterExists("cc1"))
        val store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
        val groups = store.observeGroups("cc1").first()
        assertEquals(2, groups.size) // one stimulus card (ক, খ) + one single question
        val card = groups.single { it.stimulusId == "cstim1" }
        assertEquals(listOf("cq1", "cq2"), card.subQuestions.map { it.id })
        assertEquals("সূত্র", card.referenceText)
        // A card saved AFTER the restore must be saved, get a new full-text id and be found by search (triggers work on the copy).
        val saved = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "পুনরুদ্ধারের পরের প্রশ্ন", "উত্তর")),
            ),
        )
        assertTrue("save after restore failed: $saved", saved is SaveResult.Saved)
        val found = store.search("cc1", "পুনরুদ্ধারের")
        assertTrue("Search must find a question saved after the restore: $found", found is SearchOutcome.Found)
        val foundIds = (found as SearchOutcome.Found).groups.flatMap { it.subQuestions }.map { it.id }
        assertEquals((saved as SaveResult.Saved).questionIds, foundIds)
        assertEquals(4L, db.useReaderConnection { it.scalarLong("SELECT COUNT(DISTINCT fts_id) FROM chapter_cq_questions WHERE chapter_id='cc1'") })
    }
}
