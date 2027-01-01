package com.questionbank.app.data.local.dao

import com.questionbank.app.domain.concept.conceptDraftImageIds
import androidx.room.Dao
import androidx.room.Query
import androidx.room.Transaction
import com.questionbank.app.data.local.entity.TypeCqSubjectsEntity
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.HierarchyNumbering
import com.questionbank.app.domain.hierarchy.HierarchyPlan
import com.questionbank.app.domain.hierarchy.JsonSubject
import kotlinx.coroutines.flow.Flow
import java.util.UUID

/** Topic ids below the subjects in `:ids` (plan v6 step 5). Used inside the delete-with-contents statements only. */
private const val TOPICS_OF_SUBJECTS =
    "(SELECT t.topic_id FROM type_cq_topics t JOIN type_cq_chapters c ON c.chapter_id = t.chapter_id WHERE c.subject_id IN (:ids))"

/** Subject ids per delete-with-contents statement; the draft statement repeats `:ids` eight times, so this stays far below SQLite's variable limit. */
private const val CASCADE_CHUNK = 100

/** Result of [TypeCqSubjectDao.deleteWithContents]: what went, and the pictures that were used below (to clean up after the commit). */
data class CascadeDeleted(val counts: DeleteCounts, val imageIds: List<String>)

/** Abstract class (not an interface) because [deleteIfEmpty], [reorder] and [importHierarchy] are @Transaction methods with a body. */
@Dao
abstract class TypeCqSubjectDao {
    @Query("SELECT * FROM type_cq_subjects ORDER BY sort_order, name, subject_id")
    abstract fun observeAll(): Flow<List<TypeCqSubjectsEntity>>

    @Query("SELECT * FROM type_cq_subjects WHERE subject_id = :subjectId")
    abstract fun observeById(subjectId: String): Flow<TypeCqSubjectsEntity?>

    @Query(
        "SELECT s.subject_id AS id, s.name AS name, " +
            "(SELECT COUNT(*) FROM type_cq_chapters c WHERE c.subject_id = s.subject_id) AS child_count, " +
            "(SELECT COUNT(DISTINCT COALESCE(q.stimulus_id, q.question_id)) FROM type_cq_questions q " +
            "JOIN type_cq_topics t ON t.topic_id = q.topic_id " +
            "JOIN type_cq_chapters c ON c.chapter_id = t.chapter_id " +
            "WHERE c.subject_id = s.subject_id) AS question_count " +
            "FROM type_cq_subjects s ORDER BY s.sort_order, s.name, s.subject_id"
    )
    abstract fun observeRows(): Flow<List<HierarchyRowDb>>

    @Query("SELECT COUNT(*) FROM type_cq_subjects WHERE subject_id = :subjectId")
    abstract suspend fun countById(subjectId: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_subjects WHERE name = :name")
    abstract suspend fun countByName(name: String): Int

    @Query("SELECT COUNT(*) FROM type_cq_subjects WHERE name = :name AND subject_id <> :subjectId")
    abstract suspend fun countByNameExcept(name: String, subjectId: String): Int

    /** One statement, so the next sort_order is computed and written atomically. */
    @Query(
        "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) " +
            "SELECT :subjectId, :name, COALESCE(MAX(sort_order), 0) + 1, :now, :now FROM type_cq_subjects"
    )
    abstract suspend fun insertNext(subjectId: String, name: String, now: Long)

    @Query("UPDATE type_cq_subjects SET name = :name, updated_at = :now WHERE subject_id = :subjectId")
    abstract suspend fun rename(subjectId: String, name: String, now: Long): Int

    @Query("SELECT COUNT(*) FROM type_cq_chapters WHERE subject_id = :subjectId")
    abstract suspend fun countChapters(subjectId: String): Int

    @Query(
        "SELECT COUNT(DISTINCT COALESCE(q.stimulus_id, q.question_id)) FROM type_cq_questions q " +
            "JOIN type_cq_topics t ON t.topic_id = q.topic_id " +
            "JOIN type_cq_chapters c ON c.chapter_id = t.chapter_id WHERE c.subject_id = :subjectId"
    )
    abstract suspend fun countQuestions(subjectId: String): Int

    @Query("DELETE FROM type_cq_subjects WHERE subject_id = :subjectId")
    abstract suspend fun deleteById(subjectId: String): Int

    @Query("SELECT subject_id FROM type_cq_subjects")
    abstract suspend fun allIds(): List<String>

    @Query("UPDATE type_cq_subjects SET sort_order = :position, updated_at = :now WHERE subject_id = :subjectId")
    abstract suspend fun setOrder(subjectId: String, position: Long, now: Long)

    /** Deletes only when the subject has no chapters and no questions; the check and the delete are one transaction. */
    @Transaction
    open suspend fun deleteIfEmpty(subjectId: String): DeleteOutcome {
        if (countById(subjectId) == 0) return DeleteOutcome.NotFound
        val chapters = countChapters(subjectId)
        val questions = countQuestions(subjectId)
        if (chapters > 0 || questions > 0) return DeleteOutcome.NotEmpty(chapters, questions)
        deleteById(subjectId)
        return DeleteOutcome.Deleted
    }

    /** Writes sort_order 1..n in the given order. Returns false (and writes nothing) unless [ids] is exactly the current set. */
    @Transaction
    open suspend fun reorder(ids: List<String>, now: Long): Boolean {
        val current = allIds()
        if (ids.size != current.size || ids.toSet() != current.toSet()) return false
        ids.forEachIndexed { index, id -> setOrder(id, (index + 1).toLong(), now) }
        return true
    }

    @Query("SELECT name FROM type_cq_subjects")
    abstract suspend fun allNames(): List<String>

    /** Same one-statement "next sort_order" insert as TypeCqChapterDao.insertNext, here so [importHierarchy] stays one DAO transaction. */
    @Query(
        "INSERT INTO type_cq_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) " +
            "SELECT :chapterId, :subjectId, :name, COALESCE(MAX(sort_order), 0) + 1, :now, :now " +
            "FROM type_cq_chapters WHERE subject_id = :subjectId"
    )
    abstract suspend fun insertChapterNext(chapterId: String, subjectId: String, name: String, now: Long)

    @Query(
        "INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) " +
            "SELECT :topicId, :chapterId, :name, COALESCE(MAX(sort_order), 0) + 1, :now, :now " +
            "FROM type_cq_topics WHERE chapter_id = :chapterId"
    )
    abstract suspend fun insertTopicNext(topicId: String, chapterId: String, name: String, now: Long)

    /**
     * The save of "JSON পেস্ট করে অধ্যায়-টপিক যোগ": every subject, chapter and topic in one transaction (an exception rolls
     * everything back). The numbering of equal names is decided here, against the subject names the database has right now.
     */
    @Transaction
    open suspend fun importHierarchy(items: List<JsonSubject>, now: Long): HierarchyPlan {
        val plan = HierarchyNumbering.plan(items, allNames().toSet())
        for (subject in plan.subjects) {
            val subjectId = UUID.randomUUID().toString()
            insertNext(subjectId, subject.name, now)
            for (chapter in subject.chapters) {
                val chapterId = UUID.randomUUID().toString()
                insertChapterNext(chapterId, subjectId, chapter.name, now)
                for (topic in chapter.topics) {
                    insertTopicNext(UUID.randomUUID().toString(), chapterId, topic.name, now)
                }
            }
        }
        return plan
    }

    // ---- delete with contents (plan v6 step 5). Subject ids are bound in chunks of CASCADE_CHUNK; every statement below works on whole
    // subqueries, so the number of rows never touches SQLite's variable limit. ----

    @Query("SELECT COUNT(*) FROM type_cq_subjects WHERE subject_id IN (:ids)")
    abstract suspend fun countExisting(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM type_cq_chapters WHERE subject_id IN (:ids)")
    abstract suspend fun countChaptersIn(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM type_cq_topics WHERE chapter_id IN (SELECT chapter_id FROM type_cq_chapters WHERE subject_id IN (:ids))")
    abstract suspend fun countTopicsIn(ids: List<String>): Int

    /** Question cards (a stimulus with its blocks is one), for what the person is told. */
    @Query("SELECT (SELECT COUNT(DISTINCT COALESCE(stimulus_id, question_id)) FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS)) + (SELECT COUNT(*) FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS))")
    abstract suspend fun countCardsIn(ids: List<String>): Int

    @Query("SELECT COUNT(*) FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS)")
    abstract suspend fun countQuestionsIn(ids: List<String>): Int

    /** Pictures used by a solution part, a stimulus or a concept below these subjects (type scope only). */
    @Query(
        "SELECT sp.image_id FROM type_cq_solution_parts sp JOIN type_cq_questions q ON q.question_id = sp.question_id " +
            "WHERE sp.image_id IS NOT NULL AND q.topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION " +
            "SELECT si.image_id FROM type_cq_stimulus_images si JOIN type_cq_stimuli st ON st.stimulus_id = si.stimulus_id " +
            "WHERE st.topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION " +
            "SELECT cp.image_id FROM type_cq_concept_parts cp JOIN type_cq_concepts co ON co.concept_id = cp.concept_id " +
            "WHERE cp.image_id IS NOT NULL AND (co.stimulus_id IN (SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS)) " +
            "OR co.question_id IN (SELECT question_id FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS))) " +
            "UNION " +
            "SELECT tp.image_id FROM type_cq_topic_concept_parts tp JOIN type_cq_topic_concepts tc ON tc.concept_id = tp.concept_id " +
            "WHERE tp.image_id IS NOT NULL AND tc.topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION " +
            "SELECT kp.image_id FROM type_cq_short_concept_parts kp JOIN type_cq_short_concepts kc ON kc.concept_id = kp.concept_id " +
            "WHERE kp.image_id IS NOT NULL AND kc.card_id IN (SELECT card_id FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS)) " +
            "UNION " +
            "SELECT ka.image_id FROM type_cq_short_answer_parts ka JOIN type_cq_short_questions kq ON kq.question_id = ka.question_id " +
            "WHERE ka.image_id IS NOT NULL AND kq.card_id IN (SELECT card_id FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS))"
    )
    abstract suspend fun imageIdsIn(ids: List<String>): List<String>

    /** Unsaved topic-concept drafts below these subjects; their pictures are released after the delete. */
    @Query(
        "SELECT value_json FROM app_metadata WHERE \"key\" IN (" +
            "SELECT 'draft:type_cq:concept:t-' || topic_id FROM type_cq_topics WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:concept:k-' || card_id FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS))"
    )
    abstract suspend fun topicConceptDraftJsonIn(ids: List<String>): List<String>

    /**
     * Unsaved drafts of the topics, stimuli and questions that are going: topic draft, editor draft, the card edit drafts and concept drafts
     * (`draft:type_cq:edit:<groupKey>` and `draft:type_cq:editor:edit:<groupKey>`, groupKey = "s-<id>" / "q-<id>"). Must run BEFORE the rows go.
     */
    @Query(
        "DELETE FROM app_metadata WHERE \"key\" IN (" +
            "SELECT 'draft:type_cq:' || topic_id FROM type_cq_topics WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:editor:' || topic_id FROM type_cq_topics WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:edit:s-' || stimulus_id FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:editor:edit:s-' || stimulus_id FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:edit:q-' || question_id FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:editor:edit:q-' || question_id FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:concept:t-' || topic_id FROM type_cq_topics WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:concept:k-' || card_id FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:concept:s-' || stimulus_id FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS) " +
            "UNION ALL SELECT 'draft:type_cq:concept:q-' || question_id FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS))"
    )
    abstract suspend fun deleteDraftsIn(ids: List<String>): Int

    @Query(
        "DELETE FROM type_cq_solution_parts WHERE question_id IN " +
            "(SELECT question_id FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS))"
    )
    abstract suspend fun deleteSolutionPartsIn(ids: List<String>): Int

    @Query(
        "DELETE FROM type_cq_stimulus_images WHERE stimulus_id IN " +
            "(SELECT stimulus_id FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS))"
    )
    abstract suspend fun deleteStimulusImagesIn(ids: List<String>): Int

    /** Cascades: boards and category links of the questions; the search index row goes through the delete trigger; paper items get SET NULL. */
    @Query("DELETE FROM type_cq_questions WHERE topic_id IN ($TOPICS_OF_SUBJECTS)")
    abstract suspend fun deleteQuestionsIn(ids: List<String>): Int

    @Query("DELETE FROM type_cq_stimuli WHERE topic_id IN ($TOPICS_OF_SUBJECTS)")
    abstract suspend fun deleteStimuliIn(ids: List<String>): Int

    @Query("DELETE FROM type_cq_short_cards WHERE topic_id IN ($TOPICS_OF_SUBJECTS)")
    abstract suspend fun deleteShortCardsIn(ids: List<String>): Int

    @Query("DELETE FROM type_cq_topics WHERE topic_id IN ($TOPICS_OF_SUBJECTS)")
    abstract suspend fun deleteTopicsIn(ids: List<String>): Int

    @Query("DELETE FROM type_cq_chapters WHERE subject_id IN (:ids)")
    abstract suspend fun deleteChaptersIn(ids: List<String>): Int

    @Query("DELETE FROM type_cq_subjects WHERE subject_id IN (:ids)")
    abstract suspend fun deleteSubjectsIn(ids: List<String>): Int

    /** What [deleteWithContents] would remove right now (for the confirmation text). Ids that do not exist count for nothing. */
    @Transaction
    open suspend fun countContents(subjectIds: List<String>): DeleteCounts {
        var subjects = 0
        var chapters = 0
        var topics = 0
        var questions = 0
        for (chunk in subjectIds.distinct().chunked(CASCADE_CHUNK)) {
            subjects += countExisting(chunk)
            chapters += countChaptersIn(chunk)
            topics += countTopicsIn(chunk)
            questions += countCardsIn(chunk)
        }
        return DeleteCounts(subjects, chapters, topics, questions)
    }

    /**
     * Deletes the subjects with everything inside (concepts and their parts go by ON DELETE CASCADE), in ONE transaction (an exception, or a count that does not add up, rolls everything
     * back). Order, inside to outside: drafts, solution-part and stimulus picture links, questions, stimuli, topics, chapters, subjects.
     * The picture rows and files are NOT touched here (the file work stays outside Room transactions); the ids to look at afterwards are returned.
     */
    @Transaction
    open suspend fun deleteWithContents(subjectIds: List<String>): CascadeDeleted {
        var subjects = 0
        var chapters = 0
        var topics = 0
        var questions = 0
        val images = LinkedHashSet<String>()
        for (chunk in subjectIds.distinct().chunked(CASCADE_CHUNK)) {
            val existing = countExisting(chunk)
            if (existing == 0) continue
            val chapterCount = countChaptersIn(chunk)
            val topicCount = countTopicsIn(chunk)
            val questionCount = countQuestionsIn(chunk)
            val cardCount = countCardsIn(chunk)
            images += imageIdsIn(chunk)
            images += conceptDraftImageIds(topicConceptDraftJsonIn(chunk))
            deleteDraftsIn(chunk)
            deleteSolutionPartsIn(chunk)
            deleteStimulusImagesIn(chunk)
            val deletedQuestions = deleteQuestionsIn(chunk)
            check(deletedQuestions == questionCount) { "Question delete count mismatch" }
            deleteStimuliIn(chunk)
            deleteShortCardsIn(chunk)
            check(deleteTopicsIn(chunk) == topicCount) { "Topic delete count mismatch" }
            check(deleteChaptersIn(chunk) == chapterCount) { "Chapter delete count mismatch" }
            check(deleteSubjectsIn(chunk) == existing) { "Subject delete count mismatch" }
            check(countExisting(chunk) == 0) { "Subject delete read-back failed" }
            subjects += existing
            chapters += chapterCount
            topics += topicCount
            questions += cardCount
        }
        return CascadeDeleted(DeleteCounts(subjects, chapters, topics, questions), images.toList())
    }
}
