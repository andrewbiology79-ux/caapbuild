package com.questionbank.app.data.local.dao

/**
 * One concept part of a card copy (plan §3.5). The part id is new; an image part points at the SAME image row as the
 * source part, so no picture file is duplicated and the image usage count goes up by one.
 */
data class NewConceptPartCopy(
    val partId: String,
    val partType: String,
    val textContent: String?,
    val imageId: String?,
)

/**
 * The concept that travels with a copied card. It is written by the same Room transaction that writes the new card
 * (insertGroup / saveChapterGroup), so a copied card without its concept, or the reverse, cannot be stored.
 */
data class NewConceptCopy(
    val conceptId: String,
    val categoryId: String?,
    val parts: List<NewConceptPartCopy>,
)

/**
 * Result of the "soft" import door of insertGroup / saveChapterGroup (plan ফ৪). [NotWritten]: the card was refused before the first
 * write (the same cases where insertGroup answers false). [Written]: the card is stored; [conceptParts] parts of the concept were
 * stored with it, or the concept was left out whole and [conceptSkipped] says why.
 */
sealed interface GroupInsertResult {
    data object NotWritten : GroupInsertResult
    data class Written(val conceptParts: Int, val conceptSkipped: String?) : GroupInsertResult
}

/** Plan ফ৪: the checks a concept must pass before the import door writes it. Null = acceptable. Pure Kotlin. */
object ImportConceptCheck {
    private val TEXT_KINDS = setOf("TEXT", "HEADING")

    /** [imageExists] is asked for each image part's image id. [hasOwner]: a stimulus, or exactly one stand-alone question. */
    suspend fun refusal(concept: NewConceptCopy, hasOwner: Boolean, imageExists: suspend (String) -> Boolean): String? {
        if (concept.parts.isEmpty()) return "কনসেপ্টে কোনো অংশ নেই"
        if (concept.conceptId.isBlank()) return "কনসেপ্টের আইডি ফাঁকা"
        if (!hasOwner) return "কনসেপ্ট বাঁধার মতো একটি কার্ড নেই (উদ্দীপক ছাড়া একাধিক দাগ)"
        if (concept.parts.any { it.partId.isBlank() } || concept.parts.map { it.partId }.distinct().size != concept.parts.size) {
            return "কনসেপ্টের অংশের আইডি ঠিক নয়"
        }
        concept.parts.forEachIndexed { index, part ->
            val at = "কনসেপ্টের ${index + 1} নম্বর অংশ"
            when {
                part.partType in TEXT_KINDS -> {
                    if (part.textContent.isNullOrBlank() || part.imageId != null) return "$at: লেখা ফাঁকা বা ছবি মেশানো"
                }
                part.partType == "IMAGE" -> {
                    val id = part.imageId
                    if (id.isNullOrBlank() || part.textContent != null) return "$at: ছবির আইডি নেই বা লেখা মেশানো"
                    if (!imageExists(id)) return "$at: ছবি ডাটাবেসে পাওয়া যায়নি"
                }
                else -> return "$at: অংশের ধরন অচেনা (${part.partType})"
            }
        }
        return null
    }
}
