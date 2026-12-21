package com.questionbank.app.domain.concept

import com.questionbank.app.domain.editor.EditorMode
import org.json.JSONArray
import org.json.JSONObject

/**
 * An unsaved concept-editor session of one card, as it is kept in app_metadata (key: CqScopeSpec.conceptDraftKey).
 * [baseUpdatedAt] is the concept's updated_at when editing began (null for a card that had no concept): if it differs
 * from the stored concept later, the concept was changed elsewhere while the draft waited.
 */
data class ConceptEditorDraft(
    val groupKey: String,
    val categoryId: String?,
    val mode: EditorMode,
    val parts: List<ConceptEditorPart>,
    val baseUpdatedAt: Long?,
) {
    fun imageIds(): Set<String> = parts.mapNotNull { it.imageId?.takeIf(String::isNotBlank) }.toSet()
}

object ConceptEditorDraftCodec {
    private const val VERSION = 1

    fun encode(draft: ConceptEditorDraft): String = JSONObject()
        .put("schemaVersion", VERSION)
        .put("groupKey", draft.groupKey)
        .put("categoryId", draft.categoryId ?: JSONObject.NULL)
        .put("mode", draft.mode.name)
        .put("baseUpdatedAt", draft.baseUpdatedAt ?: JSONObject.NULL)
        .put(
            "parts",
            JSONArray().apply {
                draft.parts.forEach { part ->
                    put(
                        JSONObject()
                            .put("key", part.key)
                            .put("kind", part.kind.name)
                            .put("text", part.text)
                            .put("imageId", part.imageId ?: JSONObject.NULL)
                            .put("savedId", part.savedId),
                    )
                }
            },
        )
        .toString()

    /** Null when [raw] is not a readable draft of this version (the caller then ignores it). */
    fun decode(raw: String?): ConceptEditorDraft? {
        if (raw.isNullOrBlank()) return null
        return try {
            val root = JSONObject(raw)
            if (root.optInt("schemaVersion", 0) != VERSION) return null
            val array = root.getJSONArray("parts")
            val parts = List(array.length()) { index ->
                val row = array.getJSONObject(index)
                ConceptEditorPart(
                    key = row.getString("key"),
                    kind = ConceptPartKind.entries.firstOrNull { it.name == row.optString("kind") } ?: ConceptPartKind.TEXT,
                    text = row.optString("text"),
                    imageId = if (row.isNull("imageId")) null else row.optString("imageId").takeIf { it.isNotBlank() },
                    savedId = row.optString("savedId"),
                )
            }
            if (parts.isEmpty() || parts.map { it.key }.distinct().size != parts.size) return null
            ConceptEditorDraft(
                groupKey = root.getString("groupKey"),
                categoryId = if (root.isNull("categoryId")) null else root.optString("categoryId").takeIf { it.isNotBlank() },
                mode = runCatching { EditorMode.valueOf(root.optString("mode", "MINIMUM")) }.getOrDefault(EditorMode.MINIMUM),
                parts = parts,
                baseUpdatedAt = if (root.isNull("baseUpdatedAt")) null else root.optLong("baseUpdatedAt"),
            )
        } catch (_: Exception) {
            null
        }
    }
}

/** Pictures held by unsaved concept drafts (unreadable drafts hold none). */
fun conceptDraftImageIds(raws: List<String>): List<String> =
    raws.flatMap { ConceptEditorDraftCodec.decode(it)?.imageIds().orEmpty() }
