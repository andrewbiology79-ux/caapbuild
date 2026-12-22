package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.ChapterCqConceptDao
import com.questionbank.app.data.local.dao.ConceptLevelRowDb
import com.questionbank.app.data.local.dao.ConceptPageRowDb
import com.questionbank.app.data.local.dao.MediaDataDao
import com.questionbank.app.data.local.dao.TypeCqConceptDao
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptCardOrder
import com.questionbank.app.domain.concept.ConceptPageConcept
import com.questionbank.app.domain.concept.ConceptPageRules
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptRules
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.repository.ConceptRepository
import java.util.UUID
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map

/**
 * Validation and multi-step rules of concepts for one scope. [withImageCleanup] runs a database change and then removes
 * the pictures it released, only when no card, solution, concept or draft still uses them.
 */
class ConceptRepositoryImpl private constructor(
    private val store: ConceptStore,
    private val idPrefix: String,
    private val beforeWrite: suspend () -> Unit,
    private val withImageCleanup: suspend (collect: suspend () -> List<String>, commit: suspend () -> Unit) -> Unit,
    private val clock: () -> Long,
) : ConceptRepository {

    override fun observeBadges(containerId: String): Flow<Map<String, ConceptBadge>> =
        store.observeBadges(containerId).map { rows ->
            rows.associate { row ->
                val key = row.stimulusId?.let { "s-$it" } ?: "q-${row.questionId}"
                key to ConceptBadge(row.conceptId, row.categoryId, row.color)
            }
        }

    override fun observeContainerBadge(containerId: String): Flow<ConceptBadge?> =
        store.observeContainerBadge(containerId).map { row -> row?.let { ConceptBadge(it.conceptId, it.categoryId, it.color) } }

    override fun observePage(containerId: String): Flow<List<ConceptPageCard>> = combine(
        store.observeCardOrder(containerId).distinctUntilChanged(),
        store.observePageRows(containerId).distinctUntilChanged(),
        store.observeContainerPageRows(containerId).distinctUntilChanged(),
    ) { orderRows, cardRows, containerRows ->
        val pageRows = containerRows + cardRows
        val order = orderRows.map { ConceptCardOrder(it.stimulusId, it.questionId) }
        // The rows of one concept are next to each other (the query orders by concept, then part position).
        val concepts = LinkedHashMap<String, MutableList<ConceptPageRowDb>>()
        for (row in pageRows) concepts.getOrPut(row.conceptId) { ArrayList() }.add(row)
        val stored = concepts.values.mapNotNull { rows ->
            val first = rows.first()
            val key = first.stimulusId?.let { "s-$it" } ?: first.questionId?.let { "q-$it" } ?: store.containerKey(containerId)
            val parts = rows.mapNotNull { row ->
                val type = row.partType ?: return@mapNotNull null
                val kind = ConceptPartKind.entries.firstOrNull { it.name == type } ?: ConceptPartKind.TEXT
                ConceptPart(kind, row.textContent, row.imageId, row.partId.orEmpty())
            }
            ConceptPageConcept(first.conceptId, key, first.categoryId, first.categoryName, first.color, parts)
        }
        ConceptPageRules.build(order, stored)
    }.flowOn(Dispatchers.Default)

    override fun observeLevel(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptPageCard>> = combine(
        store.observeLevelOrder(subjectId, chapterId, topicId).distinctUntilChanged(),
        store.observeLevelRows(subjectId, chapterId, topicId).distinctUntilChanged(),
        store.observeContainerLevelRows(subjectId, chapterId, topicId).distinctUntilChanged(),
    ) { orderRows, cardRows, containerRows ->
        val levelRows = containerRows + cardRows
        val orderByContainer = orderRows.groupBy({ it.containerId }, { ConceptCardOrder(it.stimulusId, it.questionId) })
        // The rows of one concept are next to each other (the query orders by concept, then part position).
        val byConcept = LinkedHashMap<String, MutableList<ConceptLevelRowDb>>()
        for (row in levelRows) byConcept.getOrPut(row.conceptId) { ArrayList() }.add(row)
        val byContainer = LinkedHashMap<String, MutableList<ConceptPageConcept>>()
        val firstRowOf = HashMap<String, ConceptLevelRowDb>()
        for (rows in byConcept.values) {
            val first = rows.first()
            val key = first.stimulusId?.let { "s-$it" } ?: first.questionId?.let { "q-$it" } ?: store.containerKey(first.containerId)
            val parts = rows.mapNotNull { row ->
                val type = row.partType ?: return@mapNotNull null
                val kind = ConceptPartKind.entries.firstOrNull { it.name == type } ?: ConceptPartKind.TEXT
                ConceptPart(kind, row.textContent, row.imageId, row.partId.orEmpty())
            }
            firstRowOf.getOrPut(first.containerId) { first }
            byContainer.getOrPut(first.containerId) { ArrayList() }
                .add(ConceptPageConcept(first.conceptId, key, first.categoryId, first.categoryName, first.color, parts))
        }
        byContainer.keys
            .sortedWith(compareBy<String>({ firstRowOf.getValue(it).subjectSort }, { firstRowOf.getValue(it).chapterSort }, { firstRowOf.getValue(it).topicSort }, { it }))
            .flatMap { containerId ->
                val head = firstRowOf.getValue(containerId)
                val title = listOfNotNull(head.subjectName, head.chapterName, head.topicName).joinToString(" › ")
                ConceptPageRules.build(orderByContainer[containerId].orEmpty(), byContainer.getValue(containerId))
                    .map { it.copy(subjectId = head.subjectId, containerId = containerId, containerTitle = title) }
            }
    }.flowOn(Dispatchers.Default)

    override suspend fun load(groupKey: String): Concept? {
        val card = QuestionGroupKey.parse(groupKey) ?: return null
        val row = store.concept(card) ?: return null
        val parts = store.parts(row.id).map { part ->
            val kind = ConceptPartKind.entries.firstOrNull { it.name == part.type } ?: ConceptPartKind.TEXT
            ConceptPart(kind, part.text, part.imageId, part.id)
        }
        return Concept(row.id, groupKey, row.categoryId, parts, row.createdAt, row.updatedAt)
    }

    override suspend fun cardExists(groupKey: String): Boolean {
        val card = QuestionGroupKey.parse(groupKey) ?: return false
        return store.cardExists(card)
    }

    override suspend fun save(groupKey: String, parts: List<ConceptPart>, categoryId: String?): ConceptSaveResult = try {
        val card = QuestionGroupKey.parse(groupKey)
        val clean = ConceptRules.normalizeParts(parts)
        when {
            card == null || !store.cardExists(card) -> ConceptSaveResult.CardMissing
            clean.isEmpty() -> ConceptSaveResult.Empty
            clean.any { it.kind == ConceptPartKind.IMAGE && !store.imageExists(it.imageId.orEmpty()) } ->
                ConceptSaveResult.ImageMissing
            else -> write(card, clean, categoryId)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ConceptSaveResult.Failed(error.message ?: error.javaClass.simpleName)
    }

    private suspend fun write(card: QuestionGroupKey.Parsed, parts: List<ConceptPart>, categoryId: String?): ConceptSaveResult {
        val existing = store.concept(card)
        if (categoryId != null) {
            val category = store.category(categoryId)
            // An archived category stays on the concept that already has it, but cannot be newly chosen.
            if (category == null || (category.archived && existing?.categoryId != categoryId)) {
                return ConceptSaveResult.CategoryMissing
            }
        }
        val now = clock()
        val oldParts = existing?.let { store.parts(it.id) }.orEmpty()
        val oldById = oldParts.associateBy { it.id }
        val used = HashSet<String>()
        val rows = parts.map { part ->
            val kept = oldById[part.id]?.takeIf { used.add(it.id) }
            ConceptPartRow(
                id = kept?.id ?: "${idPrefix}p_${UUID.randomUUID()}",
                type = part.kind.name,
                text = part.text,
                imageId = part.imageId,
                createdAt = kept?.createdAt ?: now,
            )
        }
        val row = ConceptRow(
            id = existing?.id ?: "${idPrefix}_${UUID.randomUUID()}",
            card = card,
            categoryId = categoryId,
            createdAt = existing?.createdAt ?: now,
            updatedAt = now,
        )
        withImageCleanup(
            { oldParts.mapNotNull { it.imageId } },
            {
                beforeWrite()
                store.write(row, existing == null, rows)
            },
        )
        return ConceptSaveResult.Saved(row.id)
    }

    override suspend fun delete(groupKey: String): Boolean = safeWrite {
        val card = QuestionGroupKey.parse(groupKey) ?: return@safeWrite false
        val row = store.concept(card) ?: return@safeWrite false
        var deleted = false
        withImageCleanup(
            { store.parts(row.id).mapNotNull { it.imageId } },
            {
                beforeWrite()
                deleted = store.deleteConcept(row.id) == 1
            },
        )
        deleted
    }

    override suspend fun activeCategories(): List<ConceptCategory> = store.activeCategories()

    override suspend fun allCategories(): List<ConceptCategory> = store.allCategories()

    override suspend fun addCategory(name: String, color: String): ConceptCategoryResult =
        checkedCategory(null, name, color) { clean, hex ->
            val category = ConceptCategory("${idPrefix}cat_${UUID.randomUUID()}", clean, hex, store.nextSortOrder(), false)
            beforeWrite()
            store.insertCategory(category, clock())
            ConceptCategoryResult.Done(category)
        }

    override suspend fun updateCategory(id: String, name: String, color: String): ConceptCategoryResult =
        checkedCategory(id, name, color) { clean, hex ->
            beforeWrite()
            val changed = store.updateCategory(id, clean, hex, clock())
            val category = store.category(id)
            if (changed == 1 && category != null) ConceptCategoryResult.Done(category) else ConceptCategoryResult.NotFound
        }

    private suspend fun checkedCategory(
        id: String?,
        rawName: String,
        rawColor: String,
        block: suspend (name: String, color: String) -> ConceptCategoryResult,
    ): ConceptCategoryResult = try {
        val name = ConceptRules.cleanName(rawName)
        val color = ConceptPalette.canonical(rawColor)
        val clash = store.allCategories().firstOrNull { it.name == name && it.id != id }
        when {
            name.isEmpty() -> ConceptCategoryResult.Blank
            name.length > HierarchyName.MAX_LENGTH -> ConceptCategoryResult.TooLong
            color == null -> ConceptCategoryResult.BadColor
            clash != null -> ConceptCategoryResult.Duplicate(clash.archived)
            else -> block(name, color)
        }
    } catch (cancelled: CancellationException) {
        throw cancelled
    } catch (error: Exception) {
        ConceptCategoryResult.Failed(error.message ?: error.javaClass.simpleName)
    }

    override suspend fun setCategoryArchived(id: String, archived: Boolean): Boolean = safeWrite {
        beforeWrite()
        store.setArchived(id, archived, clock()) == 1
    }

    override suspend fun reorderCategories(orderedIds: List<String>): Boolean = safeWrite {
        beforeWrite()
        store.reorder(orderedIds, clock())
    }

    override suspend fun conceptCountInCategory(id: String): Int = store.conceptCountInCategory(id)

    override suspend fun deleteCategory(id: String): Boolean = safeWrite {
        beforeWrite()
        store.deleteCategory(id) == 1
    }

    companion object {
        fun typeCq(
            dao: TypeCqConceptDao,
            media: MediaDataDao,
            beforeWrite: suspend () -> Unit = {},
            withImageCleanup: suspend (suspend () -> List<String>, suspend () -> Unit) -> Unit = { _, commit -> commit() },
            clock: () -> Long = System::currentTimeMillis,
        ): ConceptRepository = ConceptRepositoryImpl(
            TypeCqConceptStore(dao, media), "${CqScopeSpec.TYPE_CQ}_concept", beforeWrite, withImageCleanup, clock,
        )

        fun chapterCq(
            dao: ChapterCqConceptDao,
            media: MediaDataDao,
            beforeWrite: suspend () -> Unit = {},
            withImageCleanup: suspend (suspend () -> List<String>, suspend () -> Unit) -> Unit = { _, commit -> commit() },
            clock: () -> Long = System::currentTimeMillis,
        ): ConceptRepository = ConceptRepositoryImpl(
            ChapterCqConceptStore(dao, media), "${CqScopeSpec.CHAPTER_CQ}_concept", beforeWrite, withImageCleanup, clock,
        )
    }
}
