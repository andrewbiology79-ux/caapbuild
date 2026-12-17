package com.questionbank.app.ui.question

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportBoardAdd
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.cqimport.CqImportDuplicates
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.LegacyImportNotice
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.DuplicateKind
import com.questionbank.app.domain.cqimport.ImportSaveReport
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.cqimport.ImportDocument
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** What the preview page shows (plan 2026-11-29, step 5). */
sealed interface ImportPageState {
    /** Nothing read yet (e.g. waiting for the all-files permission). */
    data object Idle : ImportPageState

    data object Loading : ImportPageState

    /** Nothing can be shown but [message] (it says which path was searched). */
    data class Problem(val message: String) : ImportPageState

    /** The folder holds several JSON files: the person picks one. */
    data class Choose(val names: List<String>) : ImportPageState

    data class Ready(
        val jsonName: String,
        val items: List<PreviewItem>,
        val counts: PreviewCounts,
        /** Plan ফ৪-ক-২: why a concept of this page will not be stored; null = it is stored. */
        val conceptNote: String? = null,
        val fileIssues: List<ImportIssue>,
        val aiNotes: List<String>,
        /** [com.questionbank.app.domain.cqimport.FolderImageMatcher.key] -> the picture file, for the cards. */
        val imageFiles: Map<String, File>,
        val boards: List<BoardItem>,
        /** Step 5ক: the "নতুন বোর্ড (অ্যাপে নেই)" panel rows, the person's decisions (key -> decision) and the last board message. */
        val newBoards: List<NewBoard> = emptyList(),
        val decisions: Map<String, BoardDecision> = emptyMap(),
        val boardMessage: String? = null,
        /** Step 6: the questions the person left out of the import (file position + name), in file order. */
        val removed: List<RemovedItem> = emptyList(),
        /** Step 7-2: possible duplicates by file position (a warning only), "যুক্ত করুন" progress (done to total, null = not running) and the last result. */
        val duplicates: Map<Int, DuplicateKind> = emptyMap(),
        val saving: Pair<Int, Int>? = null,
        val result: ImportSaveReport? = null,
    ) : ImportPageState
}

/** A question the person left out of the import; [index] is its position in the file. */
data class RemovedItem(val index: Int, val name: String)

/**
 * Step 5 of the plan 2026-11-29: reads the import folder and builds the preview. Nothing is written to the database here
 * (plan 6.4): the page is a pure function of (folder, board catalog); steps 5ক-7 add the person's decisions, edits and the save.
 *
 * @param isReadable the picture check ([ImportStorageAccess.isDecodableImage] in the app; a plain size check in tests).
 */
class CqImportViewModel(
    private val repository: TypeCqQuestionRepository,
    /** Plan ফ৪: stores a question together with its concept in one transaction (Type CQ: the repository; Chapter CQ: see AppNavHost). No default. */
    private val conceptSaver: CqImportConceptSaver,
    /** The topic (Type CQ) or chapter (Chapter CQ, plan P4) the page was opened from (plan 1.4): every question is added there. */
    private val topicId: String,
    /** Imports one folder picture into the app's image store and returns its image id ([ImagePipeline.importImage] with sha256 reuse in the app). */
    private val importPicture: suspend (File) -> String = { error("ছবি আমদানির ব্যবস্থা দেওয়া হয়নি") },
    /** The scope's own import folder ([CqImportFolder.folderFor]); no default, so Type and Chapter can never read the same one by accident (plan ফ১). */
    private val folder: File,
    private val isReadable: (File) -> Boolean = { it.length() > 0L },
    private val io: CoroutineDispatcher = Dispatchers.IO,
    /** Plan P4: the failure text for a container that is gone (Type: topic, default; Chapter: "অধ্যায়টি আর পাওয়া যাচ্ছে না।"). */
    private val containerMissingText: String = "টপিকটি আর পাওয়া যাচ্ছে না।",
) : ViewModel() {

    private sealed interface Read {
        data object Idle : Read
        data object Loading : Read
        data class Problem(val message: String) : Read
        data class Choose(val names: List<String>) : Read
        data class Done(val jsonName: String, val document: ImportDocument, val images: Map<String, File>) : Read
    }

    private val read = MutableStateFlow<Read>(Read.Idle)

    /**
     * Plan ফ১-খ: old JSON files, pictures or the old "Multi Create" folder lying directly in the parent of the scope folders (null = none).
     * Only looked at, never moved or deleted; read again with every folder read, so it goes away once the person moved the files.
     */
    private val legacyNote = MutableStateFlow<String?>(null)
    val legacyNotice: StateFlow<String?> = legacyNote

    private var chosenJson: String? = null
    private var job: Job? = null

    /** null until the first catalog arrives, so no board is called "unknown" just because the catalog is still loading. */
    private val catalog: StateFlow<List<BoardItem>?> = repository.observeBoards()
        .map<List<BoardItem>, List<BoardItem>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Step 5ক: the person's board decisions, by [com.questionbank.app.domain.question.BoardRules.boardMatchKey]. Kept in memory only. */
    private val decisions = MutableStateFlow<Map<String, BoardDecision>>(emptyMap())
    private val boardMessage = MutableStateFlow<String?>(null)

    /** Step 6: file positions of the questions the person removed from the preview (in memory only; a fresh read of the folder clears them). */
    private val removedIndexes = MutableStateFlow<Set<Int>>(emptySet())

    /** Step 6: the drafts the person changed in the editor, by file position. In memory only; a fresh read of the folder clears them. */
    private val editedDrafts = MutableStateFlow<Map<Int, DraftText>>(emptyMap())

    /** Per edited question: the board tags its editor has been shown (see [CqImportPreview.seenBoards]). */
    private val editBases = HashMap<Int, DraftText>()

    /** Category and rating picks of the preview cards, by file position. Kept apart from [editedDrafts]. */
    private val cardPicks = MutableStateFlow<Map<Int, List<(DraftText) -> DraftText>>>(emptyMap())

    /** Step 7-2: file positions that are saved in the database now; the page no longer shows them. A fresh read of the folder clears this. */
    private val addedIndexes = MutableStateFlow<Set<Int>>(emptySet())

    private data class SaveUi(val progress: Pair<Int, Int>? = null, val report: ImportSaveReport? = null)

    private val saveUi = MutableStateFlow(SaveUi())

    /** The cards of the topic now, for the duplicate warning. null until the first emission. */
    private val existingGroups: StateFlow<List<SavedGroup>?> = repository.observeGroups(topicId)
        .map<List<SavedGroup>, List<SavedGroup>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    private data class PersonChoices(
        val gone: Set<Int>,
        val edits: Map<Int, DraftText>,
        val added: Set<Int>,
        val saveUi: SaveUi,
        val existing: List<SavedGroup>,
        val picks: Map<Int, List<(DraftText) -> DraftText>> = emptyMap(),
    )

    private val personChoices = combine(removedIndexes, editedDrafts, addedIndexes, saveUi, existingGroups) { gone, edits, added, ui, existing ->
        PersonChoices(gone, edits, added, ui, existing.orEmpty())
    }.combine(cardPicks) { person, picks -> person.copy(picks = picks) }

    val state: StateFlow<ImportPageState> = combine<Read, List<BoardItem>?, Map<String, BoardDecision>, String?, PersonChoices, ImportPageState>(
        read, catalog, decisions, boardMessage, personChoices,
    ) { r, boards, decided, message, choices ->
        val gone = choices.gone
        val edits = choices.edits
        val added = choices.added
        when (r) {
            Read.Idle -> ImportPageState.Idle
            Read.Loading -> ImportPageState.Loading
            is Read.Problem -> ImportPageState.Problem(r.message)
            is Read.Choose -> ImportPageState.Choose(r.names)
            is Read.Done -> if (boards == null) ImportPageState.Loading else {
                val built = CqImportPreview.buildAll(r.document, CqImportBoards.resolver(boards, decided)).map { item ->
                    val shown = edits[item.draft.source.index]?.let { CqImportPreview.withEditedDraft(item, it, r.images.keys, editBases[item.draft.source.index]) } ?: item
                    CqImportPreview.withPicks(shown, choices.picks[item.draft.source.index])
                }
                val split = CqImportPreview.split(built.filter { it.draft.source.index !in added }, gone)
                val items = split.kept
                ImportPageState.Ready(
                    jsonName = r.jsonName,
                    items = items,
                    conceptNote = conceptSaver.unsupportedReason,
                    counts = CqImportPreview.counts(items, r.document.fileWarningCount),
                    fileIssues = r.document.fileIssues,
                    aiNotes = r.document.aiNotes,
                    imageFiles = r.images,
                    boards = boards,
                    // A removed question no longer asks for a board decision (its board tags are whatever the person chose).
                    newBoards = CqImportBoards.newBoards(r.document.questions.filter { it.index !in gone && it.index !in added }, boards, decided),
                    decisions = decided,
                    boardMessage = message,
                    removed = split.removed.map { RemovedItem(it.draft.source.index, it.displayName) },
                    duplicates = CqImportDuplicates.find(items, choices.existing),
                    saving = choices.saveUi.progress,
                    result = choices.saveUi.report,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportPageState.Idle)

    /**
     * "যোগ করুন": the one place where the preview writes to the database: the board is added to the catalog. The decision keeps
     * the picked [years] (in memory only) and also ties the written name [key] to the board when the person changed name and code.
     */
    fun addBoard(key: String, code: String, name: String, years: List<Int>) {
        if (years.isEmpty()) return
        viewModelScope.launch {
            val result = CqImportBoardAdd.add(code, name, repository.observeBoards().first(), repository::addCustomBoard)
            if (result is AddBoardResult.Added) {
                decisions.value = decisions.value + (key to BoardDecision.Added(result.board.code, years))
            }
            boardMessage.value = CqImportBoardAdd.errorText(result)
        }
    }

    /** A fresh read of the files forgets the picked years; the written name stays tied to the added board. */
    private fun forgetPickedYears() {
        decisions.value = decisions.value.mapValues { (_, d) -> if (d is BoardDecision.Added) BoardDecision.MapTo(d.code) else d }
    }

    /** "মেলান": use the existing board [code] for the written name [key]. A code that is not in the current catalog is refused (findings risk 4). */
    fun mapBoard(key: String, code: String) {
        if (catalog.value?.any { it.code == code } != true) {
            boardMessage.value = "এই বোর্ডটি আর তালিকায় নেই; আবার বাছুন।"
            return
        }
        boardMessage.value = null
        decisions.value = decisions.value + (key to BoardDecision.MapTo(code))
    }

    /** "বাদ দিন": the tag is left out of every question that writes it; the questions are not blocked. */
    fun dropBoard(key: String) {
        boardMessage.value = null
        decisions.value = decisions.value + (key to BoardDecision.Drop)
    }

    /** "বাদ দিন" on a card: the question is left out of the import (nothing is deleted from the file). */
    fun removeQuestion(index: Int) {
        removedIndexes.value = removedIndexes.value + index
    }

    /** "ফিরিয়ে আনুন": the question is part of the import again. */
    fun restoreQuestion(index: Int) {
        removedIndexes.value = removedIndexes.value - index
    }

    /** The draft the editor starts from for the question at file position [index], or null when it is not on the page. */
    fun draftOf(index: Int): DraftText? =
        (state.value as? ImportPageState.Ready)?.items?.firstOrNull { it.draft.source.index == index }?.draft?.draft

    /** The AI's notes that belong to the question at file position [index] (empty when it has none). */
    fun aiNotesOf(index: Int): List<String> {
        val ready = state.value as? ImportPageState.Ready ?: return emptyList()
        val id = ready.items.firstOrNull { it.draft.source.index == index }?.draft?.source?.id ?: return emptyList()
        return com.questionbank.app.domain.cqimport.AiNoteMatcher.notesFor(id, ready.aiNotes)
    }

    /** Step 6: the person confirmed the editor; the edited draft replaces the converted one for this question. */
    fun pick(index: Int, change: (DraftText) -> DraftText) {
        cardPicks.value = cardPicks.value + (index to (cardPicks.value[index].orEmpty() + change))
    }

    fun applyEdit(index: Int, draft: DraftText) {
        draftOf(index)?.let { editBases[index] = CqImportPreview.seenBoards(editBases[index], it) }
        editedDrafts.value = editedDrafts.value + (index to draft)
        cardPicks.value = cardPicks.value - index // the edited draft already holds them
    }

    /** "মূল ফাইলের মতো করুন": the edit is forgotten and the question is the one read from the file again. */
    fun revertEdit(index: Int) {
        editBases.remove(index)
        editedDrafts.value = editedDrafts.value - index
        cardPicks.value = cardPicks.value - index
    }

    /**
     * "যুক্ত করুন" (step 7-2): adds every question that can be added, one by one ([CqImportSaver]); the ones that fail or are blocked stay on the
     * page (plan 6.7). The questions that were saved leave the page. Does nothing while a run is going.
     */
    fun addAll() {
        val ready = state.value as? ImportPageState.Ready ?: return
        if (saveUi.value.progress != null) return
        val items = ready.items
        val total = items.count { it.canAdd }
        saveUi.value = SaveUi(progress = 0 to total)
        viewModelScope.launch {
            val saver = CqImportSaver(
                topicId = topicId,
                catalogCodes = { repository.observeBoards().first().map { it.code }.toSet() },
                importImage = { key ->
                    val file = ready.imageFiles[key] ?: error("ছবির ফাইল ফোল্ডারে পাওয়া যায়নি")
                    withContext(io) { importPicture(file) }
                },
                conceptSaver = conceptSaver,
                containerMissingText = containerMissingText,
            )
            var report: ImportSaveReport? = null
            try {
                report = saver.run(items) { done, all -> saveUi.value = SaveUi(progress = done to all) }
            } finally {
                // Questions saved before an unexpected stop stay in the database; if the run did not finish, the page may offer them again (with the duplicate warning).
                report?.let { addedIndexes.value = addedIndexes.value + it.addedIndexes }
                saveUi.value = SaveUi(progress = null, report = report)
            }
        }
    }

    /** Asked when the person presses back. */
    internal fun leaveCheck(): ImportLeave {
        val added = addedIndexes.value
        val touched = removedIndexes.value + editedDrafts.value.keys + cardPicks.value.keys
        return importLeave(
            changed = (touched - added).isNotEmpty(),
            boardDecided = decisions.value.isNotEmpty(),
            allAdded = added.isNotEmpty() && (state.value as? ImportPageState.Ready)?.items?.isEmpty() == true,
            saving = saveUi.value.progress != null,
        )
    }

    /** Closes the result message. */
    fun dismissResult() {
        if (saveUi.value.progress == null) saveUi.value = SaveUi()
    }

    /** "বদলান": forgets the decision for [key], the board waits again. */
    fun undoBoardDecision(key: String) {
        boardMessage.value = null
        decisions.value = decisions.value - key
    }

    /** Reads the folder again (first open, back from Settings, "আবার চেষ্টা"). Keeps the JSON the person picked. */
    fun refresh() = load(chosenJson)

    /** The person picked [name] from the list of several JSON files. */
    fun choose(name: String) {
        chosenJson = name
        load(name)
    }

    /** Forgets the pick and shows the list again ("অন্য ফাইল"). */
    fun chooseAgain() {
        chosenJson = null
        forgetPickedYears()
        removedIndexes.value = emptySet()
        editBases.clear()
        editedDrafts.value = emptyMap()
        cardPicks.value = emptyMap()
        // Fresh read: questions that were added already show again, now with the "already in the topic" warning.
        addedIndexes.value = emptySet()
        if (saveUi.value.progress == null) saveUi.value = SaveUi()
        load(null)
    }

    private fun load(jsonName: String?) {
        job?.cancel()
        // Keep what is on the screen while a refresh runs; show the spinner only the first time.
        if (read.value is Read.Idle) read.value = Read.Loading
        job = viewModelScope.launch {
            val result = withContext(io) { CqImportFolder.load(folder, isReadable, jsonName, createIfMissing = true) }
            legacyNote.value = withContext(io) { folder.parentFile?.let { LegacyImportNotice.messageFor(it) } }
            read.value = when (result) {
                is FolderLoadResult.Problem -> Read.Problem(result.message)
                is FolderLoadResult.ChooseJson -> Read.Choose(result.jsonNames)
                is FolderLoadResult.Loaded -> Read.Done(result.jsonFile.name, result.document, result.images)
            }
        }
    }

    companion object {
        fun factory(create: () -> CqImportViewModel) = viewModelFactory { initializer { create() } }
    }
}
