package com.questionbank.app.data.local.entity

import androidx.room.ColumnInfo
import androidx.room.Entity
import androidx.room.Index
import androidx.room.PrimaryKey

/** A durable bookmark snapshot. It intentionally has no FK to a source question so a saved item remains readable after source deletion. */
@Entity(
    tableName = "saved_questions",
    indices = [
        Index(value = ["source_scope", "type_name"], name = "index_saved_questions_source_scope_type_name"),
        Index(value = ["source_scope", "subject_name", "chapter_name"], name = "index_saved_questions_scope_subject_chapter"),
        Index(value = ["saved_at"], name = "index_saved_questions_saved_at"),
    ],
)
data class SavedQuestionEntity(
    @PrimaryKey
    @ColumnInfo(name = "bookmark_id")
    val bookmarkId: String,
    @ColumnInfo(name = "source_scope")
    val sourceScope: String,
    @ColumnInfo(name = "source_question_id")
    val sourceQuestionId: String,
    @ColumnInfo(name = "source_container_id", defaultValue = "''")
    val sourceContainerId: String = "",
    @ColumnInfo(name = "source_subject_id", defaultValue = "''")
    val sourceSubjectId: String = "",
    @ColumnInfo(name = "group_key", defaultValue = "''")
    val groupKey: String = "",
    @ColumnInfo(name = "part_label", defaultValue = "''")
    val partLabel: String = "",
    @ColumnInfo(name = "question_text")
    val questionText: String,
    @ColumnInfo(name = "stimulus_text", defaultValue = "''")
    val stimulusText: String = "",
    @ColumnInfo(name = "subject_name", defaultValue = "''")
    val subjectName: String = "",
    @ColumnInfo(name = "chapter_name", defaultValue = "''")
    val chapterName: String = "",
    @ColumnInfo(name = "type_name", defaultValue = "''")
    val typeName: String = "",
    @ColumnInfo(name = "option_a", defaultValue = "''")
    val optionA: String = "",
    @ColumnInfo(name = "option_b", defaultValue = "''")
    val optionB: String = "",
    @ColumnInfo(name = "option_c", defaultValue = "''")
    val optionC: String = "",
    @ColumnInfo(name = "option_d", defaultValue = "''")
    val optionD: String = "",
    @ColumnInfo(name = "correct_option", defaultValue = "-1")
    val correctOption: Int = -1,
    @ColumnInfo(name = "explanation", defaultValue = "''")
    val explanation: String = "",
    @ColumnInfo(name = "saved_at")
    val savedAt: Long,
)
