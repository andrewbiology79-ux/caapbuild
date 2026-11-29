package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion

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
 */
data class PreviewItem(
    val draft: ImportDraft,
    val cards: List<SavedGroup>,
    val errors: List<String>,
    val warnings: List<String>,
) {
    val canAdd: Boolean get() = draft.canAdd
    val displayName: String get() = draft.source.displayName
}

/** Numbers for the one-line summary above the preview (the page formats them in Bengali). */
data class PreviewCounts(val total: Int, val blocked: Int, val warned: Int, val fileWarnings: Int = 0)

/**
 * Step 5 of the plan 2026-11-29: turns the drafts of step 4 / 4ক into what the preview page draws. Pure Kotlin; no Android.
 * The page is rebuilt from (document, board catalog, decisions) every time, so a board decision of step 5ক only needs a new call.
 */
object CqImportPreview {
    /** Marker inside preview ids so a preview card can never be mistaken for a saved one. */
    const val ID_PREFIX = "import:"

    fun build(question: ImportQuestion, resolution: (String) -> BoardResolution): PreviewItem {
        val draft = CqImportDraftAdapter.toDraftWith(question, resolution)
        return PreviewItem(
            draft = draft,
            cards = cardsOf(draft),
            errors = errorsOf(draft),
            warnings = warningsOf(draft),
        )
    }

    fun buildAll(document: ImportDocument, resolution: (String) -> BoardResolution): List<PreviewItem> =
        document.questions.map { build(it, resolution) }

    /** [warned] counts only the questions that can be added (a blocked question is already in [PreviewCounts.blocked]); file warnings are counted apart. */
    fun counts(items: List<PreviewItem>, fileWarnings: Int = 0): PreviewCounts = PreviewCounts(
        total = items.size,
        blocked = items.count { !it.canAdd },
        warned = items.count { it.canAdd && it.warnings.isNotEmpty() },
        fileWarnings = fileWarnings,
    )

    fun errorsOf(draft: ImportDraft): List<String> = buildList {
        draft.source.issues.filter { it.severity == ImportSeverity.ERROR }.forEach { add(it.message) }
        draft.notes.filter { it.severity == ImportSeverity.ERROR }.forEach { add(it.message) }
        draft.unresolvedBoards.forEach {
            add("বোর্ড \"$it\" অ্যাপে নেই। যোগ/মেলান/বাদ দেওয়ার সুবিধা পরের ধাপে আসছে; তার আগে এই প্রশ্ন যুক্ত হবে না।")
        }
    }

    fun warningsOf(draft: ImportDraft): List<String> = buildList {
        draft.source.issues.filter { it.severity == ImportSeverity.WARNING }.forEach { add(it.message) }
        draft.notes.filter { it.severity == ImportSeverity.WARNING }.forEach { add(it.message) }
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
                rating = null,
                boards = d.boards.getOrElse(i) { emptyList() },
                questionTypeId = d.questionTypeIds.getOrElse(i) { label.typeId },
                solutionParts = d.solutionTexts.getOrElse(i) { emptyList() },
                categoryIds = emptyList(),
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
                    stimulusRating = null,
                    stimulusBoards = d.stimulusBoards,
                    referenceText = d.referenceText,
                    stimulusImages = images,
                ),
            )
            else -> subs.map { SavedGroup(stimulusId = null, stimulusText = "", subQuestions = listOf(it)) }
        }
    }
}
