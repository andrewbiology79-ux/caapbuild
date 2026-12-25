package com.questionbank.app.domain.question

import java.util.Base64

/** A separately saved CQ sub-question snapshot. The store currently prunes it when its source sub-question is deleted. */
data class SavedCqPart(
    val scope: String,
    val subjectId: String,
    val containerId: String,
    val groupKey: String,
    val questionId: String,
    val label: String,
    val questionText: String,
    val stimulusText: String,
    val subjectName: String,
    val containerName: String,
    val typeName: String,
    val savedAt: Long,
    /** Chapter ancestor used by the Saved library chapter-wise view; empty for legacy bookmarks. */
    val chapterName: String = "",
) {
    val key: String get() = "$scope|$questionId"

    companion object {
        const val TYPE_CQ = "TYPE_CQ"
        const val CHAPTER_CQ = "CHAPTER_CQ"
        const val METADATA_KEY = "saved_cq_parts:v1"

        fun isValid(item: SavedCqPart): Boolean =
            item.scope in setOf(TYPE_CQ, CHAPTER_CQ) &&
                (item.scope == TYPE_CQ || item.subjectId.isNotBlank()) && item.containerId.isNotBlank() &&
                item.groupKey.length > 2 && (item.groupKey.startsWith("s-") || item.groupKey.startsWith("q-")) &&
                item.questionId.isNotBlank() && item.label in setOf("ক", "খ") && item.questionText.isNotBlank()

        /** Stable line encoding: all user text is URL-safe Base64 so delimiters/newlines in formulas remain intact. */
        fun encode(items: List<SavedCqPart>): String = items
            .filter(::isValid)
            .distinctBy { it.key }
            .joinToString("\n") { item ->
                listOf(
                    item.scope, item.subjectId, item.containerId, item.groupKey, item.questionId,
                    item.label, item.questionText, item.stimulusText, item.subjectName,
                    item.containerName, item.typeName, item.chapterName, item.savedAt.toString(),
                ).joinToString("|") { value ->
                    Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))
                }
            }

        fun decode(raw: String?): List<SavedCqPart> {
            if (raw.isNullOrBlank()) return emptyList()
            return raw.lineSequence().mapNotNull { line ->
                runCatching {
                    val fields = line.split('|')
                    if (fields.size !in 12..13) return@runCatching null
                    val values = fields.map { encoded ->
                        String(Base64.getUrlDecoder().decode(encoded), Charsets.UTF_8)
                    }
                    SavedCqPart(
                        scope = values[0], subjectId = values[1], containerId = values[2], groupKey = values[3],
                        questionId = values[4], label = values[5], questionText = values[6], stimulusText = values[7],
                        subjectName = values[8], containerName = values[9], typeName = values[10],
                        chapterName = if (values.size == 13) values[11] else "",
                        savedAt = values[if (values.size == 13) 12 else 11].toLong(),
                    ).takeIf(::isValid)
                }.getOrNull()
            }.distinctBy { it.key }.toList()
        }
    }
}
