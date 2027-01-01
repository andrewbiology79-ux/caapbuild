package com.questionbank.app.data.local.dao

import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class ShortCardRow(val cardId: String, val rating: Long?)
data class ShortQuestionRow(val questionId: String, val cardId: String, val text: String)
data class ShortBoardRow(val questionId: String, val board: String, val year: Long)
data class ShortAnswerRow(val questionId: String, val text: String?, val imageId: String?)

/** The ক and খ cards. The parent is a topic (Type Wise) or a chapter (Chapter Wise). */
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

    @Query("INSERT INTO type_cq_short_cards(card_id, topic_id, kind, rating, sort_order, created_at, updated_at) VALUES(:id, :parentId, :kind, :rating, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM type_cq_short_cards WHERE topic_id = :parentId AND kind = :kind), :now, :now)")
    suspend fun insertTypeCard(id: String, parentId: String, kind: String, rating: Long?, now: Long)

    @Query("UPDATE type_cq_short_cards SET rating = :rating, updated_at = :now WHERE card_id = :id")
    suspend fun updateTypeCard(id: String, rating: Long?, now: Long)

    @Query("DELETE FROM type_cq_short_cards WHERE card_id = :id")
    suspend fun deleteTypeCard(id: String)

    @Query("INSERT INTO type_cq_short_questions(question_id, card_id, position, question_text, created_at, updated_at) VALUES(:id, :cardId, :position, :text, :now, :now)")
    suspend fun insertTypeQuestion(id: String, cardId: String, position: Long, text: String, now: Long)

    @Query("UPDATE type_cq_short_questions SET question_text = :text, updated_at = :now WHERE question_id = :id")
    suspend fun updateTypeQuestion(id: String, text: String, now: Long)

    @Query("DELETE FROM type_cq_short_questions WHERE card_id = :cardId AND position >= :from")
    suspend fun deleteTypeQuestionsFrom(cardId: String, from: Long)

    @Query("DELETE FROM type_cq_short_answer_parts WHERE question_id = :questionId AND part_type = 'TEXT'")
    suspend fun deleteTypeAnswer(questionId: String)

    @Query("INSERT INTO type_cq_short_answer_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES(:id, :questionId, (SELECT COALESCE(MAX(position), -1) + 1 FROM type_cq_short_answer_parts WHERE question_id = :questionId), 'TEXT', :text, NULL, :now)")
    suspend fun insertTypeAnswer(id: String, questionId: String, text: String, now: Long)

    @Query("INSERT INTO chapter_cq_short_cards(card_id, chapter_id, kind, rating, sort_order, created_at, updated_at) VALUES(:id, :parentId, :kind, :rating, (SELECT COALESCE(MAX(sort_order), 0) + 1 FROM chapter_cq_short_cards WHERE chapter_id = :parentId AND kind = :kind), :now, :now)")
    suspend fun insertChapterCard(id: String, parentId: String, kind: String, rating: Long?, now: Long)

    @Query("UPDATE chapter_cq_short_cards SET rating = :rating, updated_at = :now WHERE card_id = :id")
    suspend fun updateChapterCard(id: String, rating: Long?, now: Long)

    @Query("DELETE FROM chapter_cq_short_cards WHERE card_id = :id")
    suspend fun deleteChapterCard(id: String)

    @Query("INSERT INTO chapter_cq_short_questions(question_id, card_id, position, question_text, created_at, updated_at) VALUES(:id, :cardId, :position, :text, :now, :now)")
    suspend fun insertChapterQuestion(id: String, cardId: String, position: Long, text: String, now: Long)

    @Query("UPDATE chapter_cq_short_questions SET question_text = :text, updated_at = :now WHERE question_id = :id")
    suspend fun updateChapterQuestion(id: String, text: String, now: Long)

    @Query("DELETE FROM chapter_cq_short_questions WHERE card_id = :cardId AND position >= :from")
    suspend fun deleteChapterQuestionsFrom(cardId: String, from: Long)

    @Query("DELETE FROM chapter_cq_short_answer_parts WHERE question_id = :questionId AND part_type = 'TEXT'")
    suspend fun deleteChapterAnswer(questionId: String)

    @Query("INSERT INTO chapter_cq_short_answer_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES(:id, :questionId, (SELECT COALESCE(MAX(position), -1) + 1 FROM chapter_cq_short_answer_parts WHERE question_id = :questionId), 'TEXT', :text, NULL, :now)")
    suspend fun insertChapterAnswer(id: String, questionId: String, text: String, now: Long)

    /** One card in one transaction. [questions] are (question id or "" for a new one, question text, answer text); "অথবা" ones follow the first. */
    @Transaction
    suspend fun saveCard(chapter: Boolean, parentId: String, kind: String, cardId: String?, rating: Long?, questions: List<Triple<String, String, String>>, now: Long) {
        val card = cardId ?: UUID.randomUUID().toString()
        if (cardId == null) {
            if (chapter) insertChapterCard(card, parentId, kind, rating, now) else insertTypeCard(card, parentId, kind, rating, now)
        } else {
            if (chapter) updateChapterCard(card, rating, now) else updateTypeCard(card, rating, now)
            val kept = questions.size.toLong()
            if (chapter) deleteChapterQuestionsFrom(card, kept) else deleteTypeQuestionsFrom(card, kept)
        }
        questions.forEachIndexed { position, (oldId, text, answer) ->
            val id = oldId.ifEmpty { UUID.randomUUID().toString() }
            if (oldId.isEmpty()) {
                if (chapter) insertChapterQuestion(id, card, position.toLong(), text, now) else insertTypeQuestion(id, card, position.toLong(), text, now)
            } else {
                if (chapter) updateChapterQuestion(id, text, now) else updateTypeQuestion(id, text, now)
                if (chapter) deleteChapterAnswer(id) else deleteTypeAnswer(id)
            }
            if (answer.isNotBlank()) {
                val part = UUID.randomUUID().toString()
                if (chapter) insertChapterAnswer(part, id, answer, now) else insertTypeAnswer(part, id, answer, now)
            }
        }
    }
}
