package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult

/**
 * Plan ফ৪-ক: the concept of one imported question as it goes to the database. Every image part already carries a REAL image id
 * (the picture was imported before). The parts are in reading order and already cleaned by ConceptRules.normalizeParts.
 */
data class ImportConceptDraft(val parts: List<ConceptPart>) {
    val imageCount: Int get() = parts.count { it.imageId != null }
}

/** What happened to the concept of one saved question. The question itself is described by [SaveResult]. */
sealed interface ConceptWrite {
    /** No concept was wanted (the file gave none). */
    data object None : ConceptWrite

    /** The concept is stored together with the card, in the same transaction. */
    data class Written(val partCount: Int, val imageCount: Int) : ConceptWrite

    /** The concept was NOT stored (nothing of it); [reason] says why. The question itself is not affected. */
    data class Skipped(val reason: String) : ConceptWrite
}

data class ConceptSaveOutcome(val save: SaveResult, val concept: ConceptWrite)

/**
 * Plan ফ৪-ক: a narrow, separate door for the import (so the many implementers and fakes of TypeCqQuestionRepository and
 * CqQuestionEditorStore stay untouched). One call stores the card and, when [concept] is given and acceptable, its concept in ONE
 * transaction. A concept that is not acceptable is dropped whole ([ConceptWrite.Skipped]) and the card is still stored; a card is
 * never stored with half a concept. When [SaveResult] is not [SaveResult.Saved], nothing was written at all.
 */
interface CqImportConceptSaver {
    suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome

    /** Non-null = this door cannot store concepts (yet): the import does not even import concept pictures and reports this reason. */
    val unsupportedReason: String? get() = null
}

/**
 * A door that stores the question only. Used where the concept path is not built yet (Chapter CQ until plan ফ৪-খ) and by tests of the
 * question-only behaviour. A concept in the file is reported as left out, with [reason].
 */
class PlainCqImportConceptSaver(
    private val save: suspend (QuestionGroupInput) -> SaveResult,
    private val reason: String = "এই পর্দায় কনসেপ্ট এখনো সংরক্ষণ হয় না।",
) : CqImportConceptSaver {
    override val unsupportedReason: String get() = reason

    override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome =
        ConceptSaveOutcome(save(input), ConceptWrite.None)
}
