package com.questionbank.app.domain.search

import kotlinx.coroutines.flow.Flow

/** Filter tab (Filter_Tab_Plan F1): the filter state and its pure rules. Results are cards, not single questions. */
enum class FilterScope { TYPE_CQ, CHAPTER_CQ }

enum class FilterSort { DEFAULT, RATING_DESC, RATING_ASC, MARKS_DESC, QUESTION_TYPE }

enum class Presence { ANY, YES, NO }

/** A subject, chapter or category of one scope. The two scopes have separate tables, so an ID alone is not enough. */
data class FilterRef(val scope: FilterScope, val id: String)

/**
 * Different fields must all hold (AND); several choices of one field are alternatives (OR); an empty set means "all".
 * [labels] and [marks] must hold on the SAME question; [boardCodes] and [years] on the SAME board tag.
 */
data class CardFilter(
    val query: String = "",
    /** null = both scopes. */
    val source: FilterScope? = null,
    val sort: FilterSort = FilterSort.DEFAULT,
    val subjects: Set<FilterRef> = emptySet(),
    val chapters: Set<FilterRef> = emptySet(),
    /** Type CQ only. */
    val topicIds: Set<String> = emptySet(),
    val labels: Set<String> = emptySet(),
    val ratings: Set<Int> = emptySet(),
    val marks: Set<Int> = emptySet(),
    val boardCodes: Set<String> = emptySet(),
    val years: Set<Int> = emptySet(),
    /** Question categories: a link on any question of the card or on its stimulus. */
    val categories: Set<FilterRef> = emptySet(),
    /** Categories of the papers that use a question of the card. */
    val paperCategoryIds: Set<String> = emptySet(),
    val onBoard: Presence = Presence.ANY,
    val stimulus: Presence = Presence.ANY,
    val solution: Presence = Presence.ANY,
) {
    /** How many filters are set. The search text and the sort order are not counted. */
    val activeCount: Int
        get() = listOf(
            source != null, subjects.isNotEmpty(), chapters.isNotEmpty(), topicIds.isNotEmpty(), labels.isNotEmpty(),
            ratings.isNotEmpty(), marks.isNotEmpty(), boardCodes.isNotEmpty(), years.isNotEmpty(), categories.isNotEmpty(),
            paperCategoryIds.isNotEmpty(), onBoard != Presence.ANY, stimulus != Presence.ANY, solution != Presence.ANY,
        ).count { it }
}

object CardFilterRules {
    /** Choosing one scope drops the choices that belong to the other one. */
    fun withSource(filter: CardFilter, source: FilterScope?): CardFilter {
        if (source == null) return filter.copy(source = null)
        fun Set<FilterRef>.own() = filterTo(LinkedHashSet()) { it.scope == source }
        return filter.copy(
            source = source,
            subjects = filter.subjects.own(),
            chapters = filter.chapters.own(),
            topicIds = if (source == FilterScope.TYPE_CQ) filter.topicIds else emptySet(),
            categories = filter.categories.own(),
        )
    }

    /**
     * After the subjects or chapters changed: drops chapters outside the chosen subjects, then topics outside the chosen
     * chapters / subjects. [subjectOfChapter] and [chapterOfTopic] describe the hierarchy; an unknown (deleted) ID is dropped.
     */
    fun pruneHierarchy(
        filter: CardFilter,
        subjectOfChapter: Map<FilterRef, FilterRef>,
        chapterOfTopic: Map<String, FilterRef>,
    ): CardFilter {
        fun subjectOk(subject: FilterRef?) = subject != null && (filter.subjects.isEmpty() || subject in filter.subjects)
        val chapters = filter.chapters.filterTo(LinkedHashSet()) { subjectOk(subjectOfChapter[it]) }
        val topics = filter.topicIds.filterTo(LinkedHashSet()) { topic ->
            val chapter = chapterOfTopic[topic]
            chapter != null && subjectOk(subjectOfChapter[chapter]) && (chapters.isEmpty() || chapter in chapters)
        }
        return filter.copy(chapters = chapters, topicIds = topics)
    }

    /** New chapter choice: topics outside the chosen chapters are dropped. */
    fun withChapters(filter: CardFilter, chapters: Set<FilterRef>, options: FilterOptions): CardFilter =
        reconcile(filter.copy(chapters = chapters), options)

    /** Drops choices that the hierarchy no longer allows, and chapters, topics and years that no longer exist. */
    fun reconcile(filter: CardFilter, options: FilterOptions): CardFilter = pruneHierarchy(
        filter,
        subjectOfChapter = options.chapters.associate { it.ref to it.subject },
        chapterOfTopic = options.topics.associate { it.id to it.chapter },
    ).copy(years = filter.years.filterTo(LinkedHashSet()) { it in options.years })

    /** "ফিল্টার মুছুন": every filter goes; the search text and the sort order stay. */
    fun cleared(filter: CardFilter): CardFilter = CardFilter(query = filter.query, sort = filter.sort)
}

/** One result card. [groupKey] is "s-<stimulusId>" or "q-<questionId>"; [containerId] is the topic (Type) or chapter. */
data class FilterCard(
    val scope: FilterScope,
    val groupKey: String,
    val containerId: String,
    val subjectId: String,
    val chapterId: String,
    val subjectName: String,
    val chapterName: String,
    val containerName: String,
    val rating: Int,
    val totalMarks: Double,
)

/** One page of results; [total] counts every match, not only [cards]. */
data class FilterPage(val cards: List<FilterCard>, val total: Int)

interface CardFilterRepository {
    /** Emits once at the start and again after every change of a table the result is built from. */
    fun changes(): Flow<Unit>

    suspend fun options(): FilterOptions

    suspend fun search(filter: CardFilter, offset: Int = 0, limit: Int = PAGE_SIZE): FilterPage

    companion object {
        const val PAGE_SIZE = 40
    }
}
