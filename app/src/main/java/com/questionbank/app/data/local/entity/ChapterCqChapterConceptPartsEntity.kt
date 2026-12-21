package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/**
 * Ordered part of a concept, Chapter CQ scope: TEXT (formulas allowed), HEADING (one level) or IMAGE.
 * Images live in the existing chapter_cq_images catalogue; RESTRICT keeps a used image from being deleted by accident.
 * TEXT/HEADING need [textContent] and no [imageId]; IMAGE needs [imageId] and no [textContent] (CHECK emulated by trigger).
 */
@Entity(
    tableName = "chapter_cq_chapter_concept_parts",
    primaryKeys = ["part_id"],
    foreignKeys = [
        ForeignKey(
            entity = ChapterCqChapterConceptsEntity::class,
            parentColumns = ["concept_id"],
            childColumns = ["concept_id"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.CASCADE,
        ),
        ForeignKey(
            entity = ChapterCqImagesEntity::class,
            parentColumns = ["image_id"],
            childColumns = ["image_id"],
            onUpdate = ForeignKey.CASCADE,
            onDelete = ForeignKey.RESTRICT,
        ),
    ],
    indices = [
        Index(value = ["concept_id", "position"], unique = true),
        Index(value = ["image_id"], unique = false),
    ],
)
data class ChapterCqChapterConceptPartsEntity(
    @ColumnInfo(name = "part_id") val partId: String,
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "position") val position: Long,
    @ColumnInfo(name = "part_type") val partType: String,
    @ColumnInfo(name = "text_content") val textContent: String?,
    @ColumnInfo(name = "image_id") val imageId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
)
