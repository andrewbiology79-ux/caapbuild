package com.questionbank.app.domain.search

/** A chapter of either scope, as the "অধ্যায়" dropdown lists it. */
data class FilterChapterOption(val ref: FilterRef, val subject: FilterRef, val name: String, val subjectName: String)

/** A Type CQ topic, as the "টাইপ" dropdown lists it. */
data class FilterTopicOption(val id: String, val chapter: FilterRef, val name: String, val chapterName: String)

/** The choices that come from the database, in the order of the question lists. */
data class FilterOptions(
    val chapters: List<FilterChapterOption> = emptyList(),
    val topics: List<FilterTopicOption> = emptyList(),
    /** Years used by any board tag, newest first. */
    val years: List<Int> = emptyList(),
    /** Paper categories as (id, name). */
    val paperCategories: List<Pair<String, String>> = emptyList(),
)
