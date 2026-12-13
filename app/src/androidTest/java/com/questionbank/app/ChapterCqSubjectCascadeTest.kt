package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimuliEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T10-1, T10-2, T10-3 (plan v3.45, step P5b) on the REAL Room database.
 *  - T10-1  deleting a Chapter CQ subject removes exactly its own rows (questions, stimuli, images links, category / board links,
 *           solution parts, full-text rows, drafts), turns paper items into snapshot-only items, journals its pictures and leaves
 *           the other subject and all Type CQ data alone.
 *  - T10-2  the same with 120 subjects at once (more than the 50-subject delete chunk and the 100-subject count chunk).
 *  - T10-3  a save / edit / delete done through the older (legacy) repository path shows up in the NEW list flow without a restart.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqSubjectCascadeTest {
    private val dbName = "chapter_cq_subject_cascade_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private var journaledImages: List<String> = emptyList()
    private var prunedChapters: List<String> = emptyList()
    private lateinit var repository: ChapterCqRepositoryImpl
    private lateinit var store: ChapterCqQuestionStoreImpl

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        repository = ChapterCqRepositoryImpl(
            dao = dao,
            withCascadeMediaJournal = { collect, commit ->
                journaledImages = collect()
                commit() to 0
            },
            afterContentsDeleted = { ids -> prunedChapters = ids },
        )
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun exec(sql: String, vararg args: Any?) = runBlocking { db.useWriterConnection { it.exec(sql, *args) } }
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }
    private fun text(sql: String): String = runBlocking { db.useReaderConnection { it.scalarText(sql) } }

    private fun insertQuestion(id: String, fts: Int, stimulus: String?, chapter: String, label: String, text: String) = exec(
        "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "VALUES(?, ?, ?, ?, ?, 1.0, ?, 'উত্তর', NULL, ?, 1, 1)",
        id, fts, stimulus, chapter, label, text, fts,
    )

    private fun insertImage(id: String) = exec(
        "INSERT INTO chapter_cq_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
            "VALUES(?, ?, '', ?, 'image/jpeg', 10, 10, 5, ?, 'READY', 1, 1)",
        id, "media/chapter_cq/$id.jpg", "$id.jpg", "%064x".format(id.hashCode()),
    )

    // ---------------------------------------------------------------- T10-1

    @Test fun deletingASubjectRemovesOnlyItsOwnDataAtEveryLevel() = runBlocking {
        val boardCode = text("SELECT code FROM board_catalog WHERE is_archived = 0 ORDER BY code LIMIT 1")
        assertTrue("the seeded board catalog must not be empty", boardCode.isNotEmpty())
        // subject A: one stimulus card (2 questions) + one single question, with every kind of child row
        exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('subA', 'A', 0, 1, 1)")
        exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('chA', 'subA', 'A অধ্যায়', 0, 1, 1)")
        exec("INSERT INTO chapter_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('catA', 'ক্যাটাগরি', '', '', '', 0, 0, 1, 1)")
        exec("INSERT INTO chapter_cq_stimuli(stimulus_id, chapter_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('stA', 'chA', 'A উদ্দীপক', NULL, '', 1, 1)")
        insertQuestion("qA1", 1, "stA", "chA", "ক", "A প্রথম প্রশ্ন")
        insertQuestion("qA2", 2, "stA", "chA", "খ", "A দ্বিতীয় প্রশ্ন")
        insertQuestion("qA3", 3, null, "chA", "ক", "A একক প্রশ্ন")
        exec("INSERT INTO chapter_cq_question_category_links(question_id, category_id, assigned_at) VALUES('qA1', 'catA', 1)")
        exec("INSERT INTO chapter_cq_stimulus_category_links(stimulus_id, category_id, assigned_at) VALUES('stA', 'catA', 1)")
        exec("INSERT INTO chapter_cq_question_boards(id, question_id, board_code, year, sort_order) VALUES('qbA', 'qA1', ?, 2024, 0)", boardCode)
        exec("INSERT INTO chapter_cq_stimulus_boards(id, stimulus_id, board_code, year, sort_order) VALUES('sbA', 'stA', ?, 2023, 0)", boardCode)
        insertImage("imgA")
        insertImage("imgA2")
        exec("INSERT INTO chapter_cq_stimulus_images(stimulus_id, image_id, position, placement) VALUES('stA', 'imgA', 0, 'TOP')")
        exec("INSERT INTO chapter_cq_solution_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES('partA', 'qA1', 0, 'IMAGE', NULL, 'imgA2', 1)")
        // paper item that uses a question of A
        exec("INSERT INTO paper_categories(paper_category_id, name, description, color, icon, sort_order, is_system, created_at, updated_at) VALUES('pc','পিসি','','','',0,0,1,1)")
        exec("INSERT INTO papers(paper_id, paper_category_id, short_name, title, subject_line, duration_text, total_marks, note_text, sort_order, created_at, updated_at) VALUES('p1','pc','','টেস্ট','','',NULL,'',0,1,1)")
        exec("INSERT INTO paper_question_items(item_id, paper_id, section_id, type_cq_question_id, chapter_cq_question_id, snapshot_json, sort_order, marks_override, created_at) VALUES('i1','p1',NULL,NULL,'qA1','{\"copy\":1}',0,NULL,1)")
        // drafts: A's chapter draft, another chapter's draft, a Type CQ draft
        exec("INSERT INTO app_metadata(\"key\", value_json, updated_at) VALUES('draft:chapter_cq:editor:new:chA', '{}', 1)")
        exec("INSERT INTO app_metadata(\"key\", value_json, updated_at) VALUES('draft:chapter_cq:editor:new:chB', '{}', 1)")
        exec("INSERT INTO app_metadata(\"key\", value_json, updated_at) VALUES('draft:type_cq:editor:topicX', '{}', 1)")
        // subject B (must stay), and Type CQ data (must stay)
        exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('subB', 'B', 1, 1, 1)")
        exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('chB', 'subB', 'B অধ্যায়', 0, 1, 1)")
        insertQuestion("qB1", 4, null, "chB", "ক", "B একক প্রশ্ন")
        exec("INSERT INTO chapter_cq_question_category_links(question_id, category_id, assigned_at) VALUES('qB1', 'catA', 1)")
        exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('tsub', 'Type বিষয়', 0, 1, 1)")
        exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('tch', 'tsub', 'Type অধ্যায়', 0, 1, 1)")
        assertEquals(4L, count("SELECT COUNT(*) FROM chapter_cq_question_fts"))

        assertEquals(DeleteCounts(1, 1, 0, 3), repository.countSubjectContents(listOf("subA")))
        val result = repository.deleteSubjectsWithContents(listOf("subA"))

        assertEquals(CascadeDeleteResult.Done(DeleteCounts(1, 1, 0, 3), 0), result)
        // subject A is gone at every level
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id='subA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id='chA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='chA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimulus_images WHERE stimulus_id='stA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimulus_boards WHERE stimulus_id='stA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimulus_category_links WHERE stimulus_id='stA'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_question_boards WHERE question_id='qA1'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_question_category_links WHERE question_id IN ('qA1','qA2','qA3')"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_solution_parts WHERE question_id='qA1'"))
        // full-text rows of A are gone, B's row stays and is still searchable
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_question_fts"))
        assertEquals(listOf("qB1"), db.chapterCqFtsMatch("chB", "B"))
        // drafts: only A's chapter draft is removed
        assertEquals(0L, count("SELECT COUNT(*) FROM app_metadata WHERE \"key\"='draft:chapter_cq:editor:new:chA'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM app_metadata WHERE \"key\"='draft:chapter_cq:editor:new:chB'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM app_metadata WHERE \"key\"='draft:type_cq:editor:topicX'"))
        // the paper keeps its item and its snapshot; only the live link to the deleted question is cleared
        assertEquals(1L, count("SELECT COUNT(*) FROM paper_question_items WHERE item_id='i1' AND chapter_cq_question_id IS NULL AND snapshot_json='{\"copy\":1}'"))
        // pictures of A were handed to the media journal (both the stimulus picture and the solution picture), B's none
        assertTrue("journal: $journaledImages", journaledImages.containsAll(listOf("imgA", "imgA2")))
        assertEquals(listOf("chA"), prunedChapters)
        // subject B and Type CQ are untouched
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id='subB'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='qB1'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_question_category_links WHERE question_id='qB1'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM chapter_cq_question_categories WHERE category_id='catA'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_subjects WHERE subject_id='tsub'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_chapters WHERE chapter_id='tch'"))
        assertEquals("fk check", 0L, count("SELECT COUNT(*) FROM pragma_foreign_key_check"))
    }

    // ---------------------------------------------------------------- T10-2

    @Test fun deletingOneHundredTwentySubjectsPassesTheFiftySubjectChunkLimit() = runBlocking {
        val recursive = "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 125) "
        exec(recursive + "INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) SELECT 'bs' || i, 'Subject ' || i, i, 1, 1 FROM n")
        exec(recursive + "INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) SELECT 'bc' || i, 'bs' || i, 'Chapter ' || i, 0, 1, 1 FROM n")
        exec(
            recursive + "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                "SELECT 'bq' || i, i, NULL, 'bc' || i, 'ক', 1.0, 'প্রশ্ন ' || i, '', NULL, i, 1, 1 FROM n",
        )
        assertEquals(125L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(125L, count("SELECT COUNT(*) FROM chapter_cq_question_fts"))
        val doomed = (1..120).map { "bs$it" }

        assertEquals(DeleteCounts(120, 120, 0, 120), repository.countSubjectContents(doomed))
        val result = repository.deleteSubjectsWithContents(doomed)

        assertTrue("expected Done but was $result", result is CascadeDeleteResult.Done)
        assertEquals(DeleteCounts(120, 120, 0, 120), (result as CascadeDeleteResult.Done).counts)
        assertEquals(5L, count("SELECT COUNT(*) FROM chapter_cq_subjects"))
        assertEquals(5L, count("SELECT COUNT(*) FROM chapter_cq_chapters"))
        assertEquals(5L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(5L, count("SELECT COUNT(*) FROM chapter_cq_question_fts"))
        assertEquals(120, prunedChapters.size)
        assertEquals(setOf("bs121", "bs122", "bs123", "bs124", "bs125"), runBlocking {
            db.chapterCqDataDao().allSubjectIds().toSet()
        })
        assertEquals(0L, count("SELECT COUNT(*) FROM pragma_foreign_key_check"))
    }

    @Test fun aStaleSubjectInTheSelectionDeletesNothingEvenAcrossChunks() = runBlocking {
        val recursive = "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < 60) "
        exec(recursive + "INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) SELECT 'ss' || i, 'S ' || i, i, 1, 1 FROM n")
        val selection = (1..60).map { "ss$it" } + "ss-missing"
        val result = repository.deleteSubjectsWithContents(selection)
        assertTrue("expected Failed but was $result", result is CascadeDeleteResult.Failed)
        assertEquals(60L, count("SELECT COUNT(*) FROM chapter_cq_subjects"))
    }

    // ---------------------------------------------------------------- T10-3

    private fun legacyQuestion(id: String, stimulusId: String?, label: String, text: String, sortOrder: Long) = ChapterCqQuestionsEntity(
        questionId = id, ftsId = 0, stimulusId = stimulusId, chapterId = "lc1", subquestionLabel = label, marks = 1.0,
        questionText = text, shortAnswer = "উত্তর", rating = null, sortOrder = sortOrder, createdAt = 1, updatedAt = 1,
    )

    private suspend fun awaitGroups(predicate: (List<SavedGroup>) -> Boolean): List<SavedGroup> =
        withTimeout(10_000) { store.observeGroups("lc1").first(predicate) }

    @Test fun savingEditingAndDeletingThroughTheLegacyPathRefreshesTheNewListFlow() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertSubject(ChapterCqSubjectsEntity("ls1", "Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("lc1", "ls1", "Chapter", 0, 1, 1))

        // 1. a card saved through the legacy editor appears in the new list
        val appeared = async(Dispatchers.IO) { awaitGroups { groups -> groups.any { it.stimulusText == "লিগ্যাসি উদ্দীপক" } } }
        delay(300)
        assertTrue(
            repository.saveQuestionWithStimulus(
                question = legacyQuestion("lq1", "lstim", "ক", "লিগ্যাসি প্রশ্ন", 1),
                stimulus = ChapterCqStimuliEntity("lstim", "lc1", "লিগ্যাসি উদ্দীপক", null, "", 1, 1),
                solutionParts = emptyList(), boards = emptyList(), categories = emptyList(),
                stimulusImages = null, mustUpdateExisting = false, draftOwnerId = "legacy:new:lc1",
            ),
        )
        val created = appeared.await()
        assertEquals(1, created.size)
        assertEquals("লিগ্যাসি প্রশ্ন", created.single().subQuestions.single().text)

        // 2. an edit through the legacy editor shows the new text without reopening anything
        val edited = async(Dispatchers.IO) { awaitGroups { groups -> groups.any { g -> g.subQuestions.any { it.text == "সম্পাদিত লিগ্যাসি প্রশ্ন" } } } }
        delay(300)
        val stored = dao.question("lq1")!!
        assertTrue(
            repository.saveQuestionWithStimulus(
                question = stored.copy(questionText = "সম্পাদিত লিগ্যাসি প্রশ্ন", updatedAt = 2),
                stimulus = dao.stimulus("lstim")!!,
                solutionParts = dao.solutionParts("lq1"), boards = dao.questionBoards("lq1"), categories = dao.questionCategories("lq1"),
                stimulusImages = null, mustUpdateExisting = true, draftOwnerId = "legacy:edit:lq1",
            ),
        )
        assertEquals("সম্পাদিত লিগ্যাসি প্রশ্ন", edited.await().single().subQuestions.single().text)

        // 3. a single question added through the legacy path appears as a second card
        val second = async(Dispatchers.IO) { awaitGroups { it.size == 2 } }
        delay(300)
        assertTrue(repository.saveQuestion(legacyQuestion("lq2", null, "ক", "দ্বিতীয় কার্ড", 2)))
        assertEquals(2, second.await().size)

        // 4. a delete through the legacy path removes the card from the list
        val gone = async(Dispatchers.IO) { awaitGroups { groups -> groups.none { it.subQuestions.any { q -> q.id == "lq2" } } } }
        delay(300)
        assertTrue(repository.deleteQuestion("lq2", "lc1"))
        val remaining = gone.await()
        assertEquals(1, remaining.size)
        assertFalse(remaining.any { it.subQuestions.any { q -> q.id == "lq2" } })
    }
}
