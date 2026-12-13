package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionRepositoryAdapter
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.cq.ChapterCqHierarchySource
import com.questionbank.app.domain.cq.CqLegacyEntityBridge
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.question.CqListProfile
import com.questionbank.app.ui.question.QuestionListScreen
import com.questionbank.app.ui.question.QuestionListViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T5-2 (plan v3.49, step P5c): the real shared QuestionListScreen, wired for the Chapter scope exactly like the Chapter route
 * in AppNavHost, shows the chapter's own cards and breadcrumb and never another chapter's card. Screen level; the ViewModel
 * rules are covered by QuestionListViewModelChapterScopeTest.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqListScreenSmokeTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "chapter_cq_list_screen_smoke.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl
    private lateinit var pipeline: ImagePipeline

    @Before fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        store = ChapterCqQuestionStoreImpl(dao, db.sharedDataDao(), ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) })
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "রসায়ন", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "অধ্যায় ১", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "অধ্যায় ২", 1, 1, 1))
        for (text in listOf("SmokeStimulusAlpha", "SmokeStimulusBeta", "SmokeStimulusGamma")) save("cc1", text)
        save("cc2", "SmokeStimulusOtherChapter")
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao())
        pipeline.runStartupRecovery()
    }

    @After fun tearDown() {
        if (::db.isInitialized) db.close()
        if (::context.isInitialized) context.deleteDatabase(dbName)
    }

    private suspend fun save(chapterId: String, stimulus: String) {
        val r = store.saveGroup(chapterId, QuestionGroupInput(chapterId, stimulus, listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
        assertTrue("seed failed: $r", r is SaveResult.Saved)
    }

    @Test fun theChapterListShowsItsOwnCardsAndBreadcrumbOnly() {
        // Block body: JUnit4 needs a void test method.
        val hierarchy = ChapterCqHierarchySource(ChapterCqRepositoryImpl(db.chapterCqDataDao()), "cs1", "cc1")
        val clipboard = CardClipboard()
        val viewModel = QuestionListViewModel(
            topicId = "cc1",
            repository = ChapterCqQuestionRepositoryAdapter(store, store, store, store, hierarchy),
            crumbsFlow = hierarchy.observeCrumbs(),
            categoriesFlow = store.observeCategories().map(CqLegacyEntityBridge::categories),
            questionTypesFlow = store.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes),
            scopeSpec = CqScopeSpec.CHAPTER,
            profile = CqListProfile.CHAPTER,
            clipboard = clipboard,
        )
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                QuestionListScreen(
                    viewModel = viewModel, savedCount = 0, onSavedShown = {}, edited = false, onEditedShown = {},
                    onAdd = {}, onEdit = {}, onDelete = {}, onCopy = {}, imagePipeline = pipeline, onBack = {}, onCrumbClick = {},
                    clipboard = clipboard, scopeSpec = CqScopeSpec.CHAPTER,
                )
            }
        }
        composeRule.waitUntil(20_000) {
            runCatching { composeRule.onNodeWithText("SmokeStimulusAlpha", substring = true).assertExists(); true }.getOrDefault(false)
        }
        composeRule.onNodeWithTag("question_list").assertExists()
        composeRule.onNodeWithText("SmokeStimulusBeta", substring = true).assertExists()
        composeRule.onNodeWithText("SmokeStimulusGamma", substring = true).assertExists()
        composeRule.onNodeWithText("অধ্যায় ১", substring = true).assertExists()
        composeRule.onNodeWithText("SmokeStimulusOtherChapter", substring = true).assertDoesNotExist()
    }
}
