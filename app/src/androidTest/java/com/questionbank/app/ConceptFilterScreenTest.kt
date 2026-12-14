package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryChoice
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptFilter
import com.questionbank.app.domain.concept.ConceptFilterMemory
import com.questionbank.app.domain.concept.ConceptFilterOption
import com.questionbank.app.domain.concept.ConceptFilterScope
import com.questionbank.app.domain.concept.ConceptFilterSource
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptFilterScreen
import com.questionbank.app.ui.concept.ConceptFilterViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step C5-খ: the Profile concept window on the real Room database; nothing has to be chosen, every choice only narrows the list. The seed has subject s, chapter c (Type CQ: topic t) in both
 * sides with the same card keys, so a Type result never shows a Chapter concept. Card order: stimulus st (number 1), question q (2).
 */
@RunWith(AndroidJUnit4::class)
class ConceptFilterScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "concept_filter_screen_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository

    private class FakeSource(private val withTopics: Boolean) : ConceptFilterSource {
        override suspend fun subjects() = listOf(ConceptFilterOption("s", "বিষয়"))
        override suspend fun chapters(subjectId: String) = if (subjectId == "s") listOf(ConceptFilterOption("c", "অধ্যায়")) else emptyList()
        override suspend fun topics(chapterId: String) =
            if (withTopics && chapterId == "c") listOf(ConceptFilterOption("t", "টপিক")) else emptyList()
    }

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        val cleanup: suspend (suspend () -> List<String>, suspend () -> Unit) -> Unit = { collect, commit ->
            collect()
            commit()
        }
        type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao(), withImageCleanup = cleanup)
        chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao(), withImageCleanup = cleanup)
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun show(memory: ConceptFilterMemory = ConceptFilterMemory(), onOpenCard: (ConceptFilterScope, ConceptPageCard) -> Unit = { _, _ -> }): ConceptFilterViewModel {
        lateinit var viewModel: ConceptFilterViewModel
        composeRule.runOnUiThread {
            viewModel = ConceptFilterViewModel(memory, type, chapter, FakeSource(withTopics = true), FakeSource(withTopics = false))
        }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptFilterScreen(viewModel = viewModel, onBack = {}, onOpenCard = onOpenCard)
            }
        }
        return viewModel
    }

    private fun waitFor(tag: String) = composeRule.waitUntil(10_000) {
        composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty()
    }

    private fun gone(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()

    private fun pick(dropdown: String, item: String) {
        waitFor(dropdown)
        composeRule.onNodeWithTag(dropdown).performScrollTo().performClick()
        waitFor("${dropdown}_item_$item")
        composeRule.onNodeWithTag("${dropdown}_item_$item").performClick()
    }

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)

    /** Card 1 (stimulus) has the category and two headings, card 2 (question) has none. */
    private fun saveTwo(repo: ConceptRepository): String = runBlocking {
        val hard = (repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
        assertTrue(repo.save("s-st", listOf(heading("প্রথম সূত্র"), body("প্রথমের লেখা")), hard.id) is ConceptSaveResult.Saved)
        assertTrue(repo.save("q-q", listOf(body("দ্বিতীয়ের লেখা")), null) is ConceptSaveResult.Saved)
        hard.id
    }

    @Test
    fun theWindowStartsOnChapterCqAndShowsEveryChapterConceptAtOnce() {
        saveTwo(chapter)
        runBlocking { type.save("q-q", listOf(body("টাইপের লেখা")), null) }
        show()
        waitFor("concept_page")
        composeRule.onNodeWithTag("concept_page_row_s-st").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_row_q-q").assertIsDisplayed()
        // Each row says where it lives, and the number is the number inside its own chapter.
        composeRule.onNodeWithTag("concept_page_path_q-q").assertIsDisplayed()
        // Both rows (the two cards share the same subject and chapter) show this path, so look at the first one.
        composeRule.onAllNodesWithText("বিষয় › অধ্যায়")[0].assertIsDisplayed()
        composeRule.onNodeWithText("প্রশ্ন ২").assertIsDisplayed()
        assertTrue(gone("concept_filter_topic"))
        // Rows start closed: no part text yet.
        assertTrue(composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun choosingTheSubjectAndTheChapterNarrowsAndAllOptionsWidenAgain() {
        saveTwo(chapter)
        show()
        waitFor("concept_page")
        pick("concept_filter_subject", "s")
        pick("concept_filter_chapter", "c")
        waitFor("concept_page_row_q-q")
        pick("concept_filter_chapter", "__all")
        pick("concept_filter_subject", "__all")
        waitFor("concept_page_row_s-st")
        composeRule.onNodeWithText("আগে বিষয় বাছুন").assertIsDisplayed()
    }

    @Test
    fun typeSideShowsEveryTypeConceptAndNeverAChapterConcept() {
        saveTwo(chapter)
        runBlocking { type.save("q-q", listOf(body("টাইপের লেখা")), null) }
        show()
        pick("concept_filter_scope", "type")
        waitFor("concept_filter_topic")
        composeRule.waitUntil(10_000) { gone("concept_page_row_s-st") }
        composeRule.onNodeWithTag("concept_page_row_q-q").assertIsDisplayed()
        composeRule.onNodeWithText("বিষয় › অধ্যায় › টপিক").assertIsDisplayed()
        pick("concept_filter_subject", "s")
        pick("concept_filter_chapter", "c")
        pick("concept_filter_topic", "t")
        waitFor("concept_page_row_q-q")
        assertTrue(gone("concept_page_row_s-st"))
    }

    @Test
    fun theCategoryChoiceHidesRowsButKeepsTheCardNumbers() {
        val hard = saveTwo(chapter)
        show()
        waitFor("concept_page")
        pick("concept_filter_category", "none")
        composeRule.waitUntil(10_000) { gone("concept_page_row_s-st") }
        composeRule.onNodeWithTag("concept_page_row_q-q").assertIsDisplayed()
        composeRule.onNodeWithText("প্রশ্ন ২").assertIsDisplayed()
        pick("concept_filter_category", hard)
        composeRule.waitUntil(10_000) { gone("concept_page_row_q-q") }
        composeRule.onNodeWithTag("concept_page_row_s-st").assertIsDisplayed()
        composeRule.onNodeWithText("প্রশ্ন ১").assertIsDisplayed()
    }

    @Test
    fun aCategoryWithNoConceptShowsItsOwnEmptyMessage() {
        saveTwo(chapter)
        val other = runBlocking { (chapter.addCategory("সহজ", "#2E7D32") as ConceptCategoryResult.Done).category }
        show()
        waitFor("concept_page")
        pick("concept_filter_category", other.id)
        waitFor("concept_filter_category_empty")
        assertTrue(gone("concept_filter_empty"))
    }

    @Test
    fun aSideWithoutConceptsShowsTheEmptyMessage() {
        show()
        waitFor("concept_filter_empty")
    }

    @Test
    fun theLastChoiceIsRememberedAndChangingTheSideStartsAgain() {
        saveTwo(chapter)
        val memory = ConceptFilterMemory()
        show(memory)
        pick("concept_filter_subject", "s")
        pick("concept_filter_chapter", "c")
        waitFor("concept_page")
        assertEquals(ConceptFilter(ConceptFilterScope.CHAPTER_CQ, "s", "c", null), memory.current())
        pick("concept_filter_scope", "type")
        waitFor("concept_filter_empty")
        assertEquals(ConceptFilter(scope = ConceptFilterScope.TYPE_CQ), memory.current())
    }

    @Test
    fun aRememberedSubjectThatNoLongerExistsIsDroppedAndTheWholeSideShows() {
        saveTwo(chapter)
        val memory = ConceptFilterMemory(ConceptFilter(ConceptFilterScope.CHAPTER_CQ, "gone", "c", null, ConceptCategoryChoice.Specific("gone-category")))
        show(memory)
        waitFor("concept_page_row_q-q")
        assertEquals(ConceptFilter(scope = ConceptFilterScope.CHAPTER_CQ), memory.current())
    }

    @Test
    fun theNumberOpensTheFullCardWithItsSubjectAndContainer() {
        saveTwo(chapter)
        var opened: Pair<ConceptFilterScope, ConceptPageCard>? = null
        show { scope, card -> opened = scope to card }
        waitFor("concept_page_number_q-q")
        composeRule.onNodeWithTag("concept_page_number_q-q").performClick()
        val (scope, card) = opened!!
        assertEquals(ConceptFilterScope.CHAPTER_CQ, scope)
        assertEquals(Triple("q-q", "s", "c"), Triple(card.groupKey, card.subjectId, card.containerId))
    }
}
