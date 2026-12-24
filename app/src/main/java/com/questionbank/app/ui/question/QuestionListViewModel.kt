package com.questionbank.app.ui.question

import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.PasteAnchor
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.repository.ConceptRepository
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.CardSort
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import com.questionbank.app.domain.cq.CqCrumb
import com.questionbank.app.data.local.entity.TypeCqQuestionCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionTypesEntity
import com.questionbank.app.domain.question.CardSortRules
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.withContext
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.catch
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.mapLatest
import kotlinx.coroutines.flow.onEach
import com.questionbank.app.perf.QbPerf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** What the search shows. [Idle] = the search text is empty, so the normal list is shown. */
sealed interface SearchUiState {
    data object Idle : SearchUiState
    /** The text has no usable word (for example only punctuation). */
    data object NoTerms : SearchUiState
    data class Results(val groups: List<SavedGroup>) : SearchUiState
    data class Failed(val reason: String) : SearchUiState
}

/**
 * [groups] is null until the first database result arrives (loading state).
 *
 * Search (v0.2.27): the typed text lives in Compose snapshot state (typing never races with the keyboard, same choice as the
 * editor). A search starts 300 ms after the last key; a newer text cancels an older search. While the text is empty nothing is
 * searched and the normal list shows. Search state lives in this ViewModel, so it survives rotation and a visit to the editor.
 * v0.2.28: the search also runs again whenever the rows of the topic change (an edit was saved), without waiting 300 ms.
 */
class QuestionListViewModel(
    private val topicId: String,
    private val repository: TypeCqQuestionRepository,
    /** Breadcrumb of the container (Type: subject > chapter > topic; Chapter: subject > chapter). Empty list = not found. */
    crumbsFlow: Flow<List<CqCrumb>>,
    categoriesFlow: Flow<List<TypeCqQuestionCategoriesEntity>> = flowOf(emptyList()),
    questionTypesFlow: Flow<List<TypeCqQuestionTypesEntity>> = flowOf(emptyList()),
    /** Which CQ scope this list belongs to; decides the clipboard scope that may be pasted here. Default = Type CQ. */
    private val scopeSpec: CqScopeSpec = CqScopeSpec.TYPE,
    /** Wording and data-safety extras (plan P2b, K1–K4). Default = today's Type list. */
    val profile: CqListProfile = CqListProfile.TYPE,
    /** The shared copy/cut clipboard. Only used when [CqListProfile.keepClipboardInSync] is on: deleted cards leave it (K1). */
    private val clipboard: CardClipboard? = null,
    /** Concepts of this scope (step C2): only the button colours of the cards are read here. Null = no concept button. */
    private val concepts: ConceptRepository? = null,
    private val addCategoryAction: suspend (String, String) -> Boolean = { _, _ -> false },
) : ViewModel() {

    val groups: StateFlow<List<SavedGroup>?> = repository.observeGroups(topicId)
        .onEach { rows -> QbPerf.eventLazy("question_list_ready") { "groups=${rows.size} questions=${rows.sumOf { it.subQuestions.size }}" } }
        .map<List<SavedGroup>, List<SavedGroup>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val crumbs: StateFlow<List<CqCrumb>?> = crumbsFlow
        .map<List<CqCrumb>, List<CqCrumb>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /**
     * Card key ("s-..." / "q-...") -> concept button colour, for every card of this topic / chapter, read by one query.
     * Cards without a concept are simply absent. A read failure leaves the buttons grey instead of breaking the list.
     */
    val conceptBadges: StateFlow<Map<String, ConceptBadge>> = (concepts?.observeBadges(topicId) ?: flowOf<Map<String, ConceptBadge>>(emptyMap()))
        .catch { emit(emptyMap()) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyMap())

    /** The badge of this topic's / chapter's own concept (the button in the count row). */
    val containerConceptBadge: StateFlow<ConceptBadge?> = (concepts?.observeContainerBadge(topicId) ?: flowOf<ConceptBadge?>(null))
        .catch { emit(null) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** v0.2.30c-2: the board names for the chips on the cards. */
    val boardCatalog: StateFlow<List<BoardItem>> = repository.observeBoards()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val categoryCatalog: StateFlow<List<TypeCqQuestionCategoriesEntity>> = categoriesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())
    val questionTypeCatalog: StateFlow<List<TypeCqQuestionTypesEntity>> = questionTypesFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    var searchOpen by mutableStateOf(false)
        private set
    var query by mutableStateOf("")
        private set
    /**
     * The filter (board, year, categories, rating, question type). Empty = no filter. ReviewFix10: independent of the search box: it
     * works without a search text and stays when the search is closed, until [clearFilter].
     */
    var filter by mutableStateOf(BoardFilter())
        private set
    /** ReviewFix10: the order of the cards. Not a filter: [clearFilter] does not reset it. */
    var sort by mutableStateOf(CardSort.DEFAULT)
        private set
    var deleteMessage by mutableStateOf("")
        private set

    /** Keeps rapid optimistic card-category toggles in the same order they were tapped. */
    private val stimulusCategorySaveMutex = Mutex()

    @OptIn(FlowPreview::class, ExperimentalCoroutinesApi::class)
    val searchState: StateFlow<SearchUiState> = combine(
        snapshotFlow { query }.debounce { text -> if (text.isEmpty()) 0L else SEARCH_DELAY_MS },
        // v0.2.30c-3: a filter change searches at once (no typing to wait for).
        snapshotFlow { filter },
        // v0.2.28: a saved edit changes the topic's rows; the same text is searched again so the result never shows old text.
        groups,
    ) { text, f, currentGroups -> Triple(text, f, currentGroups) }
        .mapLatest { (text, f, currentGroups) ->
            if (text.isBlank() && f.isEmpty) {
                SearchUiState.Idle
            } else if (currentGroups == null) {
                SearchUiState.Idle
            } else {
                val outcome = if (profile.backgroundListWork) {
                    withContext(Dispatchers.Default) { repository.search(topicId, text, f, currentGroups) }
                } else {
                    repository.search(topicId, text, f, currentGroups)
                }
                when (outcome) {
                    SearchOutcome.NoTerms -> SearchUiState.NoTerms
                    is SearchOutcome.Found -> SearchUiState.Results(outcome.groups)
                    is SearchOutcome.Failed -> SearchUiState.Failed(outcome.reason)
                }
            }
        }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SearchUiState.Idle)

    /**
     * K3: the cards to show (search result or whole list) in the chosen order, sorted on Dispatchers.Default. Used by the screen only
     * when [CqListProfile.backgroundListWork] is on (Chapter); the Type list keeps sorting in the composition as before.
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    val visibleGroups: StateFlow<List<SavedGroup>> = combine(
        groups,
        searchState,
        combine(snapshotFlow { sort }, questionTypeCatalog) { selectedSort, types -> selectedSort to types.map { it.questionTypeId } },
        combine(snapshotFlow { query }, snapshotFlow { filter }) { text, activeFilter -> text to activeFilter },
    ) { source, search, (selectedSort, typeIds), (text, activeFilter) ->
        val searching = (text.isNotBlank() || !activeFilter.isEmpty) && search != SearchUiState.Idle
        val base = if (!searching) source.orEmpty() else (search as? SearchUiState.Results)?.groups.orEmpty()
        Triple(base, selectedSort, typeIds)
    }.mapLatest { (base, selectedSort, typeIds) ->
        withContext(Dispatchers.Default) { CardSortRules.sort(base, selectedSort, typeIds) }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun openSearch() {
        searchOpen = true
    }

    fun closeSearch() {
        searchOpen = false
        query = ""
    }

    fun changeFilter(value: BoardFilter) {
        filter = value
    }

    /** "সব ফিল্টার মুছুন": clears the filters only; the sort order stays. */
    fun clearFilter() {
        filter = BoardFilter()
    }

    fun changeSort(value: CardSort) {
        sort = value
    }

    fun onQueryChange(text: String) {
        query = text
    }

    fun deleteGroup(group: SavedGroup) {
        val key = com.questionbank.app.domain.question.QuestionGroupKey.of(group) ?: run {
            deleteMessage = "প্রশ্ন কার্ডটি শনাক্ত করা যায়নি।"
            return
        }
        viewModelScope.launch {
            val deleted = repository.deleteGroup(topicId, key)
            if (deleted && profile.keepClipboardInSync) clipboard?.removeGroups(scopeSpec.scopeId, topicId, setOf(key))
            deleteMessage = if (deleted) "প্রশ্ন কার্ড মুছে ফেলা হয়েছে।" else profile.deleteOneFailed
        }
    }

    fun deleteGroups(groupKeys: List<String>) {
        val keys = groupKeys.distinct()
        if (keys.isEmpty()) return
        viewModelScope.launch {
            val deleted = repository.deleteGroups(topicId, keys)
            if (deleted && profile.keepClipboardInSync) clipboard?.removeGroups(scopeSpec.scopeId, topicId, keys.toSet())
            deleteMessage = if (deleted) "${keys.size} টি সম্পূর্ণ প্রশ্ন কার্ড মুছে ফেলা হয়েছে।" else profile.deleteManyFailed
        }
    }

    fun setRating(group: SavedGroup, rating: Int) {
        viewModelScope.launch {
            val saved = repository.setCardRating(topicId, group.stimulusId, group.subQuestions.singleOrNull()?.id, rating)
            if (!saved) deleteMessage = "রেটিং সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।"
        }
    }

    fun addCategory(name: String, color: String) {
        viewModelScope.launch {
            val added = try {
                addCategoryAction(name.trim(), color)
            } catch (cancelled: kotlin.coroutines.cancellation.CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            if (!added) deleteMessage = "ক্যাটাগরি তৈরি করা যায়নি। একই নাম আগে থেকে আছে কি না দেখুন।"
        }
    }

    fun setStimulusCategories(
        group: SavedGroup,
        categoryIds: List<String>,
        onResult: (Boolean) -> Unit,
    ) {
        val singleQuestionId = if (group.stimulusId == null) {
            group.subQuestions.singleOrNull()?.id
        } else {
            null
        }
        if (group.stimulusId == null && singleQuestionId == null) {
            deleteMessage = "এই কার্ডের ক্যাটাগরি পরিবর্তন করা যায়নি।"
            onResult(false)
            return
        }
        viewModelScope.launch {
            val saved = stimulusCategorySaveMutex.withLock {
                repository.setStimulusCategories(
                    topicId = topicId,
                    stimulusId = group.stimulusId,
                    singleQuestionId = singleQuestionId,
                    categoryIds = categoryIds,
                )
            }
            if (!saved) deleteMessage = "ক্যাটাগরি সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।"
            onResult(saved)
        }
    }

    fun duplicateGroup(group: SavedGroup) {
        val key = com.questionbank.app.domain.question.QuestionGroupKey.of(group) ?: run {
            deleteMessage = "প্রশ্ন কার্ডটি শনাক্ত করা যায়নি।"
            return
        }
        viewModelScope.launch {
            deleteMessage = when (val result = repository.duplicateGroup(topicId, key)) {
                is SaveResult.Saved -> "প্রশ্ন কার্ডের সম্পূর্ণ কপি তৈরি হয়েছে।"
                else -> "কপি তৈরি করা যায়নি: ${when (result) { is SaveResult.Failed -> result.reason; else -> "তথ্য সংরক্ষণে সমস্যা" }}"
            }
        }
    }

    /** Shows a short message in the list's snackbar. */
    fun showMessage(text: String) { deleteMessage = text }

    /** The concept of one card of THIS list's scope (for the ZIP export); null when it has none. */
    suspend fun conceptOf(groupKey: String) = concepts?.load(groupKey)

    /**
     * "পেস্ট করুন": saves a full copy of every clipboard card in this topic. For a cut, the originals are then deleted (one batch per
     * source topic); if that fails the copies stay and the clipboard is kept, so nothing is lost. Cards cut from this same topic are skipped.
     * [onDone] gets true when the clipboard should be cleared.
     * With an [anchor] ("এর আগে / পরে পেস্ট") the pasted cards are then put beside that card; cards cut from this same
     * list are not copied, only moved.
     */
    fun pasteCards(content: CardClipboard.Content, anchor: PasteAnchor? = null, onDone: (Boolean) -> Unit) {
        viewModelScope.launch {
            if (!content.isExclusiveTo(scopeSpec.scopeId)) {
                val containsTypeCards = content.entries.any { it.scope == scopeSpec.scopeId }
                deleteMessage = if (containsTypeCards) {
                    "একাধিক CQ scope-এর কার্ড একসঙ্গে পেস্ট করা যাবে না।"
                } else {
                    "এই ক্লিপবোর্ডে ${if (scopeSpec.scopeId == CqScopeSpec.TYPE_CQ) "Type CQ" else "Chapter CQ"}-র কার্ড নেই।"
                }
                // Wrong-scope or mixed content must remain available to its owner.
                onDone(false)
                return@launch
            }
            val entries = if (content.cut) content.entries.filter { it.containerId != topicId } else content.entries
            val movedHere = if (content.cut && anchor != null) {
                val live = groups.value.orEmpty().mapNotNull { QuestionGroupKey.of(it) }.toSet()
                content.entries.filter { it.containerId == topicId && it.groupKey in live }
            } else {
                emptyList()
            }
            if (anchor != null && movedHere.any { it.groupKey == anchor.groupKey }) {
                deleteMessage = "কাট করা কার্ডের আগে বা পরে সেটিকেই পেস্ট করা যায় না। অন্য কার্ড বেছে নিন।"
                onDone(false)
                return@launch
            }
            if (entries.isEmpty() && movedHere.isEmpty()) {
                deleteMessage = "কাট করা কার্ড এই ${profile.containerLocative}ই আছে, তাই সরানোর কিছু নেই।"
                onDone(content.cut)
                return@launch
            }
            var copied = 0
            val done = ArrayList<CardClipboard.Entry>()
            val newKeys = HashMap<CardClipboard.Entry, String>()
            for (entry in entries) {
                val result = repository.copyGroupToTopic(entry.containerId, entry.groupKey, topicId)
                if (result is SaveResult.Saved) {
                    copied++
                    done += entry
                    val key = result.stimulusId?.let { "s-$it" } ?: result.questionIds.firstOrNull()?.let { "q-$it" }
                    if (key != null) newKeys[entry] = key
                }
            }
            val failed = if (anchor == null) entries.size - copied else content.entries.size - copied - movedHere.size
            // Clipboard order is kept: moved cards keep their own key, copied cards have a new one.
            val pasted = content.entries.mapNotNull { if (it in movedHere) it.groupKey else newKeys[it] }
            val placed = anchor != null && pasted.isNotEmpty() &&
                repository.placeCards(topicId, pasted, anchor.groupKey, anchor.after)
            if (!content.cut && anchor == null) {
                deleteMessage = if (failed == 0) "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে।" else
                    "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, ${failed.toBengali()} টি পাওয়া যায়নি।"
                onDone(false)
                return@launch
            }
            var removed = true
            for ((sourceTopic, list) in done.groupBy { it.containerId }) {
                if (!repository.deleteGroups(sourceTopic, list.map { it.groupKey })) removed = false
            }
            if (anchor != null) {
                val missing = if (failed > 0) " ${failed.toBengali()} টি কার্ড পেস্ট করা যায়নি।" else ""
                val side = if (anchor.after) "পরে" else "আগে"
                val sortedNote = if (sort != CardSort.DEFAULT) " আসল অবস্থান দেখতে সাজানো বন্ধ করুন।" else ""
                deleteMessage = when {
                    !removed -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু আগের জায়গা থেকে মুছতে পারেনি ${profile.cutSourceKept}"
                    !placed && copied > 0 -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু বেছে নেওয়া জায়গায় বসানো যায়নি; তালিকার শেষে আছে।$missing"
                    !placed -> "কার্ড পেস্ট করা যায়নি। আবার চেষ্টা করুন।"
                    else -> "${pasted.size.toBengali()} টি কার্ড বেছে নেওয়া কার্ডের $side পেস্ট হয়েছে।$missing$sortedNote"
                }
                onDone(content.cut && removed && failed == 0 && (placed || movedHere.isEmpty()))
                return@launch
            }
            deleteMessage = when {
                failed == 0 && removed -> "${copied.toBengali()} টি কার্ড সরানো হয়েছে।"
                !removed -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু আগের জায়গা থেকে মুছতে পারেনি ${profile.cutSourceKept}"
                else -> "${copied.toBengali()} টি কার্ড সরানো হয়েছে, ${failed.toBengali()} টি পাওয়া যায়নি।"
            }
            onDone(removed && failed == 0)
        }
    }

    fun clearDeleteMessage() { deleteMessage = "" }

    companion object {
        const val SEARCH_DELAY_MS = 300L

        fun factory(create: () -> QuestionListViewModel) = viewModelFactory { initializer { create() } }
    }
}
