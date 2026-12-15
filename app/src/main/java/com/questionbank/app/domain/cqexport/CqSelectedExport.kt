package com.questionbank.app.domain.cqexport

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SavedGroup
import java.io.File
import java.io.IOException

/**
 * The selected cards of ONE list into one ZIP (step 2). The caller passes the list's own scope: [loadConcept] reads its concepts
 * and [imageFile] its pictures, so Type CQ and Chapter CQ never mix. Call it off the main thread.
 */
object CqSelectedExport {
    data class Saved(val file: File, val questionCount: Int, val notes: List<String>)

    suspend fun run(
        groups: List<SavedGroup>,
        loadConcept: suspend (String) -> Concept?,
        imageFile: suspend (String) -> File?,
        folder: File,
        name: String,
    ): Saved {
        val cards = groups.map { group -> CqExportCard(group, QuestionGroupKey.of(group)?.let { loadConcept(it) }) }
        val ids = cards.flatMap { card ->
            card.group.stimulusImages.map { it.imageId } +
                card.group.subQuestions.flatMap { sub -> sub.orderedSolutionParts.mapNotNull { it.imageId } } +
                card.concept?.parts.orEmpty().mapNotNull { it.imageId }
        }.distinct()
        val files = HashMap<String, File>()
        for (id in ids) imageFile(id)?.let { files[id] = it }
        val result = CqExportBuilder.build(cards) { CqExportZip.extensionOf(files[it]) }
        if (result.questionCount == 0) throw IOException("রাখার মতো কোনো প্রশ্ন নেই")
        val zip = CqExportZip.write(result, { files[it] }, folder, name)
        return Saved(zip, result.questionCount, result.notes)
    }
}
