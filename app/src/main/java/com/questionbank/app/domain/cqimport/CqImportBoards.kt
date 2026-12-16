package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules

/** What the JSON's board text turned into. */
sealed interface BoardMatch {
    /** Exactly one board of the catalog; [code] is its `board_catalog.code`. */
    data class Found(val code: String) : BoardMatch

    /** Two or more different boards fit; the person must choose ("মেলান"). */
    data class Ambiguous(val codes: List<String>) : BoardMatch

    data object NotFound : BoardMatch

    /**
     * Findings 2026-11-29, issue 5: the only boards that fit are archived. The normal board picker does not offer an archived board,
     * so the import must not choose one silently: the person decides (like for an unknown board), and [codes] are shown as candidates.
     */
    data class ArchivedOnly(val codes: List<String>) : BoardMatch
}

/** What the draft does with one written board (plan 13.2). */
sealed interface BoardResolution {
    /** [years] is null to keep the years written in the file; otherwise it replaces them (the person's pick for a new board). */
    data class Code(val code: String, val years: List<Int>? = null) : BoardResolution

    /** "বাদ দিন": the tag is left out, the question is not blocked. */
    data object Dropped : BoardResolution

    /** No decision yet: the question cannot be added. */
    data object Unresolved : BoardResolution
}

/** The person's decision on a board that is not in the app (plan 13.2, step 5ক). */
sealed interface BoardDecision {
    /** "মেলান": use this existing board ([code]) for the written name. */
    data class MapTo(val code: String) : BoardDecision

    data object Drop : BoardDecision

    /** "যোগ করুন": the board was added as [code]; [years] replace the file's years for this written name, in this import only. */
    data class Added(val code: String, val years: List<Int>) : BoardDecision
}

/** One row of the "নতুন বোর্ড (অ্যাপে নেই)" panel. */
data class NewBoard(
    /** The name as first written (cleaned): shown in the panel and used for "যোগ করুন". */
    val name: String,
    /** [BoardRules.boardMatchKey] of [name]: the key of a [BoardDecision] and the grouping of spellings. */
    val key: String,
    /** In how many questions it is written (stimulus and blocks together count once per question). */
    val questionCount: Int,
    /** Codes of the boards that fit more than one way; empty when the board is simply unknown. */
    val ambiguousCodes: List<String>,
    /** Codes of archived boards that fit the name (the only fit); empty otherwise. Step 5ক shows them as "আর্কাইভ করা বোর্ড". */
    val archivedCodes: List<String> = emptyList(),
    /** Every year the file writes beside this board, ascending; pre-ticked in the "যোগ করুন" dialog. */
    val years: List<Int> = emptyList(),
)

/**
 * Step 4ক of the plan 2026-11-29 (part 13.2): matches the board names of the JSON with the board catalog. Pure Kotlin.
 * The app never creates a board by itself: an unknown board waits for the person's decision.
 */
object CqImportBoards {
    /**
     * Compares both the NAME and the CODE of every catalog board with [written], by [BoardRules.boardMatchKey]. An active board is
     * preferred to an archived one with the same key; when only archived boards fit the result is [BoardMatch.ArchivedOnly], never an automatic [BoardMatch.Found]. A board made before the name-as-code rule (code "NDC", name "নটর ডেম কলেজ")
     * is found by its name and keeps its code.
     */
    fun match(written: String, catalog: List<BoardItem>): BoardMatch {
        val key = BoardRules.boardMatchKey(written)
        if (key.isEmpty()) return BoardMatch.NotFound
        val hits = catalog.filter { key == BoardRules.boardMatchKey(it.code) || key == BoardRules.boardMatchKey(it.displayName) }
        val active = hits.filter { !it.isArchived }
        if (active.isEmpty() && hits.isNotEmpty()) return BoardMatch.ArchivedOnly(hits.map { it.code }.distinct())
        val codes = active.map { it.code }.distinct()
        return when {
            codes.isEmpty() -> BoardMatch.NotFound
            codes.size == 1 -> BoardMatch.Found(codes.single())
            else -> BoardMatch.Ambiguous(codes)
        }
    }

    /** Every board text written in [question] (stimulus and ক খ গ ঘ), as written. */
    fun writtenBoards(question: ImportQuestion): List<String> =
        question.stimulus?.boards.orEmpty().map { it.board } + question.subs.flatMap { sub -> sub.boards.map { it.board } }

    /**
     * The "নতুন বোর্ড" list: every written board that matches nothing (or too much) in [catalog], spellings that share a key joined,
     * in the order they first appear, with the number of questions that write it.
     */
    fun newBoards(
        questions: List<ImportQuestion>,
        catalog: List<BoardItem>,
        decisions: Map<String, BoardDecision> = emptyMap(),
    ): List<NewBoard> {
        class Acc(val name: String, var count: Int, var ambiguous: List<String>, val archived: List<String>)
        val byKey = LinkedHashMap<String, Acc>()
        for (question in questions) {
            val seenInThisQuestion = HashSet<String>()
            for (written in writtenBoards(question)) {
                val m = match(written, catalog)
                val key = BoardRules.boardMatchKey(written)
                // A board added from this page matches now, but its row stays to say what was done.
                if (m is BoardMatch.Found && decisions[key] !is BoardDecision.Added) continue
                if (key.isEmpty()) continue
                val acc = byKey.getOrPut(key) {
                    Acc(BoardRules.cleanName(written) ?: written.trim(), 0, (m as? BoardMatch.Ambiguous)?.codes.orEmpty(), (m as? BoardMatch.ArchivedOnly)?.codes.orEmpty())
                }
                if (seenInThisQuestion.add(key)) acc.count++
            }
        }
        val years = questions
            .flatMap { q -> q.stimulus?.boards.orEmpty() + q.subs.flatMap { it.boards } }
            .groupBy({ BoardRules.boardMatchKey(it.board) }, { it.years })
        return byKey.map { (key, acc) ->
            NewBoard(acc.name, key, acc.count, acc.ambiguous, acc.archived, years[key].orEmpty().flatten().distinct().sorted())
        }
    }

    /**
     * Existing boards whose name looks like [written] (one contains the other, or they share a word of three letters or more), for
     * the "মেলান" list; at most [limit]. A board that already matches is not a suggestion, it is a match.
     */
    fun suggestions(written: String, catalog: List<BoardItem>, limit: Int = 3): List<BoardItem> {
        val key = BoardRules.boardMatchKey(written)
        if (key.isEmpty()) return emptyList()
        val words = key.split(' ').filter { it.length >= 3 }.toSet()
        return catalog.filter { board ->
            val other = BoardRules.boardMatchKey(board.displayName)
            !board.isArchived && other.isNotEmpty() && other != key &&
                (other.contains(key) || key.contains(other) || other.split(' ').any { it in words })
        }.take(limit)
    }

    /**
     * The resolver the draft builder takes ([CqImportDraftAdapter.toDraftWith]): a board that matches exactly one catalog board is that
     * board; otherwise the person's [decisions] (key of [BoardRules.boardMatchKey] -> decision) decide; with none it stays unresolved.
     */
    fun resolver(catalog: List<BoardItem>, decisions: Map<String, BoardDecision>): (String) -> BoardResolution = { written ->
        val d = decisions[BoardRules.boardMatchKey(written)]
        val m = match(written, catalog)
        when {
            // Checked first: after "যোগ করুন" the name usually matches by itself, but the picked years must still apply.
            d is BoardDecision.Added && catalog.any { it.code == d.code && !it.isArchived } -> BoardResolution.Code(d.code, d.years)
            m is BoardMatch.Found -> BoardResolution.Code(m.code)
            else -> when (d) {
                is BoardDecision.MapTo -> BoardResolution.Code(d.code)
                BoardDecision.Drop -> BoardResolution.Dropped
                // The added board is not in the catalog (not loaded yet, or deleted / archived since).
                is BoardDecision.Added, null -> BoardResolution.Unresolved
            }
        }
    }
}
