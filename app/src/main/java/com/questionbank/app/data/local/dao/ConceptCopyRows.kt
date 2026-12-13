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
