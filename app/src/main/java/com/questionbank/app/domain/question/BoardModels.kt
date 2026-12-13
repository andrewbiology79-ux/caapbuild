package com.questionbank.app.domain.question

import com.questionbank.app.data.local.BanglaText

/** One board and one year a question appeared in (v0.2.30c, UI-08). [boardCode] is a `board_catalog.code`. */
data class BoardTag(val boardCode: String, val year: Int)

/** One visual board chip may summarize several years for the same board. */
data class BoardYearGroup(val boardCode: String, val years: List<Int>)

/** Groups saved board-year tags without changing their underlying storage; years are displayed in ascending order. */
fun groupBoardYears(tags: List<BoardTag>): List<BoardYearGroup> =
    tags.distinct().groupBy { it.boardCode }.map { (code, rows) ->
        BoardYearGroup(code, rows.map { it.year }.distinct().sorted())
    }

/**
 * Boards and years chosen in the editor. Same meaning as [RatingsInput]: for a NEW group the map holds the labels the person
 * tagged; for an EDIT the object means "these are the wanted tags": [stimulus] is the full wanted list (empty clears), a label
 * present holds the full wanted list of that question (empty clears), a label absent keeps whatever is stored.
 */
data class BoardsInput(
    val stimulus: List<BoardTag> = emptyList(),
    val byLabel: Map<CqLabel, List<BoardTag>> = emptyMap(),
)

/**
 * The board / year filter of the search (v0.2.30c-3). [boardCode] and [year] are each optional; when both are given they must be on
 * the SAME tag ("ঢাকা" and 2019 means a tag ঢাকা 2019, not ঢাকা 2015 plus some other board 2019). Both null = no filter.
 */
data class BoardFilter(
    val boardCode: String? = null,
    val year: Int? = null,
    val categoryId: String? = null,
    val rating: Int? = null,
    val questionTypeId: String? = null,
    /** ReviewFix10: the "উদ্দীপকের ক্যাটাগরি" filter (a category linked to the card's stimulus; for a stimulus-less single question: to that question). */
    val stimulusCategoryId: String? = null,
) {
    val isEmpty: Boolean get() = activeCount == 0

    /** How many of the filter fields are set (shown as the badge on the header Filter icon). The sort order is not a filter and is not counted. */
    val activeCount: Int
        get() = listOf<Any?>(boardCode, year, categoryId, rating, questionTypeId, stimulusCategoryId).count { it != null }

    /** True when one of [tags] fits the filter. Callers test [isEmpty] first: an empty filter fits any non-empty list. */
    fun matches(tags: List<BoardTag>): Boolean =
        tags.any { (boardCode == null || it.boardCode == boardCode) && (year == null || it.year == year) }
}

/** A board of the catalog as the editor lists it. */
data class BoardItem(val code: String, val displayName: String, val isCustom: Boolean, val isArchived: Boolean)

/** The wanted tag list of a stimulus or a question on edit (an empty list clears). */
data class BoardChange(val tags: List<BoardTag>)

/** One stored sub-question whose tags change (v0.2.30c). */
data class QuestionBoardsUpdate(val questionId: String, val label: CqLabel, val change: BoardChange)

sealed interface AddBoardResult {
    data class Added(val board: BoardItem) : AddBoardResult
    /** The code is empty, longer than [BoardRules.MAX_CODE_LENGTH], or has a character other than A-Z, 0-9 and "_". */
    data object BadCode : AddBoardResult
    /** The name is empty or longer than [BoardRules.MAX_NAME_LENGTH]. */
    data object BadName : AddBoardResult
    data object CodeExists : AddBoardResult
    data object NameExists : AddBoardResult
    data class Failed(val reason: String) : AddBoardResult
}

/** Pure rules for boards and years (no database, no Android classes). */
object BoardRules {
    const val MIN_YEAR = 1900
    const val MAX_YEAR = 2200
    const val MAX_CODE_LENGTH = 20
    const val MAX_NAME_LENGTH = 100
    const val MAX_TAGS_PER_BLOCK = 30

    private val CODE_PATTERN = Regex("[A-Z0-9_]+")
    private val SPACES = Regex("\\s+")

    fun isValidYear(year: Int): Boolean = year in MIN_YEAR..MAX_YEAR

    /** A year typed with Bengali or Latin digits ("২০২৪" or "2024"): exactly four digits in the allowed range, else null. */
    fun parseYear(raw: String): Int? {
        val ascii = StringBuilder()
        for (c in raw.trim()) {
            if (c in '০'..'৯') ascii.append('0' + (c - '০')) else ascii.append(c)
        }
        if (ascii.length != 4 || !ascii.all { it in '0'..'9' }) return null
        val year = ascii.toString().toInt()
        return if (isValidYear(year)) year else null
    }

    /** How many recent years the year window shows (v0.2.30c-2); other years are typed. */
    const val YEAR_WINDOW_SIZE = 12

    /** The year window of the picker: [count] years, newest first, ending at [currentYear] at the top. Never leaves 1900..2200. */
    fun yearWindow(currentYear: Int, count: Int = YEAR_WINDOW_SIZE): List<Int> {
        val top = currentYear.coerceIn(MIN_YEAR, MAX_YEAR)
        return (0 until count).map { top - it }.filter { isValidYear(it) }
    }

    /** True when one more tag does not fit on a block. */
    fun isFull(tags: List<BoardTag>): Boolean = tags.size >= MAX_TAGS_PER_BLOCK

    /** Adds [tag] at the end. The same tag again, or a full list, leaves the list as it is. */
    fun addTag(tags: List<BoardTag>, tag: BoardTag): List<BoardTag> =
        if (tag in tags || isFull(tags)) tags else tags + tag

    fun removeTag(tags: List<BoardTag>, tag: BoardTag): List<BoardTag> = tags.filter { it != tag }

    /** The same tag twice is stored once; the order the person chose is kept. */
    fun normalizeTags(tags: List<BoardTag>): List<BoardTag> = tags.distinct()

    fun isValid(tags: List<BoardTag>): Boolean =
        normalizeTags(tags).size <= MAX_TAGS_PER_BLOCK && tags.all { it.boardCode.isNotBlank() && isValidYear(it.year) }

    fun allValid(b: BoardsInput): Boolean = isValid(b.stimulus) && b.byLabel.values.all { isValid(it) }

    /** Upper-case code of a custom board, or null when it is not usable. */
    fun cleanCode(raw: String): String? {
        val code = raw.trim().uppercase()
        if (code.isEmpty() || code.length > MAX_CODE_LENGTH || !CODE_PATTERN.matches(code)) return null
        return code
    }

    /** Name of a custom board (NFC, ends trimmed, inner runs of spaces made one), or null when empty or too long. */
    fun cleanName(raw: String): String? {
        val name = BanglaText.normalize(raw).trim().replace(SPACES, " ")
        if (name.isEmpty() || name.length > MAX_NAME_LENGTH) return null
        return name
    }

    /**
     * Plan 2026-11-29 part 13.2: the name of a board made from now on, which is also its code (the card chip shows the code, and a
     * college's initials are not readable). Same cleaning as [cleanName]; in addition only letters (Bengali or English), digits,
     * spaces and ( ) . , - _ are allowed (the comma separates a college from its place). Case is NOT changed. Null when empty, longer than [MAX_NAME_LENGTH] or with another character.
     * The 11 built-in codes (DHA ...) and boards made before this rule (short codes) are not touched by it.
     */
    fun customBoardName(raw: String): String? {
        val name = cleanName(raw) ?: return null
        return if (name.all { isAllowedNameChar(it) }) name else null
    }

    /** The code of a board made from the name [raw] (plan 13.2): the cleaned name itself, or null when the name is not usable. */
    fun customBoardCode(raw: String): String? = customBoardName(raw)

    private fun isAllowedNameChar(c: Char): Boolean {
        if (c == ' ' || c == '(' || c == ')' || c == '.' || c == '-' || c == '_' || c == ',') return true
        if (c == '\u200C' || c == '\u200D') return true // zero-width (non-)joiner, used inside Bengali words
        if (c.isLetterOrDigit()) return true
        val type = Character.getType(c)
        // Bengali vowel signs and the hasanta are combining marks, not letters.
        return type == Character.NON_SPACING_MARK.toInt() || type == Character.COMBINING_SPACING_MARK.toInt()
    }

    private const val BOARD_WORD = "বোর্ড"
    private const val BOARD_ABBREVIATION = "বো."

    /**
     * The key two board spellings are compared by (plan 13.2): Unicode NFC, lower case, runs of spaces made one, the word "বোর্ড"
     * dropped, and a last word "বো." dropped. "ঢাকা বোর্ড", "ঢাকা বো." and "ঢাকা" give the same key. When nothing is left
     * (the text was only "বোর্ড") the cleaned text itself is the key.
     */
    fun boardMatchKey(raw: String): String {
        val clean = BanglaText.normalize(raw).trim().replace(SPACES, " ").lowercase()
        val words = clean.split(' ').filter { it.isNotEmpty() }.toMutableList()
        words.removeAll { it == BOARD_WORD }
        if (words.isNotEmpty() && words.last() == BOARD_ABBREVIATION) words.removeAt(words.lastIndex)
        val key = words.joinToString(" ")
        return if (key.isEmpty()) clean else key
    }
}
