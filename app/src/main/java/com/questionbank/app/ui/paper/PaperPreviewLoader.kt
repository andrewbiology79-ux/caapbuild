package com.questionbank.app.ui.paper

import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import com.questionbank.app.data.local.entity.PaperQuestionItemsEntity
import com.questionbank.app.data.repository.PaperSnapshotCodec
import com.questionbank.app.domain.paper.PreviewCard
import com.questionbank.app.domain.paper.PreviewHeader
import com.questionbank.app.domain.paper.PreviewPart
import com.questionbank.app.domain.repository.PaperRepository
import kotlinx.coroutines.flow.first

/** A card of the preview: [topStimulusImages] are printed above its stimulus, [stimulusImages] below it. */
data class LoadedPreviewCard(
    val card: PreviewCard,
    val stimulusImages: List<PaperImagesEntity>,
    val topStimulusImages: List<PaperImagesEntity> = emptyList(),
)

/** Everything the A4 preview prints, read once from the saved paper. */
data class LoadedPaperPreview(
    val header: PreviewHeader,
    val cards: List<LoadedPreviewCard>,
)

/**
 * Plan 2026-12-01, step G: reads a saved paper for the A4 preview. It only READS. What the preview prints is what the paper holds
 * now: the saved paper-only edit (question, stimulus) wins over the snapshot, and the card's marks are the own edit, else the
 * paper-only marks, else the snapshot's sum - the same order the editor uses. Solution pictures are not printed here.
 */
object PaperPreviewLoader {
    /** Returns null when the paper does not exist (any more). */
    suspend fun load(repository: PaperRepository, paperId: String): LoadedPaperPreview? {
        val paper = repository.loadPaper(paperId) ?: return null
        val items = repository.observeItems(paperId).first()
        val cards = items.map { item -> loadCard(repository, item) }
        val header = PreviewHeader(
            title = paper.title,
            subjectLine = paper.subjectLine,
            durationText = paper.durationText,
            noteText = paper.noteText,
            declaredTotal = paper.totalMarks,
        )
        return LoadedPaperPreview(header, cards)
    }

    private suspend fun loadCard(repository: PaperRepository, item: PaperQuestionItemsEntity): LoadedPreviewCard {
        val override: PaperItemOverridesEntity? = repository.loadItemOverride(item.itemId)
        val images = repository.loadItemImages(item.itemId)
        val links = repository.loadItemImageLinks(item.itemId)
        val placements = links.associate { it.paperImageId to it.placement }
        val positions = links.associate { it.paperImageId to it.position }
        val ordered = images.sortedWith(compareBy({ positions[it.paperImageId] ?: Long.MAX_VALUE }, { it.paperImageId }))
        val topImages = ordered.filter { placements[it.paperImageId] == "STIMULUS_TOP" }
        val stimulusImages = ordered.filter { placements[it.paperImageId] != "SOLUTION" && placements[it.paperImageId] != "STIMULUS_TOP" }
        val json = item.snapshotJson
        val parts = PaperSnapshotCodec.parts(json).map { PreviewPart(it.label, it.text, it.marks) }
        val card = PreviewCard(
            itemId = item.itemId,
            stimulus = override?.stimulusTextOverride ?: PaperSnapshotCodec.stimulusText(json),
            parts = parts,
            questionOverride = override?.questionTextOverride?.takeIf { it.isNotBlank() },
            marks = item.marksOverride ?: override?.marksOverride ?: PaperSnapshotCodec.marks(json),
        )
        return LoadedPreviewCard(card, stimulusImages, topImages)
    }
}
