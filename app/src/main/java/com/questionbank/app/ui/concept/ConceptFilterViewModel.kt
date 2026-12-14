package com.questionbank.app.ui.concept

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.ConceptCategoryChoice
import com.questionbank.app.domain.concept.ConceptFilter
import com.questionbank.app.domain.concept.ConceptFilterMemory
import com.questionbank.app.domain.concept.ConceptFilterOption
import com.questionbank.app.domain.concept.ConceptFilterOptions
import com.questionbank.app.domain.concept.ConceptFilterRules
import com.questionbank.app.domain.concept.ConceptFilterScope
import com.questionbank.app.domain.concept.ConceptFilterSource
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPageOpen
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.launch

sealed interface ConceptFilterPage {
    /** No topic (Type CQ) or chapter (Chapter CQ) is chosen yet, so there is nothing to read. */
    data object NeedContainer : ConceptFilterPage

    data object Loading : ConceptFilterPage

    /** The options or the rows could not be read (nothing was changed). */
    data object Failed : ConceptFilterPage

    /** [cards] are the rows left after the category choice; [total] is how many cards of the container have a concept at all. */
    data class Ready(val cards: List<ConceptPageCard>, val total: Int) : ConceptFilterPage
}

/**
 * The Profile concept window (step C5-খ, plan §1.7): a filter (side, subject, chapter, topic, category) over the same rows as the
 * all-concepts page. The choice lives in [memory] (kept while the app runs); this class reads the lists the dropdowns offer,
 * trims a remembered choice that no longer exists ([ConceptFilterRules.reconcile], repeated until it is stable) and follows
 * `observePage` of the chosen container with the category choice applied in memory. Each side reads only its own repository and
 * its own source, so the two sides never mix (plan §1.8).
 */
class ConceptFilterViewModel(
    private val memory: ConceptFilterMemory,
    private val typeConcepts: ConceptRepository,
    private val chapterConcepts: ConceptRepository,
    private val typeSource: ConceptFilterSource,
    private val chapterSource: ConceptFilterSource,
) : ViewModel() {
    val filter: StateFlow<ConceptFilter> get() = memory.state

    var options by mutableStateOf(ConceptFilterOptions())
        private set

    var page by mutableStateOf<ConceptFilterPage>(ConceptFilterPage.Loading)
        private set

    var open by mutableStateOf(ConceptPageOpen())
        private set

    private var job: Job? = null
    private var shownContainer: Pair<ConceptFilterScope, String>? = null

    init {
        start()
    }

    /** Starts following the remembered choice (also used by "আবার চেষ্টা করুন"). */
    fun start() {
        job?.cancel()
        shownContainer = null
        page = ConceptFilterPage.Loading
        job = viewModelScope.launch {
            memory.state.collectLatest { current -> show(current) }
        }
    }

    private suspend fun show(current: ConceptFilter) {
        val concepts = if (current.scope == ConceptFilterScope.TYPE_CQ) typeConcepts else chapterConcepts
        val source = if (current.scope == ConceptFilterScope.TYPE_CQ) typeSource else chapterSource
        val loaded = try {
            loadOptions(current, concepts, source)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            page = ConceptFilterPage.Failed
            return
        }
        val cleaned = ConceptFilterRules.reconcile(current, loaded)
        if (cleaned != current) {
            // Something remembered is gone. Store the trimmed choice; that restarts this block, which reads the lists of the
            // trimmed choice and reconciles again until nothing changes.
            memory.update { if (it == current) cleaned else it }
            return
        }
        options = loaded
        val containerId = current.containerId
        if (containerId == null) {
            shownContainer = null
            open = ConceptPageOpen()
            page = ConceptFilterPage.NeedContainer
            return
        }
        val key = current.scope to containerId
        if (shownContainer != key) {
            shownContainer = key
            open = ConceptPageOpen()
            page = ConceptFilterPage.Loading
        }
        try {
            concepts.observePage(containerId).collect { cards ->
                val shown = ConceptFilterRules.applyCategory(cards, current.category)
                open = open.keepOnly(shown)
                page = ConceptFilterPage.Ready(shown, cards.size)
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failure after rows arrived leaves them on screen; only a window that never had rows shows the error.
            if (page !is ConceptFilterPage.Ready) page = ConceptFilterPage.Failed
        }
    }

    private suspend fun loadOptions(current: ConceptFilter, concepts: ConceptRepository, source: ConceptFilterSource): ConceptFilterOptions {
        val subjects = source.subjects()
        val chapters = current.subjectId?.let { source.chapters(it) }.orEmpty()
        val topics = if (current.scope == ConceptFilterScope.TYPE_CQ) current.chapterId?.let { source.topics(it) }.orEmpty() else emptyList()
        val categories = concepts.activeCategories().map { ConceptFilterOption(it.id, it.name) }
        return ConceptFilterOptions(subjects = subjects, chapters = chapters, topics = topics, categories = categories)
    }

    fun chooseScope(scope: ConceptFilterScope) {
        memory.update { ConceptFilterRules.withScope(it, scope) }
    }

    fun chooseSubject(subjectId: String?) {
        memory.update { ConceptFilterRules.withSubject(it, subjectId) }
    }

    fun chooseChapter(chapterId: String?) {
        memory.update { ConceptFilterRules.withChapter(it, chapterId) }
    }

    fun chooseTopic(topicId: String?) {
        memory.update { ConceptFilterRules.withTopic(it, topicId) }
    }

    fun chooseCategory(choice: ConceptCategoryChoice) {
        memory.update { ConceptFilterRules.withCategory(it, choice) }
    }

    fun toggle(groupKey: String) {
        open = open.toggle(groupKey)
    }

    /** Opens every row shown, or closes every row when all are already open. */
    fun toggleAll() {
        val cards = (page as? ConceptFilterPage.Ready)?.cards ?: return
        open = if (open.allOpen(cards)) open.closeAll() else open.openAll(cards)
    }

    companion object {
        fun factory(create: () -> ConceptFilterViewModel) = viewModelFactory { initializer { create() } }
    }
}
