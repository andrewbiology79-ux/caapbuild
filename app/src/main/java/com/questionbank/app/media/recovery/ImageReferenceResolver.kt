package com.questionbank.app.media.recovery

import com.questionbank.app.data.local.dao.MediaDataDao
import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.domain.editor.EditorScope
import com.questionbank.app.domain.editor.EditorSessionDraftCodec
import com.questionbank.app.media.ImageScope

/** Resolves persisted question and canonical editor-draft references before destructive image operations. */
class ImageReferenceResolver(
    private val dao: MediaDataDao,
    private val sharedDao: SharedDataDao,
) {
    suspend fun referenceCount(imageId: String, scope: ImageScope): Int {
        val databaseRefs = when (scope) {
            ImageScope.TYPE_CQ -> dao.typeImageReferenceCount(imageId)
            ImageScope.CHAPTER_CQ -> dao.chapterImageReferenceCount(imageId)
        }
        val draftRefs = draftReferenceCount(imageId, scope)
        return databaseRefs + draftRefs
    }

    suspend fun deleteIfUnreferenced(imageId: String, scope: ImageScope): Boolean {
        // Called while ImagePipeline holds MediaSnapshotCoordinator's mutation lock. Draft writes/discards use
        // the same lock, so this second check closes the race between the initial file check and metadata delete.
        if (referenceCount(imageId, scope) != 0) return false
        return when (scope) {
            ImageScope.TYPE_CQ -> dao.deleteTypeImageIfUnreferenced(imageId)
            ImageScope.CHAPTER_CQ -> dao.deleteChapterImageIfUnreferenced(imageId)
        }
    }

    private suspend fun draftReferenceCount(imageId: String, scope: ImageScope): Int {
        val (ownerType, expectedScope) = when (scope) {
            ImageScope.TYPE_CQ -> "type_cq" to EditorScope.TYPE_CQ
            ImageScope.CHAPTER_CQ -> "chapter_cq" to EditorScope.CHAPTER_CQ
        }
        val prefix = "draft:$ownerType:editor:"
        return sharedDao.editorDraftJsonByPrefix(prefix).count { raw ->
            val draft = EditorSessionDraftCodec.decode(raw)
            draft != null && draft.scope == expectedScope && (
                draft.stimulus.images.any { it.imageId == imageId } ||
                    draft.questionBlocks.any { block -> block.solutionParts.any { it.imageId == imageId } }
                )
        }
    }
}
