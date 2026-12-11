package com.questionbank.app

import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** T9-4 (paper snapshot survives source delete) and the P5c data-layer load timing for 1200 / 5000 cards. */
@RunWith(AndroidJUnit4::class)
class ChapterCqSnapshotAndScaleTest {
    private val dbName = "chapter_cq_snapshot_scale_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl

    @Before fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        context.deleteDatabase(dbName)
        db = TestDb.open(context, dbName)
        store = ChapterCqQuestionStoreImpl(
            dao = db.chapterCqDataDao(),
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
        exec("INSERT INTO chapter_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s', 'S', 0, 1, 1)")
        exec("INSERT INTO chapter_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c', 's', 'C', 0, 1, 1)")
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun exec(sql: String) = runBlocking { db.useWriterConnection { it.exec(sql) } }
    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun insertQuestions(total: Int) = exec(
        "WITH RECURSIVE n(i) AS (SELECT 1 UNION ALL SELECT i + 1 FROM n WHERE i < $total) " +
            "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
            "SELECT 'q' || i, i, NULL, 'c', 'ক', 1.0, 'প্রশ্ন ' || i, 'উত্তর', NULL, i, 1, 1 FROM n",
    )

    @Test fun deletingTheSourceCardKeepsThePaperSnapshot() = runBlocking {
        insertQuestions(1)
        exec("INSERT INTO paper_categories(paper_category_id, name, description, color, icon, sort_order, is_system, created_at, updated_at) VALUES('pc','পিসি','','','',0,0,1,1)")
        exec("INSERT INTO papers(paper_id, paper_category_id, short_name, title, subject_line, duration_text, total_marks, note_text, sort_order, created_at, updated_at) VALUES('p','pc','','T','','',NULL,'',0,1,1)")
        exec("INSERT INTO paper_question_items(item_id, paper_id, section_id, type_cq_question_id, chapter_cq_question_id, snapshot_json, sort_order, marks_override, created_at) VALUES('i','p',NULL,NULL,'q1','{\"copy\":1}',0,NULL,1)")

        assertTrue(store.deleteGroups("c", listOf("q-q1")))

        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(
            1L,
            count("SELECT COUNT(*) FROM paper_question_items WHERE item_id='i' AND chapter_cq_question_id IS NULL AND snapshot_json='{\"copy\":1}'"),
        )
    }

    @Test fun loads1200Cards() = timeLoad(1_200)

    @Test fun loads5000Cards() = timeLoad(5_000)

    /** Records the time only; there is no agreed limit yet, so the assertion checks completeness. */
    private fun timeLoad(total: Int) = runBlocking {
        insertQuestions(total)
        repeat(6) { run ->
            val start = SystemClock.elapsedRealtime()
            val groups = store.observeGroups("c").first()
            Log.i("QB_BENCH", "chapter observeGroups cards=$total run=$run ms=${SystemClock.elapsedRealtime() - start}")
            assertEquals(total, groups.size)
        }
    }
}
