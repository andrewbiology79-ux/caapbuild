package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.domain.concept.ConceptEditorDraftCodec
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.repository.ConceptDraftRepository
import com.questionbank.app.media.MediaSnapshotCoordinator

/**
 * Concept-editor drafts of ONE scope, under draft:<scope>:concept:<groupKey> in app_metadata (never under ...:editor:...,
 * so question-editor drafts and concept drafts cannot meet). The write runs inside the shared media lock, like
 * EditorDraftRepositoryImpl, so the picture bookkeeping of step C3-গ can use the same pattern.
 */
class ConceptDraftRepositoryImpl(
    private val dao: SharedDataDao,
    private val scope: CqScopeSpec,
    /** False when the card was deleted: a late write must not recreate a draft for a card that is gone. */
    private val cardExists: suspend (groupKey: String) -> Boolean,
    private val clock: () -> Long = System::currentTimeMillis,
    private val beforeWrite: suspend () -> Unit = {},
    /** Called outside the lock with the picture ids that no longer belong to the draft (wired in step C3-গ). */
    private val releaseDraftImages: suspend (imageIds: Set<String>) -> Unit = {},
) : ConceptDraftRepository {

    override suspend fun load(groupKey: String): String? = dao.metadata(scope.conceptDraftKey(groupKey))

    override suspend fun save(groupKey: String, draftJson: String) {
        require(draftJson.isNotBlank()) { "Draft JSON cannot be blank" }
        val key = scope.conceptDraftKey(groupKey)
        val newImages = imageIds(draftJson)
        val released = MediaSnapshotCoordinator.withMutation {
            val oldImages = imageIds(dao.metadata(key))
            beforeWrite()
            dao.putMetadata(AppMetadataEntity(key, draftJson, clock()))
            // Check AFTER the write: a delete of the card removes the draft key in its own transaction, so either that
            // delete runs later (and removes this row) or it already ran (and the check below removes it again).
            if (!cardExists(groupKey)) {
                dao.deleteMetadata(key)
                oldImages + newImages
            } else {
                oldImages - newImages
            }
        }
        releaseImages(released)
    }

    override suspend fun discard(groupKey: String) {
        val key = scope.conceptDraftKey(groupKey)
        val old = MediaSnapshotCoordinator.withMutation {
            val existing = imageIds(dao.metadata(key))
            beforeWrite()
            dao.deleteMetadata(key)
            existing
        }
        releaseImages(old)
    }

    private suspend fun releaseImages(ids: Set<String>) {
        if (ids.isNotEmpty()) releaseDraftImages(ids)
    }

    private fun imageIds(raw: String?): Set<String> = ConceptEditorDraftCodec.decode(raw)?.imageIds().orEmpty()
}
