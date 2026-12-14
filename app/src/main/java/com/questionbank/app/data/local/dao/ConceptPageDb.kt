package com.questionbank.app.data.local.dao

import androidx.room.ColumnInfo

/** One row of the card order of a container (ids only). Rows come in the order of the card list. */
data class ConceptCardOrderDb(
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "question_id") val questionId: String,
)

/**
 * One part of one concept together with the concept and its category colour (archived categories included): the
 * all-concepts page reads concepts and parts with ONE query. A concept without parts (not normally stored) comes as one
 * row with the part columns null.
 */
data class ConceptPageRowDb(
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "question_id") val questionId: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "category_name") val categoryName: String?,
    @ColumnInfo(name = "color") val color: String?,
    @ColumnInfo(name = "part_id") val partId: String?,
    @ColumnInfo(name = "part_type") val partType: String?,
    @ColumnInfo(name = "text_content") val textContent: String?,
    @ColumnInfo(name = "image_id") val imageId: String?,
)
