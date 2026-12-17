package com.questionbank.app.ui.question

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportBoardAdd
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.CqMultiImportFolder
import com.questionbank.app.domain.cqimport.LegacyImportNotice
import com.questionbank.app.domain.cqimport.CqMultiImportPreview
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqMultiImportSaver
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiChoices
import com.questionbank.app.domain.cqimport.MultiCreateResult
import com.questionbank.app.domain.cqimport.MultiLoadResult
import com.questionbank.app.domain.cqimport.MultiQuestionKey
import com.questionbank.app.domain.cqimport.MultiSaveReport
import com.questionbank.app.domain.cqimport.MultiSaveSection
import com.questionbank.app.domain.cqimport.MultiSection
import com.questionbank.app.domain.cqimport.MultiTopicRead
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import com.questionbank.app.ui.format.toBengali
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

/** A topic that is not in the preview, and why (no folder, no JSON, several JSON files, a wrong JSON). */
data class SkippedTopic(val topicName: String, val reason: String)

/** What the multi-topic window shows. */
sealed interface MultiPageState {
    /** Nothing read yet. */
    data object Idle : MultiPageState

    data object Loading : MultiPageState

    /** Nothing can be shown but [message] (it says which path was searched). */
    data class Problem(val message: String) : MultiPageState

    data class Ready(
        /** One section per topic that was read, in the order of the topic list. */
        val sections: List<MultiSection>,
        val skipped: List<SkippedTopic>,
        /** Folders of "Multi Create / অধ্যায়" that belong to no topic of this chapter. */
        val unknownFolders: List<String>,
        val counts: PreviewCounts,
        val boards: List<BoardItem>,
        val newBoards: List<NewBoard> = emptyList(),
        val decisions: Map<String, BoardDecision> = emptyMap(),
        val boardMessage: String? = null,
        /** "যুক্ত করুন" progress (done to total over all topics; null = not running) and the last result. */
        val saving: Pair<Int, Int>? = null,
        val result: MultiSaveReport? = null,
    ) : MultiPageState {
        val addable: Int get() = CqMultiImportPreview.addable(sections)
    }
}

/**
 * The window of "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" (topic list header menu). It is separate from [CqImportViewModel], which is not changed:
 * the single-topic option keeps working exactly as before. This one reads "Multi Create / অধ্যায় / টপিক" for every topic of the chapter and
 * adds the questions to their own topics. Nothing is written to the database until "যুক্ত করুন".
 *
 * @param chapterInfo the chapter's name and its topics now (read again at every refresh, so a topic added later is found); null = the chapter is gone.
 * @param importPicture imports one folder picture into the app's image store and returns its image id.
 */
class CqMultiImportViewModel(
    private val repository: TypeCqQuestionRepository,
    /** Plan ফ৪: stores a question together with its concept in one transaction. No default. */
    private val conceptSaver: CqImportConceptSaver,
    private val chapterInfo: suspend () -> MultiChapter?,
    private val importPicture: suspend (File) -> String = { error("ছবি আমদানির ব্যবস্থা দেওয়া হয়নি") },
    /** The Type CQ import folder ([CqImportFolder.folderFor] with [com.questionbank.app.domain.cq.CqScopeSpec.TYPE]); "Multi Create" is inside it. No default (plan ফ১). */
    private val base: File,
    private val isReadable: (File) -> Boolean = { it.length() > 0L },
    private val io: CoroutineDispatcher = Dispatchers.IO,
) : ViewModel() {

    private sealed interface Read {
        data object Idle : Read
        data object Loading : Read
        data class Problem(val message: String) : Read
        data class Done(
            val loaded: List<MultiTopicRead.Loaded>,
            val skipped: List<SkippedTopic>,
            val unknownFolders: List<String>,
            /** The cards each topic holds at read time (for the duplicate warning). */
            val existing: Map<String, List<SavedGroup>>,
        ) : Read
    }

    private val read = MutableStateFlow<Read>(Read.Idle)
    private var job: Job? = null

    private val catalog: StateFlow<List<BoardItem>?> = repository.observeBoards()
        .map<List<BoardItem>, List<BoardItem>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    /** One set of board decisions for all topics (by BoardRules.boardMatchKey): a board written in several topics is decided once. */
    private val decisions = MutableStateFlow<Map<String, BoardDecision>>(emptyMap())
    private val boardMessage = MutableStateFlow<String?>(null)

    private val choices = MutableStateFlow(MultiChoices())

    private data class SaveUi(val progress: Pair<Int, Int>? = null, val report: MultiSaveReport? = null)

    private val saveUi = MutableStateFlow(SaveUi())

    /** The last answer of "ফোল্ডার তৈরি করুন" (or null); the window shows it in every state. */
    private val folderNote = MutableStateFlow<String?>(null)
    val folderMessage: StateFlow<String?> = folderNote

    /** Plan ফ১-খ: old files or the old "Multi Create" folder lying in the parent of the scope folders (null = none). Only looked at, never moved or deleted. */
    private val legacyNote = MutableStateFlow<String?>(null)
    val legacyNotice: StateFlow<String?> = legacyNote

    private data class PersonChoices(val choices: MultiChoices, val saveUi: SaveUi)

    private val personChoices = combine(choices, saveUi) { c, ui -> PersonChoices(c, ui) }

    val state: StateFlow<MultiPageState> = combine<Read, List<BoardItem>?, Map<String, BoardDecision>, String?, PersonChoices, MultiPageState>(
        read, catalog, decisions, boardMessage, personChoices,
    ) { r, boards, decided, message, person ->
        when (r) {
            Read.Idle -> MultiPageState.Idle
            Read.Loading -> MultiPageState.Loading
            is Read.Problem -> MultiPageState.Problem(r.message)
            is Read.Done -> if (boards == null) MultiPageState.Loading else {
                val sections = CqMultiImportPreview.sections(r.loaded, boards, decided, person.choices, r.existing)
                MultiPageState.Ready(
                    sections = sections,
                    skipped = r.skipped,
                    unknownFolders = r.unknownFolders,
                    counts = CqMultiImportPreview.totals(sections),
                    boards = boards,
                    newBoards = CqMultiImportPreview.newBoards(r.loaded, boards, person.choices, decided),
                    decisions = decided,
                    boardMessage = message,
                    saving = person.saveUi.progress,
                    result = person.saveUi.report,
                )
            }
        }
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), MultiPageState.Idle)

    // ---- boards (same rules as the single-topic page; the decision counts for every topic) ----

    /**
     * "যোগ করুন": the one place where the preview writes to the database before "যুক্ত করুন": the board is added to the catalog. The decision keeps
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

    fun mapBoard(key: String, code: String) {
        if (catalog.value?.any { it.code == code } != true) {
            boardMessage.value = "এই বোর্ডটি আর তালিকায় নেই; আবার বাছুন।"
            return
        }
        boardMessage.value = null
        decisions.value = decisions.value + (key to BoardDecision.MapTo(code))
    }

    fun dropBoard(key: String) {
        boardMessage.value = null
        decisions.value = decisions.value + (key to BoardDecision.Drop)
    }

    fun undoBoardDecision(key: String) {
        boardMessage.value = null
        decisions.value = decisions.value - key
    }

    // ---- questions ----

    fun removeQuestion(topicId: String, index: Int) {
        choices.value = choices.value.let { it.copy(removed = it.removed + MultiQuestionKey(topicId, index)) }
    }

    fun restoreQuestion(topicId: String, index: Int) {
        choices.value = choices.value.let { it.copy(removed = it.removed - MultiQuestionKey(topicId, index)) }
    }

    /** The draft the editor starts from for question [index] of topic [topicId], or null when it is not on the page. */
    fun draftOf(topicId: String, index: Int): DraftText? =
        sectionOf(topicId)?.items?.firstOrNull { it.draft.source.index == index }?.draft?.draft

    /** The AI's notes that belong to that question (empty when it has none). */
    fun aiNotesOf(topicId: String, index: Int): List<String> {
        val section = sectionOf(topicId) ?: return emptyList()
        val id = section.items.firstOrNull { it.draft.source.index == index }?.draft?.source?.id ?: return emptyList()
        return com.questionbank.app.domain.cqimport.AiNoteMatcher.notesFor(id, section.aiNotes)
    }

    /** The picture files of one topic's folder, for the editor. */
    fun imageFilesOf(topicId: String): Map<String, File> = sectionOf(topicId)?.imageFiles.orEmpty()

    fun pick(topicId: String, index: Int, change: (DraftText) -> DraftText) {
        val key = MultiQuestionKey(topicId, index)
        choices.value = choices.value.let { it.copy(picks = it.picks + (key to (it.picks[key].orEmpty() + change))) }
    }

    fun applyEdit(topicId: String, index: Int, draft: DraftText) {
        val key = MultiQuestionKey(topicId, index)
        val seen = draftOf(topicId, index)?.let { com.questionbank.app.domain.cqimport.CqImportPreview.seenBoards(choices.value.editBases[key], it) }
        if (seen != null) choices.value = choices.value.copy(editBases = choices.value.editBases + (key to seen))
        choices.value = choices.value.let { it.copy(edits = it.edits + (MultiQuestionKey(topicId, index) to draft), picks = it.picks - MultiQuestionKey(topicId, index)) }
    }

    fun revertEdit(topicId: String, index: Int) {
        choices.value = choices.value.let { it.copy(edits = it.edits - MultiQuestionKey(topicId, index), editBases = it.editBases - MultiQuestionKey(topicId, index), picks = it.picks - MultiQuestionKey(topicId, index)) }
    }

    private fun sectionOf(topicId: String): MultiSection? =
        (state.value as? MultiPageState.Ready)?.sections?.firstOrNull { it.topic.id == topicId }

    /**
     * "যুক্ত করুন": adds every question that can be added, topic by topic and question by question ([CqMultiImportSaver]); the ones that fail
     * or are blocked stay on the page. The questions that were saved leave the page. Does nothing while a run is going.
     */
    fun addAll() {
        val ready = state.value as? MultiPageState.Ready ?: return
        if (saveUi.value.progress != null) return
        val total = ready.addable
        saveUi.value = SaveUi(progress = 0 to total)
        val sections = ready.sections.map { MultiSaveSection(it.topic, it.items) }
        val files: Map<String, Map<String, File>> = ready.sections.associate { it.topic.id to it.imageFiles }
        viewModelScope.launch {
            val saver = CqMultiImportSaver(
                catalogCodes = { repository.observeBoards().first().map { it.code }.toSet() },
                importImage = { topicId, key ->
                    val file = files[topicId]?.get(key) ?: error("ছবির ফাইল ফোল্ডারে পাওয়া যায়নি")
                    withContext(io) { importPicture(file) }
                },
                conceptSaver = conceptSaver,
            )
            var report: MultiSaveReport? = null
            try {
                report = saver.run(sections) { done, all -> saveUi.value = SaveUi(progress = done to all) }
            } finally {
                // Questions saved before an unexpected stop stay in the database; if the run did not finish, the page may offer them again (with the duplicate warning).
                report?.let { r -> choices.value = choices.value.let { it.copy(added = it.added + r.addedKeys) } }
                saveUi.value = SaveUi(progress = null, report = report)
            }
        }
    }

    /** Asked when the person presses back. */
    internal fun leaveCheck(): ImportLeave {
        val c = choices.value
        val touched = c.removed + c.edits.keys + c.picks.keys
        return importLeave(
            changed = (touched - c.added).isNotEmpty(),
            boardDecided = decisions.value.isNotEmpty(),
            allAdded = c.added.isNotEmpty() && (state.value as? MultiPageState.Ready)?.sections?.all { it.items.isEmpty() } == true,
            saving = saveUi.value.progress != null,
        )
    }

    /** True when a fresh read ("রিফ্রেশ", also run by "ফোল্ডার তৈরি করুন") would drop something the person did. */
    internal fun refreshLosesChanges(): Boolean {
        val c = choices.value
        val touched = c.removed + c.edits.keys + c.picks.keys
        // Board decisions stay after a read; only the picked years of a newly added board are forgotten.
        return (touched - c.added).isNotEmpty() || decisions.value.values.any { it is BoardDecision.Added }
    }

    fun dismissResult() {
        if (saveUi.value.progress == null) saveUi.value = SaveUi()
    }

    // ---- folders ----

    /** "ফোল্ডার তৈরি করুন": makes "Multi Create / অধ্যায় / টপিক" for every topic, then reads the folders again. */
    fun createFolders() {
        if (saveUi.value.progress != null) return
        viewModelScope.launch {
            val chapter = withContext(io) { chapterInfo() }
            if (chapter == null) {
                folderNote.value = "অধ্যায়টি আর পাওয়া যাচ্ছে না।"
                return@launch
            }
            if (chapter.topics.isEmpty()) {
                folderNote.value = "এই অধ্যায়ে কোনো টপিক নেই। আগে টপিক যোগ করুন।"
                return@launch
            }
            val made = withContext(io) { CqMultiImportFolder.createFolders(chapter, base) }
            folderNote.value = createNote(made)
            refresh()
        }
    }

    /** "রিফ্রেশ": reads every topic folder again. The person's board decisions stay; removed, edited and already added marks are cleared (a fresh read). Does nothing while a save runs. */
    fun refresh() {
        if (saveUi.value.progress != null) return
        choices.value = MultiChoices()
        forgetPickedYears()
        if (saveUi.value.report != null) saveUi.value = SaveUi()
        load()
    }

    /** First open (or back from Settings): reads once when nothing is shown yet; a page that is already shown is left alone (the person taps "রিফ্রেশ"). */
    fun readIfNothingShown() {
        val now = read.value
        if (now is Read.Idle || now is Read.Problem) load()
    }

    private fun load() {
        job?.cancel()
        if (read.value is Read.Idle) read.value = Read.Loading
        job = viewModelScope.launch {
            val chapter = withContext(io) { chapterInfo() }
            if (chapter == null) {
                read.value = Read.Problem("অধ্যায়টি আর পাওয়া যাচ্ছে না।")
                return@launch
            }
            val result = withContext(io) { CqMultiImportFolder.load(chapter, base, isReadable) }
            legacyNote.value = withContext(io) { base.parentFile?.let { LegacyImportNotice.messageFor(it) } }
            read.value = when (result) {
                is MultiLoadResult.Problem -> Read.Problem(result.message)
                is MultiLoadResult.Done -> {
                    val loaded = result.topics.filterIsInstance<MultiTopicRead.Loaded>()
                    val skipped = result.topics.filterIsInstance<MultiTopicRead.Skipped>().map { SkippedTopic(it.topic.name, it.reason) }
                    // The cards each topic holds now (one read per topic, only for topics that will be shown) for the duplicate warning.
                    val existing = LinkedHashMap<String, List<SavedGroup>>()
                    for (r in loaded) existing[r.topic.id] = repository.observeGroups(r.topic.id).first()
                    Read.Done(loaded, skipped, result.unknownFolders, existing)
                }
            }
        }
    }

    companion object {
        fun factory(create: () -> CqMultiImportViewModel) = viewModelFactory { initializer { create() } }
    }
}

/** The sentence after "ফোল্ডার তৈরি করুন" (pure, so a test can check the words). */
internal fun createNote(r: MultiCreateResult): String = buildString {
    if (r.created > 0) append("${r.created.toBengali()}টি টপিক ফোল্ডার তৈরি হয়েছে")
    if (r.alreadyThere > 0) {
        if (isNotEmpty()) append(" · ")
        append("${r.alreadyThere.toBengali()}টি আগে থেকেই ছিল")
    }
    if (isEmpty() && r.failed.isEmpty()) append("কোনো টপিক নেই")
    if (r.failed.isNotEmpty()) {
        if (isNotEmpty()) append(" · ")
        append("${r.failed.size.toBengali()}টি তৈরি করা যায়নি (অনুমতি দেওয়া আছে?): ${r.failed.joinToString(", ")}")
    }
    append("। পথ: ${r.chapterFolder.path}")
}
