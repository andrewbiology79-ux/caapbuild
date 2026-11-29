package com.questionbank.app.ui.question

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.cqimport.ImportDocument
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import kotlinx.coroutines.CoroutineDispatcher
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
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
        val fileIssues: List<ImportIssue>,
        val aiNotes: List<String>,
        /** [com.questionbank.app.domain.cqimport.FolderImageMatcher.key] -> the picture file, for the cards. */
        val imageFiles: Map<String, File>,
        val boards: List<BoardItem>,
        /** Step 5ক: the "নতুন বোর্ড (অ্যাপে নেই)" panel rows, the person's decisions (key -> decision) and the last board message. */
        val newBoards: List<NewBoard> = emptyList(),
        val decisions: Map<String, BoardDecision> = emptyMap(),
        val boardMessage: String? = null,
    ) : ImportPageState
}

/**
 * Step 5 of the plan 2026-11-29: reads the import folder and builds the preview. Nothing is written to the database here
 * (plan 6.4): the page is a pure function of (folder, board catalog); steps 5ক-7 add the person's decisions, edits and the save.
 *
 * @param isReadable the picture check ([ImportStorageAccess.isDecodableImage] in the app; a plain size check in tests).
 */
class CqImportViewModel(
    private val repository: TypeCqQuestionRepository,
    private val folder: File = CqImportFolder.defaultFolder(),
    private val isReadable: (File) -> Boolean = { it.length() > 0L },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private sealed interface Read {
        data object Idle : Read
        data object Loading : Read
        data class Problem(val message: String) : Read
        data class Choose(val names: List<String>) : Read
        data class Done(val jsonName: String, val document: ImportDocument, val images: Map<String, File>) : Read
    }

    private val read = MutableStateFlow<Read>(Read.Idle)
    private var chosenJson: String? = null
    private var job: Job? = null

    /** null until the first catalog arrives, so no board is called "unknown" just because the catalog is still loading. */
    private val catalog: StateFlow<List<BoardItem>?> = repository.observeBoards()
        .map<List<BoardItem>, List<BoardItem>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** Step 5ক: the person's board decisions, by [com.questionbank.app.domain.question.BoardRules.boardMatchKey]. Kept in memory only. */
    private val decisions = MutableStateFlow<Map<String, BoardDecision>>(emptyMap())
    private val boardMessage = MutableStateFlow<String?>(null)

    val state: StateFlow<ImportPageState> = combine<Read, List<BoardItem>?, Map<String, BoardDecision>, String?, ImportPageState>(
        read, catalog, decisions, boardMessage,
    ) { r, boards, decided, message ->
        when (r) {
            Read.Idle -> ImportPageState.Idle
            Read.Loading -> ImportPageState.Loading
            is Read.Problem -> ImportPageState.Problem(r.message)
            is Read.Choose -> ImportPageState.Choose(r.names)
            is Read.Done -> if (boards == null) ImportPageState.Loading else {
                val items = CqImportPreview.buildAll(r.document, CqImportBoards.resolver(boards, decided))
                ImportPageState.Ready(
                    jsonName = r.jsonName,
                    items = items,
                    counts = CqImportPreview.counts(items, r.document.fileWarningCount),
                    fileIssues = r.document.fileIssues,
                    aiNotes = r.document.aiNotes,
                    imageFiles = r.images,
                    boards = boards,
                    newBoards = CqImportBoards.newBoards(r.document.questions, boards),
                    decisions = decided,
                    boardMessage = message,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ImportPageState.Idle)

    /**
     * "যোগ করুন": the one place where the preview writes to the database, and only because the person tapped it: the board is added to the
     * catalog by its name (name = code). The catalog flow then makes the name match by itself, so no decision entry is needed.
     */
    fun addBoard(name: String) {
        viewModelScope.launch {
            boardMessage.value = when (val result = repository.addBoardByName(name)) {
                is AddBoardResult.Added -> null
                AddBoardResult.BadName, AddBoardResult.BadCode -> "\"$name\" বোর্ডের নাম হিসেবে বৈধ নয় (খালি, ৪০ অক্ষরের বেশি, বা অনুমোদিত নয় এমন চিহ্ন আছে)। \"মেলান\" বা \"বাদ দিন\" ব্যবহার করুন।"
                AddBoardResult.CodeExists, AddBoardResult.NameExists -> "\"$name\" নামে বা কোডে একটি বোর্ড আগে থেকেই আছে; \"মেলান\" দিয়ে সেটি বাছুন।"
                is AddBoardResult.Failed -> "বোর্ড যোগ করা যায়নি: ${result.reason}"
            }
        }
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
        load(null)
    }

    private fun load(jsonName: String?) {
        job?.cancel()
        // Keep what is on the screen while a refresh runs; show the spinner only the first time.
        if (read.value is Read.Idle) read.value = Read.Loading
        job = viewModelScope.launch {
            val result = withContext(io) { CqImportFolder.load(folder, isReadable, jsonName, createIfMissing = true) }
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
