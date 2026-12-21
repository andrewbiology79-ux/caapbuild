package com.questionbank.app.ui.concept

import com.questionbank.app.domain.question.QuestionGroupKey
import android.net.Uri
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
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
    /** Stores a picked picture and returns its id (ImagePipeline.importImage of the card's own scope). Null: pictures cannot be added. */
    private val importImage: (suspend (Uri) -> String)? = null,
    /** Deletes a picture of this editor that nothing uses any more; the image reference check refuses a picture still in use. */
    private val dropImage: suspend (imageId: String) -> Unit = {},
) : ViewModel() {
    /** True for the concept of a whole topic / chapter; the screens then word their messages for that. */
    val isContainer: Boolean get() = QuestionGroupKey.isContainer(groupKey)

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

    /** True while a picked picture is being stored (the picture buttons wait). */
    var importing by mutableStateOf(false)
        private set

    /** Why the last picture could not be added or replaced; cleared by the next change. */
    var imageError by mutableStateOf<String?>(null)
        private set

    /** Pictures stored by this editor session; the ones the editor no longer holds are cleaned up (never one still in use). */
    private val imageLock = Mutex()
    private val sessionImages = java.util.Collections.synchronizedSet(mutableSetOf<String>())
    /** Pictures of the stored concept as opened; the ones a save leaves out are cleaned up after that save. */
    private var savedImages: Set<String> = emptySet()
    private var baseUpdatedAt: Long? = null
    private var storedCategoryId: String? = null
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
            storedCategoryId = concept?.categoryId
            savedImages = concept?.parts?.mapNotNull { it.imageId }?.toSet().orEmpty()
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
        imageError = null
        restoredFromDraft = false
        currentCategory = categoryOf(next.categoryId)
        scheduleDraftWrite(next)
    }

    /** The add buttons: the new box goes right before the box [beforeKey]; null puts it at the end. */
    fun addText(beforeKey: String? = null) = change { it.addText(newKey(), beforeKey) }
    fun addHeading(beforeKey: String? = null) = change { it.addHeading(newKey(), beforeKey) }
    fun addImage(imageId: String, beforeKey: String? = null) = change { it.addImage(newKey(), imageId, beforeKey) }

    /** Stores the picked picture and adds it as a new picture box before the box [beforeKey] (null: at the end). */
    fun addPicture(uri: Uri, beforeKey: String? = null) = pickPicture(uri, replaceKey = null, beforeKey = beforeKey)

    /** Stores the picked picture and puts it into the existing picture box [key]. */
    fun replacePicture(key: String, uri: Uri) = pickPicture(uri, replaceKey = key, beforeKey = null)

    /** The picture editor stored an edited copy [imageId]; it goes into the picture box [key]. */
    fun usePictureEdit(key: String, imageId: String) {
        scope.launch {
            imageLock.withLock {
                if (!finished) change { it.replaceImage(key, imageId) }
                sessionImages.add(imageId)
            }
            dropSessionImages { editor?.imageIds().orEmpty() }
        }
    }

    private fun pickPicture(uri: Uri, replaceKey: String?, beforeKey: String?) {
        val importer = importImage ?: return
        if (editor == null || finished || saving || importing) return
        importing = true
        imageError = null
        scope.launch {
            try {
                val imageId = importer(uri)
                // Putting the picture into the editor and into the session list is ONE step under the lock, so a cleanup
                // running at the same time on another thread sees both or neither (never "in the list but not in the editor").
                imageLock.withLock {
                    if (!finished) {
                        if (replaceKey == null) addImage(imageId, beforeKey) else change { it.replaceImage(replaceKey, imageId) }
                    }
                    sessionImages.add(imageId)
                }
                // Not used after all (the box was removed meanwhile, or the editor is finished or saving): it goes again.
                dropSessionImages { editor?.imageIds().orEmpty() }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                imageError = imageMessage(error)
            } finally {
                importing = false
            }
        }
    }

    /**
     * Deletes the pictures of this session that [keep] (read under the lock, right before) does not hold. A picture that
     * is still referenced anywhere (a saved concept, a draft) is refused by the image check and stays.
     */
    private suspend fun dropSessionImages(keep: () -> Set<String>) {
        imageLock.withLock {
            val holding = keep()
            val candidates = synchronized(sessionImages) { sessionImages.filterNot { it in holding } }
            for (imageId in candidates) {
                safely { dropImage(imageId) }
                sessionImages.remove(imageId)
            }
        }
    }

    fun editText(key: String, text: String) = change { it.editText(key, text) }
    fun remove(key: String) = change { it.remove(key, newKey()) }
    fun setCategory(id: String?) = change { it.setCategory(id) }
    fun setMode(mode: EditorMode) = change { it.setMode(mode) }

    /** Called after "＋ নতুন ক্যাটাগরি" made a category: it appears in the list and is chosen. */
    suspend fun refreshCategories(choose: String? = null) {
        try {
            allCategories = repository.allCategories()
            categories = allCategories.filterNot { it.archived }
            val chosen = categoryOf(editor?.categoryId)
            when {
                choose != null -> setCategory(choose)
                // Deleted, or archived and not the concept's own, on the management page: saving it would fail.
                editor?.categoryId != null && (chosen == null || (chosen.archived && chosen.id != storedCategoryId)) -> setCategory(null)
                else -> currentCategory = chosen
            }
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
        }
    }

    /** Makes a category and chooses it. Returns null when done, otherwise the message for the dialog. */
    suspend fun createCategory(name: String, color: String): String? {
        val result = repository.addCategory(name, color)
        if (result is ConceptCategoryResult.Done) refreshCategories(choose = result.category.id)
        return conceptCategoryMessage(result)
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
            safely { dropSessionImages { editor?.imageIds().orEmpty() } }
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
                draftScope.launch {
                    writeLock.withLock {
                        safely { drafts.discard(groupKey) }
                        // Saved pictures are referenced by the concept now (the check refuses them); replaced or removed ones go.
                        safely { dropSessionImages { state.imageIds() } }
                        // The image check refuses a picture that another concept or card still uses.
                        (savedImages - state.imageIds()).forEach { imageId -> safely { dropImage(imageId) } }
                    }
                }.join()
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
            draftScope.launch {
                writeLock.withLock {
                    safely { drafts.discard(groupKey) }
                    safely { dropSessionImages { emptySet() } }
                }
            }.join()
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

        fun imageMessage(error: Exception): String {
            val reason = error.message?.takeIf { it.isNotBlank() }
            return if (reason == null) "ছবি যোগ করা যায়নি।" else "ছবি যোগ করা যায়নি: $reason"
        }

        fun factory(create: () -> ConceptEditorViewModel) = viewModelFactory { initializer { create() } }
    }
}
