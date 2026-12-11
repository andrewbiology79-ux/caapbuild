package com.questionbank.app.ui.paper

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import com.questionbank.app.data.local.entity.PaperQuestionItemsEntity
import com.questionbank.app.data.repository.PaperSnapshotCodec
import com.questionbank.app.data.repository.SelectedQuestionStore
import com.questionbank.app.domain.paper.DraftCard
import com.questionbank.app.domain.paper.EditorInfo
import com.questionbank.app.domain.paper.EditorOverride
import com.questionbank.app.domain.paper.PaperEditor
import com.questionbank.app.domain.paper.PaperEditorDraft
import com.questionbank.app.domain.paper.PaperEditorTexts
import com.questionbank.app.domain.repository.MissingQuestionException
import com.questionbank.app.domain.repository.PaperRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import org.json.JSONArray
import org.json.JSONObject

/**
 * What the editor shows of one card besides the draft: the saved snapshot, the saved paper-only edit, its pictures and the
 * "আগে ব্যবহৃত" warning. Read once when the editor opens (or when a card is added); the draft holds everything the person changes.
 */
data class EditorCardView(
    val itemId: String,
    val snapshotJson: String,
    val savedOverride: PaperItemOverridesEntity?,
    /** Pictures of the stimulus placed BELOW its text - shown after the stimulus. */
    val stimulusImages: List<PaperImagesEntity>,
    /** Pictures of the solution - shown with the solution. */
    val solutionImages: List<PaperImagesEntity>,
    val usedBefore: String?,
    /** Pictures of the stimulus placed ABOVE its text (STIMULUS_TOP) - shown before the stimulus. */
    val topStimulusImages: List<PaperImagesEntity> = emptyList(),
)

data class PaperEditorUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val draft: PaperEditorDraft? = null,
    val views: Map<String, EditorCardView> = emptyMap(),
    val saving: Boolean = false,
    val adding: Boolean = false,
    /** True after a save try was stopped by a blocking error: the boxes show their errors from then on. */
    val showErrors: Boolean = false,
)

/**
 * Plan 2026-12-01, step F (part 2): the question-paper editor. It works on a [PaperEditorDraft] in memory and writes it with
 * ONE `savePaperEdits`, so leaving with unsaved changes can be asked about. The one exception is "add the selected questions":
 * that is its own all-or-nothing write, and the new cards then count as saved.
 */
class PaperEditorViewModel(
    private val repository: PaperRepository,
    private val paperId: String,
    private val selectedQuestions: SelectedQuestionStore? = null,
) : ViewModel() {
    private val uiState = MutableStateFlow(PaperEditorUiState())
    val state: StateFlow<PaperEditorUiState> = uiState

    private val messageFlow = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = messageFlow

    /** How many question cards are selected in the collection (they can be added to this paper). */
    val pickedCount: StateFlow<Int> = (selectedQuestions?.items?.map { it.size } ?: MutableStateFlow(0))
        .stateIn(viewModelScope, SharingStarted.Eagerly, 0)

    init {
        viewModelScope.launch { load() }
    }

    fun consumeMessage() {
        messageFlow.value = null
    }

    // ---- loading

    private suspend fun load() {
        try {
            val paper = repository.loadPaper(paperId)
            if (paper == null) {
                uiState.value = PaperEditorUiState(loading = false, notFound = true)
                return
            }
            val items = repository.observeItems(paperId).first()
            val views = LinkedHashMap<String, EditorCardView>()
            val cards = ArrayList<Triple<String, String?, Double>>()
            for (item in items) {
                val view = readView(item)
                views[item.itemId] = view
                cards += Triple(item.itemId, item.sectionId, savedMarksOf(item, view.savedOverride))
            }
            val info = PaperEditorDraft.infoOf(paper.title, paper.subjectLine, paper.durationText, paper.noteText, paper.totalMarks)
            uiState.value = PaperEditorUiState(loading = false, draft = PaperEditorDraft.open(paperId, info, cards), views = views)
        } catch (error: Exception) {
            if (error is CancellationException) throw error
            uiState.value = PaperEditorUiState(loading = false, notFound = true)
            messageFlow.value = PaperEditorTexts.failed(error.message)
        }
    }

    private fun savedMarksOf(item: PaperQuestionItemsEntity, override: PaperItemOverridesEntity?): Double =
        item.marksOverride ?: override?.marksOverride ?: PaperSnapshotCodec.marks(item.snapshotJson)

    private suspend fun readView(item: PaperQuestionItemsEntity): EditorCardView {
        val override = repository.loadItemOverride(item.itemId)
        val images = repository.loadItemImages(item.itemId)
        val links = repository.loadItemImageLinks(item.itemId)
        val placements = links.associate { it.paperImageId to it.placement }
        val positions = links.associate { it.paperImageId to it.position }
        val ordered = images.sortedWith(compareBy({ positions[it.paperImageId] ?: Long.MAX_VALUE }, { it.paperImageId }))
        val (solutionImages, stimulusAll) = ordered.partition { placements[it.paperImageId] == "SOLUTION" }
        val (topStimulusImages, stimulusImages) = stimulusAll.partition { placements[it.paperImageId] == "STIMULUS_TOP" }
        val uses = repository.loadPaperUsesOfQuestions(PaperSnapshotCodec.questionIds(item.snapshotJson))
        return EditorCardView(
            itemId = item.itemId,
            snapshotJson = item.snapshotJson,
            savedOverride = override,
            stimulusImages = stimulusImages,
            solutionImages = solutionImages,
            usedBefore = PaperEditor.usedBeforeText(uses, paperId),
            topStimulusImages = topStimulusImages,
        )
    }

    // ---- the draft

    private fun changeDraft(transform: (PaperEditorDraft) -> PaperEditorDraft) {
        uiState.update { current ->
            val draft = current.draft ?: return@update current
            current.copy(draft = transform(draft))
        }
    }

    fun updateInfo(info: EditorInfo) = changeDraft { it.withInfo(info) }

    fun setMarksText(itemId: String, text: String) = changeDraft { it.withMarksText(itemId, text) }

    fun move(itemId: String, direction: Int) = changeDraft { it.moved(itemId, direction) }

    fun remove(itemId: String) = changeDraft { it.withRemoved(itemId) }

    /** Applies a paper-only edit to the draft. Returns the Bengali problem text (the edit is then not applied), or null when it was applied. */
    fun applyOverride(itemId: String, edit: EditorOverride): String? {
        val problem = PaperEditor.overrideError(edit) { raw -> isJson(raw) }
        if (problem != null) return problem
        changeDraft { it.withOverride(itemId, edit) }
        return null
    }

    private fun isJson(raw: String): Boolean =
        runCatching { JSONObject(raw) }.isSuccess || runCatching { JSONArray(raw) }.isSuccess

    // ---- saving

    /** Saves the whole draft in one write; [onSaved] runs after a successful save. */
    fun save(onSaved: () -> Unit = {}) {
        val current = uiState.value
        val draft = current.draft ?: return
        if (current.saving) return
        val request = draft.toRequest()
        if (request == null) {
            uiState.update { it.copy(showErrors = true) }
            messageFlow.value = draft.blockingError()
            return
        }
        uiState.update { it.copy(saving = true) }
        viewModelScope.launch {
            try {
                val ok = repository.savePaperEdits(paperId, request)
                if (ok) {
                    load()
                    messageFlow.value = PaperEditorTexts.SAVED
                    onSaved()
                } else {
                    uiState.update { it.copy(saving = false) }
                    messageFlow.value = PaperEditor.CHANGED_ELSEWHERE
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                uiState.update { it.copy(saving = false) }
                messageFlow.value = PaperEditorTexts.failed(error.message)
            }
        }
    }

    // ---- adding the selected question cards

    /** Adds the cards selected in the collection to the end of this paper (a separate all-or-nothing write), then empties the selection. */
    fun addSelectedCards() {
        val store = selectedQuestions ?: return
        val picked = store.items.value
        if (picked.isEmpty() || uiState.value.adding || uiState.value.draft == null) return
        uiState.update { it.copy(adding = true) }
        viewModelScope.launch {
            try {
                val newIds = repository.addCardsToPaper(paperId, picked)
                if (newIds.isEmpty()) {
                    messageFlow.value = PaperEditorTexts.addFailed(null)
                } else {
                    val rows = repository.observeItems(paperId).first().associateBy { it.itemId }
                    val addedCards = ArrayList<DraftCard>()
                    val marksById = LinkedHashMap<String, Double>()
                    val addedViews = LinkedHashMap<String, EditorCardView>()
                    for (id in newIds) {
                        val row = rows[id] ?: continue
                        val view = readView(row)
                        val marks = savedMarksOf(row, view.savedOverride)
                        addedViews[id] = view
                        marksById[id] = marks
                        addedCards += PaperEditorDraft.cardOf(id, row.sectionId, marks)
                    }
                    uiState.update { current ->
                        val draft = current.draft ?: return@update current
                        current.copy(draft = draft.withAddedCards(addedCards, marksById), views = current.views + addedViews)
                    }
                    store.clear()
                    messageFlow.value = PaperEditorTexts.added(addedCards.size)
                }
            } catch (error: MissingQuestionException) {
                store.requestPrune()
                messageFlow.value = PaperEditorTexts.ADD_MISSING
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                messageFlow.value = PaperEditorTexts.addFailed(error.message)
            } finally {
                uiState.update { it.copy(adding = false) }
            }
        }
    }

    companion object {
        fun factory(repository: PaperRepository, paperId: String, selectedQuestions: SelectedQuestionStore? = null) =
            viewModelFactory { initializer { PaperEditorViewModel(repository, paperId, selectedQuestions) } }
    }
}
