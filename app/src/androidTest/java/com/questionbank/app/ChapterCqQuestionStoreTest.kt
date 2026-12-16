package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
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
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.BoardsInput
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SubQuestionInput
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.atomic.AtomicInteger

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


    @Test fun questionTypeNamesFollowSharedCatalogWithFallback() = runBlocking {
        fun name(id: String) = runBlocking { store.observeQuestionTypes().first().first { it.id == id }.label }
        // Seeded catalog: same names as the fixed labels.
        assertEquals(CqLabel.KA.typeLabel, name("qt_knowledge"))
        // Rename on the reference page (Type CQ catalog) shows in Chapter CQ.
        val typeRepo = com.questionbank.app.data.repository.TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao())
        assertTrue(typeRepo.renameQuestionType("qt_knowledge", "নতুন জ্ঞান"))
        assertEquals("নতুন জ্ঞান", name("qt_knowledge"))
        // Inactive type: fixed name, never missing.
        assertTrue(typeRepo.setQuestionTypeActive("qt_knowledge", false))
        assertEquals(CqLabel.KA.typeLabel, name("qt_knowledge"))
        assertEquals(4, store.observeQuestionTypes().first().size)
        // Row removed (damaged seed / restore): fallback for that type only.
        db.useWriterConnection { connection ->
            connection.exec("DELETE FROM type_cq_question_types WHERE question_type_id = 'qt_comprehension'")
        }
        assertEquals(CqLabel.KHA.typeLabel, name("qt_comprehension"))
        assertEquals(4, store.observeQuestionTypes().first().size)
    }

    @Test fun boardEditAndDeleteReachTheChapterTagTables() = runBlocking {
        val dao = db.chapterCqDataDao()
        val catalog = com.questionbank.app.data.repository.TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao())
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board-edit", "ZQBEDIT01", "সম্পাদনা বোর্ড", "CUSTOM", 0, 0, 1, 1))
        dao.insertStimulus(ChapterCqStimuliEntity("stim-edit", "cc1", "উদ্দীপক", null, "", 1, 1))
        assertTrue(repository.saveQuestion(question("q-edit", "cc1", "stim-edit", "ক", 1)))
        dao.insertStimulusBoard(ChapterCqStimulusBoardsEntity("sb-edit", "stim-edit", "ZQBEDIT01", 2024, 0))
        db.useWriterConnection { it.exec("INSERT INTO chapter_cq_question_boards(id, question_id, board_code, year, sort_order) VALUES('qb-edit','q-edit','ZQBEDIT01',2023,0)") }

        assertEquals(com.questionbank.app.domain.repository.BoardEditResult.SAVED, catalog.updateBoard("board-edit", "নতুন কোড", "সম্পাদনা বোর্ড"))
        val group = store.observeGroups("cc1").first().single()
        assertEquals(listOf(BoardTag("নতুন কোড", 2024)), group.stimulusBoards)
        assertEquals(listOf(BoardTag("নতুন কোড", 2023)), group.subQuestions.single().boards)

        assertTrue(catalog.deleteBoard("board-edit"))
        val after = store.observeGroups("cc1").first().single()
        assertTrue(after.stimulusBoards.isEmpty())
        assertTrue(after.subQuestions.single().boards.isEmpty())
    }

    @Test fun legacyDuplicatePreservesStimulusBoardsAndCategories() = runBlocking {
        val dao = db.chapterCqDataDao()
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board-clone", "ZQBCLONE01", "কপি বোর্ড", "CUSTOM", 0, 0, 1, 1))
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-clone", "উদ্দীপক ক্যাটাগরি", "", "", "", 0, 0, 1, 1),
        )
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-clone-question", "প্রশ্ন ক্যাটাগরি", "", "", "", 1, 0, 1, 1),
        )
        dao.insertStimulus(ChapterCqStimuliEntity("stim-clone", "cc1", "উদ্দীপক", null, "সূত্র", 1, 1))
        db.mediaDataDao().insertChapterImage(
            ChapterCqImagesEntity("img-clone", "media/chapter_cq/img-clone.jpg", "img-clone.jpg", "img-clone.jpg", "image/jpeg", 320, 240, 80, "b".repeat(64), "READY", 1, 1),
        )
        assertTrue(repository.saveQuestion(question("q-clone-source", "cc1", "stim-clone", "ক", 1)))
        dao.insertCategoryLink(ChapterCqQuestionCategoryLinksEntity("q-clone-source", "cat-clone-question", 1))
        assertTrue(db.categoryDataDao().setChapterCategoryArchived("cat-clone-question", 1, 2) > 0)
        dao.insertStimulusImage(ChapterCqStimulusImagesEntity("stim-clone", "img-clone", 0, "TOP"))
        dao.insertStimulusBoard(ChapterCqStimulusBoardsEntity("sb-clone-source", "stim-clone", "ZQBCLONE01", 2024, 0))
        assertTrue(store.setStimulusCategories("cc1", "stim-clone", null, listOf("cat-clone")))
        assertTrue(db.categoryDataDao().setChapterCategoryArchived("cat-clone", 1, 3) > 0)

        assertTrue(repository.duplicateQuestion("q-clone-source", "cc1"))
        val duplicate = store.observeGroups("cc1").first().single { group ->
            group.subQuestions.single().id != "q-clone-source"
        }
        assertEquals(listOf(BoardTag("ZQBCLONE01", 2024)), duplicate.stimulusBoards)
        assertEquals(listOf("cat-clone"), duplicate.stimulusCategoryIds)
        assertEquals(listOf("cat-clone-question"), duplicate.subQuestions.single().categoryIds)
        assertEquals(listOf("img-clone"), duplicate.stimulusImages.map { it.imageId })
        assertEquals("সূত্র", duplicate.referenceText)
    }

    @Test fun detachingSharedStimulusOnLegacyEditClonesAllStimulusMetadata() = runBlocking {
        val dao = db.chapterCqDataDao()
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board-detach", "ZQBDETACH1", "সম্পর্কিত বোর্ড", "CUSTOM", 0, 0, 1, 1))
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-detach", "উদ্দীপক ক্যাটাগরি", "", "", "", 0, 0, 1, 1),
        )
        dao.insertStimulus(ChapterCqStimuliEntity("stim-shared", "cc1", "পুরোনো উদ্দীপক", null, "সূত্র", 1, 1))
        db.mediaDataDao().insertChapterImage(
            ChapterCqImagesEntity("img-detach", "media/chapter_cq/img-detach.jpg", "img-detach.jpg", "img-detach.jpg", "image/jpeg", 320, 240, 80, "c".repeat(64), "READY", 1, 1),
        )
        assertTrue(repository.saveQuestion(question("q-detach-one", "cc1", "stim-shared", "ক", 1)))
        assertTrue(repository.saveQuestion(question("q-detach-two", "cc1", "stim-shared", "খ", 2)))
        dao.insertStimulusBoard(ChapterCqStimulusBoardsEntity("sb-detach-source", "stim-shared", "ZQBDETACH1", 2025, 0))
        dao.insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity("stim-shared", "cat-detach", 1))
        dao.insertStimulusImage(ChapterCqStimulusImagesEntity("stim-shared", "img-detach", 0, "BOTTOM"))

        val oldQuestion = dao.question("q-detach-one")!!
        val oldStimulus = dao.stimulus("stim-shared")!!
        assertTrue(repository.saveQuestionWithStimulus(
            question = oldQuestion.copy(questionText = "সম্পাদিত প্রশ্ন", updatedAt = 2),
            stimulus = oldStimulus.copy(stimulusText = "সম্পাদিত উদ্দীপক", updatedAt = 2),
            solutionParts = dao.solutionParts("q-detach-one"),
            boards = dao.questionBoards("q-detach-one"),
            categories = dao.questionCategories("q-detach-one"),
            mustUpdateExisting = true,
            draftOwnerId = "legacy:edit:q-detach-one",
        ))

        val detachedStimulusId = dao.question("q-detach-one")!!.stimulusId!!
        assertTrue(detachedStimulusId != "stim-shared")
        assertEquals("stim-shared", dao.question("q-detach-two")!!.stimulusId)
        assertEquals("পুরোনো উদ্দীপক", dao.stimulus("stim-shared")!!.stimulusText)
        assertEquals("সম্পাদিত উদ্দীপক", dao.stimulus(detachedStimulusId)!!.stimulusText)
        assertEquals(listOf("ZQBDETACH1"), dao.stimulusBoards(detachedStimulusId).map { it.boardCode })
        assertEquals(listOf("cat-detach"), dao.stimulusCategoryIds(detachedStimulusId))
        assertEquals(listOf("img-detach"), dao.stimulusImages(detachedStimulusId).map { it.imageId })
    }

    @Test fun copyingCardPreservesArchivedQuestionAndStimulusCategories() = runBlocking {
        val categoryDao = db.categoryDataDao()
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-copy-question-archived", "আর্কাইভ প্রশ্ন", "", "", "", 0, 0, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-copy-stimulus-archived", "আর্কাইভ উদ্দীপক", "", "", "", 1, 0, 1, 1),
        )
        val created = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "উদ্দীপক",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", "উত্তর")),
                categoriesByLabel = mapOf(CqLabel.KA to listOf("cat-copy-question-archived")),
                stimulusCategoryIds = listOf("cat-copy-stimulus-archived"),
            ),
        ) as com.questionbank.app.domain.question.SaveResult.Saved
        assertTrue(categoryDao.setChapterCategoryArchived("cat-copy-question-archived", 1, 2) > 0)
        assertTrue(categoryDao.setChapterCategoryArchived("cat-copy-stimulus-archived", 1, 2) > 0)

        val copied = store.copyGroupToContainer("cc1", "s-${created.stimulusId}", "cc2")
        assertTrue("Expected copied card to retain pre-existing archived category links, got $copied", copied is com.questionbank.app.domain.question.SaveResult.Saved)
        val copiedGroup = store.observeGroups("cc2").first().single()
        assertEquals(listOf("cat-copy-question-archived"), copiedGroup.subQuestions.single().categoryIds)
        assertEquals(listOf("cat-copy-stimulus-archived"), copiedGroup.stimulusCategoryIds)
    }

    @Test fun editingStimulusCanKeepItsPreviouslyAssignedArchivedCategory() = runBlocking {
        val categoryDao = db.categoryDataDao()
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-stimulus-existing", "উদ্দীপকের পুরোনো ক্যাটাগরি", "", "", "", 0, 0, 1, 1),
        )
        val created = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "আগের উদ্দীপক",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", "উত্তর")),
                stimulusCategoryIds = listOf("cat-stimulus-existing"),
            ),
        ) as com.questionbank.app.domain.question.SaveResult.Saved
        assertTrue(categoryDao.setChapterCategoryArchived("cat-stimulus-existing", 1, 2) > 0)

        val result = store.updateGroup(
            "cc1",
            GroupEditInput(
                topicId = "cc1",
                groupKey = "s-${created.stimulusId}",
                stimulusText = "পরিবর্তিত উদ্দীপক",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", "উত্তর")),
                stimulusCategoryIds = listOf("cat-stimulus-existing"),
            ),
        )
        assertEquals(com.questionbank.app.domain.question.UpdateResult.Updated, result)
        val updated = store.loadGroup("cc1", "s-${created.stimulusId}")!!
        assertEquals("পরিবর্তিত উদ্দীপক", updated.stimulusText)
        assertEquals(listOf("cat-stimulus-existing"), updated.stimulusCategoryIds)
    }

    @Test fun categoryPickerCanRetainExistingArchivedLinksButCannotAddNewArchivedLinks() = runBlocking {
        val categoryDao = db.categoryDataDao()
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-question-old", "পুরোনো প্রশ্ন ক্যাটাগরি", "", "", "", 0, 0, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-question-new", "নতুন প্রশ্ন ক্যাটাগরি", "", "", "", 1, 0, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-question-not-linked", "অন্য আর্কাইভড ক্যাটাগরি", "", "", "", 2, 1, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-stimulus-old", "পুরোনো উদ্দীপক ক্যাটাগরি", "", "", "", 3, 0, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-stimulus-new", "নতুন উদ্দীপক ক্যাটাগরি", "", "", "", 4, 0, 1, 1),
        )
        categoryDao.insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-stimulus-not-linked", "অন্য আর্কাইভড উদ্দীপক ক্যাটাগরি", "", "", "", 5, 1, 1, 1),
        )
        assertTrue(repository.saveQuestion(question("q-category-picker", "cc1", null, "ক", 1)))
        db.chapterCqDataDao().insertCategoryLink(ChapterCqQuestionCategoryLinksEntity("q-category-picker", "cat-question-old", 1))
        daoArchive(categoryDao, "cat-question-old")
        db.chapterCqDataDao().insertStimulus(ChapterCqStimuliEntity("stim-category-picker", "cc1", "উদ্দীপক", null, "", 1, 1))
        assertTrue(repository.saveQuestion(question("q-category-picker-stimulus", "cc1", "stim-category-picker", "খ", 2)))
        db.chapterCqDataDao().insertStimulusCategory(ChapterCqStimulusCategoryLinksEntity("stim-category-picker", "cat-stimulus-old", 1))
        daoArchive(categoryDao, "cat-stimulus-old")

        assertFalse(store.setStimulusCategories("cc1", null, "q-category-picker", listOf("cat-question-old", "cat-question-not-linked")))
        assertTrue(store.setStimulusCategories("cc1", null, "q-category-picker", listOf("cat-question-old", "cat-question-new")))
        assertEquals(listOf("cat-question-old", "cat-question-new").sorted(), db.chapterCqDataDao().questionCategories("q-category-picker").map { it.categoryId }.sorted())

        assertFalse(store.setStimulusCategories("cc1", "stim-category-picker", null, listOf("cat-stimulus-old", "cat-stimulus-not-linked")))
        assertTrue(store.setStimulusCategories("cc1", "stim-category-picker", null, listOf("cat-stimulus-old", "cat-stimulus-new")))
        assertEquals(listOf("cat-stimulus-old", "cat-stimulus-new").sorted(), db.chapterCqDataDao().stimulusCategoryIds("stim-category-picker").sorted())

        // Public editor save has no archived-ID override; it cannot spoof the internal copy allowlist.
        val newQuestionWithArchivedCategory = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "নতুন প্রশ্ন", "")),
                categoriesByLabel = mapOf(CqLabel.KA to listOf("cat-question-not-linked")),
            ),
        )
        assertTrue(newQuestionWithArchivedCategory is com.questionbank.app.domain.question.SaveResult.Failed)
        val newStimulusWithArchivedCategory = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "নতুন উদ্দীপক",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "আরেকটি প্রশ্ন", "")),
                stimulusCategoryIds = listOf("cat-stimulus-not-linked"),
            ),
        )
        assertTrue(newStimulusWithArchivedCategory is com.questionbank.app.domain.question.SaveResult.Failed)
    }

    private suspend fun daoArchive(categoryDao: com.questionbank.app.data.local.dao.CategoryDataDao, id: String) {
        assertTrue(categoryDao.setChapterCategoryArchived(id, 1, 2) > 0)
    }

    @Test fun editingQuestionPreservesItsExistingArchivedCategoryLink() = runBlocking {
        val dao = db.chapterCqDataDao()
        db.categoryDataDao().insertChapterCategory(
            ChapterCqQuestionCategoriesEntity("cat-archived-existing", "পুরোনো ক্যাটাগরি", "", "", "", 0, 1, 1, 1),
        )
        assertTrue(repository.saveQuestion(question("q-archived-edit", "cc1", null, "ক", 1)))
        dao.insertCategoryLink(ChapterCqQuestionCategoryLinksEntity("q-archived-edit", "cat-archived-existing", 1))

        val result = store.updateGroup(
            "cc1",
            GroupEditInput(
                topicId = "cc1",
                groupKey = "q-q-archived-edit",
                stimulusText = "",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "সম্পাদিত প্রশ্ন", "")),
            ),
        )
        assertTrue("Expected archived category to be retained during an unrelated edit, got $result", result is com.questionbank.app.domain.question.UpdateResult.Updated)
        assertEquals(listOf("cat-archived-existing"), dao.questionCategories("q-archived-edit").map { it.categoryId })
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


    /** v0.2.128: group draft/image queries are chunked; a 1200-card selection must not hit the SQL variable limit. */
    @Test fun deletingTwelveHundredSelectedGroupsSucceedsInOneCall() = runBlocking {
        val keys = (1..1200).map { "bulk_q$it" }
        keys.forEachIndexed { index, id ->
            assertTrue(repository.saveQuestion(question(id, "cc1", null, "ক", index.toLong())))
        }
        db.sharedDataDao().putMetadata(AppMetadataEntity("draft:chapter_cq:editor:edit:q-bulk_q1", "{}", 2L))

        assertTrue(store.deleteGroups("cc1", keys.map { "q-$it" }))

        assertEquals(0L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id LIKE 'bulk\\_q%' ESCAPE '\\'")
        })
        assertEquals(null, db.sharedDataDao().metadata("draft:chapter_cq:editor:edit:q-bulk_q1"))
    }

    @Test fun cascadeDeleteRejectsPartiallyStaleSubjectSelectionWithoutDeletingAnySubject() = runBlocking {
        val result = repository.deleteSubjectsWithContents(listOf("cs1", "missing-subject"))
        assertTrue(result is com.questionbank.app.domain.hierarchy.CascadeDeleteResult.Failed)
        assertEquals(1L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(*) FROM chapter_cq_subjects WHERE subject_id='cs1'")
        })
        assertEquals(1L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(*) FROM chapter_cq_chapters WHERE chapter_id='cc1'")
        })
    }

    @Test fun duplicatingChapterCardDoesNotDeleteUnrelatedNewEditorDraft() = runBlocking {
        assertTrue(repository.saveQuestion(question("q-copy-source", "cc1", null, "ক", 1)))
        val draftKey = "draft:chapter_cq:editor:new:cc1"
        val draftJson = "{\"draft\":\"unfinished-editor-text\"}"
        db.sharedDataDao().putMetadata(AppMetadataEntity(draftKey, draftJson, 12L))

        val result = store.duplicateGroup("cc1", "q-q-copy-source")

        assertTrue("Expected duplicate to save, got $result", result is com.questionbank.app.domain.question.SaveResult.Saved)
        assertEquals(draftJson, db.sharedDataDao().metadata(draftKey))
        assertEquals(2L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='cc1'")
        })
    }

    @Test fun copyingCardPreservesBoardThatWasArchivedAfterAssignment() = runBlocking {
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board-archive", "ARCHIVE01", "আর্কাইভ বোর্ড", "CUSTOM", 0, 0, 1, 1))
        assertTrue(repository.saveQuestion(question("q-archived-board", "cc1", null, "ক", 1)))
        db.chapterCqDataDao().insertQuestionBoard(ChapterCqQuestionBoardsEntity("qb-archived", "q-archived-board", "ARCHIVE01", 2024, 0))
        assertEquals(1, db.sharedDataDao().setBoardArchived("board-archive", 1, 2))

        val copied = store.copyGroupToContainer("cc1", "q-q-archived-board", "cc2")

        assertTrue("Expected archived board link to be preserved on copy, got $copied", copied is com.questionbank.app.domain.question.SaveResult.Saved)
        val copiedGroup = store.observeGroups("cc2").first().single()
        assertEquals("ARCHIVE01", copiedGroup.subQuestions.single().boards.single().boardCode)
    }

    @Test fun editingCardCanKeepPreviouslyAssignedArchivedBoard() = runBlocking {
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board-edit-archive", "ARCHIVE02", "আর্কাইভ বোর্ড ২", "CUSTOM", 0, 0, 1, 1))
        assertTrue(repository.saveQuestion(question("q-edit-archived", "cc1", null, "ক", 1)))
        db.chapterCqDataDao().insertQuestionBoard(ChapterCqQuestionBoardsEntity("qb-edit-archived", "q-edit-archived", "ARCHIVE02", 2024, 0))
        assertEquals(1, db.sharedDataDao().setBoardArchived("board-edit-archive", 1, 2))

        val result = store.updateGroup(
            "cc1",
            GroupEditInput(
                topicId = "cc1",
                groupKey = "q-q-edit-archived",
                stimulusText = "",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "পরিবর্তিত প্রশ্ন", "উত্তর")),
                boards = BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(BoardTag("ARCHIVE02", 2024)))),
            ),
        )

        assertEquals(com.questionbank.app.domain.question.UpdateResult.Updated, result)
        assertEquals("পরিবর্তিত প্রশ্ন", store.loadGroup("cc1", "q-q-edit-archived")!!.subQuestions.single().text)
        assertEquals("ARCHIVE02", store.loadGroup("cc1", "q-q-edit-archived")!!.subQuestions.single().boards.single().boardCode)
    }

    @Test fun deletingSingleQuestionGroupRemovesIsolatedLegacyEditDraft() = runBlocking {
        assertTrue(repository.saveQuestion(question("q-isolated-legacy", "cc1", null, "ক", 1)))
        val draftKey = "draft:chapter_cq:editor:legacy:edit:q-isolated-legacy"
        db.sharedDataDao().putMetadata(AppMetadataEntity(draftKey, "{\"draft\":true}", 12L))

        assertTrue(store.deleteGroup("cc1", "q-q-isolated-legacy"))

        assertEquals(null, db.sharedDataDao().metadata(draftKey))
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

    @Test fun concurrentGroupSavesAllocateDistinctFtsIdsAndSortOrdersInsideTransaction() = runBlocking {
        val dao = db.chapterCqDataDao()
        val readyCount = AtomicInteger(0)
        val bothReady = CompletableDeferred<Unit>()
        val racingStore = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
            beforeWrite = {
                if (readyCount.incrementAndGet() == 2) bothReady.complete(Unit)
                bothReady.await()
            },
        )
        fun input(text: String) = QuestionGroupInput(
            topicId = "cc1",
            stimulusText = "",
            subQuestions = listOf(SubQuestionInput(CqLabel.KA, text, "উত্তর")),
        )

        val results = coroutineScope {
            listOf(
                async(Dispatchers.IO) { racingStore.saveGroup("cc1", input("প্রথম concurrent প্রশ্ন")) },
                async(Dispatchers.IO) { racingStore.saveGroup("cc1", input("দ্বিতীয় concurrent প্রশ্ন")) },
            ).awaitAll()
        }
        assertTrue(results.all { it is com.questionbank.app.domain.question.SaveResult.Saved })
        assertEquals(2L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(DISTINCT sort_order) FROM chapter_cq_questions WHERE chapter_id='cc1'")
        })
        assertEquals(2L, db.useReaderConnection {
            it.scalarLong("SELECT COUNT(DISTINCT fts_id) FROM chapter_cq_questions WHERE chapter_id='cc1'")
        })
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

        // Filter while the links exist: the stimulus group matches by its stimulus categories, the single question by its own.
        val linkedGroups = store.observeGroups("cc1").first()
        val linkedOutcome = store.search("cc1", "", com.questionbank.app.domain.question.BoardFilter(stimulusCategoryId = "cat1"), linkedGroups)
        assertTrue(linkedOutcome is com.questionbank.app.domain.question.SearchOutcome.Found)
        val linkedFound = (linkedOutcome as com.questionbank.app.domain.question.SearchOutcome.Found).groups
        assertTrue(linkedFound.any { it.stimulusId == "stim-category" })
        assertTrue(linkedFound.any { it.subQuestions.singleOrNull()?.id == "q-category-single" })

        assertTrue(store.setStimulusCategories("cc1", "stim-category", null, emptyList()))
        val cleared = store.observeGroups("cc1").first().single { it.stimulusId == "stim-category" }
        assertTrue(cleared.stimulusCategoryIds.isEmpty())

        // After clearing the stimulus links, the stimulus group must no longer match; the single question keeps matching.
        val allGroups = store.observeGroups("cc1").first()
        val filtered = store.search("cc1", "", com.questionbank.app.domain.question.BoardFilter(stimulusCategoryId = "cat1"), allGroups)
        assertTrue(filtered is com.questionbank.app.domain.question.SearchOutcome.Found)
        val filteredGroups = (filtered as com.questionbank.app.domain.question.SearchOutcome.Found).groups
        assertFalse(filteredGroups.any { it.stimulusId == "stim-category" })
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
        assertEquals(AddBoardResult.BadCode, store.addCustomBoard("   ", "লোকাল বোর্ড"))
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
