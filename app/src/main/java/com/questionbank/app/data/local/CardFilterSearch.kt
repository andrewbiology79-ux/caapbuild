package com.questionbank.app.data.local

import androidx.room.useReaderConnection
import com.questionbank.app.domain.question.QuestionSearchRules
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.search.FilterChapterOption
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.domain.search.FilterRef
import com.questionbank.app.domain.search.FilterTopicOption
import com.questionbank.app.domain.search.FilterPage
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.domain.search.FilterSort
import com.questionbank.app.domain.search.Presence

/*
 * The SQL pieces are constants so that scripts/check_filter_tab.py can read them and compile them against the canonical
 * schema. "__P__" is the table prefix (type_cq / chapter_cq). Every user value is a bound argument.
 */
private const val SQL_TYPE_SELECT =
    "SELECT 'TYPE_CQ' AS scope, 0 AS scope_rank, tp.topic_id AS container_id, sb.subject_id AS subject_id, " +
        "ch.chapter_id AS chapter_id, sb.name AS subject_name, ch.name AS chapter_name, tp.name AS container_name, " +
        "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, tp.sort_order AS container_sort, "
private const val SQL_CHAPTER_SELECT =
    "SELECT 'CHAPTER_CQ' AS scope, 1 AS scope_rank, ch.chapter_id AS container_id, sb.subject_id AS subject_id, " +
        "ch.chapter_id AS chapter_id, sb.name AS subject_name, ch.name AS chapter_name, ch.name AS container_name, " +
        "sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort, 0 AS container_sort, "
private const val SQL_CARD_COLUMNS =
    "CASE WHEN q.stimulus_id IS NULL THEN 'q-' || q.question_id ELSE 's-' || q.stimulus_id END AS group_key, " +
        "MAX(CASE WHEN q.stimulus_id IS NULL THEN COALESCE(q.rating, 3) ELSE COALESCE(s.rating, " +
        "(SELECT CAST(ROUND(AVG(r.rating)) AS INTEGER) FROM __P___questions r WHERE r.stimulus_id = q.stimulus_id), 3) END) AS card_rating, " +
        "SUM(q.marks) AS total_marks, " +
        "MIN(CASE q.subquestion_label WHEN 'ক' THEN 1 WHEN 'খ' THEN 2 WHEN 'গ' THEN 3 ELSE 4 END) AS type_rank, " +
        "MIN(q.sort_order) AS card_sort, MIN(q.question_id) AS first_id "
private const val SQL_TYPE_FROM =
    "FROM type_cq_questions q JOIN type_cq_topics tp ON tp.topic_id = q.topic_id " +
        "JOIN type_cq_chapters ch ON ch.chapter_id = tp.chapter_id JOIN type_cq_subjects sb ON sb.subject_id = ch.subject_id " +
        "LEFT JOIN type_cq_stimuli s ON s.stimulus_id = q.stimulus_id WHERE 1 = 1"
private const val SQL_CHAPTER_FROM =
    "FROM chapter_cq_questions q JOIN chapter_cq_chapters ch ON ch.chapter_id = q.chapter_id " +
        "JOIN chapter_cq_subjects sb ON sb.subject_id = ch.subject_id " +
        "LEFT JOIN chapter_cq_stimuli s ON s.stimulus_id = q.stimulus_id WHERE 1 = 1"

/* Conditions on one question row. A card matches when at least one of its rows does (MAX over the group). */
private const val SQL_FTS = "q.fts_id IN (SELECT rowid FROM __P___question_fts WHERE __P___question_fts MATCH ?)"
private const val SQL_WORD =
    "(instr(lower(q.question_text), ?) > 0 OR instr(lower(q.short_answer), ?) > 0 " +
        "OR instr(lower(COALESCE(s.stimulus_text, '')), ?) > 0)"
private const val SQL_BOARD_TAGS =
    "EXISTS (SELECT 1 FROM (SELECT board_code, year FROM __P___question_boards WHERE question_id = q.question_id " +
        "UNION ALL SELECT board_code, year FROM __P___stimulus_boards WHERE stimulus_id = q.stimulus_id) bt WHERE 1 = 1"
private const val SQL_QUESTION_CATEGORY =
    "EXISTS (SELECT 1 FROM __P___question_category_links l WHERE l.question_id = q.question_id AND l.category_id IN "
private const val SQL_STIMULUS_CATEGORY =
    "EXISTS (SELECT 1 FROM __P___stimulus_category_links l WHERE l.stimulus_id = q.stimulus_id AND l.category_id IN "
private const val SQL_PAPER_CATEGORY =
    "EXISTS (SELECT 1 FROM paper_question_items i JOIN papers pp ON pp.paper_id = i.paper_id " +
        "WHERE i.__P___question_id = q.question_id AND pp.paper_category_id IN "
private const val SQL_SOLUTION =
    "(trim(q.short_answer) <> '' OR EXISTS (SELECT 1 FROM __P___solution_parts sp WHERE sp.question_id = q.question_id))"

private const val SQL_ORDER_DEFAULT =
    "scope_rank, subject_sort, subject_name, subject_id, chapter_sort, chapter_name, chapter_id, " +
        "container_sort, container_name, container_id, card_sort, first_id"
private const val SQL_ORDER_RATING_DESC = "card_rating DESC, "
private const val SQL_ORDER_RATING_ASC = "card_rating ASC, "
private const val SQL_ORDER_MARKS_DESC = "total_marks DESC, "
private const val SQL_ORDER_QUESTION_TYPE = "type_rank ASC, "

private const val SQL_OPTION_CHAPTERS =
    "SELECT scope, chapter_id, subject_id, name, subject_name FROM (" +
        "SELECT 'TYPE_CQ' AS scope, ch.chapter_id AS chapter_id, sb.subject_id AS subject_id, ch.name AS name, " +
        "sb.name AS subject_name, 0 AS scope_rank, sb.sort_order AS subject_sort, ch.sort_order AS chapter_sort " +
        "FROM type_cq_chapters ch JOIN type_cq_subjects sb ON sb.subject_id = ch.subject_id " +
        "UNION ALL SELECT 'CHAPTER_CQ', ch.chapter_id, sb.subject_id, ch.name, sb.name, 1, sb.sort_order, ch.sort_order " +
        "FROM chapter_cq_chapters ch JOIN chapter_cq_subjects sb ON sb.subject_id = ch.subject_id" +
        ") ORDER BY scope_rank, subject_sort, subject_name, subject_id, chapter_sort, name, chapter_id"
private const val SQL_OPTION_TOPICS =
    "SELECT tp.topic_id, tp.chapter_id, tp.name, ch.name FROM type_cq_topics tp " +
        "JOIN type_cq_chapters ch ON ch.chapter_id = tp.chapter_id JOIN type_cq_subjects sb ON sb.subject_id = ch.subject_id " +
        "ORDER BY sb.sort_order, sb.name, sb.subject_id, ch.sort_order, ch.name, ch.chapter_id, tp.sort_order, tp.name, tp.topic_id"
private const val SQL_OPTION_YEARS =
    "SELECT year FROM type_cq_question_boards UNION SELECT year FROM type_cq_stimulus_boards " +
        "UNION SELECT year FROM chapter_cq_question_boards UNION SELECT year FROM chapter_cq_stimulus_boards ORDER BY year DESC"

/** The database choices of the dropdowns. */
suspend fun QuestionBankDatabase.filterOptions(): FilterOptions = useReaderConnection { connection ->
    val chapters = connection.usePrepared(SQL_OPTION_CHAPTERS) { st ->
        val found = ArrayList<FilterChapterOption>()
        while (st.step()) {
            val scope = FilterScope.valueOf(st.getText(0))
            found += FilterChapterOption(FilterRef(scope, st.getText(1)), FilterRef(scope, st.getText(2)), st.getText(3), st.getText(4))
        }
        found
    }
    val topics = connection.usePrepared(SQL_OPTION_TOPICS) { st ->
        val found = ArrayList<FilterTopicOption>()
        while (st.step()) {
            found += FilterTopicOption(st.getText(0), FilterRef(FilterScope.TYPE_CQ, st.getText(1)), st.getText(2), st.getText(3))
        }
        found
    }
    val years = connection.usePrepared(SQL_OPTION_YEARS) { st ->
        val found = ArrayList<Int>()
        while (st.step()) found += st.getLong(0).toInt()
        found
    }
    val papers = connection.usePrepared("SELECT paper_category_id, name FROM paper_categories ORDER BY sort_order, name") { st ->
        val found = ArrayList<Pair<String, String>>()
        while (st.step()) found += st.getText(0) to st.getText(1)
        found
    }
    FilterOptions(chapters, topics, years, papers)
}

/** One SQL piece with the values of its "?" marks, in text order. */
private class Part(val sql: String, val args: List<Any> = emptyList())

private fun marksOf(count: Int) = List(count) { "?" }.joinToString(", ", "(", ")")

private fun inList(column: String, values: Collection<Any>) = Part("$column IN ${marksOf(values.size)}", values.toList())

/** The query of one scope, or null when the filter cannot match anything there. */
private fun branch(filter: CardFilter, scope: FilterScope): Part? {
    val type = scope == FilterScope.TYPE_CQ
    if (filter.source != null && filter.source != scope) return null
    if (!type && filter.topicIds.isNotEmpty()) return null
    val subjects = filter.subjects.filter { it.scope == scope }.map { it.id }
    val chapters = filter.chapters.filter { it.scope == scope }.map { it.id }
    val categories = filter.categories.filter { it.scope == scope }.map { it.id }
    // A choice that belongs only to the other scope leaves nothing here.
    if (filter.subjects.isNotEmpty() && subjects.isEmpty()) return null
    if (filter.chapters.isNotEmpty() && chapters.isEmpty()) return null
    if (filter.categories.isNotEmpty() && categories.isEmpty()) return null

    val where = mutableListOf<Part>()
    if (subjects.isNotEmpty()) where += inList("sb.subject_id", subjects)
    if (chapters.isNotEmpty()) where += inList("ch.chapter_id", chapters)
    if (type && filter.topicIds.isNotEmpty()) where += inList("tp.topic_id", filter.topicIds)
    when (filter.stimulus) {
        Presence.YES -> where += Part("q.stimulus_id IS NOT NULL")
        Presence.NO -> where += Part("q.stimulus_id IS NULL")
        Presence.ANY -> Unit
    }

    val having = mutableListOf<Part>()
    fun any(part: Part) { having += Part("MAX(${part.sql}) = 1", part.args) }
    fun none(part: Part) { having += Part("MAX(${part.sql}) = 0", part.args) }

    val tokens = QuestionSearchRules.tokens(filter.query)
    if (tokens.isNotEmpty()) {
        fun word(token: String) = token.lowercase(java.util.Locale.ROOT).let { Part(SQL_WORD, listOf(it, it, it)) }
        val words = tokens.map(::word)
        var text = Part(words.joinToString(" AND ", "(", ")") { it.sql }, words.flatMap { it.args })
        QuestionSearchRules.ftsQuery(tokens)?.let { match ->
            text = Part("($SQL_FTS OR ${text.sql})", listOf<Any>(match) + text.args)
        }
        // Hashtags are not in the FTS index, so each one must also be found as plain text.
        val hashes = tokens.filter(QuestionSearchRules::isHashWord).map(::word)
        val all = listOf(text) + hashes
        any(Part(all.joinToString(" AND ", "(", ")") { it.sql }, all.flatMap { it.args }))
    }
    val sameQuestion = mutableListOf<Part>()
    if (filter.labels.isNotEmpty()) sameQuestion += inList("q.subquestion_label", filter.labels)
    if (filter.marks.isNotEmpty()) sameQuestion += inList("q.marks", filter.marks)
    if (sameQuestion.isNotEmpty()) {
        any(Part(sameQuestion.joinToString(" AND ", "(", ")") { it.sql }, sameQuestion.flatMap { it.args }))
    }
    if (filter.boardCodes.isNotEmpty() || filter.years.isNotEmpty()) {
        val tag = mutableListOf<Part>()
        if (filter.boardCodes.isNotEmpty()) tag += inList("bt.board_code", filter.boardCodes)
        if (filter.years.isNotEmpty()) tag += inList("bt.year", filter.years)
        any(Part(SQL_BOARD_TAGS + tag.joinToString("") { " AND ${it.sql}" } + ")", tag.flatMap { it.args }))
    }
    when (filter.onBoard) {
        Presence.YES -> any(Part("$SQL_BOARD_TAGS)"))
        Presence.NO -> none(Part("$SQL_BOARD_TAGS)"))
        Presence.ANY -> Unit
    }
    if (categories.isNotEmpty()) {
        val list = marksOf(categories.size) + ")"
        any(Part("($SQL_QUESTION_CATEGORY$list OR $SQL_STIMULUS_CATEGORY$list)", categories + categories))
    }
    if (filter.paperCategoryIds.isNotEmpty()) {
        any(Part(SQL_PAPER_CATEGORY + marksOf(filter.paperCategoryIds.size) + ")", filter.paperCategoryIds.toList()))
    }
    when (filter.solution) {
        Presence.YES -> any(Part(SQL_SOLUTION))
        Presence.NO -> none(Part(SQL_SOLUTION))
        Presence.ANY -> Unit
    }
    // The rating belongs to the card, so it is compared with the aggregated column.
    if (filter.ratings.isNotEmpty()) having += inList("card_rating", filter.ratings)

    val sql = (if (type) SQL_TYPE_SELECT else SQL_CHAPTER_SELECT) + SQL_CARD_COLUMNS +
        (if (type) SQL_TYPE_FROM else SQL_CHAPTER_FROM) +
        where.joinToString("") { " AND ${it.sql}" } +
        " GROUP BY group_key" +
        (if (having.isEmpty()) "" else having.joinToString(" AND ", " HAVING ") { it.sql })
    val prefix = if (type) "type_cq" else "chapter_cq"
    return Part(sql.replace("__P__", prefix), where.flatMap { it.args } + having.flatMap { it.args })
}

/** Cards of both scopes that match [filter]: one page of them and the number of all matches. */
suspend fun QuestionBankDatabase.searchCards(filter: CardFilter, offset: Int, limit: Int): FilterPage {
    val branches = FilterScope.entries.mapNotNull { branch(filter, it) }
    if (branches.isEmpty()) return FilterPage(emptyList(), 0)
    val union = branches.joinToString(" UNION ALL ") { "SELECT * FROM (${it.sql})" }
    val args = branches.flatMap { it.args }
    val order = when (filter.sort) {
        FilterSort.DEFAULT -> ""
        FilterSort.RATING_DESC -> SQL_ORDER_RATING_DESC
        FilterSort.RATING_ASC -> SQL_ORDER_RATING_ASC
        FilterSort.MARKS_DESC -> SQL_ORDER_MARKS_DESC
        FilterSort.QUESTION_TYPE -> SQL_ORDER_QUESTION_TYPE
    } + SQL_ORDER_DEFAULT
    val pageSql = "SELECT scope, group_key, container_id, subject_id, chapter_id, subject_name, chapter_name, container_name, " +
        "card_rating, total_marks FROM ($union) ORDER BY $order LIMIT ? OFFSET ?"
    val pageArgs = args + listOf<Any>(limit.coerceAtLeast(1), offset.coerceAtLeast(0))

    fun androidx.sqlite.SQLiteStatement.bind(values: List<Any>) = values.forEachIndexed { i, value ->
        when (value) {
            is String -> bindText(i + 1, value)
            is Int -> bindLong(i + 1, value.toLong())
            else -> error("Unsupported filter argument")
        }
    }

    return useReaderConnection { connection ->
        val total = connection.usePrepared("SELECT COUNT(*) FROM ($union)") { st ->
            st.bind(args)
            if (st.step()) st.getLong(0).toInt() else 0
        }
        val cards = connection.usePrepared(pageSql) { st ->
            st.bind(pageArgs)
            val found = ArrayList<FilterCard>()
            while (st.step()) {
                found += FilterCard(
                    scope = FilterScope.valueOf(st.getText(0)), groupKey = st.getText(1), containerId = st.getText(2),
                    subjectId = st.getText(3), chapterId = st.getText(4), subjectName = st.getText(5),
                    chapterName = st.getText(6), containerName = st.getText(7), rating = st.getLong(8).toInt(),
                    totalMarks = st.getDouble(9),
                )
            }
            found
        }
        FilterPage(cards, total)
    }
}
