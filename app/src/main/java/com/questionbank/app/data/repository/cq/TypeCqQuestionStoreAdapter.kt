package com.questionbank.app.data.repository.cq

import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqQuestionSearchStore
import com.questionbank.app.domain.cq.CqQuestionEditorStore
import com.questionbank.app.domain.cq.CqStimulusCategoryStore
import com.questionbank.app.domain.cq.CqQuestionClipboardStore
import com.questionbank.app.domain.cq.CqLegacyDraftStore
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.*
import com.questionbank.app.domain.repository.TypeCqRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/** A deliberately thin adapter: Type CQ remains the source of truth and its repository/DAO are not changed. */
class TypeCqQuestionStoreAdapter(
    private val repository: TypeCqQuestionRepository,
    private val catalog: TypeCqRepository,
) : CqQuestionSearchStore, CqQuestionEditorStore, CqStimulusCategoryStore, CqQuestionClipboardStore, CqLegacyDraftStore {
    override fun observeGroups(containerId: String): Flow<List<SavedGroup>> = repository.observeGroups(containerId)
    override fun observeBoards(): Flow<List<BoardItem>> = repository.observeBoards()
    override fun observeCategories(): Flow<List<CqCategory>> = catalog.observeCategories().map { rows ->
        rows.map { CqCategory(it.categoryId, it.name, it.isArchived != 0L, it.description, it.color, it.icon, it.sortOrder) }
    }
    override fun observeQuestionTypes(): Flow<List<CqQuestionTypeOption>> = catalog.observeQuestionTypes().map { rows ->
        rows.map { CqQuestionTypeOption(it.questionTypeId, it.label, it.isActive != 0L, it.code, it.sortOrder) }
    }

    override suspend fun search(containerId: String, rawQuery: String, filter: BoardFilter?, sourceGroups: List<SavedGroup>?): SearchOutcome =
        repository.search(containerId, rawQuery, filter, sourceGroups)

    override suspend fun loadGroup(containerId: String, groupKey: String): SavedGroup? = repository.loadGroup(containerId, groupKey)
    override suspend fun deleteGroup(containerId: String, groupKey: String): Boolean = repository.deleteGroup(containerId, groupKey)
    override suspend fun deleteGroups(containerId: String, groupKeys: List<String>): Boolean = repository.deleteGroups(containerId, groupKeys)
    override suspend fun saveGroup(containerId: String, input: QuestionGroupInput): SaveResult =
        repository.saveGroup(input.copy(topicId = containerId))
    override suspend fun updateGroup(containerId: String, input: GroupEditInput): UpdateResult =
        repository.updateGroup(input.copy(topicId = containerId))
    override suspend fun duplicateGroup(containerId: String, groupKey: String): SaveResult = repository.duplicateGroup(containerId, groupKey)
    override suspend fun copyGroupToContainer(sourceContainerId: String, groupKey: String, targetContainerId: String): SaveResult =
        repository.copyGroupToTopic(sourceContainerId, groupKey, targetContainerId)
    override suspend fun placeCards(containerId: String, movedKeys: List<String>, anchorKey: String, after: Boolean): Boolean =
        repository.placeCards(containerId, movedKeys, anchorKey, after)
    override suspend fun setCardRating(containerId: String, stimulusId: String?, singleQuestionId: String?, rating: Int): Boolean =
        repository.setCardRating(containerId, stimulusId, singleQuestionId, rating)
    override suspend fun setStimulusCategories(containerId: String, stimulusId: String?, singleQuestionId: String?, categoryIds: List<String>): Boolean =
        repository.setStimulusCategories(containerId, stimulusId, singleQuestionId, categoryIds)
    override suspend fun loadDraft(containerId: String): DraftText? = repository.loadDraft(containerId)
    override suspend fun saveDraft(containerId: String, draft: DraftText) = repository.saveDraft(containerId, draft)
    override suspend fun loadEditDraft(groupKey: String): DraftText? = repository.loadEditDraft(groupKey)
    override suspend fun saveEditDraft(groupKey: String, draft: DraftText) = repository.saveEditDraft(groupKey, draft)
    override suspend fun discardEditDraft(groupKey: String) = repository.discardEditDraft(groupKey)
    override suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult = repository.addCustomBoard(rawCode, rawName)
    override suspend fun addBoardByName(rawName: String): AddBoardResult = repository.addBoardByName(rawName)
}
