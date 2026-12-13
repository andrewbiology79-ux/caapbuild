package com.questionbank.app.domain.hierarchy

/**
 * How much a delete-with-contents removes (plan v6 step 5). [questions] counts question rows (one row = one sub-question, the same
 * number the list cards show as "টি প্রশ্ন").
 */
data class DeleteCounts(val subjects: Int, val chapters: Int, val topics: Int, val questions: Int) {
    val isEmpty: Boolean get() = subjects == 0 && chapters == 0 && topics == 0 && questions == 0
}

/** Result of [TypeCqHierarchyRepository.deleteSubjectsWithContents]. */
sealed interface CascadeDeleteResult {
    /**
     * Everything was removed in one transaction. [imagesRemoved] is how many pictures no card uses any more and were cleaned up afterwards
     * (a failure of that clean-up never undoes the delete: the picture just stays, unused).
     */
    data class Done(val counts: DeleteCounts, val imagesRemoved: Int) : CascadeDeleteResult

    /** None of the given subjects exists any more. Nothing changed. */
    data object NotFound : CascadeDeleteResult

    /** Nothing was deleted (the transaction was rolled back). */
    data class Failed(val reason: String) : CascadeDeleteResult
}
