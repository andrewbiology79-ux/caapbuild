package com.questionbank.app.domain.repository

import com.questionbank.app.data.local.dao.PaperSourceRowDb
import com.questionbank.app.data.local.entity.PaperCategoriesEntity
import com.questionbank.app.data.local.entity.PaperQuestionItemsEntity
import com.questionbank.app.data.local.entity.PaperSectionsEntity
import com.questionbank.app.data.local.entity.PapersEntity
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.model.PaperCategorySummary
import com.questionbank.app.domain.model.PaperListSummary
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PaperEditRequest
import com.questionbank.app.domain.paper.PaperUse
import com.questionbank.app.domain.paper.SelectedQuestionRef
import kotlinx.coroutines.flow.Flow

interface PaperRepository {
    fun observeCategories(): Flow<List<PaperCategoriesEntity>>
    fun observeCategorySummaries(): Flow<List<PaperCategorySummary>>
    fun observePaperSummaries(categoryId: String): Flow<List<PaperListSummary>>
    /** Create list: papers of every category ([categoryId] null) or one, whose title or short name contains [query]; newest first. */
    fun observeAllPaperSummaries(query: String = "", categoryId: String? = null): Flow<List<PaperCardSummary>>
    fun observePapers(categoryId: String): Flow<List<PapersEntity>>
    fun observeSections(paperId: String): Flow<List<PaperSectionsEntity>>
    fun observeItems(paperId: String): Flow<List<PaperQuestionItemsEntity>>
    /** Combined cross-scope keyset page; returns at most limit+1 rows to signal continuation. */
    suspend fun loadSourcePage(scope: String, query: String, limit: Int, after: PaperSourceRowDb? = null): List<PaperSourceRowDb>
    suspend fun loadPaper(paperId: String): PapersEntity?
    suspend fun createPaper(title: String, categoryId: String = DEFAULT_CATEGORY_ID): String
    /**
     * Step E: creates a paper from the new-paper form and copies the selected CQ cards into it, in the given order, in ONE
     * transaction (nothing is left behind when a step fails). One card = one paper item: the stimulus with every part (ক/খ/গ/ঘ),
     * marks = the sum of the parts. [cards] may be empty (an empty paper). Returns the new paper id. Throws [MissingQuestionException]
     * when a selected card no longer exists, and an exception with a Bengali message for any other problem.
     */
    suspend fun createPaperWithQuestions(request: NewPaperRequest, cards: List<SelectedQuestionRef>): String
    /** The sum of the marks of every part of the selected [cards] (a card that no longer exists counts 0; a repeated card counts once). */
    suspend fun totalMarksOfCards(cards: List<SelectedQuestionRef>): Double
    suspend fun createCategory(name: String): String
    suspend fun renameCategory(categoryId: String, name: String): Boolean
    suspend fun deleteCategoryAndContents(categoryId: String): Boolean
    suspend fun deleteCategoriesAndContents(categoryIds: List<String>): Int
    suspend fun reorderCategories(orderedCategoryIds: List<String>): Boolean
    suspend fun deletePapersByIds(paperIds: List<String>): Int
    /** Moves papers into a category (each gets the next short-name number there). Returns how many moved; all or nothing. */
    suspend fun movePapers(paperIds: List<String>, categoryId: String): Int
    /** Copies papers into a category as independent papers (items, paper-only edits, picture links). Returns the new ids; all or nothing. */
    suspend fun duplicatePapers(paperIds: List<String>, categoryId: String): List<String>
    suspend fun deletePaper(paperId: String): Boolean
    suspend fun addSection(paperId: String, title: String): String
    suspend fun moveSection(paperId: String, sectionId: String, direction: Int): Boolean
    suspend fun deleteEmptySection(paperId: String, sectionId: String): Boolean
    suspend fun renamePaper(paperId: String, title: String): Boolean
    suspend fun updatePaperMetadata(paperId: String, subjectLine: String, durationText: String, noteText: String, totalMarks: Double?): Boolean
    suspend fun addQuestionSnapshot(paperId: String, sectionId: String?, scope: String, questionId: String): Boolean
    suspend fun addSnapshotItem(item: PaperQuestionItemsEntity): Boolean
    suspend fun updateItemMarks(paperId: String, itemId: String, marks: Double?): Boolean
    suspend fun removeItem(paperId: String, itemId: String): Boolean
    suspend fun updateItemOverride(paperId: String, itemId: String, questionText: String?, stimulusText: String?, shortAnswer: String?, solutionJson: String?): Boolean
    suspend fun loadItemOverride(itemId: String): com.questionbank.app.data.local.entity.PaperItemOverridesEntity?
    suspend fun loadItemImages(itemId: String): List<com.questionbank.app.data.local.entity.PaperImagesEntity>
    suspend fun loadItemImageLinks(itemId: String): List<com.questionbank.app.data.local.entity.PaperItemImagesEntity>
    suspend fun moveItem(paperId: String, itemId: String, direction: Int): Boolean
    suspend fun validatePaper(paperId: String): PaperValidation
    /**
     * Step F: saves the editor's whole draft (details, removed cards, marks, paper-only edits, order) in ONE transaction.
     * Returns false, and writes nothing, when the paper's cards are no longer exactly those the editor started from.
     * Throws when a write fails (everything is rolled back). Pictures of removed cards are cleaned up afterwards.
     */
    suspend fun savePaperEdits(paperId: String, request: PaperEditRequest): Boolean
    /** Step F: the papers that already hold any of these questions - by the card's first part AND by every part listed in a card's snapshot. */
    suspend fun loadPaperUsesOfQuestions(questionIds: List<String>): List<PaperUse>
    /**
     * Step F part 2: adds the selected CQ cards (one full card = one item) to the end of an existing paper's first section, in the
     * given order, in ONE transaction. Returns the new item ids in that order (empty when [cards] is empty, or the paper is gone).
     * Throws [MissingQuestionException] when a card no longer exists (nothing is written); the copied picture files are removed
     * again when the write fails.
     */
    suspend fun addCardsToPaper(paperId: String, cards: List<SelectedQuestionRef>): List<String>
    suspend fun collectOrphanMedia(): Int

    companion object {
        const val DEFAULT_CATEGORY_ID = "system_uncategorized"
    }
}

/** A selected CQ card was deleted before the paper was created; nothing was created. */
class MissingQuestionException : IllegalStateException("একটি নির্বাচিত প্রশ্ন আর পাওয়া যায়নি")

data class PaperValidation(
    val valid: Boolean,
    val itemCount: Int,
    val calculatedMarks: Double,
    val issues: List<String>,
)
