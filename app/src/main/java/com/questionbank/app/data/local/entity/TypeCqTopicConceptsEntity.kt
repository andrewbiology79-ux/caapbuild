package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.ForeignKey
import androidx.room.Index

/** The one concept of a topic. Deleting the topic deletes it; deleting the category only clears [categoryId]. */
@Entity(
    tableName = "type_cq_topic_concepts",
    primaryKeys = ["concept_id"],
    foreignKeys = [
        ForeignKey(entity = TypeCqTopicsEntity::class, parentColumns = ["topic_id"], childColumns = ["topic_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.CASCADE),
        ForeignKey(entity = TypeCqConceptCategoriesEntity::class, parentColumns = ["category_id"], childColumns = ["category_id"], onUpdate = ForeignKey.CASCADE, onDelete = ForeignKey.SET_NULL),
    ],
    indices = [Index(value = ["topic_id"], unique = true), Index(value = ["category_id"])],
)
data class TypeCqTopicConceptsEntity(
    @ColumnInfo(name = "concept_id") val conceptId: String,
    @ColumnInfo(name = "topic_id") val topicId: String,
    @ColumnInfo(name = "category_id") val categoryId: String?,
    @ColumnInfo(name = "created_at") val createdAt: Long,
    @ColumnInfo(name = "updated_at") val updatedAt: Long,
)
