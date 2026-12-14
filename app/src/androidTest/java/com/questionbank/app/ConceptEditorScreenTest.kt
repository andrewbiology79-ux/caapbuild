package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptDraftRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptEditorDraft
import com.questionbank.app.domain.concept.ConceptEditorDraftCodec
import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.editor.EditorMode
import com.questionbank.app.domain.repository.ConceptDraftRepository
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptEditorScreen
import com.questionbank.app.ui.concept.ConceptEditorViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step C3-খ: the concept editor SCREEN on the real Room database. The same card key ("s-st") exists in both scopes
 * (ConceptTestSeed), so a Chapter test also shows that the Type concept of the same key is never touched.
 */
@RunWith(AndroidJUnit4::class)
class ConceptEditorScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "concept_editor_screen_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var scope: CoroutineScope

    /** The ViewModel's own scope, as in the app (viewModelScope is Main.immediate): its Compose state is written on the main thread. */
    private lateinit var uiScope: CoroutineScope
    private lateinit var type: ConceptRepository
    private lateinit var chapter: ConceptRepository
    private lateinit var typeDrafts: ConceptDraftRepository
    private lateinit var chapterDrafts: ConceptDraftRepository
    private val backs = AtomicInteger(0)
    private val saves = AtomicInteger(0)

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        uiScope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
        type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        typeDrafts = ConceptDraftRepositoryImpl(db.sharedDataDao(), CqScopeSpec.TYPE, { type.cardExists(it) })
        chapterDrafts = ConceptDraftRepositoryImpl(db.sharedDataDao(), CqScopeSpec.CHAPTER, { chapter.cardExists(it) })
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        uiScope.cancel()
        scope.cancel()
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun show(
        repository: ConceptRepository = type,
        drafts: ConceptDraftRepository = typeDrafts,
        groupKey: String = "s-st",
    ): ConceptEditorViewModel {
        lateinit var viewModel: ConceptEditorViewModel
        composeRule.runOnUiThread {
            viewModel = ConceptEditorViewModel(
                repository = repository, drafts = drafts, groupKey = groupKey, draftScope = scope,
                draftDelayMs = 20L, uiScope = uiScope,
            )
        }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptEditorScreen(viewModel = viewModel, onBack = { backs.incrementAndGet() }, onSaved = { saves.incrementAndGet() })
            }
        }
        try {
            composeRule.waitUntil(10_000) { composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().isNotEmpty() }
        } catch (timeout: Throwable) {
            // Say what state the editor was in, so a CI log shows whether it never opened or just never drew.
            throw AssertionError("The editor showed no text box in 10 s; load state = ${viewModel.load}, saveError = ${viewModel.saveError}", timeout)
        }
        return viewModel
    }

    private fun fieldCount(): Int = composeRule.onAllNodes(hasSetTextAction()).fetchSemanticsNodes().size

    private fun waitForSave() = composeRule.waitUntil(10_000) { saves.get() == 1 }

    @Test
    fun aNewConceptWithBodyAndHeadingIsTypedAndSavedThroughTheScreen() = runBlocking<Unit> {
        show()
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsNotEnabled()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("প্রথম লেখা")
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsEnabled()
        composeRule.onNodeWithTag("concept_ed_heading_bottom").performClick()
        composeRule.waitUntil(10_000) { fieldCount() == 2 }
        composeRule.onAllNodes(hasSetTextAction())[1].performTextInput("প্রথম হেডিং")
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").performClick()
        waitForSave()
        assertEquals(0, backs.get())
        val stored = type.load("s-st")
        assertNotNull(stored)
        assertEquals(
            listOf(ConceptPartKind.TEXT to "প্রথম লেখা", ConceptPartKind.HEADING to "প্রথম হেডিং"),
            stored!!.parts.map { it.kind to it.text },
        )
        // The save removed the draft.
        assertNull(typeDrafts.load("s-st"))
    }

    @Test
    fun theTopRightHeadingButtonAddsAHeadingBoxToo() {
        show()
        composeRule.onNodeWithTag("concept_ed_heading_top").performClick()
        composeRule.waitUntil(10_000) { fieldCount() == 2 }
        composeRule.onNodeWithText("হেডিং ১").assertIsDisplayed()
        composeRule.onNodeWithText("লেখা ১").assertIsDisplayed()
    }

    @Test
    fun leavingWithoutChangesGoesBackWithoutAsking() {
        show()
        composeRule.onNodeWithContentDescription("বন্ধ করুন").performClick()
        composeRule.waitUntil(10_000) { backs.get() == 1 }
        assertTrue(composeRule.onAllNodesWithTag("concept_ed_discard_confirm").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun leavingWithUnsavedChangesAsksAndDiscardThrowsTheChangesAndTheDraftAway() = runBlocking<Unit> {
        show()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("অসংরক্ষিত লেখা")
        composeRule.waitUntil(10_000) { runBlocking { typeDrafts.load("s-st") } != null }
        composeRule.onNodeWithContentDescription("বন্ধ করুন").performClick()
        composeRule.onNodeWithText("পরিবর্তন সংরক্ষিত হয়নি").assertIsDisplayed()
        // "Keep editing": the dialog closes, the editor stays, nothing is left.
        composeRule.onNodeWithTag("concept_ed_discard_cancel").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_ed_discard_confirm").fetchSemanticsNodes().isEmpty() }
        assertEquals(0, backs.get())
        // Close again and discard.
        composeRule.onNodeWithContentDescription("বন্ধ করুন").performClick()
        composeRule.onNodeWithTag("concept_ed_discard_confirm").performClick()
        composeRule.waitUntil(10_000) { backs.get() == 1 }
        composeRule.waitUntil(10_000) { runBlocking { typeDrafts.load("s-st") } == null }
        assertNull(type.load("s-st"))
        assertEquals(0, saves.get())
    }

    @Test
    fun theEyeShowsWhatWouldBeSaved() {
        show()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("প্রিভিউর লেখা")
        assertTrue(composeRule.onAllNodesWithTag("concept_ed_preview").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("concept_ed_eye").performClick()
        composeRule.onNodeWithTag("concept_ed_preview").assertIsDisplayed()
        // The preview is its own full-screen window; its back arrow returns to the editor.
        composeRule.onNodeWithTag("concept_ed_preview_part_0").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("পিছনে").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_ed_preview").fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theFormulaBarIsFullModeAndForBodyTextOnly() {
        show()
        val bar = "LaTeX টুলবার খুলুন"
        assertEquals(0, composeRule.onAllNodesWithContentDescription(bar).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Full Editor").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithContentDescription(bar).fetchSemanticsNodes().size == 1 }
        // A heading box has no formula bar, so the count stays at one.
        composeRule.onNodeWithTag("concept_ed_heading_bottom").performClick()
        composeRule.waitUntil(10_000) { fieldCount() == 2 }
        assertEquals(1, composeRule.onAllNodesWithContentDescription(bar).fetchSemanticsNodes().size)
        composeRule.onNodeWithText("Minimum").performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithContentDescription(bar).fetchSemanticsNodes().isEmpty() }
    }

    @Test
    fun theCornerCrossAppearsWithMoreThanOneBoxAndRemovesThatBox() {
        show()
        assertTrue(composeRule.onAllNodesWithTag("concept_ed_remove_0").fetchSemanticsNodes().isEmpty())
        composeRule.onNodeWithTag("concept_ed_add_text").performClick()
        composeRule.waitUntil(10_000) { fieldCount() == 2 }
        composeRule.onNodeWithTag("concept_ed_remove_0").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_ed_remove_1").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_ed_remove_0").performClick()
        composeRule.waitUntil(10_000) { fieldCount() == 1 }
        assertTrue(composeRule.onAllNodesWithTag("concept_ed_remove_0").fetchSemanticsNodes().isEmpty())
    }

    @Test
    fun thePictureButtonsAreGreyWithoutAPictureStore() {
        show()
        composeRule.onNodeWithTag("concept_ed_image_top").assertIsNotEnabled()
        composeRule.onNodeWithTag("concept_ed_image_bottom").assertIsNotEnabled()
    }

    @Test
    fun aStoredConceptOpensFilledAndEditingKeepsItsPartIds() = runBlocking<Unit> {
        assertTrue(
            type.save(
                "s-st",
                listOf(ConceptPart(ConceptPartKind.HEADING, "পুরোনো হেডিং"), ConceptPart(ConceptPartKind.TEXT, "পুরোনো লেখা")),
                null,
            ) is ConceptSaveResult.Saved,
        )
        val idsBefore = type.load("s-st")!!.parts.map { it.id }
        show()
        composeRule.onNodeWithText("পুরোনো হেডিং").assertIsDisplayed()
        composeRule.onNodeWithText("পুরোনো লেখা").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsNotEnabled()
        composeRule.onAllNodes(hasSetTextAction())[1].performTextReplacement("নতুন লেখা")
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsEnabled().performClick()
        waitForSave()
        val after = type.load("s-st")!!
        assertEquals(idsBefore, after.parts.map { it.id })
        assertEquals(listOf("পুরোনো হেডিং", "নতুন লেখা"), after.parts.map { it.text })
    }

    @Test
    fun anUnsavedDraftComesBackWithANotice() = runBlocking<Unit> {
        val draft = ConceptEditorDraft(
            "s-st", null, EditorMode.MINIMUM,
            listOf(ConceptEditorPart("a", ConceptPartKind.TEXT, "ড্রাফটের লেখা")),
            null,
        )
        typeDrafts.save("s-st", ConceptEditorDraftCodec.encode(draft))
        show()
        composeRule.onNodeWithText("ড্রাফটের লেখা").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_ed_notice_restored").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsEnabled()
    }

    @Test
    fun anEmptySaveShowsTheMessageAndKeepsTheEditorOpen() = runBlocking<Unit> {
        assertTrue(type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "আছে")), null) is ConceptSaveResult.Saved)
        show()
        composeRule.onAllNodes(hasSetTextAction())[0].performTextReplacement("")
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").assertIsEnabled().performClick()
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_ed_error").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_ed_error").assertIsDisplayed()
        assertEquals(0, saves.get())
        assertEquals("আছে", type.load("s-st")!!.parts.single().text)
    }

    @Test
    fun theChapterEditorSavesOnlyTheChapterConcept() = runBlocking<Unit> {
        show(repository = chapter, drafts = chapterDrafts)
        composeRule.onAllNodes(hasSetTextAction())[0].performTextInput("অধ্যায়ের কনসেপ্ট")
        composeRule.onNodeWithContentDescription("সংরক্ষণ করুন").performClick()
        waitForSave()
        assertEquals("অধ্যায়ের কনসেপ্ট", chapter.load("s-st")!!.parts.single().text)
        assertNull(type.load("s-st"))
    }

    @Test
    fun aMissingCardShowsTheMessageAndNoEditor() {
        lateinit var viewModel: ConceptEditorViewModel
        composeRule.runOnUiThread {
            viewModel = ConceptEditorViewModel(type, typeDrafts, "s-gone", scope, draftDelayMs = 20L, uiScope = uiScope)
        }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptEditorScreen(viewModel = viewModel, onBack = { backs.incrementAndGet() }, onSaved = { saves.incrementAndGet() })
            }
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag("concept_ed_card_missing").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithTag("concept_ed_card_missing").assertIsDisplayed()
        assertEquals(0, fieldCount())
    }

    @Test
    fun aNewCategoryIsMadeChosenAndSavedWithTheConcept() {
        val viewModel = show()
        composeRule.onNodeWithTag("concept_ed_category").performClick()
        composeRule.onNodeWithTag("concept_cat_new").performClick()
        composeRule.onNodeWithTag("concept_cat_name").performTextInput("কঠিন")
        composeRule.onNodeWithTag("concept_cat_color_2").performClick()
        composeRule.onNodeWithTag("concept_cat_ok").performClick()
        composeRule.waitUntil(10_000) { viewModel.currentCategory?.name == "কঠিন" }
        assertEquals("#C62828", viewModel.currentCategory?.color)
        assertEquals(viewModel.currentCategory?.id, viewModel.editor?.categoryId)
    }

    @Test
    fun aRepeatedCategoryNameIsRefusedAndNoneClearsTheChoice() = runBlocking<Unit> {
        type.addCategory("সহজ", "#2E7D32")
        val viewModel = show()
        assertTrue(viewModel.createCategory("সহজ", "#1565C0") != null)
        assertEquals(1, type.allCategories().size)
        val id = type.allCategories().single().id
        composeRule.onNodeWithTag("concept_ed_category").performClick()
        composeRule.onNodeWithTag("concept_cat_$id").performClick()
        composeRule.waitUntil(10_000) { viewModel.editor?.categoryId == id }
        composeRule.onNodeWithTag("concept_ed_category").performClick()
        composeRule.onNodeWithTag("concept_cat_none").performClick()
        composeRule.waitUntil(10_000) { viewModel.editor?.categoryId == null }
    }
}
