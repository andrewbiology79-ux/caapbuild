package com.questionbank.app.data.repository

import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.searchCards
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRepository
import com.questionbank.app.domain.search.FilterPage

class CardFilterRepositoryImpl(private val database: QuestionBankDatabase) : CardFilterRepository {
    override suspend fun search(filter: CardFilter, offset: Int, limit: Int): FilterPage =
        database.searchCards(filter, offset, limit)
}
