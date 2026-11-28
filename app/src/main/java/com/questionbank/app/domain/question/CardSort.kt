package com.questionbank.app.domain.question

/** How the cards of the Type CQ list are ordered (ReviewFix10, plan E2). [DEFAULT] keeps the order the database gives. Sorting is not a filter. */
enum class CardSort { DEFAULT, RATING_DESC, MARKS_DESC, QUESTION_TYPE }

/** Pure ordering rules for the card list (no Android classes, so they run in plain JVM unit tests). All sorts are stable: equal cards keep their order. */
object CardSortRules {
    /** Sum of the marks of the sub-questions the card holds. */
    fun totalMarks(group: SavedGroup): Double = group.subQuestions.sumOf { it.marks }

    /** Position of the card's earliest question type in [typeOrder]; a type that is not listed goes last. */
    fun typeRank(group: SavedGroup, typeOrder: List<String>): Int =
        group.subQuestions.minOfOrNull { q ->
            val index = typeOrder.indexOf(q.questionTypeId)
            if (index < 0) Int.MAX_VALUE else index
        } ?: Int.MAX_VALUE

    fun sort(groups: List<SavedGroup>, sort: CardSort, typeOrder: List<String>): List<SavedGroup> = when (sort) {
        CardSort.DEFAULT -> groups
        CardSort.RATING_DESC -> groups.sortedByDescending { QuestionCardRules.rating(it) }
        CardSort.MARKS_DESC -> groups.sortedByDescending { totalMarks(it) }
        CardSort.QUESTION_TYPE -> groups.sortedBy { typeRank(it, typeOrder) }
    }
}
