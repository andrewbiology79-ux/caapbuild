package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptButton
import com.questionbank.app.ui.concept.ConceptWindowScreen
import com.questionbank.app.ui.concept.ConceptWindowViewModel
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
 * Step C2: the concept window and the card's concept button, on the real Room database. The same card key ("s-st") exists in
 * both scopes (ConceptTestSeed), so every test also shows that the two scopes never see each other's concept.
 */
@RunWith(AndroidJUnit4::class)
class ConceptWindowScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "concept_window_screen_test.db"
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

    private fun show(
        repository: ConceptRepository,
        groupKey: String,
        onAdd: () -> Unit = {},
        onEdit: () -> Unit = {},
    ): ConceptWindowViewModel {
        lateinit var viewModel: ConceptWindowViewModel
        composeRule.runOnUiThread { viewModel = ConceptWindowViewModel(repository, groupKey) }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptWindowScreen(viewModel = viewModel, onBack = {}, onAdd = onAdd, onEdit = onEdit)
            }
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_window").fetchSemanticsNodes().isNotEmpty() }
        return viewModel
    }

    private fun conceptParts(fillerLines: Int): List<ConceptPart> =
        listOf(ConceptPart(ConceptPartKind.HEADING, "প্রথম হেডিং")) +
            List(fillerLines) { ConceptPart(ConceptPartKind.TEXT, "ভরাট লাইন ${it + 1}") } +
            listOf(
                ConceptPart(ConceptPartKind.HEADING, "দ্বিতীয় হেডিং"),
                ConceptPart(ConceptPartKind.TEXT, "শেষের লেখা"),
            )

    @Test
    fun aCardWithoutAConceptShowsTheEmptyWindowWithAnAddButtonAndAGreyJsonButton() {
        show(type, "s-st")
        composeRule.onNodeWithTag("concept_empty").assertIsDisplayed()
        // Step C3-খ: "যোগ করুন" opens the editor; the JSON button stays grey until step C6.
        composeRule.onNodeWithTag("concept_add").assertIsDisplayed().assertIsEnabled()
        composeRule.onNodeWithTag("concept_json").assertIsDisplayed().assertIsNotEnabled()
        assertTrue(composeRule.onAllNodesWithTag("concept_index").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aConceptIsShownWithItsCategoryAndAnEditButton() = runBlocking<Unit> {
        val category = (type.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
        val saved = type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "কনসেপ্টের লেখা")), category.id)
        assertTrue(saved is ConceptSaveResult.Saved)
        show(type, "s-st")
        composeRule.onNodeWithText("কনসেপ্টের লেখা", substring = true).assertIsDisplayed()
        composeRule.onNodeWithTag("concept_category").assertIsDisplayed()
        composeRule.onNodeWithText("কঠিন").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_edit").assertIsDisplayed().assertIsEnabled()
        assertTrue(composeRule.onAllNodesWithTag("concept_empty").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun addAndEditOpenTheEditorThroughTheirCallbacks() = runBlocking<Unit> {
        var adds = 0
        var edits = 0
        show(type, "s-st", onAdd = { adds++ }, onEdit = { edits++ })
        composeRule.onNodeWithTag("concept_add").performClick()
        assertEquals(1, adds)
        assertEquals(0, edits)
    }

    @Test
    fun editOpensTheEditorWhenTheCardHasAConcept() = runBlocking<Unit> {
        assertTrue(type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "আছে")), null) is ConceptSaveResult.Saved)
        var adds = 0
        var edits = 0
        show(type, "s-st", onAdd = { adds++ }, onEdit = { edits++ })
        composeRule.onNodeWithTag("concept_edit").performClick()
        assertEquals(0, adds)
        assertEquals(1, edits)
    }

    @Test
    fun deleteAsksFirstThenRemovesTheConceptAndShowsTheEmptyWindow() = runBlocking<Unit> {
        assertTrue(type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "মোছার লেখা")), null) is ConceptSaveResult.Saved)
        show(type, "s-st")
        composeRule.onNodeWithTag("concept_delete").assertIsDisplayed().assertIsEnabled()
        // Cancel keeps the concept.
        composeRule.onNodeWithTag("concept_delete").performClick()
        composeRule.onNodeWithTag("concept_delete_cancel").performClick()
        assertEquals(1, runBlocking { type.load("s-st") }?.parts?.size)
        // Confirm removes it and the window shows the empty state.
        composeRule.onNodeWithTag("concept_delete").performClick()
        composeRule.onNodeWithTag("concept_delete_confirm").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_empty").fetchSemanticsNodes().isNotEmpty() }
        assertEquals(null, runBlocking { type.load("s-st") })
        assertTrue(composeRule.onAllNodesWithTag("concept_delete").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun aCardWithoutAConceptHasNoDeleteButton() {
        show(type, "s-st")
        assertTrue(composeRule.onAllNodesWithTag("concept_delete").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun refreshShowsAConceptSavedMeanwhileWithoutGoingBackToTheSpinner() = runBlocking<Unit> {
        val viewModel = show(type, "s-st")
        composeRule.onNodeWithTag("concept_empty").assertIsDisplayed()
        assertTrue(type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "পরে সংরক্ষিত")), null) is ConceptSaveResult.Saved)
        composeRule.runOnUiThread { viewModel.refresh() }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("পরে সংরক্ষিত", substring = true).fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_edit").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithTag("concept_empty").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun tappingAHeadingInTheIndexScrollsToThatPlace() = runBlocking<Unit> {
        assertTrue(type.save("s-st", conceptParts(fillerLines = 60), null) is ConceptSaveResult.Saved)
        show(type, "s-st")
        composeRule.onNodeWithTag("concept_index").assertIsDisplayed()
        // parts: 0 = first heading, 1..60 = filler, 61 = second heading, 62 = last text. The second heading is far below the screen.
        assertTrue(composeRule.onAllNodesWithTag("concept_part_61").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("concept_heading_61").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_part_61").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_part_61").assertIsDisplayed()
    }

    @Test
    fun aTypeConceptIsNeverShownInTheChapterWindowOfTheSameCardKey() = runBlocking<Unit> {
        assertTrue(type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "শুধু টাইপ সিকিউ")), null) is ConceptSaveResult.Saved)
        show(chapter, "s-st")
        composeRule.onNodeWithTag("concept_empty").assertIsDisplayed()
        assertTrue(composeRule.onAllNodesWithText("শুধু টাইপ সিকিউ").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun theButtonSaysWhetherAConceptExistsAndOpensOnTap() {
        var taps = 0
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                androidx.compose.foundation.layout.Column {
                    ConceptButton(badge = null, onClick = { taps++ })
                    ConceptButton(badge = ConceptBadge("c1", "k", "#2E7D32"), onClick = {})
                    ConceptButton(badge = ConceptBadge("c2", null, null), onClick = {})
                }
            }
        }
        composeRule.onNodeWithContentDescription("কনসেপ্ট (এখনো নেই)").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("কনসেপ্ট (আছে)").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("কনসেপ্ট (আছে, ক্যাটাগরি নেই)").assertIsDisplayed()
        assertEquals(1, taps)
    }
}
