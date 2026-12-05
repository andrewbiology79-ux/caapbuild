package com.questionbank.app

import android.content.Context
import androidx.room.Transactor
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqSolutionPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimuliEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChapterCqRepositoryTest {
    private val dbName = "chapter_cq_repository_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repository: ChapterCqRepositoryImpl

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        repository = ChapterCqRepositoryImpl(db.chapterCqDataDao())
        db.chapterCqDataDao().insertSubject(ChapterCqSubjectsEntity("cs1", "Chapter Subject", 0, 1, 1))
        db.chapterCqDataDao().insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "Chapter One", 0, 1, 1))
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    @Test fun chapterSaveAllocatesItsOwnFtsIdAndDoesNotWriteTypeCq() = runBlocking {
        val saved = repository.saveQuestion(
            ChapterCqQuestionsEntity("chq1", 0, null, "cc1", "ক", 1.0, "Chapter-only question", "answer", null, 0, 2, 2)
        )
        assertTrue(saved)
        val ftsId = db.useReaderConnection { it.scalarLong("SELECT fts_id FROM chapter_cq_questions WHERE question_id = 'chq1'") }
        val typeCount = db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM type_cq_questions") }
        val ftsCount = db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_question_fts WHERE chapter_cq_question_fts MATCH 'Chapter'") }
        assertEquals(1L, ftsId)
        assertEquals(0L, typeCount)
        assertEquals(1L, ftsCount)
    }

    @Test fun invalidChapterReferenceIsRejectedWithoutWriting() = runBlocking {
        val saved = repository.saveQuestion(
            ChapterCqQuestionsEntity("chq2", 0, null, "missing-chapter", "ক", 1.0, "Invalid", "", null, 0, 2, 2)
        )
        val count = db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id = 'chq2'") }
        assertFalse(saved)
        assertEquals(0L, count)
    }

    @Test fun chapterCardMetadataUsesScopedBatchQueriesAndPreservesImageDimensions() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertStimulus(ChapterCqStimuliEntity("stim1", "cc1", "উদ্দীপক", 3, "রেফারেন্স", 1, 1))
        assertTrue(repository.saveQuestion(
            ChapterCqQuestionsEntity("chq-meta", 0, "stim1", "cc1", "ক", 1.0, "প্রশ্ন", "উত্তর", null, 0, 1, 1),
        ))
        db.mediaDataDao().insertChapterImage(
            ChapterCqImagesEntity("chapter-img", "media/chapter_cq/chapter-img.jpg", "chapter-img.jpg", "chapter-img.jpg", "image/jpeg", 1280, 720, 100, "a".repeat(64), "READY", 1, 1),
        )
        dao.insertStimulusImage(ChapterCqStimulusImagesEntity("stim1", "chapter-img", 0, "TOP"))
        dao.insertSolutionPart(ChapterCqSolutionPartsEntity("part1", "chq-meta", 0, "TEXT", "সমাধানের ধাপ", null, 1))

        val metadata = repository.loadChapterCardMetadata("cc1")
        assertEquals("সমাধানের ধাপ", metadata.solutionParts.getValue("chq-meta").single().textContent)
        assertEquals("রেফারেন্স", metadata.stimulusReferences.getValue("stim1"))
        val image = metadata.stimulusImages.getValue("stim1").single()
        assertEquals("chapter-img", image.imageId)
        assertEquals(1280L to 720L, image.width to image.height)
    }

    @Test fun deletingLargeSelectionChunksIdsAndRemovesOnlyUnusedStimulus() = runBlocking {
        val dao = db.chapterCqDataDao()
        val sharedStimulusId = "large-chapter-shared-stimulus"
        val selectedOnlyStimulusPrefix = "large-chapter-selected-only-"
        dao.insertStimulus(ChapterCqStimuliEntity(sharedStimulusId, "cc1", "শেয়ার করা উদ্দীপক", 3, "", 1, 1))
        val questionIds = (1..1_200).map { "large-chapter-question-$it" }
        db.useWriterConnection { tx ->
            tx.withTransaction(Transactor.SQLiteTransactionType.IMMEDIATE) {
                for (i in 1..1_200) {
                    val stimulusId = if (i == 1_200) sharedStimulusId else "$selectedOnlyStimulusPrefix$i"
                    if (i < 1_200) {
                        exec(
                            "INSERT INTO chapter_cq_stimuli(stimulus_id, chapter_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES(?, 'cc1', ?, 3, '', 1, 1)",
                            stimulusId, "নির্বাচিত উদ্দীপক $i",
                        )
                    }
                    exec(
                        "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) VALUES(?, ?, ?, 'cc1', 'ক', 1.0, ?, '', NULL, ?, 1, 1)",
                        questionIds[i - 1], i.toLong(), stimulusId,
                        "বড় অধ্যায়ের প্রশ্ন $i", i.toLong(),
                    )
                    exec(
                        "INSERT INTO chapter_cq_solution_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES(?, ?, 0, 'TEXT', ?, NULL, 1)",
                        "large-chapter-solution-$i", questionIds[i - 1], "সমাধান $i",
                    )
                }
                // This unselected question must keep its shared stimulus and its FTS row.
                exec(
                    "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) VALUES('retained-chapter-question', 1201, ?, 'cc1', 'খ', 1.0, 'অবশিষ্ট প্রশ্ন', '', NULL, 1201, 1, 1)",
                    sharedStimulusId,
                )
            }
        }

        // A missing selected ID must reject the whole operation before any chunk is deleted.
        assertFalse(repository.deleteQuestions(questionIds + "missing-question", "cc1"))
        assertEquals(1_201L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='cc1'") })
        assertEquals(1_200L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_solution_parts") })
        assertEquals(1_200L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE chapter_id='cc1'") })

        // Exercise the Repository API with 1,200 questions and 1,200 candidate stimuli.
        assertTrue(repository.deleteQuestions(questionIds, "cc1"))
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='cc1'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='retained-chapter-question'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id=?", sharedStimulusId) })
        assertEquals(0L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id GLOB ?", "$selectedOnlyStimulusPrefix*") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE chapter_id='cc1'") })
        assertEquals(0L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_solution_parts") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_question_fts") })
        assertEquals("ok", db.useReaderConnection { it.scalarText("PRAGMA integrity_check") })
    }

    @Test fun nonPositiveMarksAreRejectedWithoutWriting() = runBlocking {
        val saved = repository.saveQuestion(
            ChapterCqQuestionsEntity("chq3", 0, null, "cc1", "ক", 0.0, "Invalid marks", "", null, 0, 2, 2)
        )
        assertFalse(saved)
    }
}
