package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules

/**
 * "যোগ করুন" of the import preview with an editable code and name. The repository's addCustomBoard compares codes (any case) but
 * names only literally, so the import's wider name rule ([BoardRules.boardMatchKey]) is checked here first.
 */
object CqImportBoardAdd {
    suspend fun add(
        code: String,
        name: String,
        catalog: List<BoardItem>,
        addCustomBoard: suspend (String, String) -> AddBoardResult,
    ): AddBoardResult {
        val cleanCode = BoardRules.cleanCode(code) ?: return AddBoardResult.BadCode
        val cleanName = BoardRules.cleanName(name) ?: return AddBoardResult.BadName
        if (catalog.any { it.code.equals(cleanCode, ignoreCase = true) }) return AddBoardResult.CodeExists
        val keys = setOf(BoardRules.boardMatchKey(cleanName), BoardRules.boardMatchKey(cleanCode)) - ""
        if (catalog.any { BoardRules.boardMatchKey(it.code) in keys || BoardRules.boardMatchKey(it.displayName) in keys }) {
            return AddBoardResult.NameExists
        }
        return addCustomBoard(cleanCode, cleanName)
    }

    /** The message under the panel, or null when the board was added. */
    fun errorText(result: AddBoardResult): String? = when (result) {
        is AddBoardResult.Added -> null
        AddBoardResult.BadName, AddBoardResult.BadCode -> "বোর্ডের কোড ও নাম দুটোই দিতে হবে।"
        AddBoardResult.CodeExists -> "এই কোড আগে থেকেই আছে; অন্য কোড দিন, অথবা \"মেলান\" ব্যবহার করুন।"
        AddBoardResult.NameExists -> "এই নাম আগে থেকেই আছে; অন্য নাম দিন, অথবা \"মেলান\" ব্যবহার করুন।"
        is AddBoardResult.Failed -> "বোর্ড যোগ করা যায়নি: ${result.reason}"
    }
}
