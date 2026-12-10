package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.AppMetadataEntity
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
import com.questionbank.app.data.local.entity.ChapterCqStimulusCategoryLinksEntity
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
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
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
        assertEquals(0L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim1'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q2'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim2'") })
    }


    @Test fun deletingSingleQuestionGroupRemovesLegacyWorkspaceEditDraft() = runBlocking {
        assertTrue(repository.saveQuestion(question("q-single-draft", "cc1", null, "ক", 1)))
        val draftKey = "draft:chapter_cq:editor:edit:q-single-draft"
        db.sharedDataDao().putMetadata(AppMetadataEntity(draftKey, "{\"testDraft\":true}", 12L))
        assertEquals("{\"testDraft\":true}", db.sharedDataDao().metadata(draftKey))

        assertTrue(store.deleteGroup("cc1", "q-q-single-draft"))

        assertEquals(null, db.sharedDataDao().metadata(draftKey))
        assertEquals(0L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q-single-draft'")
        })
    }

    @Test fun canonicalTriggersRejectCrossChapterInsertAndUpdates() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertStimulus(ChapterCqStimuliEntity("stim-parent-cc1", "cc1", "উদ্দীপক", null, "", 1, 1))

        val insertError = try {
            // Use the raw DAO insert so the database trigger—not repository pre-validation—is exercised.
            dao.insertQuestion(question("q-invalid-cross-chapter", "cc2", "stim-parent-cc1", "ক", 1, ftsId = 8001))
            null
        } catch (error: Exception) {
            error.messageChain()
        }
        assertTrue(insertError.orEmpty().contains("Chapter_CQ question chapter must match stimulus chapter"))
        assertEquals(0L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q-invalid-cross-chapter'") })

        assertTrue(repository.saveQuestion(question("q-valid", "cc1", "stim-parent-cc1", "ক", 2, ftsId = 8002)))

        val questionUpdateError = try {
            db.useWriterConnection { connection ->
                connection.exec("UPDATE chapter_cq_questions SET chapter_id='cc2' WHERE question_id='q-valid'")
            }
            null
        } catch (error: Exception) {
            error.messageChain()
        }
        assertTrue(questionUpdateError.orEmpty().contains("Chapter_CQ question chapter must match stimulus chapter"))

        val stimulusUpdateError = try {
            db.useWriterConnection { connection ->
                connection.exec("UPDATE chapter_cq_stimuli SET chapter_id='cc2' WHERE stimulus_id='stim-parent-cc1'")
            }
            null
        } catch (error: Exception) {
            error.messageChain()
        }
        assertTrue(stimulusUpdateError.orEmpty().contains("Cannot move stimulus to a chapter that conflicts with its questions"))

        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='q-valid' AND chapter_id='cc1'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim-parent-cc1' AND chapter_id='cc1'") })
    }

    @Test fun deleteRejectsStimulusParentOrMembersOutsideSelectedChapter() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertStimulus(ChapterCqStimuliEntity("stim-shared", "cc1", "Shared stimulus", null, "", 1, 1))
        dao.insertStimulus(ChapterCqStimuliEntity("stim-wrong-parent", "cc2", "Wrong parent", null, "", 1, 1))

        // Normal Room writes are protected by canonical chapter-match triggers. Drop only the insert
        // trigger in this isolated test to simulate a damaged/legacy database row that bypassed them;
        // the store must still refuse to delete a mixed or wrong-parent stimulus group.
        db.useWriterConnection { connection ->
            connection.exec("DROP TRIGGER IF EXISTS trg_chapter_question_chapter_match_insert")
        }
        dao.insertQuestion(question("q-shared-1", "cc1", "stim-shared", "ক", 1, ftsId = 9001))
        dao.insertQuestion(question("q-shared-2", "cc2", "stim-shared", "খ", 2, ftsId = 9002))
        dao.insertQuestion(question("q-wrong-parent", "cc1", "stim-wrong-parent", "গ", 3, ftsId = 9003))

        assertFalse(store.deleteGroup("cc1", "s-stim-shared"))
        assertFalse(store.deleteGroup("cc1", "s-stim-wrong-parent"))
        assertTrue(store.observeGroups("cc1").first().isEmpty())
        assertEquals(null, store.loadGroup("cc1", "s-stim-shared"))
        assertEquals(3L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id IN ('q-shared-1','q-shared-2','q-wrong-parent')") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim-shared'") })
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM chapter_cq_stimuli WHERE stimulus_id='stim-wrong-parent'") })
    }

    @Test fun maps1200ChapterGroupsInStableDatabaseOrder() = runBlocking {
        val dao = db.chapterCqDataDao()
        repeat(1_200) { index ->
            val id = "large-${index.toString().padStart(4, '0')}"
            dao.insertQuestion(question(id, "cc1", null, "ক", index.toLong(), ftsId = 20_000L + index))
        }
        val groups = store.observeGroups("cc1").first()
        assertEquals(1_200, groups.size)
        assertEquals("large-0000", groups.first().subQuestions.single().id)
        assertEquals("large-1199", groups.last().subQuestions.single().id)
    }

    @Test fun chapterSearchUsesFtsAndCannotReturnAnotherChapter() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertQuestion(question("q-search-cc1", "cc1", null, "ক", 1, ftsId = 30_001))
        dao.insertQuestion(question("q-search-cc2", "cc2", null, "ক", 1, ftsId = 30_002))
        // Both rows contain the same text; FTS match must still be constrained by the selected Chapter.
        val result = store.search("cc1", "প্রশ্ন")
        assertTrue(result is com.questionbank.app.domain.question.SearchOutcome.Found)
        val found = (result as com.questionbank.app.domain.question.SearchOutcome.Found).groups
        assertTrue(found.any { it.subQuestions.any { sub -> sub.id == "q-search-cc1" } })
        assertFalse(found.any { it.subQuestions.any { sub -> sub.id == "q-search-cc2" } })
    }

    @Test fun stimulusAndSingleQuestionCategoriesArePersistedInTheirOwnChapterLinks() = runBlocking {
        val dao = db.chapterCqDataDao()
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat1", "প্রশ্ন ক্যাটাগরি", "", "", "", 0, 0, 1, 1),
        )
        dao.insertStimulus(ChapterCqStimuliEntity("stim-category", "cc1", "উদ্দীপক", null, "", 1, 1))
        assertTrue(repository.saveQuestion(question("q-category-stim", "cc1", "stim-category", "ক", 1)))
        assertTrue(store.setStimulusCategories("cc1", "stim-category", null, listOf("cat1")))
        val stimulusGroup = store.observeGroups("cc1").first().single()
        assertEquals(listOf("cat1"), stimulusGroup.stimulusCategoryIds)

        assertTrue(repository.saveQuestion(question("q-category-single", "cc1", null, "ক", 2)))
        assertTrue(store.setStimulusCategories("cc1", null, "q-category-single", listOf("cat1")))
        val single = store.observeGroups("cc1").first().single { it.subQuestions.single().id == "q-category-single" }
        assertEquals(listOf("cat1"), single.subQuestions.single().categoryIds)

        assertTrue(store.setStimulusCategories("cc1", "stim-category", null, emptyList()))
        val cleared = store.observeGroups("cc1").first().single { it.stimulusId == "stim-category" }
        assertTrue(cleared.stimulusCategoryIds.isEmpty())

        val allGroups = store.observeGroups("cc1").first()
        val filtered = store.search("cc1", "", com.questionbank.app.domain.question.BoardFilter(stimulusCategoryId = "cat1"), allGroups)
        assertTrue(filtered is com.questionbank.app.domain.question.SearchOutcome.Found)
        val filteredGroups = (filtered as com.questionbank.app.domain.question.SearchOutcome.Found).groups
        assertTrue(filteredGroups.any { it.stimulusId == "stim-category" })
        assertTrue(filteredGroups.any { it.subQuestions.singleOrNull()?.id == "q-category-single" })
    }

    @Test fun chapterCategoryReassignCountsAndMovesQuestionAndStimulusLinksAtomically() = runBlocking {
        val dao = db.chapterCqDataDao()
        val categoryDao = db.categoryDataDao()
        categoryDao.insertChapterCategory(ChapterCqQuestionCategoriesEntity("cat-source", "পুরোনো", "", "", "", 0, 0, 1, 1))
        categoryDao.insertChapterCategory(ChapterCqQuestionCategoriesEntity("cat-target", "নতুন", "", "", "", 1, 0, 1, 1))
        dao.insertStimulus(ChapterCqStimuliEntity("stim-reassign", "cc1", "উদ্দীপক", null, "", 1, 1))
        assertTrue(repository.saveQuestion(question("q-reassign", "cc1", "stim-reassign", "ক", 1)))
        dao.insertCategoryLink(ChapterCqQuestionCategoryLinksEntity("q-reassign", "cat-source", 2))
        dao.insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity("stim-reassign", "cat-source", 2))

        assertEquals(2, categoryDao.chapterCategoryLinkCount("cat-source"))
        assertFalse(categoryDao.archiveChapterIfUnused("cat-source", 10))
        assertTrue(categoryDao.reassignAndArchiveChapter("cat-source", "cat-target", 30))

        assertEquals(0, categoryDao.chapterCategoryLinkCount("cat-source"))
        assertEquals(2, categoryDao.chapterCategoryLinkCount("cat-target"))
        assertEquals(1L, db.useReaderConnection { it.scalarLong("SELECT is_archived FROM chapter_cq_question_categories WHERE category_id='cat-source'") })
        assertEquals(30L, db.useReaderConnection { it.scalarLong("SELECT updated_at FROM chapter_cq_questions WHERE question_id='q-reassign'") })
        assertEquals(30L, db.useReaderConnection { it.scalarLong("SELECT updated_at FROM chapter_cq_stimuli WHERE stimulus_id='stim-reassign'") })
        assertEquals("cat-target", dao.questionCategories("q-reassign").single().categoryId)
        assertEquals("cat-target", dao.stimulusCategoryIds("stim-reassign").single())
    }

    @Test fun boardAdditionReportsValidationAndDuplicateResults() = runBlocking {
        assertEquals(AddBoardResult.BadCode, store.addCustomBoard("bad code", "লোকাল বোর্ড"))
        assertEquals(AddBoardResult.BadName, store.addCustomBoard("V3CUSTOM", "   "))
        assertTrue(store.addCustomBoard("V3CUSTOM", "লোকাল বোর্ড") is AddBoardResult.Added)
        assertEquals(AddBoardResult.CodeExists, store.addCustomBoard("V3CUSTOM", "অন্য বোর্ড"))
        assertEquals(AddBoardResult.NameExists, store.addCustomBoard("V3CUSTOM2", "লোকাল বোর্ড"))
        assertTrue(store.addBoardByName("নতুন কলেজ") is AddBoardResult.Added)
    }

    private fun Throwable.messageChain(): String =
        generateSequence(this) { it.cause }.mapNotNull { it.message }.joinToString(" | ")

    private fun question(
        id: String,
        chapterId: String,
        stimulusId: String?,
        label: String,
        sortOrder: Long,
        ftsId: Long = 0,
    ) = ChapterCqQuestionsEntity(
        questionId = id,
        ftsId = ftsId,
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
