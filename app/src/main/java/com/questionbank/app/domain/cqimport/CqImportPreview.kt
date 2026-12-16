package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion

/** What the preview says about the concept of one question (plan ফ৩). It never decides whether the question can be added. */
sealed interface PreviewConcept {
    /** The file gives no concept for this question. */
    data object None : PreviewConcept

    data class Ready(val parts: List<ImportConceptPart>) : PreviewConcept

    /** A concept was written but will not be used; the reason is among [PreviewItem.warnings]. */
    data object Dropped : PreviewConcept
}

/**
 * One imported question as the preview page shows it (step 5 of the plan 2026-11-29, part 6.4).
 *
 * @property draft the draft ([CqImportDraftAdapter]); the preview only reads it, nothing is saved.
 * @property cards the existing card shape ([SavedGroup]) so the existing QuestionCard draws it unchanged. A question with a stimulus
 *   (text, reference or picture) is ONE card; without any stimulus the app saves each block as its own single-question card
 *   (TypeCqQuestionRepositoryImpl: stimulusId only when there is stimulus text, reference or pictures), so the preview shows the
 *   same. Empty when no block has text (the page then shows only the reasons).
 * @property errors why this question will not be added (parser, folder check, conversion, unresolved boards).
 * @property warnings what the person should look at; the question is still created.
 * @property edited true when the person changed this question in the editor (step 6): it is then judged by [CqImportPreview.withEditedDraft].
 */
data class PreviewItem(
    val draft: ImportDraft,
    val cards: List<SavedGroup>,
    val errors: List<String>,
    val warnings: List<String>,
    val edited: Boolean = false,
) {
    val canAdd: Boolean get() = draft.canAdd
    val displayName: String get() = draft.source.displayName

    /** Worked out from the draft every time, so editing, removing and restoring a question need nothing extra. */
    val concept: PreviewConcept get() = CqImportPreview.conceptOf(draft.source, cards.size)
}

/** Step 6 of the plan 2026-11-29 (6.6): the cards the person left out of the import, kept apart so "ফিরিয়ে আনুন" can bring them back. */
data class PreviewSplit(val kept: List<PreviewItem>, val removed: List<PreviewItem>)

/** Numbers for the one-line summary above the preview (the page formats them in Bengali). */
data class PreviewCounts(
    val total: Int,
    val blocked: Int,
    val warned: Int,
    val fileWarnings: Int = 0,
    /** Questions that can be added but whose written concept will not be used. */
    val conceptDropped: Int = 0,
)

/**
 * Step 5 of the plan 2026-11-29: turns the drafts of step 4 / 4ক into what the preview page draws. Pure Kotlin; no Android.
 * The page is rebuilt from (document, board catalog, decisions) every time, so a board decision of step 5ক only needs a new call.
 */
object CqImportPreview {
    /** Marker inside preview ids so a preview card can never be mistaken for a saved one. */
    const val ID_PREFIX = "import:"

    /** Plan §2.8: without a stimulus every block is its own card, so there is no single card for the question's concept. */
    const val CONCEPT_NO_SINGLE_CARD = "কনসেপ্ট যোগ হবে না (প্রশ্ন আটকাবে না) — উদ্দীপক ছাড়া একাধিক দাগ; কনসেপ্ট কোন কার্ডে যাবে ঠিক নেই।"

    fun conceptOf(question: ImportQuestion, cardCount: Int): PreviewConcept {
        val concept = question.concept ?: return PreviewConcept.None
        return if (concept.dropped || cardCount > 1) PreviewConcept.Dropped else PreviewConcept.Ready(concept.parts)
    }

    fun build(question: ImportQuestion, resolution: (String) -> BoardResolution): PreviewItem {
        val draft = CqImportDraftAdapter.toDraftWith(question, resolution)
        return PreviewItem(
            draft = draft,
            cards = cardsOf(draft),
            errors = errorsOf(draft),
            warnings = warningsOf(draft),
        )
    }

    /**
     * Category and rating picks made on the preview card. They are not an edit: the file's errors and its unknown boards stay, so the
     * "new board" panel keeps asking for them.
     */
    fun withPicks(item: PreviewItem, picks: List<(com.questionbank.app.domain.question.DraftText) -> com.questionbank.app.domain.question.DraftText>?): PreviewItem {
        if (picks.isNullOrEmpty()) return item
        val draft = item.draft.copy(draft = picks.fold(item.draft.draft) { d, pick -> pick(d) })
        return item.copy(draft = draft, cards = cardsOf(draft))
    }

    fun seenBoards(previous: com.questionbank.app.domain.question.DraftText?, shown: com.questionbank.app.domain.question.DraftText): com.questionbank.app.domain.question.DraftText =
        if (previous == null) shown else shown.copy(
            stimulusBoards = (previous.stimulusBoards + shown.stimulusBoards).distinct(),
            boards = List(4) { i -> (previous.boards.getOrElse(i) { emptyList() } + shown.boards.getOrElse(i) { emptyList() }).distinct() },
        )

    fun buildAll(document: ImportDocument, resolution: (String) -> BoardResolution): List<PreviewItem> =
        document.questions.map { build(it, resolution) }

    /**
     * Step 6 of the plan 2026-11-29 (6.5): the person changed [item] in the editor, so the edited draft replaces the converted one.
     * The errors of the file (a missing text, an unknown board) were about the old content and are dropped; the edited draft is judged
     * again by the same text rules the save uses, and every picture it still uses must be a picture found in the folder
     * ([availableImageKeys], the [FolderImageMatcher.key]s). The warnings of the file stay.
     */
    fun withEditedDraft(item: PreviewItem, edited: com.questionbank.app.domain.question.DraftText, availableImageKeys: Set<String>, base: com.questionbank.app.domain.question.DraftText? = null): PreviewItem {
        val problems = ArrayList<ImportIssue>()
        fun error(message: String) { problems += ImportIssue(ImportSeverity.ERROR, message) }
        when (val c = com.questionbank.app.domain.question.QuestionRules.check(CqImportDraftAdapter.toGroupInput("", edited, allowPending = true))) {
            is com.questionbank.app.domain.question.QuestionRules.Checked.Ok -> Unit
            com.questionbank.app.domain.question.QuestionRules.Checked.Empty -> error("কমপক্ষে একটি প্রশ্নের লেখা দিন।")
            is com.questionbank.app.domain.question.QuestionRules.Checked.MissingText -> error("${c.label.letter}) এর উত্তর লেখা আছে, কিন্তু প্রশ্ন খালি।")
            is com.questionbank.app.domain.question.QuestionRules.Checked.TooLong -> error("${c.field} অনেক বড়।")
            else -> error("সম্পাদিত প্রশ্নটি নিয়ম মানছে না (রেটিং, বোর্ড বা ক্যাটাগরি দেখুন)।")
        }
        val keys = CqImportDraftAdapter.pendingKeysOf(edited)
        keys.filter { it !in availableImageKeys }.forEach { error("ছবি ফোল্ডারে পাওয়া যায়নি বা নষ্ট: $it") }
        // A board decided after the edit reaches the edited draft: tags the file gives now that the editor never had ([base]).
        val merged = if (base == null) edited else edited.copy(
            stimulusBoards = edited.stimulusBoards + item.draft.draft.stimulusBoards.filter { it !in base.stimulusBoards && it !in edited.stimulusBoards },
            boards = List(4) { i ->
                val mine = edited.boards.getOrElse(i) { emptyList() }
                mine + item.draft.draft.boards.getOrElse(i) { emptyList() }.filter { it !in base.boards.getOrElse(i) { emptyList() } && it !in mine }
            },
        )
        val warnings = item.draft.source.issues.filter { it.severity == ImportSeverity.WARNING }
        val draft = ImportDraft(
            source = item.draft.source.copy(issues = warnings),
            draft = merged,
            droppedLabels = emptyList(),
            unresolvedBoards = item.draft.unresolvedBoards, // still undecided: stays until added, matched or dropped
            pendingImageKeys = keys,
            notes = problems,
        )
        return PreviewItem(draft, cardsOf(draft), errorsOf(draft), warningsOf(draft), edited = true)
    }

    /** Splits the built items by the file position ([ImportQuestion.index]) of the questions the person removed; the order is kept. */
    fun split(all: List<PreviewItem>, removedIndexes: Set<Int>): PreviewSplit {
        val (gone, kept) = all.partition { it.draft.source.index in removedIndexes }
        return PreviewSplit(kept = kept, removed = gone)
    }

    /** [warned] counts only the questions that can be added (a blocked question is already in [PreviewCounts.blocked]); file warnings are counted apart. */
    fun counts(items: List<PreviewItem>, fileWarnings: Int = 0): PreviewCounts = PreviewCounts(
        total = items.size,
        blocked = items.count { !it.canAdd },
        warned = items.count { it.canAdd && it.warnings.isNotEmpty() },
        fileWarnings = fileWarnings,
        conceptDropped = items.count { it.canAdd && it.concept == PreviewConcept.Dropped },
    )

    fun errorsOf(draft: ImportDraft): List<String> = buildList {
        draft.source.issues.filter { it.severity == ImportSeverity.ERROR }.forEach { add(it.message) }
        draft.notes.filter { it.severity == ImportSeverity.ERROR }.forEach { add(it.message) }
        draft.unresolvedBoards.forEach {
            add("বোর্ড \"$it\" অ্যাপে নেই। \"নতুন বোর্ড\" অংশে যোগ/মেলান/বাদ দিন; তার আগে এই প্রশ্ন যুক্ত হবে না।")
        }
    }

    fun warningsOf(draft: ImportDraft): List<String> = buildList {
        draft.source.issues.filter { it.severity == ImportSeverity.WARNING }.forEach { add(it.message) }
        draft.notes.filter { it.severity == ImportSeverity.WARNING }.forEach { add(it.message) }
        if (draft.source.concept?.dropped == false && cardsOf(draft).size > 1) add(CONCEPT_NO_SINGLE_CARD)
    }

    /** The existing card shape of [draft] (see [PreviewItem.cards]). */
    fun cardsOf(draft: ImportDraft): List<SavedGroup> {
        val d = draft.draft
        val index = draft.source.index
        val subs = ArrayList<SavedSubQuestion>()
        CqLabel.entries.forEachIndexed { i, label ->
            val text = d.texts.getOrElse(i) { "" }
            if (text.isBlank()) return@forEachIndexed
            subs += SavedSubQuestion(
                id = "$ID_PREFIX$index:${label.letter}",
                label = label,
                marks = d.marks.getOrElse(i) { label.marks },
                text = text,
                shortAnswer = d.answers.getOrElse(i) { "" },
                rating = d.ratings.getOrNull(i),
                boards = d.boards.getOrElse(i) { emptyList() },
                questionTypeId = d.questionTypeIds.getOrElse(i) { label.typeId },
                solutionParts = d.solutionTexts.getOrElse(i) { emptyList() },
                categoryIds = d.categoryIdsByLabel?.getOrNull(i).orEmpty(),
                orderedSolutionParts = d.solutionPartsByLabel?.getOrNull(i).orEmpty(),
            )
        }
        val images = d.stimulusImages.orEmpty()
        val hasStimulus = d.stimulus.isNotBlank() || d.referenceText.isNotBlank() || images.isNotEmpty()
        return when {
            hasStimulus -> listOf(
                SavedGroup(
                    stimulusId = "$ID_PREFIX$index",
                    stimulusText = d.stimulus,
                    subQuestions = subs,
                    stimulusRating = d.stimulusRating,
                    stimulusBoards = d.stimulusBoards,
                    stimulusCategoryIds = d.stimulusCategoryIds,
                    referenceText = d.referenceText,
                    stimulusImages = images,
                ),
            )
            else -> subs.map { SavedGroup(stimulusId = null, stimulusText = "", subQuestions = listOf(it)) }
        }
    }
}
