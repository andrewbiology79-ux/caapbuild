package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.DeleteOutcome
import com.questionbank.app.domain.concept.conceptDraftImageIds
import com.questionbank.app.data.local.dao.HierarchyRowDb
import com.questionbank.app.data.local.dao.TopicPathDb
import com.questionbank.app.data.local.dao.TypeCqChapterDao
import com.questionbank.app.data.local.dao.TypeCqSubjectDao
import com.questionbank.app.data.local.dao.TypeCqTopicDao
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.ChapterPath
import com.questionbank.app.domain.hierarchy.EditResult
import com.questionbank.app.domain.hierarchy.HierarchyImportResult
import com.questionbank.app.domain.hierarchy.HierarchyItem
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.domain.hierarchy.JsonSubject
import com.questionbank.app.domain.hierarchy.TypeCqHierarchyRepository
import com.questionbank.app.domain.hierarchy.TopicPath
import java.util.UUID
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map

/**
 * IDs are random UUID v4 text; timestamps are epoch milliseconds (UTC). Both can be replaced in tests.
 */
class TypeCqHierarchyRepositoryImpl(
    private val subjects: TypeCqSubjectDao,
    private val chapters: TypeCqChapterDao,
    private val topics: TypeCqTopicDao,
    private val clock: () -> Long = { System.currentTimeMillis() },
    private val newId: () -> String = { UUID.randomUUID().toString() },
    /** The app's "before write" backup point (full sync of the writer connection); runs before a delete with contents. */
    private val beforeWrite: suspend () -> Unit = {},
    /** Gets the picture ids that were used below the deleted subjects; removes those no card uses any more; returns how many went. */
    private val cleanupImages: suspend (List<String>) -> Int = { 0 },
    /** Runs after a successful delete with contents (the app drops deleted cards from the picked-for-paper list). */
    private val afterContentsDeleted: suspend () -> Unit = {},
) : TypeCqHierarchyRepository {

    override fun observeSubjects(): Flow<List<HierarchyItem>> =
        subjects.observeAll().map { rows -> rows.map { HierarchyItem(it.subjectId, it.name) } }

    override fun observeSubject(subjectId: String): Flow<HierarchyItem?> =
        subjects.observeById(subjectId).map { row -> row?.let { HierarchyItem(it.subjectId, it.name) } }

    override fun observeChapters(subjectId: String): Flow<List<HierarchyItem>> =
        chapters.observeBySubject(subjectId).map { rows -> rows.map { HierarchyItem(it.chapterId, it.name) } }

    override fun observeChapter(chapterId: String): Flow<HierarchyItem?> =
        chapters.observeById(chapterId).map { row -> row?.let { HierarchyItem(it.chapterId, it.name) } }

    override fun observeTopics(chapterId: String): Flow<List<HierarchyItem>> =
        topics.observeByChapter(chapterId).map { rows -> rows.map { HierarchyItem(it.topicId, it.name) } }

    override fun observeSubjectRows(): Flow<List<HierarchyRow>> = subjects.observeRows().map { it.toRows() }

    override fun observeChapterRows(subjectId: String): Flow<List<HierarchyRow>> =
        chapters.observeRows(subjectId).map { it.toRows() }

    override fun observeTopicRows(chapterId: String): Flow<List<HierarchyRow>> =
        topics.observeRows(chapterId).map { it.toRows() }

    override fun observeChapterPath(chapterId: String): Flow<ChapterPath?> =
        chapters.observePath(chapterId).map { row ->
            row?.let {
                ChapterPath(
                    subject = HierarchyItem(it.subjectId, it.subjectName),
                    chapter = HierarchyItem(it.chapterId, it.chapterName),
                )
            }
        }

    override fun observeTopicPath(topicId: String): Flow<TopicPath?> =
        topics.observePath(topicId).map { row -> row?.toTopicPath() }

    private fun TopicPathDb.toTopicPath() = TopicPath(
        subject = HierarchyItem(subjectId, subjectName),
        chapter = HierarchyItem(chapterId, chapterName),
        topic = HierarchyItem(topicId, topicName),
    )

    private fun List<HierarchyRowDb>.toRows(): List<HierarchyRow> =
        map { HierarchyRow(it.id, it.name, it.childCount, it.questionCount) }

    override suspend fun addSubject(rawName: String): AddResult = guarded(rawName) { name ->
        if (subjects.countByName(name) > 0) return@guarded AddResult.Duplicate
        val id = newId()
        subjects.insertNext(id, name, clock())
        AddResult.Added(id)
    }

    override suspend fun addChapter(subjectId: String, rawName: String): AddResult = guarded(rawName) { name ->
        if (subjects.countById(subjectId) == 0) return@guarded AddResult.ParentMissing
        if (chapters.countByName(subjectId, name) > 0) return@guarded AddResult.Duplicate
        val id = newId()
        chapters.insertNext(id, subjectId, name, clock())
        AddResult.Added(id)
    }

    override suspend fun addTopic(chapterId: String, rawName: String): AddResult = guarded(rawName) { name ->
        if (chapters.countById(chapterId) == 0) return@guarded AddResult.ParentMissing
        if (topics.countByName(chapterId, name) > 0) return@guarded AddResult.Duplicate
        val id = newId()
        topics.insertNext(id, chapterId, name, clock())
        AddResult.Added(id)
    }

    override suspend fun addFromJson(items: List<JsonSubject>): HierarchyImportResult {
        if (items.isEmpty()) return HierarchyImportResult.Failed("যোগ করার মতো কিছু নেই।")
        return try {
            HierarchyImportResult.Done(subjects.importHierarchy(items, clock()))
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            HierarchyImportResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    override suspend fun renameSubject(subjectId: String, rawName: String): EditResult = guardedEdit(rawName) { name ->
        if (subjects.countById(subjectId) == 0) return@guardedEdit EditResult.NotFound
        if (subjects.countByNameExcept(name, subjectId) > 0) return@guardedEdit EditResult.Duplicate
        subjects.rename(subjectId, name, clock())
        EditResult.Done
    }

    override suspend fun renameChapter(chapterId: String, rawName: String): EditResult = guardedEdit(rawName) { name ->
        val subjectId = chapters.subjectIdOf(chapterId) ?: return@guardedEdit EditResult.NotFound
        if (chapters.countByNameExcept(subjectId, name, chapterId) > 0) return@guardedEdit EditResult.Duplicate
        chapters.rename(chapterId, name, clock())
        EditResult.Done
    }

    override suspend fun renameTopic(topicId: String, rawName: String): EditResult = guardedEdit(rawName) { name ->
        val chapterId = topics.chapterIdOf(topicId) ?: return@guardedEdit EditResult.NotFound
        if (topics.countByNameExcept(chapterId, name, topicId) > 0) return@guardedEdit EditResult.Duplicate
        topics.rename(topicId, name, clock())
        EditResult.Done
    }

    override suspend fun deleteSubject(subjectId: String): EditResult =
        guardedDelete { subjects.deleteIfEmpty(subjectId) }

    override suspend fun deleteChapter(chapterId: String): EditResult =
        guardedDelete { chapters.deleteIfEmpty(chapterId) }

    override suspend fun topicHasConcept(topicId: String): Boolean = topics.conceptCount(topicId) > 0

    override suspend fun deleteTopic(topicId: String): EditResult {
        var imageIds: List<String> = emptyList()
        val result = guardedDelete {
            imageIds = (topics.conceptImageIds(topicId) + conceptDraftImageIds(topics.conceptDraftJson(topicId))).distinct()
            topics.deleteIfEmpty(topicId, TypeCqQuestionRepositoryImpl.draftKey(topicId), "draft:type_cq:editor:$topicId")
        }
        if (result == EditResult.Done && imageIds.isNotEmpty()) {
            try {
                cleanupImages(imageIds)
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                // the topic is already deleted; a picture that stays must not turn that into a failure
            }
        }
        return result
    }

    override suspend fun countSubjectContents(subjectIds: List<String>): DeleteCounts =
        if (subjectIds.isEmpty()) DeleteCounts(0, 0, 0, 0) else subjects.countContents(subjectIds)

    override suspend fun deleteSubjectsWithContents(subjectIds: List<String>): CascadeDeleteResult {
        val ids = subjectIds.distinct()
        if (ids.isEmpty() || ids.any { it.isBlank() }) return CascadeDeleteResult.NotFound
        val deleted = try {
            beforeWrite()
            subjects.deleteWithContents(ids)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return CascadeDeleteResult.Failed(e.message ?: e.javaClass.simpleName)
        }
        if (deleted.counts.subjects == 0) return CascadeDeleteResult.NotFound
        // The delete is committed. What follows is clean-up: a failure here must never be reported as "nothing was deleted".
        val imagesRemoved = try {
            if (deleted.imageIds.isEmpty()) 0 else cleanupImages(deleted.imageIds)
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            0
        }
        try {
            afterContentsDeleted()
        } catch (e: CancellationException) {
            throw e
        } catch (_: Exception) {
            // the picked-for-paper list is pruned again the next time a list screen opens
        }
        return CascadeDeleteResult.Done(deleted.counts, imagesRemoved)
    }

    override suspend fun reorderSubjects(orderedIds: List<String>): EditResult =
        guardedReorder { subjects.reorder(orderedIds, clock()) }

    override suspend fun reorderChapters(subjectId: String, orderedIds: List<String>): EditResult =
        guardedReorder { chapters.reorder(subjectId, orderedIds, clock()) }

    override suspend fun reorderTopics(chapterId: String, orderedIds: List<String>): EditResult =
        guardedReorder { topics.reorder(chapterId, orderedIds, clock()) }

    private suspend fun guarded(rawName: String, block: suspend (String) -> AddResult): AddResult {
        val name = HierarchyName.clean(rawName)
        if (name.isEmpty()) return AddResult.Blank
        if (name.length > HierarchyName.MAX_LENGTH) return AddResult.TooLong
        return try {
            block(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AddResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun guardedEdit(rawName: String, block: suspend (String) -> EditResult): EditResult {
        val name = HierarchyName.clean(rawName)
        if (name.isEmpty()) return EditResult.Blank
        if (name.length > HierarchyName.MAX_LENGTH) return EditResult.TooLong
        return try {
            block(name)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            EditResult.Failed(e.message ?: e.javaClass.simpleName)
        }
    }

    private suspend fun guardedDelete(block: suspend () -> DeleteOutcome): EditResult = try {
        when (val outcome = block()) {
            DeleteOutcome.Deleted -> EditResult.Done
            DeleteOutcome.NotFound -> EditResult.NotFound
            is DeleteOutcome.NotEmpty -> EditResult.NotEmpty(outcome.childCount, outcome.questionCount)
        }
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        EditResult.Failed(e.message ?: e.javaClass.simpleName)
    }

    private suspend fun guardedReorder(block: suspend () -> Boolean): EditResult = try {
        if (block()) EditResult.Done else EditResult.NotFound
    } catch (e: CancellationException) {
        throw e
    } catch (e: Exception) {
        EditResult.Failed(e.message ?: e.javaClass.simpleName)
    }
}
