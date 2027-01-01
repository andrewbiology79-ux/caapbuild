package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.ChapterCqConceptDao
import com.questionbank.app.data.local.dao.ConceptBadgeDb
import com.questionbank.app.data.local.dao.ConceptCardOrderDb
import com.questionbank.app.data.local.dao.ConceptLevelOrderDb
import com.questionbank.app.data.local.dao.ConceptLevelRowDb
import com.questionbank.app.data.local.dao.ConceptPageRowDb
import com.questionbank.app.data.local.dao.MediaDataDao
import com.questionbank.app.data.local.dao.TypeCqConceptDao
import com.questionbank.app.data.local.entity.ChapterCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqShortConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortConceptsEntity
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.question.QuestionGroupKey
import kotlinx.coroutines.flow.Flow

internal data class ConceptRow(
    val id: String,
    val card: QuestionGroupKey.Parsed,
    val categoryId: String?,
    val createdAt: Long,
    val updatedAt: Long,
)

internal data class ConceptPartRow(
    val id: String,
    val type: String,
    val text: String?,
    val imageId: String?,
    val createdAt: Long,
)

/** The only difference between the two scopes: which tables are used. All rules are in ConceptRepositoryImpl. */
internal interface ConceptStore {
    fun observeBadges(containerId: String): Flow<List<ConceptBadgeDb>>
    fun observeCardOrder(containerId: String): Flow<List<ConceptCardOrderDb>>
    fun observePageRows(containerId: String): Flow<List<ConceptPageRowDb>>

    /** The Profile concept window: the containers of a level (null = no limit; [topicId] is ignored on the Chapter CQ side). */
    fun observeLevelOrder(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelOrderDb>>
    fun observeLevelRows(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelRowDb>>
    fun observeContainerBadge(containerId: String): Flow<ConceptBadgeDb?>

    /** The key of the topic's / chapter's own concept, and its rows for the page and for the Profile window. */
    fun containerKey(containerId: String): String
    fun observeContainerPageRows(containerId: String): Flow<List<ConceptPageRowDb>>
    fun observeContainerLevelRows(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptLevelRowDb>>
    suspend fun cardExists(card: QuestionGroupKey.Parsed): Boolean
    suspend fun imageExists(imageId: String): Boolean
    suspend fun concept(card: QuestionGroupKey.Parsed): ConceptRow?
    suspend fun parts(conceptId: String): List<ConceptPartRow>
    suspend fun write(concept: ConceptRow, isNew: Boolean, parts: List<ConceptPartRow>)
    suspend fun deleteConcept(conceptId: String): Int

    suspend fun activeCategories(): List<ConceptCategory>
    suspend fun allCategories(): List<ConceptCategory>
    suspend fun category(id: String): ConceptCategory?
    suspend fun nextSortOrder(): Long
    suspend fun insertCategory(category: ConceptCategory, now: Long)
    suspend fun updateCategory(id: String, name: String, color: String, now: Long): Int
    suspend fun setArchived(id: String, archived: Boolean, now: Long): Int
    suspend fun reorder(orderedIds: List<String>, now: Long): Boolean
    suspend fun conceptCountInCategory(id: String): Int
    suspend fun deleteCategory(id: String): Int
}

internal class TypeCqConceptStore(
    private val dao: TypeCqConceptDao,
    private val media: MediaDataDao,
) : ConceptStore {
    override fun observeBadges(containerId: String) = dao.observeBadges(containerId)
    override fun observeCardOrder(containerId: String) = dao.observeCardOrder(containerId)
    override fun observePageRows(containerId: String) = dao.observePageRows(containerId)
    override fun observeLevelOrder(subjectId: String?, chapterId: String?, topicId: String?) = dao.observeLevelOrder(subjectId, chapterId, topicId)
    override fun observeLevelRows(subjectId: String?, chapterId: String?, topicId: String?) = dao.observeLevelRows(subjectId, chapterId, topicId)

    override suspend fun cardExists(card: QuestionGroupKey.Parsed): Boolean = when (card) {
        is QuestionGroupKey.Parsed.Stimulus -> dao.stimulusCount(card.id) == 1
        is QuestionGroupKey.Parsed.Single -> dao.standAloneQuestionCount(card.id) == 1
        is QuestionGroupKey.Parsed.Topic -> dao.topicCount(card.id) == 1
        is QuestionGroupKey.Parsed.Chapter -> false
        is QuestionGroupKey.Parsed.ShortCard -> dao.shortCardCount(card.id) == 1
    }

    override suspend fun imageExists(imageId: String) = media.typeImage(imageId) != null

    override fun observeContainerBadge(containerId: String) = dao.observeTopicBadge(containerId)
    override fun containerKey(containerId: String) = QuestionGroupKey.ofTopic(containerId)
    override fun observeContainerPageRows(containerId: String) = dao.observeContainerPageRows(containerId)
    override fun observeContainerLevelRows(subjectId: String?, chapterId: String?, topicId: String?) =
        dao.observeContainerLevelRows(subjectId, chapterId, topicId)

    override suspend fun concept(card: QuestionGroupKey.Parsed): ConceptRow? = when (card) {
        is QuestionGroupKey.Parsed.Stimulus -> dao.conceptByStimulus(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Single -> dao.conceptByQuestion(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Topic -> dao.conceptByTopic(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Chapter -> null
        is QuestionGroupKey.Parsed.ShortCard -> dao.conceptByShortCard(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
    }

    /** A concept id lives in exactly one of the two part tables. */
    override suspend fun parts(conceptId: String): List<ConceptPartRow> =
        dao.partsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) }
            .ifEmpty { dao.topicPartsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) } }
            .ifEmpty { dao.shortPartsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) } }

    override suspend fun write(concept: ConceptRow, isNew: Boolean, parts: List<ConceptPartRow>) {
        val card = concept.card
        if (card is QuestionGroupKey.Parsed.ShortCard) {
            dao.writeShortConcept(
                TypeCqShortConceptsEntity(concept.id, card.id, concept.categoryId, concept.createdAt, concept.updatedAt),
                isNew,
                parts.mapIndexed { index, part ->
                    TypeCqShortConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
                },
            )
            return
        }
        if (card is QuestionGroupKey.Parsed.Topic) {
            dao.writeTopicConcept(
                TypeCqTopicConceptsEntity(concept.id, card.id, concept.categoryId, concept.createdAt, concept.updatedAt),
                isNew,
                parts.mapIndexed { index, part ->
                    TypeCqTopicConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
                },
            )
            return
        }
        dao.writeConcept(
            TypeCqConceptsEntity(
                concept.id,
                (card as? QuestionGroupKey.Parsed.Stimulus)?.id,
                (card as? QuestionGroupKey.Parsed.Single)?.id,
                concept.categoryId,
                concept.createdAt,
                concept.updatedAt,
            ),
            isNew,
            parts.mapIndexed { index, part ->
                TypeCqConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
            },
        )
    }

    override suspend fun deleteConcept(conceptId: String) = dao.deleteConcept(conceptId) + dao.deleteShortConcept(conceptId) + dao.deleteTopicConcept(conceptId)

    override suspend fun activeCategories() = dao.activeCategories().map { it.toDomain() }
    override suspend fun allCategories() = dao.allCategories().map { it.toDomain() }
    override suspend fun category(id: String) = dao.categoryById(id)?.toDomain()
    override suspend fun nextSortOrder() = dao.nextCategorySortOrder()
    override suspend fun insertCategory(category: ConceptCategory, now: Long) = dao.insertCategory(
        TypeCqConceptCategoriesEntity(category.id, category.name, category.color, category.sortOrder, 0, now, now),
    )
    override suspend fun updateCategory(id: String, name: String, color: String, now: Long) = dao.updateCategory(id, name, color, now)
    override suspend fun setArchived(id: String, archived: Boolean, now: Long) =
        dao.setCategoryArchived(id, if (archived) 1L else 0L, now)
    override suspend fun reorder(orderedIds: List<String>, now: Long) = dao.reorderCategories(orderedIds, now)
    override suspend fun conceptCountInCategory(id: String) = dao.conceptCountInCategory(id)
    override suspend fun deleteCategory(id: String) = dao.deleteCategory(id)

    private fun TypeCqConceptCategoriesEntity.toDomain() = ConceptCategory(categoryId, name, color, sortOrder, isArchived != 0L)
}

internal class ChapterCqConceptStore(
    private val dao: ChapterCqConceptDao,
    private val media: MediaDataDao,
) : ConceptStore {
    override fun observeBadges(containerId: String) = dao.observeBadges(containerId)
    override fun observeCardOrder(containerId: String) = dao.observeCardOrder(containerId)
    override fun observePageRows(containerId: String) = dao.observePageRows(containerId)
    override fun observeLevelOrder(subjectId: String?, chapterId: String?, topicId: String?) = dao.observeLevelOrder(subjectId, chapterId)
    override fun observeLevelRows(subjectId: String?, chapterId: String?, topicId: String?) = dao.observeLevelRows(subjectId, chapterId)

    override suspend fun cardExists(card: QuestionGroupKey.Parsed): Boolean = when (card) {
        is QuestionGroupKey.Parsed.Stimulus -> dao.stimulusCount(card.id) == 1
        is QuestionGroupKey.Parsed.Single -> dao.standAloneQuestionCount(card.id) == 1
        is QuestionGroupKey.Parsed.Chapter -> dao.chapterCount(card.id) == 1
        is QuestionGroupKey.Parsed.Topic -> false
        is QuestionGroupKey.Parsed.ShortCard -> dao.shortCardCount(card.id) == 1
    }

    override suspend fun imageExists(imageId: String) = media.chapterImage(imageId) != null

    override fun observeContainerBadge(containerId: String) = dao.observeChapterBadge(containerId)
    override fun containerKey(containerId: String) = QuestionGroupKey.ofChapter(containerId)
    override fun observeContainerPageRows(containerId: String) = dao.observeContainerPageRows(containerId)
    override fun observeContainerLevelRows(subjectId: String?, chapterId: String?, topicId: String?) =
        dao.observeContainerLevelRows(subjectId, chapterId)

    override suspend fun concept(card: QuestionGroupKey.Parsed): ConceptRow? = when (card) {
        is QuestionGroupKey.Parsed.Stimulus -> dao.conceptByStimulus(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Single -> dao.conceptByQuestion(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Chapter -> dao.conceptByChapter(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
        is QuestionGroupKey.Parsed.Topic -> null
        is QuestionGroupKey.Parsed.ShortCard -> dao.conceptByShortCard(card.id)?.let { ConceptRow(it.conceptId, card, it.categoryId, it.createdAt, it.updatedAt) }
    }

    /** A concept id lives in exactly one of the two part tables. */
    override suspend fun parts(conceptId: String): List<ConceptPartRow> =
        dao.partsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) }
            .ifEmpty { dao.chapterPartsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) } }
            .ifEmpty { dao.shortPartsOf(conceptId).map { ConceptPartRow(it.partId, it.partType, it.textContent, it.imageId, it.createdAt) } }

    override suspend fun write(concept: ConceptRow, isNew: Boolean, parts: List<ConceptPartRow>) {
        val card = concept.card
        if (card is QuestionGroupKey.Parsed.ShortCard) {
            dao.writeShortConcept(
                ChapterCqShortConceptsEntity(concept.id, card.id, concept.categoryId, concept.createdAt, concept.updatedAt),
                isNew,
                parts.mapIndexed { index, part ->
                    ChapterCqShortConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
                },
            )
            return
        }
        if (card is QuestionGroupKey.Parsed.Chapter) {
            dao.writeChapterConcept(
                ChapterCqChapterConceptsEntity(concept.id, card.id, concept.categoryId, concept.createdAt, concept.updatedAt),
                isNew,
                parts.mapIndexed { index, part ->
                    ChapterCqChapterConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
                },
            )
            return
        }
        dao.writeConcept(
            ChapterCqConceptsEntity(
                concept.id,
                (card as? QuestionGroupKey.Parsed.Stimulus)?.id,
                (card as? QuestionGroupKey.Parsed.Single)?.id,
                concept.categoryId,
                concept.createdAt,
                concept.updatedAt,
            ),
            isNew,
            parts.mapIndexed { index, part ->
                ChapterCqConceptPartsEntity(part.id, concept.id, index.toLong(), part.type, part.text, part.imageId, part.createdAt)
            },
        )
    }

    override suspend fun deleteConcept(conceptId: String) = dao.deleteConcept(conceptId) + dao.deleteShortConcept(conceptId) + dao.deleteChapterConcept(conceptId)

    override suspend fun activeCategories() = dao.activeCategories().map { it.toDomain() }
    override suspend fun allCategories() = dao.allCategories().map { it.toDomain() }
    override suspend fun category(id: String) = dao.categoryById(id)?.toDomain()
    override suspend fun nextSortOrder() = dao.nextCategorySortOrder()
    override suspend fun insertCategory(category: ConceptCategory, now: Long) = dao.insertCategory(
        ChapterCqConceptCategoriesEntity(category.id, category.name, category.color, category.sortOrder, 0, now, now),
    )
    override suspend fun updateCategory(id: String, name: String, color: String, now: Long) = dao.updateCategory(id, name, color, now)
    override suspend fun setArchived(id: String, archived: Boolean, now: Long) =
        dao.setCategoryArchived(id, if (archived) 1L else 0L, now)
    override suspend fun reorder(orderedIds: List<String>, now: Long) = dao.reorderCategories(orderedIds, now)
    override suspend fun conceptCountInCategory(id: String) = dao.conceptCountInCategory(id)
    override suspend fun deleteCategory(id: String) = dao.deleteCategory(id)

    private fun ChapterCqConceptCategoriesEntity.toDomain() = ConceptCategory(categoryId, name, color, sortOrder, isArchived != 0L)
}
