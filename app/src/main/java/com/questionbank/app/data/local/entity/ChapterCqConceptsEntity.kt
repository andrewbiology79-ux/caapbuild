package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * One concept per card, Chapter CQ scope. A card with a stimulus is identified by [stimulusId]; a stand-alone
 * question card (no stimulus) by [questionId]. Exactly one of the two is set (CHECK emulated by trigger).
 * Deleting the card deletes the concept (CASCADE); deleting the category only clears [categoryId] (SET NULL).
 */
@Entity(
    tableName = "chapter_cq_concepts",
    primaryKeys = ["concept_id"],
    foreignKeys = [
        ForeignKey(
            entity = ChapterCqStimuliEntity::class,
            parentColumns = ["stimulus_id"],
            childColumns = ["stimulus_id"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChapterCqQuestionsEntity::class,
            parentColumns = ["question_id"],
            childColumns = ["question_id"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChapterCqConceptCategoriesEntity::class,
            parentColumns = ["category_id"],
            childColumns = ["category_id"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.SET_NULL,
        ),
    ],
    indices = [
        Index(value = ["stimulus_id"], unique = true),
        Index(value = ["question_id"], unique = true),
        Index(value = ["category_id"], unique = false),
    ],
)
data class ChapterCqConceptsEntity(
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "stimulus_id") val stimulusId: String?,
    @ColumnInfo(name = "question_id") val questionId: String?,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
