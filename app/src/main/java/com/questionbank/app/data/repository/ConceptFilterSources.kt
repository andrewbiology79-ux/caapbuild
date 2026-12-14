package com.questionbank.app.data.repository

import com.questionbank.app.domain.concept.ConceptFilterOption
import com.questionbank.app.domain.concept.ConceptFilterSource
import com.questionbank.app.domain.hierarchy.TypeCqHierarchyRepository
import com.questionbank.app.domain.repository.ChapterCqRepository
import kotlinx.coroutines.flow.first

/** Type CQ side of the Profile concept window: subject, chapter, topic (the existing hierarchy repository, read once). */
class TypeCqConceptFilterSource(private val hierarchy: TypeCqHierarchyRepository) : ConceptFilterSource {
    override suspend fun subjects(): List<ConceptFilterOption> =
        hierarchy.observeSubjects().first().map { ConceptFilterOption(it.id, it.name) }

    override suspend fun chapters(subjectId: String): List<ConceptFilterOption> =
        hierarchy.observeChapters(subjectId).first().map { ConceptFilterOption(it.id, it.name) }

    override suspend fun topics(chapterId: String): List<ConceptFilterOption> =
        hierarchy.observeTopics(chapterId).first().map { ConceptFilterOption(it.id, it.name) }
}

/** Chapter CQ side of the Profile concept window: subject, chapter (no topic level). */
class ChapterCqConceptFilterSource(private val repository: ChapterCqRepository) : ConceptFilterSource {
    override suspend fun subjects(): List<ConceptFilterOption> =
        repository.observeSubjects().first().map { ConceptFilterOption(it.subjectId, it.name) }

    override suspend fun chapters(subjectId: String): List<ConceptFilterOption> =
        repository.observeChapters(subjectId).first().map { ConceptFilterOption(it.chapterId, it.name) }

    override suspend fun topics(chapterId: String): List<ConceptFilterOption> = emptyList()
}
