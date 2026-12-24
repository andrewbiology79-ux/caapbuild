package com.questionbank.app.data.repository.cq

import com.questionbank.app.domain.cq.CqHierarchySource
import com.questionbank.app.domain.cq.CqQuestionEditorStore
import com.questionbank.app.domain.cq.CqQuestionSearchStore
import com.questionbank.app.domain.cq.CqQuestionClipboardStore
import com.questionbank.app.domain.cq.CqStimulusCategoryStore
import com.questionbank.app.domain.question.*
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * Compatibility bridge that lets the existing shared editor screens use the Chapter store.
 * All writes/read operations are delegated to the chapter-scoped store; legacy DraftText keys are
 * intentionally not persisted. Chapter's canonical EditorSessionDraft is owned by the ViewModels.
 */
class ChapterCqQuestionRepositoryAdapter(
    private val store: CqQuestionEditorStore,
    private val searchStore: CqQuestionSearchStore,
    private val clipboardStore: CqQuestionClipboardStore,
    private val categoryStore: CqStimulusCategoryStore,
    private val hierarchy: CqHierarchySource,
) : TypeCqQuestionRepository {
    override fun observeTopicName(topicId: String): Flow<String?> = hierarchy.observeCrumbs().map { crumbs ->
        crumbs.lastOrNull()?.label
    }

    override fun observeGroups(topicId: String): Flow<List<SavedGroup>> = store.observeGroups(topicId)

    override suspend fun saveGroup(input: QuestionGroupInput): SaveResult = store.saveGroup(input.topicId, input)

    override suspend fun search(topicId: String, rawQuery: String, filter: BoardFilter?, sourceGroups: List<SavedGroup>?): SearchOutcome =
        searchStore.search(topicId, rawQuery, filter, sourceGroups)

    override suspend fun loadGroup(topicId: String, groupKey: String): SavedGroup? = store.loadGroup(topicId, groupKey)

    override suspend fun setCardRating(topicId: String, stimulusId: String?, singleQuestionId: String?, rating: Int): Boolean =
        categoryStore.setCardRating(topicId, stimulusId, singleQuestionId, rating)

    override suspend fun setStimulusCategories(topicId: String, stimulusId: String?, singleQuestionId: String?, categoryIds: List<String>): Boolean =
        categoryStore.setStimulusCategories(topicId, stimulusId, singleQuestionId, categoryIds)

    override suspend fun deleteGroup(topicId: String, groupKey: String): Boolean = store.deleteGroup(topicId, groupKey)
    override suspend fun deleteGroups(topicId: String, groupKeys: List<String>): Boolean = store.deleteGroups(topicId, groupKeys)
    override suspend fun duplicateGroup(topicId: String, groupKey: String): SaveResult = clipboardStore.duplicateGroup(topicId, groupKey)
    override suspend fun copyGroupToTopic(sourceTopicId: String, groupKey: String, targetTopicId: String): SaveResult =
        clipboardStore.copyGroupToContainer(sourceTopicId, groupKey, targetTopicId)
    override suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean =
        clipboardStore.placeCards(containerId, movedKeys, anchorKey, after)
    override suspend fun updateGroup(input: GroupEditInput): UpdateResult = store.updateGroup(input.topicId, input)

    // Chapter drafts use only the canonical `chapter_cq` EditorSessionDraft owner/key contract.
    // These legacy bridge methods deliberately remain no-op so a Chapter draft can never be
    // written under a Type CQ owner or collide with an old workspace key.
    override suspend fun loadEditDraft(groupKey: String): DraftText? = null
    override suspend fun saveEditDraft(groupKey: String, draft: DraftText) = Unit
    override suspend fun discardEditDraft(groupKey: String) = Unit
    override suspend fun loadDraft(topicId: String): DraftText? = null
    override suspend fun saveDraft(topicId: String, draft: DraftText) = Unit

    override fun observeBoards(): Flow<List<BoardItem>> = store.observeBoards()
    override suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult = store.addCustomBoard(rawCode, rawName)
    override suspend fun addBoardByName(rawName: String): AddBoardResult = store.addBoardByName(rawName)
}
