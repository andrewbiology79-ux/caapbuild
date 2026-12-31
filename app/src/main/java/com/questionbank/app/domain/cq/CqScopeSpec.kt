package com.questionbank.app.domain.cq

import com.questionbank.app.domain.editor.EditorScope
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.media.ImageScope

/** Immutable rules that describe the differences between the two CQ containers. */
data class CqScopeSpec(
    val scopeId: String,
    /** Plan ফ১: the folder inside "00. Create QA" this scope's folder-import reads (the only place the names live). */
    val importFolderName: String,
    val imageScope: ImageScope,
    val draftOwnerType: String,
    val editorScope: EditorScope,
    val screenTitle: String,
    val showQuestionTypeSelector: Boolean,
    val hasStimulusCategories: Boolean,
    val hasMultiTopicImport: Boolean,
    val enabledMenuActions: Set<String>,
) {
    init {
        require(scopeId == "type_cq" || scopeId == "chapter_cq")
        require(draftOwnerType == scopeId)
        require((scopeId == "type_cq") == (editorScope == EditorScope.TYPE_CQ))
        require((scopeId == "type_cq") == (imageScope == ImageScope.TYPE_CQ))
        require(importFolderName.isNotBlank() && '/' !in importFolderName && '\\' !in importFolderName)
    }

    /** Type CQ's legacy new-draft owner is the topic id; Chapter CQ namespaces it as new:<chapterId>. */
    fun newDraftOwnerId(containerId: String): String {
        require(containerId.isNotBlank())
        return if (scopeId == TYPE_CQ) containerId else "new:$containerId"
    }

    fun editDraftOwnerId(groupKey: String): String {
        require(QuestionGroupKey.parse(groupKey) != null)
        return "edit:$groupKey"
    }

    fun editorDraftKey(ownerId: String): String {
        require(ownerId.isNotBlank())
        return "draft:$draftOwnerType:editor:$ownerId"
    }

    /** Unsaved concept-editor draft of one card (written from step C3; the delete paths already remove it). */
    fun conceptDraftKey(groupKey: String): String {
        require(QuestionGroupKey.parse(groupKey) != null)
        return conceptDraftPrefix() + groupKey
    }

    /** Every concept draft of this scope starts with this text; the picture-safety check reads drafts by it (step C3-গ). */
    fun conceptDraftPrefix(): String = "draft:$draftOwnerType:concept:"

    companion object {
        const val TYPE_CQ = "type_cq"
        const val CHAPTER_CQ = "chapter_cq"

        const val TYPE_IMPORT_FOLDER = "Type Wise"
        const val CHAPTER_IMPORT_FOLDER = "Chapter Wise"

        val TYPE = CqScopeSpec(
            scopeId = TYPE_CQ,
            importFolderName = TYPE_IMPORT_FOLDER,
            imageScope = ImageScope.TYPE_CQ,
            draftOwnerType = TYPE_CQ,
            editorScope = EditorScope.TYPE_CQ,
            screenTitle = "প্রশ্ন",
            showQuestionTypeSelector = true,
            hasStimulusCategories = true,
            hasMultiTopicImport = true,
            enabledMenuActions = setOf("select", "delete", "duplicate", "copy", "cut", "paste", "folder_import", "concepts"),
        )

        val CHAPTER = CqScopeSpec(
            scopeId = CHAPTER_CQ,
            importFolderName = CHAPTER_IMPORT_FOLDER,
            imageScope = ImageScope.CHAPTER_CQ,
            draftOwnerType = CHAPTER_CQ,
            editorScope = EditorScope.CHAPTER_CQ,
            screenTitle = "প্রশ্ন",
            // Plan P5 (G21): Chapter's filter sheet shows the question-type selector exactly like Type's (since P2b); the old `false` was stale.
            showQuestionTypeSelector = true,
            hasStimulusCategories = true,
            hasMultiTopicImport = false,
            enabledMenuActions = setOf("select", "delete", "duplicate", "copy", "cut", "paste", "folder_import", "concepts"),
        )
    }
}
