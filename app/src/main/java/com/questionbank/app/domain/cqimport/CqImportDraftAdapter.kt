package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.BoardsInput
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionSolutionPart
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.RatingsInput
import com.questionbank.app.domain.question.SubQuestionInput

/**
 * One imported question after step 4 of the plan 2026-11-29: the in-memory draft the preview shows and the editor opens.
 * Nothing here is saved.
 *
 * @property source the parsed question this draft came from (its issues are the parser's and the folder check's).
 * @property draft the SAME [DraftText] the existing "new question" editor uses, so the preview card and the editor need no new shape.
 *   Pictures are still file references (see [CqImportDraftAdapter.pendingImageId]); step 7 swaps them for real image ids.
 * @property droppedLabels labels whose block has no question text. The app never saves a block without text (QuestionRules), and a
 *   short answer without text would refuse the WHOLE group, so such a block is left out of the draft (the parser already warned).
 * @property unresolvedBoards board names the resolver could not match to a board code; they are not in the draft's tags. While any
 *   is left the question cannot be added (plan part 5; step 4ক and 5ক resolve them).
 * @property pendingImageKeys [FolderImageMatcher.key] of every picture the draft uses, in reading order, without repeats.
 * @property notes problems found while converting (they add to [source]'s issues; they do not replace them).
 */
data class ImportDraft(
    val source: ImportQuestion,
    val draft: DraftText,
    val droppedLabels: List<CqLabel>,
    val unresolvedBoards: List<String>,
    val pendingImageKeys: List<String>,
    val notes: List<ImportIssue>,
) {
    val hasBlockingProblem: Boolean
        get() = source.hasErrors || notes.any { it.severity == ImportSeverity.ERROR } || unresolvedBoards.isNotEmpty()

    /** True when "যুক্ত করুন" may add this question. */
    val canAdd: Boolean get() = !hasBlockingProblem
}

/**
 * Step 4 of the plan 2026-11-29: turns a parsed [ImportQuestion] into the existing editor draft ([DraftText]) and, later, into the
 * existing save input ([QuestionGroupInput]). Pure Kotlin: no Android, no database, no files.
 *
 * Pictures: the JSON names a file; the real image id only exists after the picture is imported (step 7, ImagePipeline). Until then a
 * picture is the id [pendingImageId] (prefix + the comparison key of its file name). The save path refuses an unknown image id, so a
 * draft that still has such an id cannot be saved by mistake; [toGroupInput] refuses it too.
 *
 * Boards: matching a written board to the board catalog is step 4ক. Here the caller passes the matcher as [toDraft]'s `resolveBoard`
 * (board text as written -> board code, or null), so the draft is always a pure function of (question, decisions) and the preview
 * can simply be rebuilt after the person decides on a "new board".
 *
 * The draft stays the same shape the editor builds itself, so [toGroupInput] copies QuestionEditorViewModel.save field by field.
 */
object CqImportDraftAdapter {
    const val PENDING_PREFIX = "pending-file:"

    /** The temporary image id of a picture that is named in the JSON but not imported yet. */
    fun pendingImageId(file: String): String = PENDING_PREFIX + FolderImageMatcher.key(file)

    fun isPending(imageId: String?): Boolean = imageId != null && imageId.startsWith(PENDING_PREFIX)

    /** The [FolderImageMatcher.key] inside a pending id. */
    fun pendingKey(imageId: String): String = imageId.removePrefix(PENDING_PREFIX)

    /** Simple form: [resolveBoard] gives the board code of a written board, or null when it is not matched (then it is unresolved). */
    fun toDraft(question: ImportQuestion, resolveBoard: (String) -> String?): ImportDraft =
        toDraftWith(question) { written -> resolveBoard(written)?.let { BoardResolution.Code(it) } ?: BoardResolution.Unresolved }

    /** Full form (step 4ক): [resolution] can also say "drop this board" ([BoardResolution.Dropped]). See [CqImportBoards.resolver]. */
    fun toDraftWith(question: ImportQuestion, resolution: (String) -> BoardResolution): ImportDraft {
        val unresolved = LinkedHashSet<String>()
        fun tags(refs: List<ImportBoardRef>): List<BoardTag> {
            val out = ArrayList<BoardTag>()
            for (ref in refs) {
                when (val r = resolution(ref.board)) {
                    is BoardResolution.Code -> for (year in r.years ?: ref.years) out += BoardTag(r.code, year)
                    BoardResolution.Dropped -> Unit
                    BoardResolution.Unresolved -> unresolved += ref.board
                }
            }
            return out.distinct()
        }

        val stimulus = question.stimulus
        val stimulusImages = stimulus?.images.orEmpty().mapIndexed { index, image ->
            QuestionStimulusImage(pendingImageId(image.file), image.placement.name, index.toLong())
        }
        val stimulusBoards = tags(stimulus?.boards.orEmpty())

        val byLabel = question.subs.associateBy { it.label }
        val dropped = ArrayList<CqLabel>()
        val texts = ArrayList<String>()
        val answers = ArrayList<String>()
        val marks = ArrayList<Double>()
        val boards = ArrayList<List<BoardTag>>()
        val solutionParts = ArrayList<List<QuestionSolutionPart>>()
        val pendingKeys = LinkedHashSet<String>()
        stimulusImages.forEach { pendingKeys += pendingKey(it.imageId) }

        for (label in CqLabel.entries) {
            val sub = byLabel[label]
            if (sub != null && sub.text.isBlank()) dropped += label
            val kept = if (sub != null && sub.text.isNotBlank()) sub else null
            texts.add(kept?.text.orEmpty())
            answers.add(kept?.answer.orEmpty())
            marks.add(kept?.marks ?: label.marks)
            boards.add(if (kept != null) tags(kept.boards) else emptyList<BoardTag>())
            solutionParts.add(
                if (kept != null) partsOf(question.index, label, kept.solution, pendingKeys) else emptyList<QuestionSolutionPart>(),
            )
        }

        val draft = DraftText(
            stimulus = stimulus?.text.orEmpty(),
            texts = texts,
            answers = answers,
            stimulusRating = null,
            ratings = List(4) { null },
            stimulusBoards = stimulusBoards,
            boards = boards,
            referenceText = stimulus?.reference.orEmpty(),
            questionTypeIds = CqLabel.entries.map { it.typeId },
            marks = marks,
            solutionTexts = solutionParts.map { row -> row.filter { it.partType == "TEXT" }.mapNotNull { it.textContent } },
            stimulusImages = stimulusImages,
            solutionPartsByLabel = solutionParts,
            categoryIdsByLabel = null,
        )

        val notes = ArrayList<ImportIssue>()
        if (texts.all { it.isBlank() }) {
            notes += ImportIssue(
                ImportSeverity.ERROR,
                "কোনো দাগে প্রশ্নের লেখা নেই — অ্যাপ লেখাহীন দাগ সংরক্ষণ করে না, তাই এই প্রশ্ন যুক্ত হবে না।",
            )
        }

        return ImportDraft(
            source = question,
            draft = draft,
            droppedLabels = dropped,
            unresolvedBoards = unresolved.toList(),
            pendingImageKeys = pendingKeys.toList(),
            notes = notes,
        )
    }

    /**
     * The solution of one label in the saved shape: TEXT and IMAGE rows in the written order, positions 0,1,2... A text row that is
     * blank is left out (it would store nothing), and the positions close up.
     */
    private fun partsOf(
        questionIndex: Int,
        label: CqLabel,
        solution: List<ImportSolutionPart>,
        pendingKeys: MutableSet<String>,
    ): List<QuestionSolutionPart> {
        val out = ArrayList<QuestionSolutionPart>()
        for (part in solution) {
            val position = out.size.toLong()
            val partId = "import:$questionIndex:${label.letter}:$position"
            when (part) {
                is ImportSolutionPart.Text -> {
                    if (part.value.isBlank()) continue
                    out += QuestionSolutionPart(partId, "TEXT", position, part.value, null)
                }
                is ImportSolutionPart.Image -> {
                    val id = pendingImageId(part.file)
                    pendingKeys += pendingKey(id)
                    out += QuestionSolutionPart(partId, "IMAGE", position, null, id)
                }
            }
        }
        return out
    }

    /** True while any picture of [draft] is still a file reference (stimulus or solution). */
    fun hasPendingImages(draft: DraftText): Boolean = pendingKeysOf(draft).isNotEmpty()

    /** The [FolderImageMatcher.key] of every still-pending picture of [draft], in reading order, without repeats. */
    fun pendingKeysOf(draft: DraftText): List<String> {
        val keys = LinkedHashSet<String>()
        draft.stimulusImages.orEmpty().forEach { if (isPending(it.imageId)) keys += pendingKey(it.imageId) }
        draft.solutionPartsByLabel.orEmpty().forEach { row ->
            row.forEach { if (isPending(it.imageId)) keys += pendingKey(it.imageId!!) }
        }
        return keys.toList()
    }

    /**
     * Step 7 helper: replaces every pending picture id by the real image id of its key ([idByKey]: [FolderImageMatcher.key] -> image id
     * after the import). Returns null when a pending key has no real id (that picture was not imported: nothing may be saved).
     * Ids that are not pending are kept as they are.
     */
    fun withImportedImages(draft: DraftText, idByKey: Map<String, String>): DraftText? {
        fun swap(imageId: String): String? = if (isPending(imageId)) idByKey[pendingKey(imageId)] else imageId
        val stimulus = draft.stimulusImages?.map { image ->
            val id = swap(image.imageId) ?: return null
            image.copy(imageId = id)
        }
        val parts = draft.solutionPartsByLabel?.map { row ->
            row.map { part ->
                val old = part.imageId
                if (old == null) part else part.copy(imageId = swap(old) ?: return null)
            }
        }
        return draft.copy(stimulusImages = stimulus, solutionPartsByLabel = parts)
    }

    /**
     * The existing save input for [draft], built exactly like QuestionEditorViewModel.save builds it. Refuses (IllegalArgumentException)
     * a draft that still has pending pictures: call [withImportedImages] first.
     */
    fun toGroupInput(topicId: String, draft: DraftText, editorDraftKey: String? = null, allowPending: Boolean = false): QuestionGroupInput {
        // allowPending is only for checking a draft against the text rules (step 6); a draft that is saved never has pending pictures.
        require(allowPending || !hasPendingImages(draft)) { "ছবি এখনো আমদানি হয়নি: ${pendingKeysOf(draft).joinToString(", ")}" }
        return QuestionGroupInput(
            topicId = topicId,
            stimulusText = draft.stimulus,
            referenceText = draft.referenceText,
            editorDraftKey = editorDraftKey,
            subQuestions = CqLabel.entries.mapIndexed { i, label ->
                SubQuestionInput(
                    label, draft.texts[i], draft.answers[i],
                    draft.questionTypeIds[i], draft.marks[i], draft.solutionTexts[i],
                )
            },
            ratings = RatingsInput(
                stimulus = draft.stimulusRating,
                byLabel = CqLabel.entries.mapIndexed { i, label -> label to draft.ratings[i] }.toMap(),
            ),
            boards = BoardsInput(
                stimulus = draft.stimulusBoards,
                byLabel = CqLabel.entries.mapIndexed { i, label -> label to draft.boards[i] }.toMap(),
            ),
            categoriesByLabel = CqLabel.entries.mapIndexed { i, label ->
                label to draft.categoryIdsByLabel?.getOrNull(i).orEmpty()
            }.toMap(),
            stimulusImages = draft.stimulusImages.orEmpty(),
            stimulusCategoryIds = draft.stimulusCategoryIds,
            solutionPartsByLabel = draft.solutionPartsByLabel?.let { rows ->
                CqLabel.entries.mapIndexedNotNull { index, label ->
                    label to rows.getOrNull(index).orEmpty()
                }.toMap()
            }.orEmpty(),
        )
    }
}
