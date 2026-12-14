package com.questionbank.app.domain.concept

/** Which side the Profile concept window reads. The two sides never mix (plan §1.7, §1.8). */
enum class ConceptFilterScope { TYPE_CQ, CHAPTER_CQ }

/** The category dropdown of the filter. [None] is "ক্যাটাগরিহীন" (no category, or a deleted one). */
sealed interface ConceptCategoryChoice {
    data object All : ConceptCategoryChoice
    data object None : ConceptCategoryChoice
    data class Specific(val categoryId: String) : ConceptCategoryChoice
}

/** One entry of a filter dropdown (a subject, a chapter, a topic or a concept category). */
data class ConceptFilterOption(val id: String, val name: String)

/**
 * What the Profile concept window shows (step C5, plan §1.7): first the side, then where in the hierarchy, then the category.
 *
 *  - Chapter CQ: subject, then chapter. The chapter is the container.
 *  - Type CQ: subject, then chapter, then topic. The topic is the container.
 *
 * Only a chosen container can show rows ([containerId] is null until then). Immutable: every change returns a new value.
 */
data class ConceptFilter(
    val scope: ConceptFilterScope = ConceptFilterScope.CHAPTER_CQ,
    val subjectId: String? = null,
    val chapterId: String? = null,
    val topicId: String? = null,
    val category: ConceptCategoryChoice = ConceptCategoryChoice.All,
) {
    /** The id the all-concepts page reads: a topic for Type CQ, a chapter for Chapter CQ; null while it is not chosen yet. */
    val containerId: String?
        get() = when (scope) {
            ConceptFilterScope.TYPE_CQ -> topicId
            ConceptFilterScope.CHAPTER_CQ -> chapterId
        }
}

/**
 * What the dropdowns can offer right now. [chapters] are the chapters of the chosen subject, [topics] the topics of the chosen
 * chapter (Type CQ only) and [categories] the ACTIVE concept categories of the chosen side: an archived category is never
 * offered (plan §9), so concepts of an archived category can only be found with "সব ক্যাটাগরি".
 */
data class ConceptFilterOptions(
    val subjects: List<ConceptFilterOption> = emptyList(),
    val chapters: List<ConceptFilterOption> = emptyList(),
    val topics: List<ConceptFilterOption> = emptyList(),
    val categories: List<ConceptFilterOption> = emptyList(),
)

/** Pure rules of the Profile concept window (step C5), shared by both sides. */
object ConceptFilterRules {
    /**
     * Changing the side starts again from nothing: the hierarchies differ and the concept categories of the two sides are
     * separate lists, so no earlier choice may carry over. Choosing the same side keeps everything.
     */
    fun withScope(filter: ConceptFilter, scope: ConceptFilterScope): ConceptFilter =
        if (filter.scope == scope) filter else ConceptFilter(scope = scope)

    /** A different subject clears the chapter and the topic below it; choosing the same subject again changes nothing. */
    fun withSubject(filter: ConceptFilter, subjectId: String?): ConceptFilter =
        if (filter.subjectId == subjectId) filter else filter.copy(subjectId = subjectId, chapterId = null, topicId = null)

    /** A different chapter clears the topic below it; choosing the same chapter again changes nothing. */
    fun withChapter(filter: ConceptFilter, chapterId: String?): ConceptFilter =
        if (filter.chapterId == chapterId) filter else filter.copy(chapterId = chapterId, topicId = null)

    /** A Chapter CQ filter has no topic, so a topic is ignored there. */
    fun withTopic(filter: ConceptFilter, topicId: String?): ConceptFilter =
        if (filter.scope != ConceptFilterScope.TYPE_CQ || filter.topicId == topicId) filter else filter.copy(topicId = topicId)

    /** The category choice survives a change of subject, chapter or topic: the categories belong to the side, not to a container. */
    fun withCategory(filter: ConceptFilter, category: ConceptCategoryChoice): ConceptFilter =
        if (filter.category == category) filter else filter.copy(category = category)

    /**
     * Drops what no longer exists, from the top down: a subject, chapter or topic that was deleted (or never belonged to the
     * level above), a topic on the Chapter side, and a remembered category that is gone or archived (it becomes "all").
     *
     * [options] must be what was read for the filter's CURRENT subject and chapter. When a level is dropped, the lists of the
     * levels below it belong to something else, so the caller reads the options again for the returned filter and
     * reconciles once more; a result that equals its input is final (the rule is idempotent).
     * Returns the same instance when nothing changed.
     */
    fun reconcile(filter: ConceptFilter, options: ConceptFilterOptions): ConceptFilter {
        var result = filter
        if (result.subjectId != null && options.subjects.none { it.id == result.subjectId }) {
            result = result.copy(subjectId = null, chapterId = null, topicId = null)
        }
        if (result.subjectId == null && (result.chapterId != null || result.topicId != null)) {
            result = result.copy(chapterId = null, topicId = null)
        }
        if (result.chapterId != null && options.chapters.none { it.id == result.chapterId }) {
            result = result.copy(chapterId = null, topicId = null)
        }
        if (result.chapterId == null && result.topicId != null) {
            result = result.copy(topicId = null)
        }
        if (result.scope == ConceptFilterScope.CHAPTER_CQ && result.topicId != null) {
            result = result.copy(topicId = null)
        }
        if (result.topicId != null && options.topics.none { it.id == result.topicId }) {
            result = result.copy(topicId = null)
        }
        val choice = result.category
        if (choice is ConceptCategoryChoice.Specific && options.categories.none { it.id == choice.categoryId }) {
            result = result.copy(category = ConceptCategoryChoice.All)
        }
        return result
    }

    /**
     * The rows left after the category choice. The order and the card numbers are untouched ("প্রশ্ন N" stays the number of the
     * card in its list, whatever is hidden). "None" keeps concepts without a category, which includes those whose category was
     * deleted; a concept of an archived category is in neither "None" nor any offered category, only in "all".
     */
    fun applyCategory(cards: List<ConceptPageCard>, choice: ConceptCategoryChoice): List<ConceptPageCard> = when (choice) {
        ConceptCategoryChoice.All -> cards
        ConceptCategoryChoice.None -> cards.filter { it.categoryId == null }
        is ConceptCategoryChoice.Specific -> cards.filter { it.categoryId == choice.categoryId }
    }
}
