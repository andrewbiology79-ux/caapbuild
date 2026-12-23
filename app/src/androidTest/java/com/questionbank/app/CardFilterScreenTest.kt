package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.ui.question.FilterDropdownRow
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.CardFilterRepositoryImpl
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.domain.search.CardFilterRepository
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.ui.question.CardFilterResults
import com.questionbank.app.ui.question.CardFilterViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.FilterPage
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Filter_Tab_Plan F2: the search box filter, the result count, refresh on data change, empty and error states. */
@RunWith(AndroidJUnit4::class)
class CardFilterScreenTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "card_filter_screen_test.db"
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    /** Card contents stand in for the question lists: one card per key of the seed. */
    private fun groups(scope: FilterScope) = flowOf(
        listOf("st" to "child", null to "q").map { (stimulus, id) ->
            SavedGroup(stimulus, "", listOf(SavedSubQuestion(id, CqLabel.entries.first(), 1.0, "${scope.name} $id", "")))
        }
    )

    private fun start(repository: CardFilterRepository): CardFilterViewModel {
        val viewModel = CardFilterViewModel(repository, { scope, _ -> groups(scope) }, textDelayMs = 0L)
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                CardFilterResults(viewModel, emptyList(), emptyList(), emptyList(), null, onDetail = {}, onEdit = {})
            }
        }
        return viewModel
    }

    private fun await(viewModel: CardFilterViewModel, total: Int) {
        composeRule.waitUntil(10_000) { !viewModel.state.loading && viewModel.state.total == total }
    }

    @Test
    fun searchNarrowsAndClearingTheTextBringsAllBack() {
        val viewModel = start(CardFilterRepositoryImpl(db))
        await(viewModel, 4)
        assertEquals(4, viewModel.state.items.size)
        composeRule.runOnIdle { viewModel.setQuery("child") }
        await(viewModel, 2)
        composeRule.runOnIdle { viewModel.setQuery("এমনকিছুনেই") }
        await(viewModel, 0)
        composeRule.onNodeWithText("কোনো প্রশ্ন পাওয়া যায়নি।").assertExists()
        composeRule.runOnIdle { viewModel.setQuery("") }
        await(viewModel, 4)
    }

    @Test
    fun optionsComeFromTheDatabase() = runBlocking {
        val options = CardFilterRepositoryImpl(db).options()
        assertEquals(listOf(FilterScope.TYPE_CQ, FilterScope.CHAPTER_CQ), options.chapters.map { it.ref.scope })
        assertEquals(listOf("t"), options.topics.map { it.id })
        assertTrue(options.years.isEmpty())
    }

    @Test
    fun aDropdownChoiceFiltersAndClearingItBringsAllBack() {
        var filter by mutableStateOf(CardFilter(source = FilterScope.TYPE_CQ,
            subjects = setOf(com.questionbank.app.domain.search.FilterRef(FilterScope.TYPE_CQ, "s"))))
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                FilterDropdownRow(filter, FilterOptions(), emptyList(), emptyList(), emptyList()) { filter = it }
            }
        }
        composeRule.onNodeWithTag("filter_dropdown_ধরন (ক–ঘ)").performScrollTo().performClick()
        composeRule.onNodeWithText("ক").performClick()
        composeRule.runOnIdle { assertEquals(setOf("ক"), filter.labels) }
        composeRule.onNodeWithText("মুছুন").performClick()
        composeRule.runOnIdle { assertEquals(emptySet<String>(), filter.labels) }
    }

    @Test
    fun aDeletedQuestionLeavesTheResult() {
        val viewModel = start(CardFilterRepositoryImpl(db))
        await(viewModel, 4)
        // Through the DAO, as the app deletes, so that Room reports the change.
        runBlocking { assertTrue(ChapterCqRepositoryImpl(db.chapterCqDataDao()).deleteQuestion("q", "c")) }
        await(viewModel, 3)
    }

    @Test
    fun actionsTakeOnlyShownCardsAndReportAFailedSave() {
        val deleted = mutableListOf<String>()
        val viewModel = CardFilterViewModel(
            CardFilterRepositoryImpl(db), { scope, _ -> groups(scope) }, textDelayMs = 0L,
            saveRating = { card, _ -> card.scope == FilterScope.CHAPTER_CQ },
            deleteCards = { _, _, keys -> deleted.addAll(keys) },
        )
        composeRule.setContent {}
        val all = runBlocking { viewModel.matchingRefs()!! }.toSet()
        composeRule.runOnIdle {
            viewModel.update(com.questionbank.app.domain.search.CardFilterRules.withSource(viewModel.filter, FilterScope.CHAPTER_CQ))
        }
        val shown = runBlocking { viewModel.selectedMatching(all)!! }
        assertEquals(2, shown.size)
        var rated: Boolean? = null
        composeRule.runOnIdle { viewModel.rate(shown, 4) { rated = it } }
        composeRule.waitUntil(10_000) { rated != null }
        assertTrue(rated!!)
        composeRule.runOnIdle { viewModel.delete(shown) {} }
        composeRule.waitUntil(10_000) { deleted.size == 2 }
    }

    @Test
    fun aFailedQueryShowsAnErrorWithRetry() {
        val failing = object : CardFilterRepository by CardFilterRepositoryImpl(db) {
            override suspend fun search(filter: CardFilter, offset: Int, limit: Int): FilterPage = error("boom")
        }
        val viewModel = start(failing)
        composeRule.waitUntil(10_000) { viewModel.state.failed }
        composeRule.onNodeWithText("আবার চেষ্টা করুন").assertExists()
    }

    @Test
    fun sheetChipChangesTheSharedFilter() {
        var filter by mutableStateOf(CardFilter(source = FilterScope.TYPE_CQ,
            subjects = setOf(com.questionbank.app.domain.search.FilterRef(FilterScope.TYPE_CQ, "s"))))
        composeRule.setContent {
            com.questionbank.app.ui.question.FilterSheetContent(
                com.questionbank.app.ui.question.filterSections(filter,
                    com.questionbank.app.domain.search.FilterOptions(), emptyList(), emptyList(), emptyList()),
                "results", true, { filter = it }, {}, {},
            )
        }
        composeRule.onNodeWithTag("sheet_প্রশ্নের ধরন_ক").performScrollTo().performClick()
        composeRule.runOnIdle { org.junit.Assert.assertEquals(setOf("ক"), filter.labels) }
    }
}
