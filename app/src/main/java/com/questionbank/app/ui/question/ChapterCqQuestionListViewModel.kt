package com.questionbank.app.ui.question

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.snapshotFlow
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import androidx.lifecycle.viewModelScope
import com.questionbank.app.domain.cq.CqQuestionSearchStore
import com.questionbank.app.domain.cq.CqQuestionClipboardStore
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.cq.CqStimulusCategoryStore
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqCrumb
import com.questionbank.app.domain.cq.CqHierarchySource
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.CardSort
import com.questionbank.app.domain.question.CardSortRules
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Chapter CQ list state uses only the CQ-neutral store port; no Type CQ DAO/entity enters this ViewModel. */
class ChapterCqQuestionListViewModel(
    val chapterId: String,
    private val store: CqQuestionSearchStore,
    private val categoryStore: CqStimulusCategoryStore,
    private val clipboardStore: CqQuestionClipboardStore,
    hierarchySource: CqHierarchySource,
    private val sharedClipboard: CardClipboard,
) : ViewModel() {
    init { require(chapterId.isNotBlank()) }

    val groups: StateFlow<List<SavedGroup>?> = store.observeGroups(chapterId)
        .map<List<SavedGroup>, List<SavedGroup>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val crumbs: StateFlow<List<CqCrumb>> = hierarchySource.observeCrumbs()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val boardCatalog: StateFlow<List<BoardItem>> = store.observeBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val categoryCatalog: StateFlow<List<CqCategory>> = store.observeCategories()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val questionTypeCatalog: StateFlow<List<CqQuestionTypeOption>> = store.observeQuestionTypes()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var searchOpen by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    var filter by mutableStateOf(BoardFilter())
        private set
    var sort by mutableStateOf(CardSort.DEFAULT)
        private set
    var message by mutableStateOf("")
        private set

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchState: StateFlow<SearchUiState> = combine(
        snapshotFlow { query }.debounce { if (it.isEmpty()) 0L else SEARCH_DELAY_MS },
        snapshotFlow { filter },
        groups,
    ) { text, activeFilter, source -> Triple(text, activeFilter, source) }
        .mapLatest { (text, activeFilter, source) ->
            if (text.isBlank() && activeFilter.isEmpty) SearchUiState.Idle
            else if (source == null) SearchUiState.Idle
            else withContext(Dispatchers.Default) {
                when (val result = store.search(chapterId, text, activeFilter, source)) {
                    SearchOutcome.NoTerms -> SearchUiState.NoTerms
                    is SearchOutcome.Found -> SearchUiState.Results(result.groups)
                    is SearchOutcome.Failed -> SearchUiState.Failed(result.reason)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState.Idle)

    /** Sort large result sets off the main thread; the same comparator used by Type CQ remains authoritative. */
    private val sortConfig = combine(snapshotFlow { sort }, questionTypeCatalog) { selectedSort, types ->
        selectedSort to types.map { it.id }
    }
    private val searchConfig = combine(snapshotFlow { query }, snapshotFlow { filter }) { text, activeFilter ->
        text to activeFilter
    }
    @OptIn(ExperimentalCoroutinesApi::class)
    val visibleGroups: StateFlow<List<SavedGroup>> = combine(
        groups, searchState, sortConfig, searchConfig,
    ) { source, search, (selectedSort, typeIds), (text, activeFilter) ->
        val searching = (text.isNotBlank() || !activeFilter.isEmpty) && search != SearchUiState.Idle
        val base = if (!searching) source.orEmpty() else (search as? SearchUiState.Results)?.groups.orEmpty()
        Triple(base, selectedSort, typeIds)
    }.mapLatest { (base, selectedSort, typeIds) ->
        withContext(Dispatchers.Default) { CardSortRules.sort(base, selectedSort, typeIds) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun openSearch() { searchOpen = true }
    fun closeSearch() { searchOpen = false; query = "" }
    fun onQueryChange(value: String) { query = value }
    fun changeFilter(value: BoardFilter) { filter = value }
    fun clearFilter() { filter = BoardFilter() }
    fun changeSort(value: CardSort) { sort = value }
    fun clearMessage() { message = "" }

    fun deleteGroup(group: SavedGroup) {
        val key = com.questionbank.app.domain.question.QuestionGroupKey.of(group)
        if (key == null) { message = "প্রশ্ন কার্ডটি শনাক্ত করা যায়নি।"; return }
        viewModelScope.launch {
            val deleted = store.deleteGroup(chapterId, key)
            if (deleted) {
                sharedClipboard.removeGroups(
                    com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER_CQ,
                    chapterId,
                    setOf(key),
                )
            }
            message = if (deleted) "সম্পূর্ণ প্রশ্ন কার্ড মুছে ফেলা হয়েছে।" else
                "কার্ডটি মুছতে পারেনি। তথ্য পরিবর্তিত হয়ে থাকলে তালিকা রিফ্রেশ করুন; না হলে আবার চেষ্টা করুন।"
        }
    }

    fun deleteGroups(keys: List<String>) {
        val selected = keys.distinct()
        if (selected.isEmpty()) return
        viewModelScope.launch {
            val deleted = store.deleteGroups(chapterId, selected)
            if (deleted) {
                sharedClipboard.removeGroups(
                    com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER_CQ,
                    chapterId,
                    selected.toSet(),
                )
            }
            message = if (deleted) "${selected.size} টি সম্পূর্ণ কার্ড মুছে ফেলা হয়েছে।" else
                "নির্বাচিত কার্ডগুলো মুছে ফেলা যায়নি। তথ্য পরিবর্তিত হয়ে থাকলে তালিকা রিফ্রেশ করুন; না হলে আবার চেষ্টা করুন।"
        }
    }

    fun duplicateGroup(group: SavedGroup) {
        val key = com.questionbank.app.domain.question.QuestionGroupKey.of(group)
        if (key == null) { message = "প্রশ্ন কার্ডটি শনাক্ত করা যায়নি।"; return }
        viewModelScope.launch {
            message = when (val result = clipboardStore.duplicateGroup(chapterId, key)) {
                is SaveResult.Saved -> "সম্পূর্ণ প্রশ্ন কার্ড কপি হয়েছে।"
                else -> "প্রশ্ন কার্ড কপি করা যায়নি।"
            }
        }
    }

    /**
     * Chapter clipboard copy/paste is deliberately not exposed by the current capability set.
     * In particular, cut must fail closed until copy+source-delete can be made one atomic move.
     * This guard prevents a future UI wiring mistake from turning a cut into a duplicate.
     */
    fun pasteCards(content: CardClipboard.Content, onRemaining: (List<CardClipboard.Entry>) -> Unit) {
        if (content.cut) {
            message = "Chapter CQ-তে কাট/পেস্ট এখনো চালু নয়; কোনো কার্ড পরিবর্তন করা হয়নি।"
            onRemaining(content.entries)
            return
        }
        val entries = content.entries
        if (entries.size != 1) {
            message = "একাধিক কার্ড একসঙ্গে পেস্ট এখনো চালু নয়; আংশিক কপি এড়াতে কোনো কার্ড পেস্ট করা হয়নি।"
            onRemaining(content.entries)
            return
        }
        val entry = entries.single()
        if (entry.scope != com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER_CQ) {
            message = "এই ক্লিপবোর্ডে Chapter CQ-র কার্ড নেই।"
            onRemaining(content.entries)
            return
        }
        viewModelScope.launch {
            val result = clipboardStore.copyGroupToContainer(entry.containerId, entry.groupKey, chapterId)
            message = if (result is SaveResult.Saved) {
                "১টি কার্ড পেস্ট হয়েছে। ক্লিপবোর্ডে মূল নির্বাচন রাখা হয়েছে।"
            } else {
                "কার্ডটি পেস্ট হয়নি। ক্লিপবোর্ড অক্ষত আছে; আবার চেষ্টা করার আগে তালিকা যাচাই করুন।"
            }
            onRemaining(content.entries)
        }
    }

    fun setStimulusCategories(group: SavedGroup, ids: List<String>, onResult: (Boolean) -> Unit) {
        val singleQuestionId = if (group.stimulusId == null) group.subQuestions.singleOrNull()?.id else null
        if (group.stimulusId == null && singleQuestionId == null) { onResult(false); return }
        viewModelScope.launch {
            val saved = try {
                categoryStore.setStimulusCategories(chapterId, group.stimulusId, singleQuestionId, ids)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) { false }
            if (!saved) message = "ক্যাটাগরি সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।"
            onResult(saved)
        }
    }

    companion object {
        const val SEARCH_DELAY_MS = 300L
        fun factory(create: () -> ChapterCqQuestionListViewModel) = viewModelFactory {
            initializer { create() }
        }
    }

}
