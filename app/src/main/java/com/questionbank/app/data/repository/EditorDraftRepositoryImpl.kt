package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.domain.editor.EditorSessionDraftCodec
import com.questionbank.app.domain.repository.EditorDraftRepository
import com.questionbank.app.media.MediaSnapshotCoordinator

/** Stores opaque canonical draft JSON and releases draft-only image references after the DB key is committed. */
class EditorDraftRepositoryImpl(
    private val dao: SharedDataDao,
    private val clock: () -> Long = System::currentTimeMillis,
    private val beforeWrite: suspend () -> Unit = {},
    private val releaseDraftImages: suspend (scope: String, imageIds: Set<String>) -> Unit = { _, _ -> },
) : EditorDraftRepository {
    private fun key(scope: String, ownerId: String): String {
        require(scope == "type_cq" || scope == "chapter_cq") { "Unknown editor scope" }
        require(ownerId.isNotBlank()) { "Draft owner is required" }
        return "draft:$scope:editor:$ownerId"
    }

    override suspend fun load(scope: String, ownerId: String): String? = dao.metadata(key(scope, ownerId))

    override suspend fun save(scope: String, ownerId: String, draftJson: String) {
        require(draftJson.isNotBlank()) { "Draft JSON cannot be blank" }
        val draftKey = key(scope, ownerId)
        val newImages = imageIds(draftJson)
        val released = MediaSnapshotCoordinator.withMutation {
            val oldImages = imageIds(dao.metadata(draftKey))
            beforeWrite()
            dao.putMetadata(AppMetadataEntity(draftKey, draftJson, clock()))
            oldImages - newImages
        }
        // Cleanup is intentionally outside the shared media lock: ImagePipeline.deleteImage acquires it itself.
        releaseDraftImages(scope, released)
    }

    override suspend fun discard(scope: String, ownerId: String) {
        val draftKey = key(scope, ownerId)
        val oldImages = MediaSnapshotCoordinator.withMutation {
            val existing = imageIds(dao.metadata(draftKey))
            beforeWrite()
            dao.deleteMetadata(draftKey)
            existing
        }
        releaseDraftImages(scope, oldImages)
    }

    private fun imageIds(raw: String?): Set<String> {
        if (raw.isNullOrBlank()) return emptySet()
        val draft = EditorSessionDraftCodec.decode(raw) ?: return emptySet()
        return buildSet {
            draft.stimulus.images.forEach { image -> image.imageId.takeIf(String::isNotBlank)?.let(::add) }
            draft.questionBlocks.flatMap { it.solutionParts }.forEach { part ->
                part.imageId?.takeIf(String::isNotBlank)?.let(::add)
            }
        }
    }
}
