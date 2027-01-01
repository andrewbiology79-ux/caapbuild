package com.questionbank.app

import android.content.Context
import android.util.Log
import androidx.room.Transactor
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.TestDb.INSERT_QUESTION
import com.questionbank.app.TestDb.INSERT_QUESTION_EXPLICIT_FTS
import com.questionbank.app.data.local.BanglaText
import com.questionbank.app.data.local.CanonicalDatabaseObjects
import com.questionbank.app.data.local.QuestionBankDatabase
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Runtime checks on the REAL Room database (bundled SQLite driver, WAL, canonical callback).
 * The JVM tests only check the SQL on JDBC SQLite; these tests check what the app really opens.
 */
@RunWith(AndroidJUnit4::class)
class RoomRuntimeTest {
    private val dbName = "runtime_test.db"
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        runBlocking { db.useWriterConnection { it.seedHierarchy() } }
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun <T> write(block: suspend (Transactor) -> T): T = runBlocking { db.useWriterConnection { block(it) } }

    private fun expectFailure(message: String, block: suspend (Transactor) -> Unit) {
        val failed = try {
            write(block)
            false
        } catch (e: Exception) {
            true
        }
        assertTrue(message, failed)
    }

    @Test
    fun walJournalModeIsActive() {
        val mode = write { it.scalarText("PRAGMA journal_mode") }
        assertEquals("wal", mode.lowercase())
    }

    @Test
    fun foreignKeysAreEnabledAndEnforced() {
        assertEquals(1L, write { it.scalarLong("PRAGMA foreign_keys") })
        expectFailure("chapter with unknown subject must be rejected") {
            it.exec("INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('cx','missing','X',0,1,1)")
        }
    }

    @Test
    fun installedObjectsMatchInstaller() {
        val expectedTriggers = CanonicalDatabaseObjects.statements.count {
            it.trimStart().startsWith("CREATE TRIGGER", ignoreCase = true)
        }
        assertEquals("17 canonical + 78 CHECK-emulation", 95, expectedTriggers)
        val actualTriggers = write { it.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='trigger'") }
        assertEquals(expectedTriggers.toLong(), actualTriggers)
        val ftsTables = write {
            it.scalarLong("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND sql LIKE 'CREATE VIRTUAL TABLE%'")
        }
        assertEquals(2L, ftsTables)
        val ordinary = write {
            it.scalarLong(
                "SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND sql NOT LIKE 'CREATE VIRTUAL TABLE%' " +
                    "AND name NOT LIKE 'sqlite_%' AND name NOT LIKE '%_fts_%' AND name <> 'room_master_table'"
            )
        }
        // Schema v6: 14 ক/খ tables + 35 (v1) + 2 stimulus-category link tables (v2, v3) + 6 concept tables (v4) + 4 topic/chapter concept tables (v5) = 61 ordinary tables.
        assertEquals(61L, ordinary)
    }

    @Test
    fun checkEmulationRejectsInvalidRows() {
        expectFailure("marks = 0 must be rejected") { it.exec(INSERT_QUESTION, "b1", "t1", "ক", 0.0, "x", "y", 0) }
        expectFailure("label outside ক/খ/গ/ঘ must be rejected") { it.exec(INSERT_QUESTION, "b2", "t1", "ঙ", 1.0, "x", "y", 0) }
        write { it.exec(INSERT_QUESTION, "ok", "t1", "ক", 1.0, "text", "answer", 0) }
        assertEquals(1L, write { it.scalarLong("SELECT COUNT(*) FROM type_cq_questions") })
        expectFailure("rating 6 must be rejected on update") { it.exec("UPDATE type_cq_questions SET rating = 6 WHERE question_id = 'ok'") }
    }

    @Test
    fun topicMismatchTriggerRejectsStimulusOfAnotherTopic() {
        write { it.exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, reference_text, created_at, updated_at) VALUES('st1','t1','','',1,1)") }
        expectFailure("question topic must match stimulus topic") {
            it.exec(
                "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, subquestion_label, marks, created_at, updated_at) " +
                    "VALUES('m1',99,'st1','t2','qt1','ক',1,1,1)"
            )
        }
    }

    @Test
    fun ftsStaysInSyncWithInsertUpdateDelete() {
        write { it.exec(INSERT_QUESTION, "q1", "t1", "ক", 1.0, "বিদ্যুৎ প্রবাহ কী", "উত্তর", 0) }
        assertEquals(1L, write { it.ftsCount("\"বিদ্যুৎ\"") })
        write { it.exec("UPDATE type_cq_questions SET question_text = ? WHERE question_id = 'q1'", "চুম্বক ক্ষেত্র") }
        assertEquals(0L, write { it.ftsCount("\"বিদ্যুৎ\"") })
        assertEquals(1L, write { it.ftsCount("\"চুম্বক\"") })
        write { it.exec("DELETE FROM type_cq_questions WHERE question_id = 'q1'") }
        assertEquals(0L, write { it.ftsCount("\"চুম্বক\"") })
    }

    @Test
    fun banglaWordsAndPrefixesAreSearchable() {
        val rows = listOf(
            "বিদ্যুৎ প্রবাহ", "কর্মক্ষমতা বৃদ্ধি", "প্রতিক্রিয়া ও বিক্রিয়া", "শক্তি সংরক্ষণ"
        )
        rows.forEachIndexed { i, text -> write { it.exec(INSERT_QUESTION, "b$i", "t1", "ক", 1.0, text, "", i) } }
        for (word in listOf("বিদ্যুৎ", "কর্মক্ষমতা", "প্রতিক্রিয়া", "বিক্রিয়া", "শক্তি")) {
            assertEquals("whole word: $word", 1L, write { it.ftsCount("\"$word\"") })
        }
        assertEquals("prefix বিদ্য", 1L, write { it.ftsCount("\"বিদ্য\"*") })
        assertEquals("prefix কর্ম", 1L, write { it.ftsCount("\"কর্ম\"*") })
    }

    /** F-2: both spellings of য় must find the same question once text and query are normalized. */
    @Test
    fun banglaNormalizationMakesBothSpellingsSearchable() {
        val pre = "দ\u09DFা"
        val dec = "দ\u09AF\u09BCা"
        write { it.exec(INSERT_QUESTION, "n1", "t1", "ক", 1.0, BanglaText.normalize("$pre করে"), "", 0) }
        val viaPre = write { it.ftsCount("\"${BanglaText.normalize(pre)}\"") }
        val viaDec = write { it.ftsCount("\"${BanglaText.normalize(dec)}\"") }
        Log.i("QB_BENCH", "normalization: normalized store+query; precomposed=$viaPre decomposed=$viaDec")
        assertEquals("precomposed query", 1L, viaPre)
        assertEquals("decomposed query", 1L, viaDec)
    }

    @Test
    fun ftsIdIsRequiredAndUnique() {
        val noId = "INSERT INTO type_cq_questions(question_id, topic_id, question_type_id, subquestion_label, marks, created_at, updated_at) VALUES('x1','t1','qt1','ক',1,1,1)"
        expectFailure("fts_id missing must be rejected") { it.exec(noId) }
        write { it.exec(INSERT_QUESTION_EXPLICIT_FTS, "u1", 500L, "t1", "ক", 1.0, "প্রথম", "", 0) }
        expectFailure("duplicate fts_id must be rejected") {
            it.exec(INSERT_QUESTION_EXPLICIT_FTS, "u2", 500L, "t1", "ক", 1.0, "দ্বিতীয়", "", 1)
        }
    }

    @Test
    fun searchJoinByFtsIdReturnsTheRightQuestionAndFollowsEditsAndDeletes() {
        write { it.exec(INSERT_QUESTION_EXPLICIT_FTS, "j1", 7L, "t1", "ক", 1.0, "আলোর প্রতিফলন", "", 0) }
        write { it.exec(INSERT_QUESTION_EXPLICIT_FTS, "j2", 8L, "t1", "খ", 1.0, "ধ্বনির প্রতিধ্বনি", "", 1) }
        val join = "SELECT q.question_id FROM type_cq_question_fts f JOIN type_cq_questions q ON q.fts_id = f.rowid WHERE f.type_cq_question_fts MATCH ?"
        assertEquals("j1", write { it.scalarText(join, "\"আলোর\"") })
        write { it.exec("UPDATE type_cq_questions SET question_text = ? WHERE question_id = 'j1'", "চুম্বকত্ব") }
        assertEquals(0L, write { it.ftsCount("\"আলোর\"") })
        assertEquals("j1", write { it.scalarText(join, "\"চুম্বকত্ব\"") })
        write { it.exec("DELETE FROM type_cq_questions WHERE question_id = 'j2'") }
        assertEquals(0L, write { it.ftsCount("\"প্রতিধ্বনি\"") })
        assertEquals(
            write { it.scalarLong("SELECT COUNT(*) FROM type_cq_questions") },
            write { it.scalarLong("SELECT COUNT(*) FROM type_cq_question_fts") }
        )
    }
}
