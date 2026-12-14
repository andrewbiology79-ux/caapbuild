package com.questionbank.app.domain.concept

/**
 * Where the Profile concept window reads the hierarchy lists of ONE side (step C5-খ): the subjects, the chapters of a subject
 * and, for Type CQ only, the topics of a chapter. Plain lists in their saved order; a subject or chapter that does not exist
 * (any more) gives an empty list, which [ConceptFilterRules.reconcile] turns into "drop the choice". There is one source per
 * side, so a Type CQ list can never contain a Chapter CQ subject.
 */
interface ConceptFilterSource {
    suspend fun subjects(): List<ConceptFilterOption>
    suspend fun chapters(subjectId: String): List<ConceptFilterOption>

    /** Always empty on the Chapter CQ side (it has no topic level). */
    suspend fun topics(chapterId: String): List<ConceptFilterOption>
}
