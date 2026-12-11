package com.questionbank.app.domain.cq

import com.questionbank.app.domain.hierarchy.TypeCqHierarchyRepository
import com.questionbank.app.domain.repository.ChapterCqRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.map

/** Scope-neutral breadcrumb source used by the shared question screens. */
fun interface CqHierarchySource {
    fun observeCrumbs(): Flow<List<CqCrumb>>
}

class TypeCqHierarchySource(
    private val repository: TypeCqHierarchyRepository,
    private val topicId: String,
) : CqHierarchySource {
    override fun observeCrumbs(): Flow<List<CqCrumb>> = repository.observeTopicPath(topicId).map { path ->
        if (path == null) emptyList() else listOf(
            CqCrumb(path.subject.id, path.subject.name, 0),
            CqCrumb(path.chapter.id, path.chapter.name, 1),
            CqCrumb(path.topic.id, path.topic.name, 2),
        )
    }
}

class ChapterCqHierarchySource(
    private val repository: ChapterCqRepository,
    private val subjectId: String,
    private val chapterId: String,
) : CqHierarchySource {
    override fun observeCrumbs(): Flow<List<CqCrumb>> = combine(
        repository.observeSubjects(),
        repository.observeChapters(subjectId),
    ) { subjects, chapters ->
        val subject = subjects.firstOrNull { it.subjectId == subjectId }
        val chapter = chapters.firstOrNull { it.chapterId == chapterId }
        if (subject == null || chapter == null) emptyList() else listOf(
            CqCrumb(subject.subjectId, subject.name, 0),
            CqCrumb(chapter.chapterId, chapter.name, 1),
        )
    }
}
