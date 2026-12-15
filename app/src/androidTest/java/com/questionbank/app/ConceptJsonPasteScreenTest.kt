package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertTextContains
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptWindowScreen
import com.questionbank.app.ui.concept.ConceptWindowViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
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
 * Step C6-খ: the JSON paste dialog of the concept window, on the real Room database. The card key "s-st" exists in both scopes
 * (ConceptTestSeed), so the tests also show that a paste in one scope never touches the other scope's concepts or categories.
 */
@RunWith(AndroidJUnit4::class)
class ConceptJsonPasteScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "concept_json_paste_screen_test.db"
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

    private fun show(repository: ConceptRepository, groupKey: String = "s-st"): ConceptWindowViewModel {
        lateinit var viewModel: ConceptWindowViewModel
        composeRule.runOnUiThread { viewModel = ConceptWindowViewModel(repository, groupKey) }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptWindowScreen(viewModel = viewModel, onBack = {})
            }
        }
        waitTag("concept_window")
        return viewModel
    }

    private fun waitTag(tag: String) = composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
    private fun waitGone(tag: String) = composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty() }
    private fun isGone(tag: String) = composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isEmpty()

    private fun openDialog() {
        composeRule.onNodeWithTag("concept_json").performClick()
        waitTag("concept_json_dialog")
    }

    private fun typeJson(text: String) {
        composeRule.onNodeWithTag("concept_json_input").performTextInput(text)
    }

    private fun json(category: String? = null): String = buildString {
        append("{")
        if (category != null) append("\"category\": \"$category\", ")
        append("\"parts\": [{\"heading\": \"মূল সূত্র\"}, {\"text\": \"প্রথম লাইন\"}]}")
    }

    private fun stored(repository: ConceptRepository, groupKey: String = "s-st") = runBlocking { repository.load(groupKey) }

    @Test
    fun theJsonButtonOpensTheDialogWithTheExampleAndAnAddButtonThatWaitsForAPaste() {
        show(type)
        openDialog()
        composeRule.onNodeWithTag("concept_json_example").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_json_input").assertIsDisplayed()
        composeRule.onNodeWithTag("concept_json_confirm").assertIsNotEnabled()
        composeRule.onNodeWithTag("concept_json_cancel").performClick()
        waitGone("concept_json_dialog")
        assertNull(stored(type))
    }

    @Test
    fun aFaultyPasteShowsAClearBengaliMessageAndWritesNothing() {
        show(type)
        openDialog()
        typeJson("{ \"parts\": [ { \"text\": ")
        waitTag("concept_json_error")
        composeRule.onNodeWithTag("concept_json_confirm").assertIsNotEnabled()
        assertNull(stored(type))
    }

    @Test
    fun aPictureInTheJsonIsRefusedWithTheSentenceThatSaysToUseTheEditor() {
        show(type)
        openDialog()
        typeJson("{\"parts\": [{\"text\": \"আছে\"}, {\"image\": \"a.png\"}]}")
        waitTag("concept_json_error")
        composeRule.onNodeWithTag("concept_json_error").assertTextContains("ছবি JSON দিয়ে আসে না", substring = true)
        composeRule.onNodeWithTag("concept_json_confirm").assertIsNotEnabled()
        assertNull(stored(type))
    }

    @Test
    fun aCleanPasteWithoutACategoryAddsTheConceptAndTheWindowShowsItAtOnce() {
        show(type)
        openDialog()
        typeJson(json())
        waitTag("concept_json_counts")
        composeRule.onNodeWithTag("concept_json_counts").assertTextContains("১টি হেডিং, ১টি লেখা", substring = true)
        assertTrue("no category named: no choice is asked", isGone("concept_json_choice_create"))
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("প্রথম লাইন", substring = true).fetchSemanticsNodes().isNotEmpty() }
        val concept = stored(type)
        assertNotNull(concept)
        assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT), concept!!.parts.map { it.kind })
        assertEquals(listOf("মূল সূত্র", "প্রথম লাইন"), concept.parts.map { it.text })
        assertNull(concept.categoryId)
        composeRule.onNodeWithTag("concept_edit").assertIsDisplayed()
    }

    @Test
    fun anExistingCategoryNameIsUsedWithoutAskingAnything() {
        val kothin = (runBlocking { type.addCategory("কঠিন", "#C62828") } as ConceptCategoryResult.Done).category
        show(type)
        openDialog()
        typeJson(json("কঠিন"))
        waitTag("concept_json_category")
        composeRule.onNodeWithTag("concept_json_category").assertTextContains("কঠিন", substring = true)
        assertTrue(isGone("concept_json_choice_create"))
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        assertEquals(kothin.id, stored(type)?.categoryId)
        assertEquals(1, runBlocking { type.allCategories() }.size)
    }

    @Test
    fun aMissingCategoryAsksAndCreateMakesItWithTheFirstFreeColour() {
        show(type)
        openDialog()
        typeJson(json("নতুন"))
        waitTag("concept_json_choice_create")
        composeRule.onNodeWithTag("concept_json_choice_without").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithTag("concept_json_confirm").assertIsNotEnabled()
        assertEquals("nothing is created before the person chooses", 0, runBlocking { type.allCategories() }.size)
        composeRule.onNodeWithTag("concept_json_choice_create").performScrollTo().performClick()
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        val categories = runBlocking { type.allCategories() }
        assertEquals(listOf("নতুন"), categories.map { it.name })
        assertEquals(ConceptPalette.colors.first(), categories.single().color)
        assertEquals(categories.single().id, stored(type)?.categoryId)
    }

    @Test
    fun aMissingCategoryAnsweredWithoutKeepsTheConceptWithoutACategoryAndCreatesNone() {
        show(type)
        openDialog()
        typeJson(json("নতুন"))
        waitTag("concept_json_choice_without")
        composeRule.onNodeWithTag("concept_json_choice_without").performScrollTo().performClick()
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        assertNull(stored(type)?.categoryId)
        assertNotNull(stored(type))
        assertTrue(runBlocking { type.allCategories() }.isEmpty())
    }

    @Test
    fun anArchivedCategoryIsNeverReusedAndTheConceptGoesWithoutAfterOneTap() {
        val old = (runBlocking { type.addCategory("পুরোনো", "#1565C0") } as ConceptCategoryResult.Done).category
        assertTrue(runBlocking { type.setCategoryArchived(old.id, true) })
        show(type)
        openDialog()
        typeJson(json("পুরোনো"))
        waitTag("concept_json_category")
        composeRule.onNodeWithTag("concept_json_category").assertTextContains("আর্কাইভ", substring = true)
        assertTrue("only one answer is possible, so none is asked", isGone("concept_json_choice_create"))
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        assertNull(stored(type)?.categoryId)
        assertNotNull(stored(type))
        assertEquals("no second category with the archived name", 1, runBlocking { type.allCategories() }.size)
    }

    @Test
    fun aCardThatAlreadyHasAConceptAsksBeforeReplacingAndCancelChangesNothing() {
        assertTrue(runBlocking { type.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "পুরোনো লেখা")), null) } is ConceptSaveResult.Saved)
        show(type)
        openDialog()
        typeJson(json())
        waitTag("concept_json_counts")
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitTag("concept_json_replace_confirm")
        // Cancel: the old concept stays, the dialog and the pasted text stay too.
        composeRule.onNodeWithTag("concept_json_replace_cancel").performClick()
        waitGone("concept_json_replace_confirm")
        assertEquals(listOf("পুরোনো লেখা"), stored(type)?.parts?.map { it.text })
        composeRule.onNodeWithTag("concept_json_dialog").assertIsDisplayed()
        // Confirm: the paste replaces the old concept.
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitTag("concept_json_replace_confirm")
        composeRule.onNodeWithTag("concept_json_replace_confirm").performClick()
        waitGone("concept_json_dialog")
        assertEquals(listOf("মূল সূত্র", "প্রথম লাইন"), stored(type)?.parts?.map { it.text })
    }

    @Test
    fun aCardThatIsGoneWritesNothingAndMakesNoCategory() {
        show(type, groupKey = "s-gone")
        openDialog()
        typeJson(json("নতুন"))
        waitTag("concept_json_choice_create")
        composeRule.onNodeWithTag("concept_json_choice_create").performScrollTo().performClick()
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitTag("concept_json_problem")
        composeRule.onNodeWithTag("concept_json_problem").assertTextContains("কার্ডটি আর পাওয়া যাচ্ছে না", substring = true)
        composeRule.onNodeWithTag("concept_json_dialog").assertIsDisplayed()
        assertNull(stored(type, "s-gone"))
        assertTrue(runBlocking { type.allCategories() }.isEmpty())
    }

    @Test
    fun aTypePasteNeverTouchesTheChapterScopeAndTheChapterPasteNeverTouchesType() {
        show(type)
        openDialog()
        typeJson(json("নতুন"))
        waitTag("concept_json_choice_create")
        composeRule.onNodeWithTag("concept_json_choice_create").performScrollTo().performClick()
        composeRule.onNodeWithTag("concept_json_confirm").performClick()
        waitGone("concept_json_dialog")
        assertNotNull(stored(type))
        assertEquals(1, runBlocking { type.allCategories() }.size)
        assertNull("same card key, other scope", stored(chapter))
        assertTrue(runBlocking { chapter.allCategories() }.isEmpty())
    }

    @Test
    fun theChapterWindowPastesIntoTheChapterScopeOnlyAndFindsItsOwnCategories() {
        val chapterCategory = (runBlocking { chapter.addCategory("কঠিন", "#C62828") } as ConceptCategoryResult.Done).category
        show(chapter)
        openDialog()
        typeJson(json("কঠিন"))
        waitTag("concept_json_category")
        composeRule.onNodeWithTag("concept_json_confirm").assertIsEnabled().performClick()
        waitGone("concept_json_dialog")
        assertEquals(chapterCategory.id, stored(chapter)?.categoryId)
        assertNull("same card key, other scope", stored(type))
        assertTrue(runBlocking { type.allCategories() }.isEmpty())
    }

    @Test
    fun aCategoryOfTheOtherScopeIsNotFoundByName() {
        assertTrue(runBlocking { chapter.addCategory("কঠিন", "#C62828") } is ConceptCategoryResult.Done)
        show(type)
        openDialog()
        typeJson(json("কঠিন"))
        // The Type CQ scope has no such category, so the person is asked, as for any missing name.
        waitTag("concept_json_choice_create")
        composeRule.onNodeWithTag("concept_json_confirm").assertIsNotEnabled()
    }
}
