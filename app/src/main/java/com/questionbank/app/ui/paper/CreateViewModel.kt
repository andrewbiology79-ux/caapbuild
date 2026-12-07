package com.questionbank.app.ui.paper

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateActionTexts
import com.questionbank.app.domain.paper.CreateCategory
import com.questionbank.app.domain.paper.CreateCategoryChip
import com.questionbank.app.domain.paper.CreateListRules
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.NewPaperTexts
import com.questionbank.app.domain.paper.PaperClipboard
import com.questionbank.app.domain.paper.PaperClipboardMode
import com.questionbank.app.domain.paper.PaperClipboardRules
import com.questionbank.app.domain.paper.PaperSelectionRules
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBatchEntry
import com.questionbank.app.domain.paper.PdfBatchOutcome
import com.questionbank.app.domain.paper.PdfBatchProgress
import com.questionbank.app.domain.paper.PdfBatchRules
import com.questionbank.app.domain.paper.PdfBatchTarget
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.repository.MissingQuestionException
import com.questionbank.app.domain.repository.PaperRepository
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import com.questionbank.app.data.repository.SelectedQuestionStore
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/**
 * What the Create list shows (plan 2026-11-30, steps B and C).
 * [loading] is true until the first database result; [totalCount] counts the papers that match the search in every category;
 * [cards] are the ones of the selected chip; [searching] tells the empty text apart ("nothing found" vs "no paper yet").
 * Step C: [selecting] / [selectedIds] (selection mode), [clipboard] (copy / cut waiting for paste), [categories] (for the category pickers).
 */
data class CreateListState(
    val loading: Boolean = true,
    val searching: Boolean = false,
    val chips: List<CreateCategoryChip> = emptyList(),
    val selectedCategoryId: String? = null,
    val cards: List<PaperCardSummary> = emptyList(),
    val totalCount: Int = 0,
    val selecting: Boolean = false,
    val selectedIds: List<String> = emptyList(),
    val clipboard: PaperClipboard? = null,
    /** Step D: how many question cards (one CQ each) are selected for a new paper, in the Type CQ and Chapter CQ lists together. */
    val selectedQuestionCount: Int = 0,
    /** The sum of the marks of those question cards (0 when none has marks); shown beside "N টি নির্বাচিত প্রশ্ন…" in the new-paper form. */
    val selectedTotalMarks: Double = 0.0,
    val categories: List<CreateCategory> = emptyList(),
    val categoryOfPaper: Map<String, String> = emptyMap(),
    /** Step H-2: the name of every paper ("<short name> - <title>") for the PDF progress and result lists. */
    val labelOfPaper: Map<String, String> = emptyMap(),
) {
    val allShownSelected: Boolean get() = PaperSelectionRules.allSelected(selectedIds, cards.map { it.paperId })

    /** Whether "পেস্ট" does anything for [targetCategoryId] (null = the target is not chosen yet: any clipboard counts). */
    fun canPaste(targetCategoryId: String?): Boolean =
        if (targetCategoryId == null) clipboard != null else PaperClipboardRules.canPaste(clipboard, targetCategoryId, categoryOfPaper)
}

private data class SelectionState(val active: Boolean = false, val ids: List<String> = emptyList())

/**
 * Step H-2: where the selection bar's [PDF] run stands. [Running] holds the progress; [Done] holds what the run did ([total] = how
 * many papers it was asked to do, so a stopped run can say how many were left). A run that cannot start (the all-files permission is
 * missing) is a [Done] whose every entry failed with `needsAccess`.
 */
sealed interface PdfBatchUiState {
    data object Idle : PdfBatchUiState
    data class Running(val progress: PdfBatchProgress) : PdfBatchUiState
    data class Done(val entries: List<PdfBatchEntry>, val total: Int) : PdfBatchUiState
}

private data class ListData(
    val query: String,
    val cards: List<PaperCardSummary>,
    val allCards: List<PaperCardSummary>,
    val categories: List<CreateCategory>,
)

/**
 * The Create list: search box, category chips with counts, the papers (newest first), selection mode with copy / cut / paste /
 * move / delete. The clipboard is owned by the app ([clipboardFlow]) so it survives a tab change.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class CreateViewModel(
    private val repository: PaperRepository,
    private val clipboardFlow: MutableStateFlow<PaperClipboard?> = MutableStateFlow(null),
    private val selectedQuestions: SelectedQuestionStore? = null,
    /** Step H-2: saves ONE paper as a PDF (paper id, copy, text size). Null = the PDF button does nothing (tests of the list). */
    private val pdfSaver: (suspend (String, PdfAnswerMode, Int) -> PdfSaveResult)? = null,
    /** Step H-2: whether the all-files permission is there (checked once before a run, so a missing permission is one message, not one per paper). */
    private val hasAllFilesAccess: () -> Boolean = { true },
) : ViewModel() {
    private val query = MutableStateFlow("")
    private val selectedCategory = MutableStateFlow<String?>(null)
    private val selection = MutableStateFlow(SelectionState())
    private val messageFlow = MutableStateFlow<String?>(null)
    private val creatingFlow = MutableStateFlow(false)
    private val addingCategoryFlow = MutableStateFlow(false)

    private val cardsOfQuery = query.flatMapLatest { text ->
        repository.observeAllPaperSummaries(text).map { cards -> text to cards }
    }

    private val data = combine(
        cardsOfQuery,
        repository.observeAllPaperSummaries(""),
        repository.observeCategories().map { rows -> rows.map { CreateCategory(it.paperCategoryId, it.name, it.isSystem != 0L) } },
    ) { (text, cards), allCards, categories -> ListData(text, cards, allCards, categories) }

    private val pickedQuestions: kotlinx.coroutines.flow.Flow<List<SelectedQuestionRef>> =
        selectedQuestions?.items ?: MutableStateFlow(emptyList<SelectedQuestionRef>())

    // the marks sum is asked from the database only when the picked cards change (not on every search letter or list change)
    private var totalMarksOf: List<SelectedQuestionRef>? = null
    private var totalMarksValue = 0.0

    val state: StateFlow<CreateListState> = combine(data, selectedCategory, selection, clipboardFlow, pickedQuestions) { d, selected, sel, clip, picked ->
        if (totalMarksOf != picked) {
            totalMarksValue = if (picked.isEmpty()) 0.0 else runCatching { repository.totalMarksOfCards(picked) }.getOrDefault(0.0)
            totalMarksOf = picked
        }
        val chips = CreateListRules.chips(d.categories, d.cards)
        val effective = CreateListRules.effectiveSelection(selected, chips)
        val existing = d.allCards.map { it.paperId }.toSet()
        CreateListState(
            loading = false,
            searching = d.query.isNotBlank(),
            chips = chips,
            selectedCategoryId = effective,
            cards = CreateListRules.visibleCards(d.cards, effective),
            totalCount = d.cards.size,
            selecting = sel.active,
            selectedIds = PaperSelectionRules.prune(sel.ids, existing),
            clipboard = PaperClipboardRules.prune(clip, existing),
            selectedQuestionCount = picked.size,
            selectedTotalMarks = totalMarksValue,
            categories = d.categories,
            categoryOfPaper = d.allCards.associate { it.paperId to it.categoryId },
            labelOfPaper = d.allCards.associate { it.paperId to PdfBatchRules.labelOf(it.shortName, it.title) },
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), CreateListState())

    /** Drops selected questions that were deleted meanwhile (called when the Create window opens). */
    fun pruneSelectedQuestions() {
        val store = selectedQuestions ?: return
        viewModelScope.launch { store.pruneMissing() }
    }

    /** "নির্বাচন বাদ দিন": unselects every saved question card (the saved selection is emptied too). */
    fun clearSelectedQuestions() {
        selectedQuestions?.clear()
    }

    /** A one-time message for the screen (shown once, then [consumeMessage]). */
    val message: StateFlow<String?> = messageFlow

    fun consumeMessage() {
        messageFlow.value = null
    }

    /** True while a new paper is being created (the form's save button waits). */
    val creating: StateFlow<Boolean> = creatingFlow

    /** True while the optional new category row is being saved from the paper form. */
    val addingCategory: StateFlow<Boolean> = addingCategoryFlow

    /**
     * Step E: creates the paper of the form. With [withSelectedQuestions] the picked CQ cards are copied into it in the order they
     * were picked (the whole creation is one transaction in the repository), then the selection is emptied. [onCreated] gets the
     * category id and paper id so the screen can open the paper in the editor.
     */
    fun createPaper(request: NewPaperRequest, withSelectedQuestions: Boolean, onCreated: (categoryId: String, paperId: String) -> Unit) {
        if (creatingFlow.value) return
        creatingFlow.value = true
        viewModelScope.launch {
            try {
                val cards = if (withSelectedQuestions) selectedQuestions?.items?.value.orEmpty() else emptyList()
                val paperId = repository.createPaperWithQuestions(request, cards)
                if (cards.isNotEmpty()) selectedQuestions?.clear()
                messageFlow.value = NewPaperTexts.withQuestions(cards.size)
                onCreated(request.categoryId, paperId)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                if (error is MissingQuestionException) {
                    selectedQuestions?.pruneMissing()
                    messageFlow.value = NewPaperTexts.QUESTION_MISSING
                } else {
                    messageFlow.value = NewPaperTexts.failed(error.message)
                }
            } finally {
                creatingFlow.value = false
            }
        }
    }

    /** The form's "নতুন ক্যাটাগরি": makes the category and hands back its id (a message when the name is not allowed). */
    fun addCategory(name: String, onDone: (String) -> Unit) {
        if (addingCategoryFlow.value || name.isBlank()) return
        addingCategoryFlow.value = true
        viewModelScope.launch {
            try {
                onDone(repository.createCategory(name))
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                messageFlow.value = CreateActionTexts.failed(error.message)
            } finally {
                addingCategoryFlow.value = false
            }
        }
    }

    fun setQuery(text: String) {
        query.value = text
    }

    fun selectCategory(categoryId: String?) {
        selectedCategory.value = categoryId
    }

    // ---- selection mode

    fun startSelection(firstId: String? = null) {
        selection.value = SelectionState(true, listOfNotNull(firstId))
    }

    fun clearSelection() {
        selection.value = SelectionState()
    }

    fun toggle(paperId: String) {
        val current = selection.value
        if (!current.active) return
        selection.value = current.copy(ids = PaperSelectionRules.toggle(current.ids, paperId))
    }

    fun selectAllShown() {
        val current = selection.value
        if (!current.active) return
        val shown = state.value.cards.map { it.paperId }
        // a second tap on "সব নির্বাচন" clears the shown ones again
        selection.value = if (PaperSelectionRules.allSelected(current.ids, shown)) current.copy(ids = current.ids.filter { it !in shown })
        else current.copy(ids = PaperSelectionRules.selectAll(current.ids, shown))
    }

    // ---- clipboard

    fun copySelected() = putOnClipboard(PaperClipboardMode.COPY)

    fun cutSelected() = putOnClipboard(PaperClipboardMode.CUT)

    private fun putOnClipboard(mode: PaperClipboardMode) {
        val clip = PaperClipboardRules.create(mode, state.value.selectedIds) ?: return
        clipboardFlow.value = clip
        clearSelection()
        messageFlow.value = if (mode == PaperClipboardMode.COPY) CreateActionTexts.copied(clip.paperIds.size) else CreateActionTexts.cut(clip.paperIds.size)
    }

    fun clearClipboard() {
        clipboardFlow.value = null
    }

    /** Pastes the clipboard into [targetCategoryId]: a cut moves the papers, a copy makes new independent papers. */
    fun paste(targetCategoryId: String) {
        val snapshot = state.value
        val clip = snapshot.clipboard
        if (clip == null) {
            messageFlow.value = CreateActionTexts.NOTHING_TO_PASTE
            return
        }
        viewModelScope.launch {
            try {
                if (clip.mode == PaperClipboardMode.CUT) {
                    val ids = PaperSelectionRules.idsToMove(clip.paperIds, snapshot.categoryOfPaper, targetCategoryId)
                    if (ids.isEmpty()) {
                        messageFlow.value = CreateActionTexts.NOTHING_TO_MOVE
                        return@launch
                    }
                    val moved = repository.movePapers(ids, targetCategoryId)
                    clipboardFlow.value = PaperClipboardRules.afterPaste(clip)
                    messageFlow.value = CreateActionTexts.pasted(clip.mode, moved)
                } else {
                    val created = repository.duplicatePapers(clip.paperIds, targetCategoryId)
                    messageFlow.value = CreateActionTexts.pasted(clip.mode, created.size)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                messageFlow.value = CreateActionTexts.failed(error.message)
            }
        }
    }

    // ---- move and delete of the selected papers

    fun moveSelected(targetCategoryId: String) {
        val snapshot = state.value
        val ids = PaperSelectionRules.idsToMove(snapshot.selectedIds, snapshot.categoryOfPaper, targetCategoryId)
        if (ids.isEmpty()) {
            messageFlow.value = CreateActionTexts.NOTHING_TO_MOVE
            return
        }
        viewModelScope.launch {
            try {
                val moved = repository.movePapers(ids, targetCategoryId)
                clearSelection()
                messageFlow.value = CreateActionTexts.moved(moved)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                messageFlow.value = CreateActionTexts.failed(error.message)
            }
        }
    }

    fun deleteSelected() {
        val ids = state.value.selectedIds
        if (ids.isEmpty()) return
        viewModelScope.launch {
            try {
                val deleted = repository.deletePapersByIds(ids)
                clearSelection()
                messageFlow.value = CreateActionTexts.deleted(deleted)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                messageFlow.value = CreateActionTexts.failed(error.message)
            }
        }
    }

    // ---- PDF of the selected papers (step H-2)

    private val pdfBatchFlow = MutableStateFlow<PdfBatchUiState>(PdfBatchUiState.Idle)
    val pdfBatch: StateFlow<PdfBatchUiState> = pdfBatchFlow
    private var pdfJob: Job? = null

    /**
     * Saves every selected paper as a PDF, one after the other, all with the same copy [mode] and text size [zoomPercent]. The
     * permission is checked once first. A paper that fails does not stop the others. The result stays in [pdfBatch] until
     * [closePdfResult].
     */
    fun savePdfs(mode: PdfAnswerMode, zoomPercent: Int) {
        val saver = pdfSaver ?: return
        if (pdfBatchFlow.value !is PdfBatchUiState.Idle) return
        val snapshot = state.value
        val targets = snapshot.selectedIds.map { id -> PdfBatchTarget(id, snapshot.labelOfPaper[id] ?: PdfBatchRules.labelOf("", "")) }
        if (targets.isEmpty()) return
        if (!hasAllFilesAccess()) {
            val failed = PdfBatchOutcome.Failed(PdfSaveTexts.NO_ACCESS, needsAccess = true)
            pdfBatchFlow.value = PdfBatchUiState.Done(targets.map { PdfBatchEntry(it, failed) }, targets.size)
            return
        }
        pdfBatchFlow.value = PdfBatchUiState.Running(PdfBatchProgress(targets.size, 0, targets.first(), emptyList()))
        pdfJob = viewModelScope.launch {
            // A stop ([stopPdfs]) cancels this job and has already set the result of the papers finished so far.
            val entries = PdfBatchRules.run(
                targets = targets,
                save = { target -> saver(target.paperId, mode, zoomPercent).toBatchOutcome() },
                onProgress = { progress -> pdfBatchFlow.update { if (it is PdfBatchUiState.Running) PdfBatchUiState.Running(progress) else it } },
            )
            pdfBatchFlow.value = PdfBatchUiState.Done(entries, targets.size)
        }
    }

    /** Stops the run: the paper being drawn is dropped (its temporary file is removed), the finished ones stay saved. */
    fun stopPdfs() {
        val running = pdfBatchFlow.value as? PdfBatchUiState.Running ?: return
        pdfJob?.cancel()
        pdfJob = null
        pdfBatchFlow.value = PdfBatchUiState.Done(running.progress.entries, running.progress.total)
    }

    /** The result dialog was closed. A run that saved something also leaves the selection mode; a run that saved nothing keeps the selection (try again). */
    fun closePdfResult() {
        val done = pdfBatchFlow.value as? PdfBatchUiState.Done ?: return
        pdfBatchFlow.value = PdfBatchUiState.Idle
        if (done.entries.any { it.outcome is PdfBatchOutcome.Saved }) clearSelection()
    }

    companion object {
        fun factory(
            repository: PaperRepository,
            clipboard: MutableStateFlow<PaperClipboard?>,
            selectedQuestions: SelectedQuestionStore? = null,
            pdfSaver: (suspend (String, PdfAnswerMode, Int) -> PdfSaveResult)? = null,
            hasAllFilesAccess: () -> Boolean = { true },
        ) = viewModelFactory { initializer { CreateViewModel(repository, clipboard, selectedQuestions, pdfSaver, hasAllFilesAccess) } }
    }
}
