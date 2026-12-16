package com.questionbank.app

import android.content.Context
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.DeleteCounts
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Plan v6 step 5 on the REAL Room database: delete a subject with everything inside, in one transaction. */
@RunWith(AndroidJUnit4::class)
class TypeCqSubjectCascadeDeleteTest {
    private val dbName = "subject_cascade_delete_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqHierarchyRepositoryImpl
    private var beforeWriteCalls = 0
    private var afterCalls = 0
    private var cleanupIds: List<String>? = null

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = newRepo()
        exec("INSERT INTO type_cq_question_types(question_type_id, code, label, sort_order) VALUES('qt1','Q1','Label',0)")
        exec("INSERT INTO type_cq_question_categories(category_id, name, description, color, icon, sort_order, is_archived, created_at, updated_at) VALUES('cat1','ক্যাটাগরি','','','',0,0,1,1)")
    }

    private fun newRepo(cleanup: suspend (List<String>) -> Int = { ids ->
        cleanupIds = ids
        var removed = 0
        for (id in ids) if (db.mediaDataDao().deleteTypeImageIfUnreferenced(id)) removed++
        removed
    }) = TypeCqHierarchyRepositoryImpl(
        db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao(),
        beforeWrite = { beforeWriteCalls++ },
        cleanupImages = cleanup,
        afterContentsDeleted = { afterCalls++ },
    )

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun write(block: suspend (androidx.room.Transactor) -> Unit) = runBlocking { db.useWriterConnection { block(it) } }
    private fun exec(sql: String, vararg args: Any?) = write { it.exec(sql, *args) }
    private fun count(table: String): Int = runBlocking { db.useWriterConnection { it.scalarLong("SELECT COUNT(*) FROM $table").toInt() } }

    private fun insertImage(id: String) = exec(
        "INSERT INTO type_cq_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
            "VALUES(?, ?, '', ?, 'image/jpeg', 10, 10, 5, ?, 'READY', 1, 1)",
        id, "media/type_cq/$id.jpg", "$id.jpg", "a".repeat(63) + id.length.toString().take(1),
    )

    /**
     * One subject [p] with 1 chapter, 2 topics, one stimulus card (stimulus + 2 questions) in the first topic and one plain question in the second,
     * with board, category link, solution text, topic draft and edit draft.
     */
    private fun seed(p: String, imageIds: List<String> = emptyList()) {
        exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES(?, ?, 0, 1, 1)", "s$p", "Subject $p")
        exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES(?, ?, 'Ch', 0, 1, 1)", "c$p", "s$p")
        for (t in 1..2) {
            exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES(?, ?, ?, ?, 1, 1)", "t$p$t", "c$p", "T$t", t)
        }
        exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, reference_text, created_at, updated_at) VALUES(?, ?, 'উদ্দীপক', '', 1, 1)", "st$p", "t${p}1")
        for ((q, stim) in listOf("q${p}1" to "st$p", "q${p}2" to "st$p")) {
            exec(
                "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                    "VALUES(?, (SELECT COALESCE(MAX(fts_id), 0) + 1 FROM type_cq_questions), ?, ?, 'qt1', ?, 1.0, ?, 'উত্তর', NULL, 0, 1, 1)",
                q, stim, "t${p}1", if (q.endsWith("1")) "ক" else "খ", "প্রশ্ন $q",
            )
        }
        exec(TestDb.INSERT_QUESTION, "q${p}3", "t${p}2", "ক", 1.0, "প্রশ্ন q${p}3", "উত্তর", 0)
        exec("INSERT INTO type_cq_question_boards(id, question_id, board_code, year, sort_order) VALUES(?, ?, (SELECT code FROM board_catalog LIMIT 1), 2020, 0)", "b$p", "q${p}1")
        exec("INSERT INTO type_cq_question_category_links(question_id, category_id, assigned_at) VALUES(?, 'cat1', 1)", "q${p}1")
        exec("INSERT INTO type_cq_stimulus_category_links(stimulus_id, category_id, assigned_at) VALUES(?, 'cat1', 1)", "st$p")
        exec(TestDb.INSERT_SOLUTION, "sol$p", "q${p}1", 1, "সমাধান")
        exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", "draft:type_cq:t${p}1")
        exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", "draft:type_cq:editor:t${p}2")
        exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", "draft:type_cq:edit:s-st$p")
        exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", "draft:type_cq:editor:edit:q-q${p}3")
        imageIds.forEachIndexed { i, image ->
            insertImage(image)
            if (i == 0) exec("INSERT INTO type_cq_stimulus_images(stimulus_id, image_id, position, placement) VALUES(?, ?, 1, 'TOP')", "st$p", image)
            else exec("INSERT INTO type_cq_solution_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES(?, ?, ?, 'IMAGE', NULL, ?, 1)", "img-sol$p$i", "q${p}2", i + 10, image)
        }
    }

    private val sizeOfOne = DeleteCounts(subjects = 1, chapters = 1, topics = 2, questions = 2) // cards: the stimulus card and the plain question

    @Test
    fun deletesTheSubjectWithEverythingInsideAndLeavesTheOtherSubjectUntouched() = runBlocking {
        seed("A"); seed("B")
        assertEquals(sizeOfOne, repo.countSubjectContents(listOf("sA")))

        val result = repo.deleteSubjectsWithContents(listOf("sA"))
        assertEquals(CascadeDeleteResult.Done(sizeOfOne, 0), result)

        assertEquals(1, count("type_cq_subjects")); assertEquals(1, count("type_cq_chapters")); assertEquals(2, count("type_cq_topics"))
        assertEquals(1, count("type_cq_stimuli")); assertEquals(3, count("type_cq_questions"))
        assertEquals(1, count("type_cq_question_boards")); assertEquals(1, count("type_cq_question_category_links"))
        assertEquals(1, count("type_cq_stimulus_category_links")); assertEquals(1, count("type_cq_solution_parts"))
        db.useWriterConnection {
            assertEquals("B", it.scalarText("SELECT subject_id FROM type_cq_subjects").removePrefix("s"))
            assertEquals(3, it.scalarLong("SELECT COUNT(*) FROM type_cq_questions WHERE question_id LIKE 'qB%'").toInt())
        }
        assertEquals(1, beforeWriteCalls); assertEquals(1, afterCalls)
    }

    @Test
    fun draftsOfTheDeletedSubjectGoAndOtherDraftsStay() = runBlocking {
        seed("A"); seed("B")
        exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES('create:selected_questions', '[]', 1)")
        repo.deleteSubjectsWithContents(listOf("sA"))
        db.useWriterConnection {
            assertEquals(
                0,
                it.rowCount(
                    "SELECT 1 FROM app_metadata WHERE \"key\" IN ('draft:type_cq:tA1','draft:type_cq:editor:tA2','draft:type_cq:edit:s-stA','draft:type_cq:editor:edit:q-qA3')",
                ),
            )
            assertEquals(5, it.rowCount("SELECT 1 FROM app_metadata WHERE \"key\" LIKE 'draft:%' OR \"key\" = 'create:selected_questions'") )
        }
    }

    @Test
    fun deletedQuestionsLeaveTheSearchIndexAndTheOthersStay() = runBlocking {
        seed("A"); seed("B")
        db.useWriterConnection { assertEquals(6, it.scalarLong("SELECT COUNT(*) FROM type_cq_question_fts").toInt()) }
        repo.deleteSubjectsWithContents(listOf("sA"))
        db.useWriterConnection {
            assertEquals(3, it.scalarLong("SELECT COUNT(*) FROM type_cq_question_fts").toInt())
            assertEquals(0, it.ftsCount("\"qA1\""))
            assertEquals(1, it.ftsCount("\"qB1\""))
        }
    }

    @Test
    fun aPaperKeepsItsCopyAndOnlyTheLinkToTheQuestionIsCut() = runBlocking {
        seed("A")
        exec("INSERT INTO paper_categories(paper_category_id, name, description, color, icon, sort_order, is_system, created_at, updated_at) VALUES('pc','পিসি','','','',0,0,1,1)")
        exec("INSERT INTO papers(paper_id, paper_category_id, short_name, title, subject_line, duration_text, total_marks, note_text, sort_order, created_at, updated_at) VALUES('p1','pc','','টেস্ট','','',NULL,'',0,1,1)")
        exec("INSERT INTO paper_question_items(item_id, paper_id, section_id, type_cq_question_id, chapter_cq_question_id, snapshot_json, sort_order, marks_override, created_at) VALUES('i1','p1',NULL,'qA1',NULL,'{\"copy\":1}',0,NULL,1)")
        repo.deleteSubjectsWithContents(listOf("sA"))
        db.useWriterConnection {
            assertEquals(1, it.rowCount("SELECT 1 FROM paper_question_items WHERE item_id = 'i1' AND type_cq_question_id IS NULL AND snapshot_json = '{\"copy\":1}'"))
        }
    }

    @Test
    fun pictureCleanupGetsTheUsedPictureIdsAndASharedPictureOutsideStays() = runBlocking {
        seed("A", listOf("imgOnlyA", "imgShared"))
        seed("B")
        // imgShared is also used by a card of subject B, so it must survive; imgOnlyA is used only below subject A.
        exec("INSERT INTO type_cq_solution_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES('solB-img','qB2',20,'IMAGE',NULL,'imgShared',1)")
        val result = repo.deleteSubjectsWithContents(listOf("sA"))
        assertEquals(setOf("imgOnlyA", "imgShared"), cleanupIds!!.toSet())
        assertEquals(1, (result as CascadeDeleteResult.Done).imagesRemoved)
        db.useWriterConnection {
            assertEquals(0, it.rowCount("SELECT 1 FROM type_cq_images WHERE image_id = 'imgOnlyA'"))
            assertEquals(1, it.rowCount("SELECT 1 FROM type_cq_images WHERE image_id = 'imgShared'"))
        }
    }

    @Test
    fun aFailingPictureCleanupNeverUndoesTheDelete() = runBlocking {
        seed("A", listOf("img1"))
        val failing = newRepo(cleanup = { error("disk problem") })
        val result = failing.deleteSubjectsWithContents(listOf("sA"))
        assertEquals(CascadeDeleteResult.Done(sizeOfOne, 0), result)
        assertEquals(0, count("type_cq_subjects"))
        assertEquals(1, count("type_cq_images")) // the unused picture just stays
    }

    @Test
    fun aFailureHalfWayRollsEverythingBack() = runBlocking {
        seed("A"); seed("B")
        db.useWriterConnection { it.exec("CREATE TRIGGER fail_topic_delete BEFORE DELETE ON type_cq_topics BEGIN SELECT RAISE(ABORT, 'test failure'); END") }
        val result = repo.deleteSubjectsWithContents(listOf("sA", "sB"))
        assertTrue("was $result", result is CascadeDeleteResult.Failed)
        assertEquals(2, count("type_cq_subjects")); assertEquals(4, count("type_cq_topics")); assertEquals(6, count("type_cq_questions"))
        assertEquals(2, count("type_cq_stimuli")); assertEquals(2, count("type_cq_question_boards")); assertEquals(8, count("app_metadata"))
        db.useWriterConnection { assertEquals(6, it.scalarLong("SELECT COUNT(*) FROM type_cq_question_fts").toInt()) }
        assertEquals(0, afterCalls)
        assertEquals(null, cleanupIds)
        db.useWriterConnection { it.exec("DROP TRIGGER fail_topic_delete") }
        assertTrue(repo.deleteSubjectsWithContents(listOf("sA", "sB")) is CascadeDeleteResult.Done)
        assertEquals(0, count("type_cq_subjects"))
    }

    @Test
    fun manySubjectsAreDeletedInOneGoAcrossTheChunkSize() = runBlocking {
        val ids = (1..230).map { "s$it" }
        write { c ->
            ids.forEach { c.exec("INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES(?, ?, 0, 1, 1)", it, "N $it") }
            c.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('cx','s230','Ch',0,1,1)")
            c.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('tx','cx','T',0,1,1)")
        }
        exec(TestDb.INSERT_QUESTION, "qx", "tx", "ক", 1.0, "প্রশ্ন", "উত্তর", 0)
        val result = repo.deleteSubjectsWithContents(ids)
        assertEquals(CascadeDeleteResult.Done(DeleteCounts(230, 1, 1, 1), 0), result)
        assertEquals(0, count("type_cq_subjects"))
    }

    @Test
    fun missingSubjectsAreSkippedAndWhenNoneExistsNothingHappens() = runBlocking {
        seed("A")
        assertEquals(CascadeDeleteResult.NotFound, repo.deleteSubjectsWithContents(listOf("nope")))
        assertEquals(CascadeDeleteResult.NotFound, repo.deleteSubjectsWithContents(emptyList()))
        assertEquals(0, afterCalls)
        val result = repo.deleteSubjectsWithContents(listOf("nope", "sA"))
        assertEquals(CascadeDeleteResult.Done(sizeOfOne, 0), result)
        assertEquals(DeleteCounts(0, 0, 0, 0), repo.countSubjectContents(listOf("sA")))
    }

    @Test
    fun chapterCqDataIsNeverTouched() = runBlocking {
        seed("A")
        exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('cs1','Ch subject',0,1,1)")
        repo.deleteSubjectsWithContents(listOf("sA"))
        assertEquals(1, count("chapter_cq_subjects"))
    }
}
