package com.questionbank.app.ui.concept

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptEditorDraft
import com.questionbank.app.domain.concept.ConceptEditorDraftCodec
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.editor.EditorMode
import com.questionbank.app.domain.repository.ConceptDraftRepository
import com.questionbank.app.domain.repository.ConceptRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

enum class ConceptEditorLoad { LOADING, READY, FAILED, CARD_MISSING }

/**
 * The concept editor of ONE card (step C3-ক: logic only, no screen yet). [repository] and [drafts] belong to the card's own
 * scope, so a Type CQ editor can never touch a Chapter CQ concept. Typing is written to a draft after a short pause;
 * the draft goes away on save or discard. [draftScope] outlives the screen, so a write that has started is never lost
 * when the screen closes.
 */
class ConceptEditorViewModel(
    private val repository: ConceptRepository,
    private val drafts: ConceptDraftRepository,
    private val groupKey: String,
    private val draftScope: CoroutineScope,
    private val newKey: () -> String = { UUID.randomUUID().toString() },
    private val draftDelayMs: Long = 400L,
    /** Tests give their own scope; the app uses viewModelScope. */
    uiScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope: CoroutineScope = uiScope ?: viewModelScope

    var load by mutableStateOf(ConceptEditorLoad.LOADING)
        private set
    var editor by mutableStateOf<ConceptEditorState?>(null)
        private set

    /** Categories to pick from: archived ones are not included (plan §1.6). */
    var categories by mutableStateOf<List<ConceptCategory>>(emptyList())
        private set

    /** The category the concept has now, archived or not, so it stays visible as the chosen one (plan §9). */
    var currentCategory by mutableStateOf<ConceptCategory?>(null)
        private set
    var restoredFromDraft by mutableStateOf(false)
        private set

    /** The concept was changed elsewhere after this draft began; the screen may warn before saving over it. */
    var draftIsStale by mutableStateOf(false)
        private set
    var saving by mutableStateOf(false)
        private set
    var saveError by mutableStateOf<String?>(null)
        private set

    /** Set after a successful save or a discard: the screen closes and nothing is written any more. */
    var finished by mutableStateOf(false)
        private set
    var saved by mutableStateOf(false)
        private set

    private var baseUpdatedAt: Long? = null
    private var allCategories: List<ConceptCategory> = emptyList()
    private var writeJob: Job? = null
    private var version = 0L
    private var lastWritten = 0L
    private val writeLock = Mutex()

    val hasUnsavedChanges: Boolean get() = !finished && editor?.isDirty == true

    init {
        scope.launch { open() }
    }

    fun reload() {
        load = ConceptEditorLoad.LOADING
        scope.launch { open() }
    }

    private suspend fun open() {
        try {
            if (!repository.cardExists(groupKey)) {
                safely { drafts.discard(groupKey) }
                load = ConceptEditorLoad.CARD_MISSING
                return
            }
            val concept = repository.load(groupKey)
            allCategories = repository.allCategories()
            categories = allCategories.filterNot { it.archived }
            baseUpdatedAt = concept?.updatedAt
            val draft = ConceptEditorDraftCodec.decode(drafts.load(groupKey))?.takeIf { it.groupKey == groupKey }
            val opened = if (draft != null) fromDraft(draft, concept) else ConceptEditorState.open(groupKey, concept, newKey)
            restoredFromDraft = draft != null
            draftIsStale = draft != null && draft.baseUpdatedAt != concept?.updatedAt
            editor = opened
            currentCategory = categoryOf(opened.categoryId)
            load = ConceptEditorLoad.READY
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            load = ConceptEditorLoad.FAILED
        }
    }

    /** A draft keeps its boxes; a category that is gone, or archived and not the concept's own, is dropped (saving it would fail). */
    private fun fromDraft(draft: ConceptEditorDraft, concept: Concept?): ConceptEditorState {
        val category = draft.categoryId?.let { id -> allCategories.firstOrNull { it.id == id } }
        val usable = category != null && (!category.archived || category.id == concept?.categoryId)
        return ConceptEditorState(
            groupKey = groupKey,
            parts = draft.parts,
            categoryId = if (usable) category?.id else null,
            mode = draft.mode,
            baseline = ConceptEditorState.baselineOf(concept),
        )
    }

    private fun categoryOf(id: String?): ConceptCategory? = id?.let { wanted -> allCategories.firstOrNull { it.id == wanted } }

    private fun change(transform: (ConceptEditorState) -> ConceptEditorState) {
        val current = editor ?: return
        if (finished || saving) return
        val next = transform(current)
        if (next == current) return
        editor = next
        saveError = null
        restoredFromDraft = false
        currentCategory = categoryOf(next.categoryId)
        scheduleDraftWrite(next)
    }

    fun addText() = change { it.addText(newKey()) }
    fun addHeading() = change { it.addHeading(newKey()) }
    fun addImage(imageId: String) = change { it.addImage(newKey(), imageId) }
    fun editText(key: String, text: String) = change { it.editText(key, text) }
    fun remove(key: String) = change { it.remove(key, newKey()) }
    fun setCategory(id: String?) = change { it.setCategory(id) }
    fun setMode(mode: EditorMode) = change { it.setMode(mode) }

    /** Called after "＋ নতুন ক্যাটাগরি" made a category: it appears in the list and is chosen. */
    suspend fun refreshCategories(choose: String? = null) {
        try {
            allCategories = repository.allCategories()
            categories = allCategories.filterNot { it.archived }
            if (choose != null) setCategory(choose) else currentCategory = categoryOf(editor?.categoryId)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }

    private fun scheduleDraftWrite(state: ConceptEditorState) {
        val mine = ++version
        writeJob?.cancel()
        writeJob = scope.launch {
            delay(draftDelayMs)
            persist(mine, state)
        }
    }

    /** Writes the newest unsaved change right now (the screen calls this when it stops, e.g. in onPause). */
    fun flushDraft() {
        val state = editor ?: return
        if (finished || version == lastWritten) return
        writeJob?.cancel()
        val mine = version
        draftScope.launch { persist(mine, state) }
    }

    private suspend fun persist(mine: Long, state: ConceptEditorState) {
        writeLock.withLock {
            // An older write never overtakes a newer one, and nothing is written after save or discard.
            if (finished || mine < lastWritten) return
            safely {
                if (state.isDirty) {
                    val draft = ConceptEditorDraft(groupKey, state.categoryId, state.mode, state.parts, baseUpdatedAt)
                    drafts.save(groupKey, ConceptEditorDraftCodec.encode(draft))
                } else {
                    drafts.discard(groupKey)
                }
            }
            lastWritten = mine
        }
    }

    fun save() {
        val state = editor ?: return
        if (finished || saving) return
        saving = true
        saveError = null
        writeJob?.cancel()
        scope.launch {
            val result = try {
                repository.save(groupKey, state.savableParts(), state.categoryId)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                ConceptSaveResult.Failed(error.message ?: error.javaClass.simpleName)
            }
            if (result is ConceptSaveResult.Saved) {
                finished = true
                saved = true
                // The draft must go even if the screen closes now, so it runs in the longer-lived scope.
                draftScope.launch { writeLock.withLock { safely { drafts.discard(groupKey) } } }.join()
            } else {
                saveError = messageOf(result)
            }
            saving = false
        }
    }

    /** "বাতিল": throws the unsaved changes away, with their draft. */
    fun discard() {
        if (finished) return
        finished = true
        writeJob?.cancel()
        scope.launch {
            draftScope.launch { writeLock.withLock { safely { drafts.discard(groupKey) } } }.join()
        }
    }

    override fun onCleared() {
        // A change that is still waiting for its pause is written now, in the longer-lived scope.
        val state = editor
        if (!finished && state != null && version != lastWritten) {
            val mine = version
            draftScope.launch { persist(mine, state) }
        }
        super.onCleared()
    }

    private suspend fun safely(block: suspend () -> Unit) {
        try {
            block()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            // A failed draft write never blocks editing; the next change tries again.
        }
    }

    companion object {
        fun messageOf(result: ConceptSaveResult): String = when (result) {
            is ConceptSaveResult.Saved -> ""
            ConceptSaveResult.Empty -> "কনসেপ্ট খালি। অন্তত একটি হেডিং, লেখা বা ছবি দিন।"
            ConceptSaveResult.CardMissing -> "কার্ডটি আর নেই, তাই কনসেপ্ট সংরক্ষণ করা গেল না।"
            ConceptSaveResult.CategoryMissing -> "বাছা ক্যাটাগরিটি আর পাওয়া যাচ্ছে না। অন্য ক্যাটাগরি বাছুন বা ক্যাটাগরি বাদ দিন।"
            ConceptSaveResult.ImageMissing -> "একটি ছবি খুঁজে পাওয়া যাচ্ছে না। ছবিটি মুছে আবার যোগ করুন।"
            is ConceptSaveResult.Failed -> "সংরক্ষণ করা যায়নি: ${result.message}"
        }

        fun factory(create: () -> ConceptEditorViewModel) = viewModelFactory { initializer { create() } }
    }
}
