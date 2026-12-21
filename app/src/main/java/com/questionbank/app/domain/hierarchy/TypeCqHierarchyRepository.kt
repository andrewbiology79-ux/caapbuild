package com.questionbank.app.domain.hierarchy

import kotlinx.coroutines.flow.Flow

/**
 * Type_CQ subject -> chapter -> topic hierarchy. The UI talks to this interface only (never to a DAO).
 * Chapter_CQ has its own repository; nothing here touches chapter_cq_* tables.
 * Names are cleaned with [HierarchyName.clean]. Subject names are unique (database index); chapter names are unique
 * inside one subject and topic names inside one chapter (checked here).
 *
 * Delete (ADR-010): only an EMPTY item can be deleted (no chapters/topics and no questions below it). A non-empty item
 * returns [EditResult.NotEmpty] and nothing changes. Deleting questions arrives in v0.2.29 (delete-safety design).
 * Reorder: the caller sends the complete list of ids in the new order; if the list no longer matches the database
 * (an item was added or deleted meanwhile) nothing is written.
 */
interface TypeCqHierarchyRepository {
    fun observeSubjects(): Flow<List<HierarchyItem>>
    fun observeSubject(subjectId: String): Flow<HierarchyItem?>
    fun observeChapters(subjectId: String): Flow<List<HierarchyItem>>
    fun observeChapter(chapterId: String): Flow<HierarchyItem?>
    fun observeTopics(chapterId: String): Flow<List<HierarchyItem>>

    /** The same lists with counts, for the list screens. */
    fun observeSubjectRows(): Flow<List<HierarchyRow>>
    fun observeChapterRows(subjectId: String): Flow<List<HierarchyRow>>
    fun observeTopicRows(chapterId: String): Flow<List<HierarchyRow>>
    /** Null when the chapter does not exist (any more). */
    fun observeChapterPath(chapterId: String): Flow<ChapterPath?>
    /** Null when the topic or one of its ancestors does not exist (any more). */
    fun observeTopicPath(topicId: String): Flow<TopicPath?>

    suspend fun addSubject(rawName: String): AddResult
    suspend fun addChapter(subjectId: String, rawName: String): AddResult
    suspend fun addTopic(chapterId: String, rawName: String): AddResult

    /**
     * Saves the subjects of a pasted JSON with their chapters and topics in ONE transaction (all or nothing), at the end of the
     * lists. A name that is already taken gets a number ([HierarchyNumbering]); the numbering is decided inside the transaction,
     * against the names the database has at that moment. The names really written are in [HierarchyImportResult.Done].
     */
    suspend fun addFromJson(items: List<JsonSubject>): HierarchyImportResult

    suspend fun renameSubject(subjectId: String, rawName: String): EditResult
    suspend fun renameChapter(chapterId: String, rawName: String): EditResult
    suspend fun renameTopic(topicId: String, rawName: String): EditResult

    suspend fun deleteSubject(subjectId: String): EditResult

    /** True when the topic has its own concept (the delete confirmation warns that it goes too). */
    suspend fun topicHasConcept(topicId: String): Boolean = false
    suspend fun deleteChapter(chapterId: String): EditResult
    suspend fun deleteTopic(topicId: String): EditResult

    /** What [deleteSubjectsWithContents] would remove right now (ids that no longer exist count for nothing). For the confirmation text. */
    suspend fun countSubjectContents(subjectIds: List<String>): DeleteCounts

    /**
     * Plan v6 step 5: deletes the subjects with ALL chapters, topics, stimuli and questions inside, in ONE transaction (all or nothing).
     * A "before write" backup point runs first. Afterwards pictures no card uses any more are cleaned up, the picked-for-paper list is
     * pruned and the search index follows by itself; paper copies stay (their link to the question is cut). Subjects that are gone
     * already are skipped; [CascadeDeleteResult.NotFound] when none exists.
     */
    suspend fun deleteSubjectsWithContents(subjectIds: List<String>): CascadeDeleteResult

    suspend fun reorderSubjects(orderedIds: List<String>): EditResult
    suspend fun reorderChapters(subjectId: String, orderedIds: List<String>): EditResult
    suspend fun reorderTopics(chapterId: String, orderedIds: List<String>): EditResult
}
