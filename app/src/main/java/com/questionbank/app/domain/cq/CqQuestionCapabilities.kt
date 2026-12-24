package com.questionbank.app.domain.cq

import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.UpdateResult
import com.questionbank.app.domain.question.SavedGroup

/** Search is exposed only by stores that implement the same search contract. */
interface CqQuestionSearchStore : CqQuestionStore {
    suspend fun search(
        containerId: String,
        rawQuery: String,
        filter: BoardFilter? = null,
        sourceGroups: List<SavedGroup>? = null,
    ): SearchOutcome
}

/** Create/edit support is separate from the read-only foundation. */
interface CqQuestionEditorStore : CqQuestionStore {
    suspend fun saveGroup(containerId: String, input: QuestionGroupInput): SaveResult
    suspend fun updateGroup(containerId: String, input: GroupEditInput): UpdateResult
}

/** Category assignment can be enabled independently from question editing. */
interface CqStimulusCategoryStore : CqQuestionStore {
    suspend fun setCardRating(containerId: String, stimulusId: String?, singleQuestionId: String?, rating: Int): Boolean = false

    suspend fun setStimulusCategories(
        containerId: String,
        stimulusId: String?,
        singleQuestionId: String?,
        categoryIds: List<String>,
    ): Boolean
}

/** Duplicate/copy operations form a distinct capability because their media and ownership rules differ. */
interface CqQuestionClipboardStore : CqQuestionStore {
    suspend fun duplicateGroup(containerId: String, groupKey: String): SaveResult
    suspend fun copyGroupToContainer(sourceContainerId: String, groupKey: String, targetContainerId: String): SaveResult
    /** Moves the cards [movedKeys] of this container right before / after the card [anchorKey]. False = order unchanged. */
    suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean = false
}

/** Transitional adapter only: the canonical EditorSessionDraft port is introduced with the editor slice. */
interface CqLegacyDraftStore : CqQuestionStore {
    suspend fun loadDraft(containerId: String): DraftText?
    suspend fun saveDraft(containerId: String, draft: DraftText)
    suspend fun loadEditDraft(groupKey: String): DraftText?
    suspend fun saveEditDraft(groupKey: String, draft: DraftText)
    suspend fun discardEditDraft(groupKey: String)
}
