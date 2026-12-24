package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.CardFilterRepositoryImpl
import com.questionbank.app.data.repository.SelectedQuestionStore
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.TypeCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.data.repository.cq.TypeCqQuestionStoreAdapter
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRules
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.ui.question.CardFilterViewModel
import com.questionbank.app.ui.question.selectionRef
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Filter_Tab_Plan F5: selection, rating and delete against the real stores of both scopes. */
@RunWith(AndroidJUnit4::class)
class CardFilterActionsTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "card_filter_actions_test.db"
    private lateinit var db: QuestionBankDatabase
    private val appScope = CoroutineScope(SupervisorJob() + Dispatchers.IO)

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        seedConceptCards(db) // per scope: card s-st and card q-q
    }

    @After
    fun tearDown() {
        appScope.cancel()
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun viewModel(): CardFilterViewModel {
        val type = TypeCqQuestionStoreAdapter(
            TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao()),
            TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao()) {},
        )
        val chapter = ChapterCqQuestionStoreImpl(db.chapterCqDataDao(), db.sharedDataDao(), ftsMatch = { _, _ -> emptyList() })
        val model = CardFilterViewModel(
            CardFilterRepositoryImpl(db),
            { scope, id -> if (scope == FilterScope.TYPE_CQ) type.observeGroups(id) else chapter.observeGroups(id) },
            textDelayMs = 0L,
            saveRating = { card, rating ->
                val store = if (card.scope == FilterScope.TYPE_CQ) type else chapter
                val key = card.groupKey
                store.setCardRating(
                    card.containerId,
                    key.removePrefix("s-").takeIf { key.startsWith("s-") },
                    key.removePrefix("q-").takeIf { key.startsWith("q-") },
                    rating,
                )
            },
            deleteCards = { scope, id, keys ->
                if (scope == FilterScope.TYPE_CQ) type.deleteGroups(id, keys) else chapter.deleteGroups(id, keys)
            },
        )
        composeRule.setContent {}
        return model
    }

    private fun matching(filter: CardFilter): List<FilterCard> =
        runBlocking { CardFilterRepositoryImpl(db).search(filter).cards }

    private fun run(action: ((Boolean) -> Unit) -> Unit) {
        var result: Boolean? = null
        composeRule.runOnIdle { action { result = it } }
        composeRule.waitUntil(10_000) { result != null }
        assertEquals(true, result)
    }

    @Test
    fun aNewRatingIsSavedInBothScopes() {
        val model = viewModel()
        val cards = matching(CardFilter())
        assertEquals(4, cards.size)
        run { done -> model.rate(cards, 4, done) }
        assertEquals(4, matching(CardFilter(ratings = setOf(4))).size)
    }

    @Test
    fun deleteRemovesShownCardsAndKeepsTheHiddenSelection() {
        val model = viewModel()
        val selection = SelectedQuestionStore(db.sharedDataDao(), appScope)
        val all = matching(CardFilter())
        selection.setAll(all.map { it.selectionRef() }, true)
        composeRule.runOnIdle { model.update(CardFilterRules.withSource(model.filter, FilterScope.TYPE_CQ)) }
        val shown = runBlocking { model.selectedMatching(selection.items.value.toSet())!! }
        assertEquals(2, shown.size)

        run { done -> model.delete(shown, done) }
        runBlocking { selection.pruneMissing() }

        val left = matching(CardFilter())
        assertEquals(listOf(FilterScope.CHAPTER_CQ, FilterScope.CHAPTER_CQ), left.map { it.scope })
        assertEquals(left.map { it.selectionRef() }.toSet(), selection.items.value.toSet())
    }

    @Test
    fun deleteWorksForChapterCards() {
        val model = viewModel()
        val chapterCards = matching(CardFilter(source = FilterScope.CHAPTER_CQ))
        run { done -> model.delete(chapterCards, done) }
        assertEquals(listOf(FilterScope.TYPE_CQ, FilterScope.TYPE_CQ), matching(CardFilter()).map { it.scope })
    }
}
