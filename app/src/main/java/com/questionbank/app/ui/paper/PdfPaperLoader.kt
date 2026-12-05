package com.questionbank.app.ui.paper

import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.repository.PaperSnapshotCodec
import com.questionbank.app.domain.paper.PdfCardInput
import com.questionbank.app.domain.paper.PdfPaperInput
import com.questionbank.app.domain.paper.PdfSolutionText
import com.questionbank.app.domain.paper.PreviewCard
import com.questionbank.app.domain.paper.PreviewHeader
import com.questionbank.app.domain.paper.PreviewPart
import com.questionbank.app.domain.repository.PaperRepository
import kotlinx.coroutines.flow.first

/** A paper read for the PDF: what to print, and the picture rows by id (the files are read when the PDF is drawn). */
internal class LoadedPdfPaper(
    val input: PdfPaperInput,
    val images: Map<String, PaperImagesEntity>,
)

/**
 * Plan 2026-12-01, step H-1b: reads a saved paper for the PDF. Like [PaperPreviewLoader] it only READS, and what is printed is
 * what the paper holds now: a saved paper-only edit (question, stimulus, short answer, solution) wins over the snapshot; the
 * card marks are the editor's own marks, else the paper-only marks, else the snapshot's sum. On top of the preview it also reads
 * the short answers, the solution texts, and the pictures of the stimulus and of the solution. Returns null when the paper does
 * not exist (any more).
 */
internal object PdfPaperLoader {
    suspend fun load(repository: PaperRepository, paperId: String): LoadedPdfPaper? {
        val paper = repository.loadPaper(paperId) ?: return null
        val categoryName = repository.observeCategories().first()
            .firstOrNull { it.paperCategoryId == paper.paperCategoryId }?.name.orEmpty()
        val items = repository.observeItems(paperId).first()
        val images = LinkedHashMap<String, PaperImagesEntity>()
        val cards = items.map { item ->
            val override = repository.loadItemOverride(item.itemId)
            val assetById = repository.loadItemImages(item.itemId).associateBy { it.paperImageId }
            val links = repository.loadItemImageLinks(item.itemId).sortedWith(compareBy({ it.position }, { it.paperImageId }))
            val topIds = ArrayList<String>()
            val stimulusIds = ArrayList<String>()
            val solutionIds = ArrayList<String>()
            links.forEach { link ->
                val asset = assetById[link.paperImageId] ?: return@forEach
                images[asset.paperImageId] = asset
                when (link.placement) {
                    "SOLUTION" -> solutionIds += asset.paperImageId
                    "STIMULUS_TOP" -> topIds += asset.paperImageId
                    else -> stimulusIds += asset.paperImageId
                }
            }
            val json = item.snapshotJson
            val parts = PaperSnapshotCodec.parts(json)
            PdfCardInput(
                card = PreviewCard(
                    itemId = item.itemId,
                    stimulus = override?.stimulusTextOverride ?: PaperSnapshotCodec.stimulusText(json),
                    parts = parts.map { PreviewPart(it.label, it.text, it.marks) },
                    questionOverride = override?.questionTextOverride?.takeIf { it.isNotBlank() },
                    marks = item.marksOverride ?: override?.marksOverride ?: PaperSnapshotCodec.marks(json),
                ),
                stimulusImageIds = stimulusIds,
                stimulusTopImageIds = topIds,
                partAnswers = parts.map { it.shortAnswer },
                answerOverride = override?.shortAnswerOverride?.takeIf { it.isNotBlank() },
                solutions = PaperSnapshotCodec.solutionTexts(json, override).map { PdfSolutionText(it.first, it.second) },
                solutionImageIds = solutionIds,
            )
        }
        val header = PreviewHeader(
            title = paper.title,
            subjectLine = paper.subjectLine,
            durationText = paper.durationText,
            noteText = paper.noteText,
            declaredTotal = paper.totalMarks,
        )
        return LoadedPdfPaper(PdfPaperInput(header, paper.shortName, categoryName, cards), images)
    }
}
