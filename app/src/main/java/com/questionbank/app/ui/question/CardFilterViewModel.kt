package com.questionbank.app.ui.question

import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRepository
import com.questionbank.app.domain.search.CardFilterRules
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.domain.search.FilterPage
import com.questionbank.app.domain.search.FilterScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** One result of the Filter tab: where the card lives and what it holds. */
data class FilterResultItem(val card: FilterCard, val group: SavedGroup)

data class CardFilterUiState(
    val loading: Boolean = true,
    val items: List<FilterResultItem> = emptyList(),
    /** All matches, not only the loaded ones. */
    val total: Int = 0,
    val hasMore: Boolean = false,
    val failed: Boolean = false,
)

/**
 * Filter tab (plan F2). The result follows the filter and the database: an edit, delete or import runs the query again.
 * The card contents come from the same per-topic / per-chapter flows as the question lists.
 */
class CardFilterViewModel(
    private val repository: CardFilterRepository,
    private val observeGroups: (FilterScope, String) -> Flow<List<SavedGroup>>,
    private val saveCategories: suspend (FilterCard, SavedGroup, List<String>) -> Boolean = { _, _, _ -> false },
    private val textDelayMs: Long = 300L,
    private val saveRating: suspend (FilterCard, Int) -> Boolean = { _, _ -> false },
    private val deleteCards: suspend (FilterScope, String, List<String>) -> Boolean = { _, _, _ -> false },
) : ViewModel() {
    private data class Request(val filter: CardFilter, val limit: Int, val attempt: Int)

    var filter by mutableStateOf(CardFilter())
        private set
    var state by mutableStateOf(CardFilterUiState())
        private set

    /** The choices of the dropdowns that come from the database. */
    var options by mutableStateOf(FilterOptions())
        private set

    /** Grows with every filter change, so the screen knows when to go back to the top. */
    var generation by mutableStateOf(0)
        private set

    private val requests = MutableStateFlow(Request(CardFilter(), CardFilterRepository.PAGE_SIZE, 0))

    init {
        viewModelScope.launch {
            repository.changes().collectLatest {
                try {
                    val loaded = repository.options()
                    options = loaded
                    // A deleted chapter, topic or year must not stay as a filter nobody can see.
                    update(CardFilterRules.reconcile(filter, loaded))
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    // The old choices stay; the result area reports database errors.
                }
            }
        }
        viewModelScope.launch {
            var ranQuery = ""
            requests.collectLatest { request ->
                if (request.filter.query != ranQuery) delay(textDelayMs)
                ranQuery = request.filter.query
                try {
                    repository.changes().collectLatest {
                        val page = repository.search(request.filter, 0, request.limit)
                        contents(page).collect { items ->
                            state = CardFilterUiState(
                                loading = false, items = items, total = page.total, hasMore = request.limit < page.total,
                            )
                        }
                    }
                } catch (cancelled: CancellationException) {
                    throw cancelled
                } catch (_: Exception) {
                    state = CardFilterUiState(loading = false, failed = true)
                }
            }
        }
    }

    private fun contents(page: FilterPage): Flow<List<FilterResultItem>> {
        if (page.cards.isEmpty()) return flowOf(emptyList())
        val containers = page.cards.map { it.scope to it.containerId }.distinct()
        return combine(containers.map { (scope, id) -> observeGroups(scope, id) }) { lists ->
            val byContainer = containers.indices.associate { i ->
                containers[i] to lists[i].associateBy { QuestionGroupKey.of(it) }
            }
            page.cards.mapNotNull { card ->
                byContainer[card.scope to card.containerId]?.get(card.groupKey)?.let { FilterResultItem(card, it) }
            }
        }
    }

    fun update(next: CardFilter) {
        if (next == filter) return
        filter = next
        generation++
        state = state.copy(loading = true, failed = false)
        requests.value = Request(next, CardFilterRepository.PAGE_SIZE, requests.value.attempt)
    }

    /** Every match of the current filter, not only the loaded cards. Null when the database read fails. */
    suspend fun matchingRefs(): List<SelectedQuestionRef>? = try {
        repository.search(filter, 0, Int.MAX_VALUE).cards.map { it.selectionRef() }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** The selected cards that match the current filter; actions never touch a card the filter hides. Null on a read error. */
    suspend fun selectedMatching(selected: Set<SelectedQuestionRef>): List<FilterCard>? = try {
        repository.search(filter, 0, Int.MAX_VALUE).cards.filter { it.selectionRef() in selected }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (_: Exception) {
        null
    }

    /** Sets the rating of every card; [onResult] is false when any save failed. */
    fun rate(cards: List<FilterCard>, rating: Int, onResult: (Boolean) -> Unit) = write(onResult) {
        cards.map { saveRating(it, rating) }.all { it }
    }

    /** Deletes the cards, one call per topic / chapter; [onResult] is false when any call failed. */
    fun delete(cards: List<FilterCard>, onResult: (Boolean) -> Unit) = write(onResult) {
        cards.groupBy { it.scope to it.containerId }
            .map { (place, list) -> deleteCards(place.first, place.second, list.map { it.groupKey }) }
            .all { it }
    }

    private fun write(onResult: (Boolean) -> Unit, block: suspend () -> Boolean) {
        viewModelScope.launch {
            val done = try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onResult(done)
        }
    }

    /** A card menu write; it runs here so leaving the tab does not stop a paste half way. */
    fun launchWrite(block: suspend () -> Unit) {
        viewModelScope.launch { block() }
    }

    fun setQuery(query: String) = update(filter.copy(query = query))

    fun clearFilters() = update(CardFilterRules.cleared(filter))

    fun loadMore() {
        if (state.loading || !state.hasMore) return
        state = state.copy(loading = true)
        requests.value = requests.value.copy(limit = requests.value.limit + CardFilterRepository.PAGE_SIZE)
    }

    fun retry() {
        state = state.copy(loading = true, failed = false)
        requests.value = requests.value.copy(attempt = requests.value.attempt + 1)
    }

    fun setCategories(item: FilterResultItem, categoryIds: List<String>, onResult: (Boolean) -> Unit) {
        viewModelScope.launch {
            val saved = try {
                saveCategories(item.card, item.group, categoryIds)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            onResult(saved)
        }
    }

    companion object {
        fun factory(create: () -> CardFilterViewModel) = viewModelFactory { initializer { create() } }
    }
}

internal fun FilterCard.selectionRef() = SelectedQuestionRef(
    if (scope == FilterScope.TYPE_CQ) SelectedQuestions.SCOPE_TYPE_CQ else SelectedQuestions.SCOPE_CHAPTER_CQ,
    groupKey,
)
