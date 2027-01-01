package com.questionbank.app.data.local.dao

import com.questionbank.app.domain.cqimport.ShortCardPlan
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.domain.question.BoardTag
import kotlinx.coroutines.flow.Flow
import java.util.UUID

data class ShortCardRow(val cardId: String, val rating: Long?)
data class ShortQuestionRow(val questionId: String, val cardId: String, val text: String)
data class ShortBoardRow(val questionId: String, val boardCode: String, val year: Long)
data class ShortAnswerRow(val questionId: String, val text: String?, val imageId: String?)
data class ShortCategoryRow(val cardId: String, val categoryId: String)
data class ShortConceptRow(val cardId: String, val conceptId: String, val categoryId: String?, val color: String?)

/** The ক and খ cards. The parent is a topic (Type Wise) or a chapter (Chapter Wise). */
@Dao
interface ShortCardDao {
    @Query("SELECT c.card_id AS cardId, c.rating AS rating FROM type_cq_short_cards c WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY c.sort_order, c.created_at, c.card_id")
    fun typeCards(parentId: String, kind: String): Flow<List<ShortCardRow>>

    @Query("SELECT q.question_id AS questionId, q.card_id AS cardId, q.question_text AS text FROM type_cq_short_questions q JOIN type_cq_short_cards c ON c.card_id = q.card_id WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY q.card_id, q.position")
    fun typeQuestions(parentId: String, kind: String): Flow<List<ShortQuestionRow>>

    @Query("SELECT x.question_id AS questionId, b.code AS boardCode, x.year AS year FROM type_cq_short_question_boards x JOIN type_cq_short_questions q ON q.question_id = x.question_id JOIN type_cq_short_cards c ON c.card_id = q.card_id JOIN board_catalog b ON b.code = x.board_code WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY x.sort_order")
    fun typeBoards(parentId: String, kind: String): Flow<List<ShortBoardRow>>

    @Query("SELECT x.question_id AS questionId, x.text_content AS text, x.image_id AS imageId FROM type_cq_short_answer_parts x JOIN type_cq_short_questions q ON q.question_id = x.question_id JOIN type_cq_short_cards c ON c.card_id = q.card_id WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY x.question_id, x.position")
    fun typeAnswers(parentId: String, kind: String): Flow<List<ShortAnswerRow>>

    @Query("SELECT c.card_id AS cardId, c.rating AS rating FROM chapter_cq_short_cards c WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY c.sort_order, c.created_at, c.card_id")
    fun chapterCards(parentId: String, kind: String): Flow<List<ShortCardRow>>

    @Query("SELECT q.question_id AS questionId, q.card_id AS cardId, q.question_text AS text FROM chapter_cq_short_questions q JOIN chapter_cq_short_cards c ON c.card_id = q.card_id WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY q.card_id, q.position")
    fun chapterQuestions(parentId: String, kind: String): Flow<List<ShortQuestionRow>>

    @Query("SELECT x.question_id AS questionId, b.code AS boardCode, x.year AS year FROM chapter_cq_short_question_boards x JOIN chapter_cq_short_questions q ON q.question_id = x.question_id JOIN chapter_cq_short_cards c ON c.card_id = q.card_id JOIN board_catalog b ON b.code = x.board_code WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY x.sort_order")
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

    @Query("DELETE FROM chapter_cq_short_answer_parts WHERE question_id = :questionId AND part_type = 'TEXT'")
    suspend fun deleteChapterAnswer(questionId: String)

    @Query("INSERT INTO chapter_cq_short_answer_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) VALUES(:id, :questionId, (SELECT COALESCE(MAX(position), -1) + 1 FROM chapter_cq_short_answer_parts WHERE question_id = :questionId), 'TEXT', :text, NULL, :now)")
    suspend fun insertChapterAnswer(id: String, questionId: String, text: String, now: Long)

    @Query("DELETE FROM type_cq_short_question_boards WHERE question_id = :questionId")
    suspend fun deleteTypeTags(questionId: String)

    @Query("INSERT INTO type_cq_short_question_boards(id, question_id, board_code, year, sort_order) VALUES(:id, :questionId, :code, :year, :order)")
    suspend fun insertTypeTag(id: String, questionId: String, code: String, year: Long, order: Long)

    @Query("DELETE FROM chapter_cq_short_question_boards WHERE question_id = :questionId")
    suspend fun deleteChapterTags(questionId: String)

    @Query("INSERT INTO chapter_cq_short_question_boards(id, question_id, board_code, year, sort_order) VALUES(:id, :questionId, :code, :year, :order)")
    suspend fun insertChapterTag(id: String, questionId: String, code: String, year: Long, order: Long)

    @Query("SELECT x.card_id AS cardId, x.category_id AS categoryId FROM type_cq_short_category_links x JOIN type_cq_short_cards c ON c.card_id = x.card_id WHERE c.topic_id = :parentId AND c.kind = :kind ORDER BY x.card_id, x.assigned_at, x.category_id")
    fun typeCategories(parentId: String, kind: String): Flow<List<ShortCategoryRow>>

    @Query("INSERT OR IGNORE INTO type_cq_short_category_links(card_id, category_id, assigned_at) VALUES(:cardId, :categoryId, :now)")
    suspend fun addTypeCategory(cardId: String, categoryId: String, now: Long)

    @Query("DELETE FROM type_cq_short_category_links WHERE card_id = :cardId AND category_id = :categoryId")
    suspend fun removeTypeCategory(cardId: String, categoryId: String)

    @Query("SELECT x.card_id AS cardId, x.category_id AS categoryId FROM chapter_cq_short_category_links x JOIN chapter_cq_short_cards c ON c.card_id = x.card_id WHERE c.chapter_id = :parentId AND c.kind = :kind ORDER BY x.card_id, x.assigned_at, x.category_id")
    fun chapterCategories(parentId: String, kind: String): Flow<List<ShortCategoryRow>>

    @Query("INSERT OR IGNORE INTO chapter_cq_short_category_links(card_id, category_id, assigned_at) VALUES(:cardId, :categoryId, :now)")
    suspend fun addChapterCategory(cardId: String, categoryId: String, now: Long)

    @Query("DELETE FROM chapter_cq_short_category_links WHERE card_id = :cardId AND category_id = :categoryId")
    suspend fun removeChapterCategory(cardId: String, categoryId: String)

    @Query("SELECT x.card_id AS cardId, x.concept_id AS conceptId, x.category_id AS categoryId, k.color AS color FROM type_cq_short_concepts x JOIN type_cq_short_cards c ON c.card_id = x.card_id LEFT JOIN type_cq_concept_categories k ON k.category_id = x.category_id WHERE c.topic_id = :parentId AND c.kind = :kind")
    fun typeConcepts(parentId: String, kind: String): Flow<List<ShortConceptRow>>

    @Query("SELECT image_id FROM (SELECT p.image_id AS image_id FROM type_cq_short_concept_parts p JOIN type_cq_short_concepts x ON x.concept_id = p.concept_id WHERE x.card_id = :cardId UNION SELECT a.image_id AS image_id FROM type_cq_short_answer_parts a JOIN type_cq_short_questions q ON q.question_id = a.question_id WHERE q.card_id = :cardId) WHERE image_id IS NOT NULL")
    suspend fun typeCardImageIds(cardId: String): List<String>

    @Query("SELECT x.card_id AS cardId, x.concept_id AS conceptId, x.category_id AS categoryId, k.color AS color FROM chapter_cq_short_concepts x JOIN chapter_cq_short_cards c ON c.card_id = x.card_id LEFT JOIN chapter_cq_concept_categories k ON k.category_id = x.category_id WHERE c.chapter_id = :parentId AND c.kind = :kind")
    fun chapterConcepts(parentId: String, kind: String): Flow<List<ShortConceptRow>>

    @Query("SELECT image_id FROM (SELECT p.image_id AS image_id FROM chapter_cq_short_concept_parts p JOIN chapter_cq_short_concepts x ON x.concept_id = p.concept_id WHERE x.card_id = :cardId UNION SELECT a.image_id AS image_id FROM chapter_cq_short_answer_parts a JOIN chapter_cq_short_questions q ON q.question_id = a.question_id WHERE q.card_id = :cardId) WHERE image_id IS NOT NULL")
    suspend fun chapterCardImageIds(cardId: String): List<String>

    @Query("SELECT value_json FROM app_metadata WHERE \"key\" = :key")
    suspend fun draftJson(key: String): String?

    @Query("DELETE FROM app_metadata WHERE \"key\" = :key")
    suspend fun deleteDraft(key: String)

    /** The card and its unsaved concept draft go together. */
    @Transaction
    suspend fun deleteCardAndDraft(chapter: Boolean, cardId: String, draftKey: String) {
        if (chapter) deleteChapterCard(cardId) else deleteTypeCard(cardId)
        deleteDraft(draftKey)
    }

    @Query("SELECT card_id FROM type_cq_short_cards WHERE topic_id = :parentId AND kind = :kind ORDER BY sort_order, created_at, card_id")
    suspend fun typeCardIds(parentId: String, kind: String): List<String>

    @Query("SELECT COUNT(*) FROM type_cq_short_cards WHERE card_id = :cardId AND kind = :kind")
    suspend fun typeCardOfKind(cardId: String, kind: String): Int

    @Query("UPDATE type_cq_short_cards SET topic_id = :parentId, updated_at = :now WHERE card_id = :cardId")
    suspend fun moveTypeCard(cardId: String, parentId: String, now: Long)

    @Query("UPDATE type_cq_short_cards SET sort_order = :order WHERE card_id = :cardId")
    suspend fun orderTypeCard(cardId: String, order: Long)

    @Query("INSERT INTO type_cq_short_cards(card_id, topic_id, kind, rating, sort_order, created_at, updated_at) SELECT :newId, :parentId, kind, rating, sort_order, :now, :now FROM type_cq_short_cards WHERE card_id = :sourceId")
    suspend fun copyTypeCardRow(sourceId: String, newId: String, parentId: String, now: Long)

    @Query("SELECT question_id FROM type_cq_short_questions WHERE card_id = :cardId ORDER BY position")
    suspend fun typeQuestionIds(cardId: String): List<String>

    @Query("INSERT INTO type_cq_short_questions(question_id, card_id, position, question_text, created_at, updated_at) SELECT :newId, :cardId, position, question_text, :now, :now FROM type_cq_short_questions WHERE question_id = :sourceId")
    suspend fun copyTypeQuestionRow(sourceId: String, newId: String, cardId: String, now: Long)

    @Query("INSERT INTO type_cq_short_answer_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) SELECT lower(hex(randomblob(16))), :newId, position, part_type, text_content, image_id, :now FROM type_cq_short_answer_parts WHERE question_id = :sourceId")
    suspend fun copyTypeAnswers(sourceId: String, newId: String, now: Long)

    @Query("INSERT INTO type_cq_short_question_boards(id, question_id, board_code, year, sort_order) SELECT lower(hex(randomblob(16))), :newId, board_code, year, sort_order FROM type_cq_short_question_boards WHERE question_id = :sourceId")
    suspend fun copyTypeTags(sourceId: String, newId: String)

    @Query("INSERT INTO type_cq_short_category_links(card_id, category_id, assigned_at) SELECT :newId, category_id, assigned_at FROM type_cq_short_category_links WHERE card_id = :sourceId")
    suspend fun copyTypeCategoryLinks(sourceId: String, newId: String)

    @Query("SELECT concept_id FROM type_cq_short_concepts WHERE card_id = :cardId")
    suspend fun typeConceptId(cardId: String): String?

    @Query("INSERT INTO type_cq_short_concepts(concept_id, card_id, category_id, created_at, updated_at) SELECT :newId, :cardId, category_id, :now, :now FROM type_cq_short_concepts WHERE concept_id = :sourceId")
    suspend fun copyTypeConceptRow(sourceId: String, newId: String, cardId: String, now: Long)

    @Query("INSERT INTO type_cq_short_concept_parts(part_id, concept_id, position, part_type, text_content, image_id, created_at) SELECT lower(hex(randomblob(16))), :newId, position, part_type, text_content, image_id, :now FROM type_cq_short_concept_parts WHERE concept_id = :sourceId")
    suspend fun copyTypeConceptParts(sourceId: String, newId: String, now: Long)

    @Query("SELECT card_id FROM chapter_cq_short_cards WHERE chapter_id = :parentId AND kind = :kind ORDER BY sort_order, created_at, card_id")
    suspend fun chapterCardIds(parentId: String, kind: String): List<String>

    @Query("SELECT COUNT(*) FROM chapter_cq_short_cards WHERE card_id = :cardId AND kind = :kind")
    suspend fun chapterCardOfKind(cardId: String, kind: String): Int

    @Query("UPDATE chapter_cq_short_cards SET chapter_id = :parentId, updated_at = :now WHERE card_id = :cardId")
    suspend fun moveChapterCard(cardId: String, parentId: String, now: Long)

    @Query("UPDATE chapter_cq_short_cards SET sort_order = :order WHERE card_id = :cardId")
    suspend fun orderChapterCard(cardId: String, order: Long)

    @Query("INSERT INTO chapter_cq_short_cards(card_id, chapter_id, kind, rating, sort_order, created_at, updated_at) SELECT :newId, :parentId, kind, rating, sort_order, :now, :now FROM chapter_cq_short_cards WHERE card_id = :sourceId")
    suspend fun copyChapterCardRow(sourceId: String, newId: String, parentId: String, now: Long)

    @Query("SELECT question_id FROM chapter_cq_short_questions WHERE card_id = :cardId ORDER BY position")
    suspend fun chapterQuestionIds(cardId: String): List<String>

    @Query("INSERT INTO chapter_cq_short_questions(question_id, card_id, position, question_text, created_at, updated_at) SELECT :newId, :cardId, position, question_text, :now, :now FROM chapter_cq_short_questions WHERE question_id = :sourceId")
    suspend fun copyChapterQuestionRow(sourceId: String, newId: String, cardId: String, now: Long)

    @Query("INSERT INTO chapter_cq_short_answer_parts(part_id, question_id, position, part_type, text_content, image_id, created_at) SELECT lower(hex(randomblob(16))), :newId, position, part_type, text_content, image_id, :now FROM chapter_cq_short_answer_parts WHERE question_id = :sourceId")
    suspend fun copyChapterAnswers(sourceId: String, newId: String, now: Long)

    @Query("INSERT INTO chapter_cq_short_question_boards(id, question_id, board_code, year, sort_order) SELECT lower(hex(randomblob(16))), :newId, board_code, year, sort_order FROM chapter_cq_short_question_boards WHERE question_id = :sourceId")
    suspend fun copyChapterTags(sourceId: String, newId: String)

    @Query("INSERT INTO chapter_cq_short_category_links(card_id, category_id, assigned_at) SELECT :newId, category_id, assigned_at FROM chapter_cq_short_category_links WHERE card_id = :sourceId")
    suspend fun copyChapterCategoryLinks(sourceId: String, newId: String)

    @Query("SELECT concept_id FROM chapter_cq_short_concepts WHERE card_id = :cardId")
    suspend fun chapterConceptId(cardId: String): String?

    @Query("INSERT INTO chapter_cq_short_concepts(concept_id, card_id, category_id, created_at, updated_at) SELECT :newId, :cardId, category_id, :now, :now FROM chapter_cq_short_concepts WHERE concept_id = :sourceId")
    suspend fun copyChapterConceptRow(sourceId: String, newId: String, cardId: String, now: Long)

    @Query("INSERT INTO chapter_cq_short_concept_parts(part_id, concept_id, position, part_type, text_content, image_id, created_at) SELECT lower(hex(randomblob(16))), :newId, position, part_type, text_content, image_id, :now FROM chapter_cq_short_concept_parts WHERE concept_id = :sourceId")
    suspend fun copyChapterConceptParts(sourceId: String, newId: String, now: Long)

    /**
     * Pastes one card into [parentId], beside [anchorId] or at the end, in one transaction. A cut moves the card itself, so
     * nothing of it is lost; a copy also copies answers, board tags, categories and the concept (pictures are shared).
     * False, with nothing changed, when the card or the anchor is gone, or the card is of the other kind.
     */
    @Transaction
    suspend fun pasteCard(chapter: Boolean, sourceId: String, cut: Boolean, parentId: String, kind: String, anchorId: String?, after: Boolean, now: Long): Boolean {
        val found = if (chapter) chapterCardOfKind(sourceId, kind) else typeCardOfKind(sourceId, kind)
        val order = (if (chapter) chapterCardIds(parentId, kind) else typeCardIds(parentId, kind)).toMutableList()
        if (found == 0 || (anchorId != null && anchorId !in order) || (cut && anchorId == sourceId)) return false
        val id = if (cut) sourceId else UUID.randomUUID().toString()
        if (cut) {
            if (chapter) moveChapterCard(id, parentId, now) else moveTypeCard(id, parentId, now)
        } else if (chapter) {
            copyChapterCardRow(sourceId, id, parentId, now)
            chapterQuestionIds(sourceId).forEach { old ->
                val question = UUID.randomUUID().toString()
                copyChapterQuestionRow(old, question, id, now)
                copyChapterAnswers(old, question, now)
                copyChapterTags(old, question)
            }
            copyChapterCategoryLinks(sourceId, id)
            chapterConceptId(sourceId)?.let { old ->
                val concept = UUID.randomUUID().toString()
                copyChapterConceptRow(old, concept, id, now)
                copyChapterConceptParts(old, concept, now)
            }
        } else {
            copyTypeCardRow(sourceId, id, parentId, now)
            typeQuestionIds(sourceId).forEach { old ->
                val question = UUID.randomUUID().toString()
                copyTypeQuestionRow(old, question, id, now)
                copyTypeAnswers(old, question, now)
                copyTypeTags(old, question)
            }
            copyTypeCategoryLinks(sourceId, id)
            typeConceptId(sourceId)?.let { old ->
                val concept = UUID.randomUUID().toString()
                copyTypeConceptRow(old, concept, id, now)
                copyTypeConceptParts(old, concept, now)
            }
        }
        order.remove(id)
        val at = if (anchorId == null) order.size else order.indexOf(anchorId) + if (after) 1 else 0
        order.add(at, id)
        order.forEachIndexed { index, card -> if (chapter) orderChapterCard(card, index + 1L) else orderTypeCard(card, index + 1L) }
        return true
    }

    @Query("DELETE FROM type_cq_short_questions WHERE question_id = :questionId")
    suspend fun deleteTypeQuestion(questionId: String)

    @Query("UPDATE type_cq_short_questions SET position = :position WHERE question_id = :questionId")
    suspend fun positionTypeQuestion(questionId: String, position: Long)

    @Query("SELECT text_content FROM type_cq_short_answer_parts WHERE question_id = :questionId AND part_type = 'TEXT' ORDER BY position")
    suspend fun typeAnswerTexts(questionId: String): List<String?>

    @Query("DELETE FROM chapter_cq_short_questions WHERE question_id = :questionId")
    suspend fun deleteChapterQuestion(questionId: String)

    @Query("UPDATE chapter_cq_short_questions SET position = :position WHERE question_id = :questionId")
    suspend fun positionChapterQuestion(questionId: String, position: Long)

    @Query("SELECT text_content FROM chapter_cq_short_answer_parts WHERE question_id = :questionId AND part_type = 'TEXT' ORDER BY position")
    suspend fun chapterAnswerTexts(questionId: String): List<String?>

    /** One card in one transaction. [tags] holds the board tags by question position; a position without an entry keeps its tags. [questions] are (question id or "" for a new one, question text, answer text); "অথবা" ones follow the first. */
    @Transaction
    suspend fun saveCard(chapter: Boolean, parentId: String, kind: String, cardId: String?, rating: Long?, questions: List<Triple<String, String, String>>, now: Long, tags: List<List<BoardTag>>) {
        val card = cardId ?: UUID.randomUUID().toString()
        if (cardId == null) {
            if (chapter) insertChapterCard(card, parentId, kind, rating, now) else insertTypeCard(card, parentId, kind, rating, now)
        } else {
            if (chapter) updateChapterCard(card, rating, now) else updateTypeCard(card, rating, now)
            // Removed questions go by id (one may be removed from the middle), then the rest close the gap. Kept ones stay
            // in their old order, so moving them up one by one never meets an occupied position.
            val keptIds = questions.map { it.first }.filter { it.isNotEmpty() }.toSet()
            (if (chapter) chapterQuestionIds(card) else typeQuestionIds(card)).filter { it !in keptIds }.forEach {
                if (chapter) deleteChapterQuestion(it) else deleteTypeQuestion(it)
            }
        }
        questions.forEachIndexed { position, (oldId, text, answer) ->
            val id = oldId.ifEmpty { UUID.randomUUID().toString() }
            // An unchanged answer is not rewritten, so several text parts stay as they are.
            val sameAnswer = oldId.isNotEmpty() &&
                (if (chapter) chapterAnswerTexts(id) else typeAnswerTexts(id)).filterNotNull().joinToString("\n").trim() == answer
            if (oldId.isEmpty()) {
                if (chapter) insertChapterQuestion(id, card, position.toLong(), text, now) else insertTypeQuestion(id, card, position.toLong(), text, now)
            } else {
                if (chapter) updateChapterQuestion(id, text, now) else updateTypeQuestion(id, text, now)
                if (chapter) positionChapterQuestion(id, position.toLong()) else positionTypeQuestion(id, position.toLong())
                if (!sameAnswer) { if (chapter) deleteChapterAnswer(id) else deleteTypeAnswer(id) }
            }
            tags.getOrNull(position)?.let { chosen ->
                if (chapter) deleteChapterTags(id) else deleteTypeTags(id)
                chosen.distinct().forEachIndexed { order, tag ->
                    val row = UUID.randomUUID().toString()
                    if (chapter) insertChapterTag(row, id, tag.boardCode, tag.year.toLong(), order.toLong())
                    else insertTypeTag(row, id, tag.boardCode, tag.year.toLong(), order.toLong())
                }
            }
            if (answer.isNotBlank() && !sameAnswer) {
                val part = UUID.randomUUID().toString()
                if (chapter) insertChapterAnswer(part, id, answer, now) else insertTypeAnswer(part, id, answer, now)
            }
        }
    }

    /** All the cards of one JSON file, or none of them. */
    @Transaction
    suspend fun importCards(chapter: Boolean, parentId: String, cards: List<ShortCardPlan>, now: Long) {
        cards.forEach { saveCard(chapter, parentId, it.kind, null, null, it.questions, now, it.tags) }
    }
}
