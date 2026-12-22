package com.questionbank.app.domain.repository

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptSaveResult
import kotlinx.coroutines.flow.Flow

/**
 * Concepts and concept categories of ONE scope (Type CQ or Chapter CQ); there is one instance per scope and they share
 * no row. Nothing here reads or writes question categories (plan §1.8).
 */
interface ConceptRepository {
    /** Card key -> badge for every card of a topic (Type CQ) or chapter (Chapter CQ), read by one query. */
    fun observeBadges(containerId: String): Flow<Map<String, ConceptBadge>>

    /** Badge of the topic's (Type CQ) or chapter's (Chapter CQ) own concept, or null when it has none. */
    fun observeContainerBadge(containerId: String): Flow<ConceptBadge?>

    /**
     * The rows of the all-concepts page of a topic (Type CQ) or chapter (Chapter CQ): the topic's / chapter's own concept
     * first, then every card that has a concept, in card
     * order, with its number, category colour, headings and parts. Read by three queries for the whole container (never one
     * per card); cards without a concept are not in it. Re-emits when concepts, categories or the card order change.
     */
    fun observePage(containerId: String): Flow<List<ConceptPageCard>>

    /**
     * The Profile concept window: the rows of every container inside a level, one list. Level = all (every argument null), one
     * subject, one chapter, or (Type CQ only) one topic; a more precise argument wins. Containers come in hierarchy order, each
     * with its own card order; a row carries its container, subject and path ([ConceptPageCard.containerTitle]) and its number is
     * the number inside its own container. A container's own concept is its first row, even when no card of it has a concept.
     * Containers without any concept are not in it. Re-emits like [observePage].
     */
    fun observeLevel(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptPageCard>>

    suspend fun load(groupKey: String): Concept?

    /** True while the card (stimulus or stand-alone question) of [groupKey] exists in this scope. */
    suspend fun cardExists(groupKey: String): Boolean

    /** Creates or replaces the concept of a card. */
    suspend fun save(groupKey: String, parts: List<ConceptPart>, categoryId: String?): ConceptSaveResult

    /** Removes the concept of a card, and its pictures when nothing else uses them. */
    suspend fun delete(groupKey: String): Boolean

    /** For pickers and filters: archived categories are not included. */
    suspend fun activeCategories(): List<ConceptCategory>

    /** For the management page only: archived categories included. */
    suspend fun allCategories(): List<ConceptCategory>

    suspend fun addCategory(name: String, color: String): ConceptCategoryResult
    suspend fun updateCategory(id: String, name: String, color: String): ConceptCategoryResult
    suspend fun setCategoryArchived(id: String, archived: Boolean): Boolean

    /** [orderedIds] must be exactly the active categories. */
    suspend fun reorderCategories(orderedIds: List<String>): Boolean

    /** How many concepts would lose their category (for the delete confirmation). */
    suspend fun conceptCountInCategory(id: String): Int

    /** The concepts stay, without a category. */
    suspend fun deleteCategory(id: String): Boolean
}
