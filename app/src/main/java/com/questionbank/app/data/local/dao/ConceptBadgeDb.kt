package com.questionbank.app.data.local.dao

import androidx.room.ColumnInfo

/** One concept of a container with the colour of its category (archived categories included). */
data class ConceptBadgeDb(
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "question_id") val questionId: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "color") val color: String?,
)
