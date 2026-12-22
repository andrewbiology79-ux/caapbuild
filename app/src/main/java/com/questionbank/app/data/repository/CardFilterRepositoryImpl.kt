package com.questionbank.app.data.repository

import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.filterOptions
import com.questionbank.app.data.local.searchCards
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRepository
import com.questionbank.app.domain.search.FilterPage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

class CardFilterRepositoryImpl(private val database: QuestionBankDatabase) : CardFilterRepository {
    override fun changes(): Flow<Unit> = database.invalidationTracker.createFlow(*TABLES).map { }

    override suspend fun options(): FilterOptions = database.filterOptions()

    override suspend fun search(filter: CardFilter, offset: Int, limit: Int): FilterPage =
        database.searchCards(filter, offset, limit)

    private companion object {
        val TABLES = arrayOf(
            "type_cq_subjects",
            "type_cq_chapters",
            "type_cq_stimuli",
            "type_cq_questions",
            "type_cq_question_boards",
            "type_cq_stimulus_boards",
            "type_cq_question_category_links",
            "type_cq_stimulus_category_links",
            "type_cq_solution_parts",
            "type_cq_stimulus_images",
            "chapter_cq_subjects",
            "chapter_cq_chapters",
            "chapter_cq_stimuli",
            "chapter_cq_questions",
            "chapter_cq_question_boards",
            "chapter_cq_stimulus_boards",
            "chapter_cq_question_category_links",
            "chapter_cq_stimulus_category_links",
            "chapter_cq_solution_parts",
            "chapter_cq_stimulus_images",
            "type_cq_topics",
            "papers",
            "paper_categories",
            "paper_question_items",
            "type_cq_question_categories",
            "chapter_cq_question_categories",
        )
    }
}
