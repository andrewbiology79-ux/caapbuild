package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardTag

/** One card ready to save. [questions] are (empty id, text, answer), the shape saveCard takes. */
data class ShortCardPlan(val kind: String, val questions: List<Triple<String, String, String>>, val tags: List<List<BoardTag>>)

data class ShortImportPlan(val cards: List<ShortCardPlan>, val problems: List<String>, val unknownBoards: List<String>)

/** Turns parsed questions into cards. A question with any problem is left out and said why. */
fun planShortImport(questions: List<ShortImportQuestion>, catalog: List<BoardItem>): ShortImportPlan {
    val cards = ArrayList<ShortCardPlan>()
    val problems = ArrayList<String>()
    val unknown = LinkedHashSet<String>()
    questions.forEachIndexed { index, q ->
        val name = q.id.ifBlank { "প্রশ্ন #${index + 1}" }
        val own = q.issues.filter { it.severity == ImportSeverity.ERROR }.map { it.message }.toMutableList()
        val tags = q.variants.map { variant ->
            variant.boards.flatMap { ref ->
                val match = CqImportBoards.match(ref.board, catalog)
                if (match is BoardMatch.Found) {
                    ref.years.map { BoardTag(match.code, it) }
                } else {
                    if (match is BoardMatch.NotFound) unknown += ref.board
                    own += "$name: বোর্ড \"${ref.board}\" অ্যাপে নেই বা স্পষ্ট নয়।"
                    emptyList()
                }
            }
        }
        if (q.variants.any { v -> v.answer.any { it is ImportSolutionPart.Image } }) {
            own += "$name: উত্তরে ছবি আছে; ছবি import এখনো হয় না।"
        }
        if (own.isEmpty()) {
            val rows = q.variants.map { v ->
                val answer = v.answer.filterIsInstance<ImportSolutionPart.Text>().joinToString("\n") { it.value }
                Triple("", v.text.replace("<br>", "\n"), answer.replace("<br>", "\n").trim())
            }
            cards += ShortCardPlan(q.kind.uppercase(), rows, tags)
        } else {
            problems += own
        }
    }
    return ShortImportPlan(cards, problems, unknown.toList())
}
