package com.questionbank.app.domain.cq

/** CQ category fields shared by card chips, filter sheets and category-management surfaces. */
data class CqCategory(
    val id: String,
    val name: String,
    val archived: Boolean,
    val description: String = "",
    val color: String = "",
    val icon: String = "",
    val sortOrder: Long = 0L,
)

/** Question-type option; Chapter CQ derives these from its fixed ক/খ/গ/ঘ label rules. */
data class CqQuestionTypeOption(
    val id: String,
    val label: String,
    val active: Boolean = true,
    val code: String = "",
    val sortOrder: Long = 0L,
)

/** A breadcrumb item contains a stable id and its display label; navigation is decided by the host screen. */
data class CqCrumb(
    val id: String,
    val label: String,
    val level: Int,
)
