package com.questionbank.app.domain.model

data class PaperCategorySummary(
    val categoryId: String,
    val name: String,
    val sortOrder: Long,
    val isSystem: Boolean,
    val paperCount: Int,
    val questionCount: Int,
)

data class PaperListSummary(
    val paperId: String,
    val title: String,
    val subjectLine: String,
    val sortOrder: Long,
    val questionCount: Int,
)

/** One card of the Create list (plan 2026-11-30, step A): papers of every category, newest first. [questionCount] counts whole CQs. */
data class PaperCardSummary(
    val paperId: String,
    val categoryId: String,
    val shortName: String,
    val title: String,
    val subjectLine: String,
    val totalMarks: Double?,
    val questionCount: Int,
    val createdAt: Long,
)
