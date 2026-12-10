package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionCategoryLinksEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqSolutionPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimuliEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.question.AddBoardResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ChapterCqQuestionStoreTest {
    private val dbName = "chapter_cq_question_store_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl
    private lateinit var repository: ChapterCqRepositoryImpl

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        repository = ChapterCqRepositoryImpl(dao)
        store = ChapterCqQuestionStoreImpl(dao, db.sharedDataDao())
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "Chapter 1", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "Chapter 2", 1, 1, 1))
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    @Test fun observesChapterScopedGroupsWithBatchMetadata() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertStimulus(ChapterCqStimuliEntity("stim1", "cc1", "উদ্দীপক", 4, "সূত্র", 1, 1))
        assertTrue(repository.saveQuestion(question("q1", "cc1", "stim1", "ক", 10)))
        assertTrue(repository.saveQuestion(question("q2", "cc1", "stim1", "খ", 11)))
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board1", "ZQBTEST01", "পরীক্ষা বোর্ড", "CUSTOM", 0, 0, 1, 1))
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat1", "প্রশ্ন ক্যাটাগরি", "ক্যাটাগরির বর্ণনা", "#AABBCC", "book", 0, 0, 1, 1),
        )
        dao.insertQuestionBoard(ChapterCqQuestionBoardsEntity("qb1", "q1", "ZQBTEST01", 2024, 0))
        dao.insertCategoryLink(ChapterCqQuestionCategoryLinksEntity("q1", "cat1", 1))
        dao.insertStimulusBoard(ChapterCqStimulusBoardsEntity("sb1", "stim1", "ZQBTEST01", 2023, 0))
        db.mediaDataDao().insertChapterImage(
            ChapterCqImagesEntity("img1", "media/chapter_cq/img1.jpg", "img1.jpg", "img1.jpg", "image/jpeg", 640, 480, 100, "a".repeat(64), "READY", 1, 1),
        )
        dao.insertStimulusImage(ChapterCqStimulusImagesEntity("stim1", "img1", 0, "TOP"))
        dao.insertSolutionPart(ChapterCqSolutionPartsEntity("part1", "q1", 0, "TEXT", "সমাধানের ধাপ", null, 1))

        val group = store.observeGroups("cc1").first().single()
        assertEquals("stim1", group.stimulusId)
        assertEquals(listOf("q1", "q2"), group.subQuestions.map { it.id })
        assertEquals(listOf("ক", "খ"), group.subQuestions.map { it.label?.letter })
        assertEquals(listOf("cat1"), group.subQuestions.first().categoryIds)
        assertEquals("ZQBTEST01", group.subQuestions.first().boards.single().boardCode)
        assertEquals("ZQBTEST01", group.stimulusBoards.single().boardCode)
        assertEquals(640L to 480L, group.stimulusImages.single().width to group.stimulusImages.single().height)
        assertEquals(listOf("সমাধানের ধাপ"), group.subQuestions.first().solutionParts)
        assertEquals("সূত্র", group.referenceText)
        assertEquals(group, store.loadGroup("cc1", "s-stim1"))

        val category = store.observeCategories().first().single()
        assertEquals("প্রশ্ন ক্যাটাগরি", category.name)
        assertEquals("ক্যাটাগরির বর্ণনা", category.description)
        assertEquals("#AABBCC", category.color)
        assertEquals("book", category.icon)
        assertTrue(store.observeBoards().first().any { it.code == "ZQBTEST01" })
        val type = store.observeQuestionTypes().first().first { it.id == "qt_knowledge" }
        assertEquals("KNOWLEDGE", type.code)
        assertEquals(1L, type.sortOrder)
        assertTrue(store.observeGroups("cc2").first().isEmpty())
    }

    @Test fun deleteValidatesCompleteSelectionAndKeepsOtherChapterData() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertStimulus(ChapterCqStimuliEntity("stim1", "cc1", "উদ্দীপক ১", null, "", 1, 1))
        dao.insertStimulus(ChapterCqStimuliEntity("stim2", "cc2", "উদ্দীপক ২", null, "", 1, 1))
        assertTrue(repository.saveQuestion(question("q1", "cc1", "stim1", "ক", 1)))
        assertTrue(repository.saveQuestion(question("q2", "cc2", "stim2", "ক", 1)))

        assertFalse(store.deleteGroups("cc1", listOf("s-stim1", "q-missing")))
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q1'") })
        assertFalse(store.deleteGroup("cc1", "s-stim2"))
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q2'") })

        assertTrue(store.deleteGroup("cc1", "s-stim1"))
        assertEquals(0L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q1'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q2'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim2'") })
    }

    @Test fun boardAdditionReportsValidationAndDuplicateResults() = runBlocking {
        assertEquals(AddBoardResult.BadCode, store.addCustomBoard("bad code", "লোকাল বোর্ড"))
        assertEquals(AddBoardResult.BadName, store.addCustomBoard("V3CUSTOM", "   "))
        assertTrue(store.addCustomBoard("V3CUSTOM", "লোকাল বোর্ড") is AddBoardResult.Added)
        assertEquals(AddBoardResult.CodeExists, store.addCustomBoard("V3CUSTOM", "অন্য বোর্ড"))
        assertEquals(AddBoardResult.NameExists, store.addCustomBoard("V3CUSTOM2", "লোকাল বোর্ড"))
        assertTrue(store.addBoardByName("নতুন কলেজ") is AddBoardResult.Added)
    }

    private fun question(
        id: String,
        chapterId: String,
        stimulusId: String?,
        label: String,
        sortOrder: Long,
    ) = ChapterCqQuestionsEntity(
        questionId = id,
        ftsId = 0,
        stimulusId = stimulusId,
        chapterId = chapterId,
        subquestionLabel = label,
        marks = 1.0,
        questionText = "প্রশ্ন $id",
        shortAnswer = "উত্তর",
        rating = null,
        sortOrder = sortOrder,
        createdAt = 1,
        updatedAt = 1,
    )
}
