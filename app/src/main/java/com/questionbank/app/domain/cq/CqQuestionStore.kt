package com.questionbank.app.domain.cq

import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.flow.Flow

/**
 * Minimum read/delete port shared by Type CQ and Chapter CQ.
 * Optional capabilities live in narrow sub-interfaces; an implementation must never advertise
 * an operation by returning null/no-op or a fabricated success when it is not supported.
 */
interface CqQuestionStore {
    fun observeGroups(containerId: String): Flow<List<SavedGroup>>
    fun observeBoards(): Flow<List<BoardItem>>
    fun observeCategories(): Flow<List<CqCategory>>
    fun observeQuestionTypes(): Flow<List<CqQuestionTypeOption>>

    suspend fun loadGroup(containerId: String, groupKey: String): SavedGroup?
    suspend fun deleteGroup(containerId: String, groupKey: String): Boolean
    suspend fun deleteGroups(containerId: String, groupKeys: List<String>): Boolean

    suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult
    suspend fun addBoardByName(rawName: String): AddBoardResult
}
