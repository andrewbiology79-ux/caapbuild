package com.questionbank.app.domain.saved

/** Stable snapshot for a complete saved MCQ. CQ k/kh bookmarks remain in SavedCqPartStore. */
data class SavedQuestion(
    val bookmarkId: String,
    val sourceScope: String,
    val sourceQuestionId: String,
    val sourceContainerId: String,
    val sourceSubjectId: String,
    val groupKey: String,
    val partLabel: String,
    val questionText: String,
    val stimulusText: String,
    val subjectName: String,
    val chapterName: String,
    val typeName: String,
    val optionA: String = "",
    val optionB: String = "",
    val optionC: String = "",
    val optionD: String = "",
    val correctOption: Int = -1,
    val explanation: String = "",
    val savedAt: Long,
)

object SavedQuestionScope {
    const val MCQ = "mcq"
}

interface SavedQuestionRepository {
    fun observeAll(): kotlinx.coroutines.flow.Flow<List<SavedQuestion>>
    suspend fun isSaved(bookmarkId: String): Boolean
    suspend fun save(question: SavedQuestion)
    suspend fun remove(bookmarkId: String): Boolean
    suspend fun toggle(question: SavedQuestion): Boolean
    suspend fun clearAll(): Int
}
