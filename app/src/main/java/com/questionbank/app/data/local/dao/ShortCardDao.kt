package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import kotlinx.coroutines.flow.Flow

data class ShortCardRow(val cardId: String, val rating: Long?)
data class ShortQuestionRow(val questionId: String, val cardId: String, val text: String)
data class ShortBoardRow(val questionId: String, val board: String, val year: Long)
data class ShortAnswerRow(val questionId: String, val text: String?, val imageId: String?)

/** Read side of the ক and খ cards. The parent is a topic (Type Wise) or a chapter (Chapter Wise). */
@Dao
interface ShortCardDao {
    @Query("SELECT c.card_id AS cardId, c.rating AS rating FROM type_cq_short_cards c WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY c.sort_order, c.created_at, c.card_id")
    fun typeCards(parentId: String, kind: String): Flow<List<ShortCardRow>>

    @Query("SELECT q.question_id AS questionId, q.card_id AS cardId, q.question_text AS text FROM type_cq_short_questions q JOIN type_cq_short_cards c ON c.card_id = q.card_id WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY q.card_id, q.position")
    fun typeQuestions(parentId: String, kind: String): Flow<List<ShortQuestionRow>>

    @Query("SELECT x.question_id AS questionId, b.display_name AS board, x.year AS year FROM type_cq_short_question_boards x JOIN type_cq_short_questions q ON q.question_id = x.question_id JOIN type_cq_short_cards c ON c.card_id = q.card_id JOIN board_catalog b ON b.code = x.board_code WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY x.sort_order")
    fun typeBoards(parentId: String, kind: String): Flow<List<ShortBoardRow>>

    @Query("SELECT x.question_id AS questionId, x.text_content AS text, x.image_id AS imageId FROM type_cq_short_answer_parts x JOIN type_cq_short_questions q ON q.question_id = x.question_id JOIN type_cq_short_cards c ON c.card_id = q.card_id WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY x.question_id, x.position")
    fun typeAnswers(parentId: String, kind: String): Flow<List<ShortAnswerRow>>

    @Query("SELECT c.card_id AS cardId, c.rating AS rating FROM chapter_cq_short_cards c WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY c.sort_order, c.created_at, c.card_id")
    fun chapterCards(parentId: String, kind: String): Flow<List<ShortCardRow>>

    @Query("SELECT q.question_id AS questionId, q.card_id AS cardId, q.question_text AS text FROM chapter_cq_short_questions q JOIN chapter_cq_short_cards c ON c.card_id = q.card_id WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY q.card_id, q.position")
    fun chapterQuestions(parentId: String, kind: String): Flow<List<ShortQuestionRow>>

    @Query("SELECT x.question_id AS questionId, b.display_name AS board, x.year AS year FROM chapter_cq_short_question_boards x JOIN chapter_cq_short_questions q ON q.question_id = x.question_id JOIN chapter_cq_short_cards c ON c.card_id = q.card_id JOIN board_catalog b ON b.code = x.board_code WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY x.sort_order")
    fun chapterBoards(parentId: String, kind: String): Flow<List<ShortBoardRow>>

    @Query("SELECT x.question_id AS questionId, x.text_content AS text, x.image_id AS imageId FROM chapter_cq_short_answer_parts x JOIN chapter_cq_short_questions q ON q.question_id = x.question_id JOIN chapter_cq_short_cards c ON c.card_id = q.card_id WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY x.question_id, x.position")
    fun chapterAnswers(parentId: String, kind: String): Flow<List<ShortAnswerRow>>
}
