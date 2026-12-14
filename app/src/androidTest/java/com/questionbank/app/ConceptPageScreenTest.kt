package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptPageScreen
import com.questionbank.app.ui.concept.ConceptPageViewModel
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
 * Step C4-খ: the all-concepts page on the real Room database. The same card keys exist in both scopes (ConceptTestSeed), so the
 * isolation test also shows that a Type page never shows a Chapter concept. Card order: stimulus st (number 1), question q (2).
 */
@RunWith(AndroidJUnit4::class)
class ConceptPageScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "concept_page_screen_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository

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

    private fun show(repository: ConceptRepository, containerId: String, onOpenCard: (String) -> Unit = {}): ConceptPageViewModel {
        lateinit var viewModel: ConceptPageViewModel
        composeRule.runOnUiThread { viewModel = ConceptPageViewModel(repository, containerId) }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptPageScreen(viewModel = viewModel, onBack = {}, onOpenCard = onOpenCard)
            }
        }
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithTag("concept_page").fetchSemanticsNodes().isNotEmpty() ||
                composeRule.onAllNodesWithTag("concept_page_empty").fetchSemanticsNodes().isNotEmpty()
        }
        return viewModel
    }

    private fun heading(text: String) = ConceptPart(ConceptPartKind.HEADING, text)
    private fun body(text: String) = ConceptPart(ConceptPartKind.TEXT, text)

    private fun saveTwo(repo: ConceptRepository) = runBlocking<Unit> {
        val hard = (repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
        assertTrue(repo.save("s-st", listOf(heading("প্রথম সূত্র"), body("প্রথমের লেখা"), heading("প্রথম প্রমাণ")), hard.id) is ConceptSaveResult.Saved)
        assertTrue(repo.save("q-q", listOf(body("দ্বিতীয়ের লেখা")), null) is ConceptSaveResult.Saved)
    }

    @Test
    fun aContainerWithoutConceptsShowsTheEmptyPage() {
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_empty").assertIsDisplayed()
    }

    @Test
    fun rowsStartClosedWithTheNumberAndTheHeadingsButNoParts() {
        saveTwo(type)
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_row_s-st").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_row_q-q").assertIsDisplayed()
        composeRule.onNodeWithText("প্রশ্ন ১").assertIsDisplayed()
        composeRule.onNodeWithText("প্রশ্ন ২").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_color_s-st").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_summary_s-st").assertIsDisplayed()
        composeRule.onNodeWithText("প্রথম সূত্র • প্রথম প্রমাণ").assertIsDisplayed()
        // A closed row draws no part: its text is not on the page at all.
        assertTrue(composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isEmpty())
        assertTrue(composeRule.onAllNodesWithText("দ্বিতীয়ের লেখা", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun tappingARowOpensItAndTappingAgainClosesIt() {
        saveTwo(type)
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_summary_s-st").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_page_part_s-st_1").assertIsDisplayed()
        // The other row stays closed.
        assertTrue(composeRule.onAllNodesWithText("দ্বিতীয়ের লেখা", substring = true).fetchSemanticsNodes().isEmpty())
        // An open row shows its heading index instead of the joined summary.
        assertTrue(composeRule.onAllNodesWithTag("concept_page_summary_s-st").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("concept_page_heading_s-st_0").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_heading_s-st_2").performClick() // scrolls to a part that is already near; must not close the row
        composeRule.onNodeWithText("প্রথমের লেখা", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_toggle_s-st").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theTopOptionOpensEveryRowAndThenClosesEveryRow() {
        saveTwo(type)
        val viewModel = show(type, "t")
        composeRule.onNodeWithTag("concept_page_menu").performClick()
        composeRule.onNodeWithText("সব খুলুন").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_toggle_all").performClick()
        composeRule.waitUntil(10_000) {
            composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isNotEmpty() &&
                composeRule.onAllNodesWithText("দ্বিতীয়ের লেখা", substring = true).fetchSemanticsNodes().isNotEmpty()
        }
        composeRule.onNodeWithTag("concept_page_menu").performClick()
        composeRule.onNodeWithText("সব বন্ধ করুন").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_toggle_all").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("প্রথমের লেখা", substring = true).fetchSemanticsNodes().isEmpty() }
        assertTrue(viewModel.open.keys.isEmpty())
    }

    @Test
    fun theNumberOpensTheFullCardAndDoesNotToggleTheRow() {
        saveTwo(type)
        var opened: String? = null
        val viewModel = show(type, "t", onOpenCard = { opened = it })
        composeRule.onNodeWithText("প্রশ্ন ২").performClick()
        assertEquals("q-q", opened)
        assertTrue(viewModel.open.keys.isEmpty())
    }

    @Test
    fun aHeadingInTheIndexScrollsToItsPartFarBelow() = runBlocking<Unit> {
        val parts = listOf(heading("প্রথম")) + List(60) { body("ভরাট লাইন ${it + 1}") } + listOf(heading("শেষ"), body("শেষের লেখা"))
        assertTrue(type.save("s-st", parts, null) is ConceptSaveResult.Saved)
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_summary_s-st").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_page_heading_s-st_61").fetchSemanticsNodes().isNotEmpty() }
        assertTrue(composeRule.onAllNodesWithTag("concept_page_part_s-st_61").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("concept_page_heading_s-st_61").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_page_part_s-st_61").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_page_part_s-st_61").assertIsDisplayed()
    }

    @Test
    fun aRowAppearsWhenAConceptIsSavedWhileThePageIsOpen() = runBlocking<Unit> {
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_empty").assertIsDisplayed()
        assertTrue(type.save("q-q", listOf(heading("নতুন হেডিং")), null) is ConceptSaveResult.Saved)
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_page_row_q-q").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("নতুন হেডিং").assertIsDisplayed()
    }

    @Test
    fun aTypePageNeverShowsAChapterConceptOfTheSameCardKey() {
        assertTrue(runBlocking { chapter.save("s-st", listOf(heading("শুধু চ্যাপ্টার")), null) } is ConceptSaveResult.Saved)
        show(type, "t")
        composeRule.onNodeWithTag("concept_page_empty").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("শুধু চ্যাপ্টার", substring = true).fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theChapterPageShowsItsOwnRows() {
        saveTwo(chapter)
        show(chapter, "c")
        composeRule.onNodeWithTag("concept_page_row_s-st").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_page_row_q-q").assertIsDisplayed()
    }
}
