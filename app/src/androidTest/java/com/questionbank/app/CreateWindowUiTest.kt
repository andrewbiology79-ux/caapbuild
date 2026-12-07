package com.questionbank.app

import androidx.compose.foundation.layout.Column
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertCountEquals
import androidx.compose.ui.test.assertDoesNotExist
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.assertExists
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performLongClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateCategoryChip
import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperHistoryMap
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.ui.paper.CreatePaperCard
import com.questionbank.app.ui.paper.CreateEmptyState
import com.questionbank.app.ui.paper.CreateHeaderSearchButton
import com.questionbank.app.ui.paper.CreatePasteBanner
import com.questionbank.app.ui.paper.CreateCategoryChips
import com.questionbank.app.ui.paper.CreateSearchField
import com.questionbank.app.ui.paper.CreateSelectedQuestionsBanner
import com.questionbank.app.ui.paper.CreateSelectionActionBar
import com.questionbank.app.ui.paper.NewPaperFormDialog
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Instrumented Compose smoke tests for the redesigned Create components and form. */
@RunWith(AndroidJUnit4::class)
class CreateWindowUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun paperCardRendersRealMetadataAndSelectionActionsRemainAvailable() {
        val actions = mutableSetOf<String>()
        var opened = false
        var enteredSelection = false
        val paper = PaperCardSummary(
            paperId = "paper-1",
            categoryId = "category-1",
            shortName = "মডেল টেস্ট ১",
            title = "পদার্থবিজ্ঞান ১ম পত্র",
            subjectLine = "বিষয়: পদার্থবিজ্ঞান",
            totalMarks = 50.0,
            questionCount = 5,
            createdAt = 1_786_000_000_000L,
        )
        composeRule.setContent {
            MaterialTheme {
                Column {
                    CreatePaperCard(
                        paper = paper,
                        selecting = false,
                        selected = false,
                        onClick = { opened = true },
                        onLongClick = { enteredSelection = true },
                    )
                    CreateSelectionActionBar(
                        hasSelection = true,
                        onCategory = { actions += "category" },
                        onCopy = { actions += "copy" },
                        onCut = { actions += "cut" },
                        onPdf = { actions += "pdf" },
                        onDelete = { actions += "delete" },
                    )
                }
            }
        }

        composeRule.onNodeWithText("পদার্থবিজ্ঞান ১ম পত্র").assertExists().performClick()
        composeRule.onNodeWithText("পূর্ণমান: ৫০  ·  প্রশ্ন: ৫টি", useUnmergedTree = true).assertExists()
        listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট").forEach { label ->
            composeRule.onNodeWithContentDescription(label).assertIsDisplayed().performClick()
        }
        composeRule.runOnIdle {
            assertTrue(opened)
            assertTrue(actions == setOf("category", "copy", "cut", "pdf", "delete"))
        }
        composeRule.onNodeWithText("পদার্থবিজ্ঞান ১ম পত্র").performLongClick()
        composeRule.runOnIdle { assertTrue(enteredSelection) }
    }

    @Test
    fun searchClearAndCategoryChipSelectionWork() {
        var query by mutableStateOf("বাংলা")
        var selected by mutableStateOf<String?>(null)
        composeRule.setContent {
            MaterialTheme {
                Column {
                    CreateSearchField(value = query, onValueChange = { query = it })
                    CreateCategoryChips(
                        chips = listOf(
                            CreateCategoryChip(null, "সব", 8),
                            CreateCategoryChip("category-1", "মডেল টেস্ট", 2),
                        ),
                        selectedCategoryId = selected,
                        onSelect = { selected = it },
                    )
                }
            }
        }

        composeRule.onNodeWithContentDescription("সার্চ মুছুন").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("সার্চ মুছুন").assertDoesNotExist()
        composeRule.onNodeWithText("মডেল টেস্ট (২)").performClick()
        composeRule.runOnIdle {
            assertTrue(query.isEmpty())
            assertTrue(selected == "category-1")
        }
    }

    @Test
    fun clipboardBannerExplainsDestinationAndRunsActions() {
        var pasted = false
        var cleared = false
        composeRule.setContent {
            MaterialTheme {
                CreatePasteBanner(
                    text = "কপি মোড · ২টি প্রশ্নপত্র",
                    destination = "গন্তব্য: মডেল টেস্ট",
                    canPaste = true,
                    onPaste = { pasted = true },
                    onClear = { cleared = true },
                )
            }
        }
        composeRule.onNodeWithText("কপি মোড · ২টি প্রশ্নপত্র").assertExists()
        composeRule.onNodeWithText("গন্তব্য: মডেল টেস্ট").assertExists()
        composeRule.onNodeWithText("পেস্ট").performClick()
        composeRule.onNodeWithContentDescription("ক্লিপবোর্ড খালি করুন").performClick()
        composeRule.runOnIdle {
            assertTrue(pasted)
            assertTrue(cleared)
        }
    }

    @Test
    fun selectionActionsAreDisabledWithoutSelectedPapers() {
        composeRule.setContent {
            MaterialTheme {
                CreateSelectionActionBar(
                    hasSelection = false,
                    onCategory = {},
                    onCopy = {},
                    onCut = {},
                    onPdf = {},
                    onDelete = {},
                )
            }
        }
        listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট").forEach { label ->
            composeRule.onNodeWithContentDescription(label).assertIsNotEnabled()
        }
    }


    @Test
    fun emptyPaperStateOffersCreateAction() {
        var createRequested = false
        composeRule.setContent {
            MaterialTheme {
                CreateEmptyState(
                    title = "এখনো কোনো প্রশ্নপত্র নেই",
                    description = "এখানে তৈরি করা প্রশ্নপত্রগুলো দেখা যাবে।",
                    actionLabel = "নতুন প্রশ্নপত্র",
                    onAction = { createRequested = true },
                )
            }
        }
        composeRule.onNodeWithText("এখনো কোনো প্রশ্নপত্র নেই").assertIsDisplayed()
        composeRule.onNodeWithText("নতুন প্রশ্নপত্র").performClick()
        composeRule.runOnIdle { assertTrue(createRequested) }
    }

    @Test
    fun selectedQuestionBannerShowsContextualActions() {
        var created = false
        var deselected = false
        composeRule.setContent {
            MaterialTheme {
                CreateSelectedQuestionsBanner(
                    count = 3,
                    totalMarks = 15.0,
                    onGoToCollection = {},
                    onCreate = { created = true },
                    onDeselectAll = { deselected = true },
                )
            }
        }
        composeRule.onNodeWithText("৩ টি প্রশ্ন নির্বাচিত আছে").assertExists()
        composeRule.onNodeWithText("মোট মান: ১৫").assertExists()
        composeRule.onNodeWithText("নির্বাচিত প্রশ্ন দিয়ে তৈরি করুন").performClick()
        composeRule.onNodeWithText("নির্বাচন বাতিল").performClick()
        composeRule.runOnIdle {
            assertTrue(created)
            assertTrue(deselected)
        }
    }

    @Test
    fun newPaperFormShowsTheSixFieldSectionsAndValidatesRequiredFields() {
        var saved: NewPaperRequest? = null
        val history: NewPaperHistoryMap = NewPaperField.values().associateWith { emptyList<String>() }
        composeRule.setContent {
            MaterialTheme {
                NewPaperFormDialog(
                    questionCount = 2,
                    totalMarks = 10.0,
                    history = history,
                    onRemoveHistory = { _, _ -> },
                    categories = listOf(CreateCategory("category-1", "মডেল টেস্ট", false)),
                    initialCategoryId = null,
                    defaultTitle = "",
                    defaultNote = "",
                    saving = false,
                    addingCategorySaving = false,
                    onDismiss = {},
                    onSave = { request, _ -> saved = request },
                    onAddCategory = { _, done -> done("category-1") },
                )
            }
        }

        composeRule.onNodeWithText("নতুন প্রশ্নপত্র").assertExists()
        composeRule.onNodeWithText("প্রাথমিক তথ্য").assertExists()
        composeRule.onNodeWithText("পরীক্ষার বিবরণ").assertExists()
        composeRule.onNodeWithText("প্রশ্নপত্রের শিরোনাম *").assertExists()
        composeRule.onNodeWithText("ক্যাটাগরি *").assertExists()
        composeRule.onNodeWithText("বিষয় লাইন (প্রশ্নপত্রের ওপরে)").assertExists()
        composeRule.onNodeWithText("দ্রষ্টব্য (প্রশ্নপত্রের হেডারের নিচে)").assertExists()
        composeRule.onNodeWithText("সময়").assertExists()
        composeRule.onNodeWithText("পূর্ণমান").assertExists()
        composeRule.onNodeWithText("২ টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে").assertExists()

        composeRule.onNodeWithText("প্রশ্নপত্র তৈরি করুন").performClick()
        composeRule.onNodeWithText("প্রশ্নপত্রের শিরোনাম লিখুন").assertExists()
        // the category button shows the same words as its placeholder, so two nodes carry the text: button + error line
        composeRule.onAllNodesWithText("ক্যাটাগরি বাছাই করুন").assertCountEquals(2)
        composeRule.runOnIdle { assertNull(saved) }
    }

    private val noHistory: NewPaperHistoryMap = NewPaperField.values().associateWith { emptyList<String>() }

    private fun setForm(
        history: NewPaperHistoryMap = noHistory,
        saving: Boolean = false,
        initialCategoryId: String? = "category-1",
        onDismiss: () -> Unit = {},
        onRemoveHistory: (NewPaperField, String) -> Unit = { _, _ -> },
        onSave: (NewPaperRequest) -> Unit = {},
    ) {
        composeRule.setContent {
            MaterialTheme {
                NewPaperFormDialog(
                    questionCount = 0,
                    totalMarks = 0.0,
                    history = history,
                    onRemoveHistory = onRemoveHistory,
                    categories = listOf(CreateCategory("category-1", "মডেল টেস্ট", false)),
                    initialCategoryId = initialCategoryId,
                    defaultTitle = "",
                    defaultNote = "",
                    saving = saving,
                    addingCategorySaving = false,
                    onDismiss = onDismiss,
                    onSave = { request, _ -> onSave(request) },
                    onAddCategory = { _, done -> done("category-1") },
                )
            }
        }
    }

    @Test
    fun headerSearchButtonShowsOpenAndClosedLabels() {
        var open by mutableStateOf(false)
        var toggles = 0
        composeRule.setContent {
            MaterialTheme { CreateHeaderSearchButton(open = open, onToggle = { toggles++; open = !open }) }
        }
        composeRule.onNodeWithContentDescription("খুঁজুন").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("সার্চ বন্ধ করুন").assertIsDisplayed().performClick()
        composeRule.onNodeWithContentDescription("খুঁজুন").assertExists()
        composeRule.runOnIdle { assertTrue(toggles == 2) }
    }

    @Test
    fun selectedCardAnnouncesSelectedState() {
        val paper = PaperCardSummary("p", "c", "ক", "নির্বাচিত কার্ড", "", null, 1, 1_786_000_000_000L)
        composeRule.setContent {
            MaterialTheme { CreatePaperCard(paper = paper, selecting = true, selected = true, onClick = {}, onLongClick = {}) }
        }
        composeRule.onNodeWithText("নির্বাচিত কার্ড")
            .assert(SemanticsMatcher.expectValue(SemanticsProperties.StateDescription, "নির্বাচিত"))
    }

    @Test
    fun cancelClosesTheFormWithoutSaving() {
        var dismissed = false
        var saved = false
        setForm(onDismiss = { dismissed = true }, onSave = { saved = true })
        composeRule.onNodeWithText("বাতিল").performClick()
        composeRule.runOnIdle {
            assertTrue(dismissed)
            assertTrue(!saved)
        }
    }

    @Test
    fun validFormSavesCleanedRequestWithMarksAndCategory() {
        var saved: NewPaperRequest? = null
        setForm(onSave = { saved = it })
        composeRule.onNodeWithText("প্রশ্নপত্রের শিরোনাম *").performTextInput("  মডেল টেস্ট ১  ")
        composeRule.onNodeWithText("প্রশ্নপত্র তৈরি করুন").performClick()
        composeRule.runOnIdle {
            val request = saved
            assertTrue(request != null)
            assertTrue(request!!.title == "মডেল টেস্ট ১")
            assertTrue(request.categoryId == "category-1")
            assertTrue(request.totalMarks == 50.0)
        }
    }

    @Test
    fun savingStateDisablesTheCreateButton() {
        var saved = false
        setForm(saving = true, onSave = { saved = true })
        composeRule.onNodeWithText("সংরক্ষণ হচ্ছে…").assertIsNotEnabled()
        composeRule.runOnIdle { assertTrue(!saved) }
    }

    @Test
    fun invalidMarksShowsErrorAndDoesNotSave() {
        var saved = false
        setForm(onSave = { saved = true })
        composeRule.onNodeWithText("প্রশ্নপত্রের শিরোনাম *").performTextInput("শিরোনাম")
        composeRule.onNodeWithText("পূর্ণমান").performTextReplacement("abc")
        composeRule.onNodeWithText("প্রশ্নপত্র তৈরি করুন").performClick()
        composeRule.onNodeWithText("পূর্ণমান একটি সংখ্যা হতে হবে (যেমন ৫০)").assertExists()
        composeRule.runOnIdle { assertTrue(!saved) }
    }

    @Test
    fun historyEntryCanBePickedAndOnlyThatEntryIsRemoved() {
        var removed: Pair<NewPaperField, String>? = null
        val history: NewPaperHistoryMap = noHistory + (NewPaperField.TITLE to listOf("পুরোনো শিরোনাম"))
        setForm(history = history, onRemoveHistory = { field, text -> removed = field to text })
        composeRule.onNodeWithContentDescription("শিরোনামের আগের লেখা").performClick()
        composeRule.onNodeWithText("মুছুন").performClick()
        composeRule.runOnIdle { assertTrue(removed == (NewPaperField.TITLE to "পুরোনো শিরোনাম")) }
    }
}
