package com.questionbank.app.domain.concept

import com.questionbank.app.domain.editor.EditorMode

/** One box of the concept editor. [key] is the box's identity on screen; [savedId] is the stored part id ("" for a new box). */
data class ConceptEditorPart(
    val key: String,
    val kind: ConceptPartKind,
    val text: String = "",
    val imageId: String? = null,
    val savedId: String = "",
)

/** What a concept holds, as it would be stored. Two editors with the same signature have nothing to save. */
data class ConceptSignature(val parts: List<ConceptPart>, val categoryId: String?)

/**
 * The state of the concept editor of ONE card (step C3-ক). Pure: no Android, no database. Every change returns a new
 * state; the new box keys come from the caller, so tests need no randomness. The editor always shows at least one box.
 */
data class ConceptEditorState(
    val groupKey: String,
    val parts: List<ConceptEditorPart>,
    val categoryId: String?,
    val mode: EditorMode = EditorMode.MINIMUM,
    /** What is stored now (empty for a card without a concept); "unsaved changes" means the editor differs from it. */
    val baseline: ConceptSignature = ConceptSignature(emptyList(), null),
) {
    init {
        require(parts.isNotEmpty()) { "The concept editor always has at least one box" }
        require(parts.map { it.key }.distinct().size == parts.size) { "Box keys must be unique" }
    }

    fun signature(): ConceptSignature = ConceptSignature(
        ConceptRules.normalizeParts(toParts()).map { it.copy(id = "") },
        categoryId,
    )

    /** True when saving would change something. A blank box that was added and left empty is not a change. */
    val isDirty: Boolean get() = signature() != baseline

    /** The parts to hand to ConceptRepository.save: blank boxes are dropped there; kept boxes carry their stored id. */
    fun toParts(): List<ConceptPart> = parts.map { part ->
        ConceptPart(
            kind = part.kind,
            text = if (part.kind == ConceptPartKind.IMAGE) null else part.text,
            imageId = if (part.kind == ConceptPartKind.IMAGE) part.imageId else null,
            id = part.savedId,
        )
    }

    fun savableParts(): List<ConceptPart> = ConceptRules.normalizeParts(toParts())

    /**
     * Puts [part] right before the box [beforeKey]; a null or unknown [beforeKey] puts it at the end. This is how every
     * add button works: a new box lands exactly where the button sits, never at the bottom by force.
     */
    private fun insertBefore(beforeKey: String?, part: ConceptEditorPart): ConceptEditorState {
        val at = parts.indexOfFirst { it.key == beforeKey }.let { if (beforeKey == null || it < 0) parts.size else it }
        return copy(parts = parts.take(at) + part + parts.drop(at))
    }

    /** Adds an empty body box before the box [beforeKey] (null: at the end). */
    fun addText(newKey: String, beforeKey: String? = null): ConceptEditorState =
        insertBefore(beforeKey, ConceptEditorPart(newKey, ConceptPartKind.TEXT))

    /** Adds an empty heading box before the box [beforeKey] (null: at the end). */
    fun addHeading(newKey: String, beforeKey: String? = null): ConceptEditorState =
        insertBefore(beforeKey, ConceptEditorPart(newKey, ConceptPartKind.HEADING))

    /** Adds a picture box before the box [beforeKey] (null: at the end) (step C3-গ). */
    fun addImage(newKey: String, imageId: String, beforeKey: String? = null): ConceptEditorState =
        insertBefore(beforeKey, ConceptEditorPart(newKey, ConceptPartKind.IMAGE, imageId = imageId))

    /**
     * Puts [imageId] into the picture box [key] (step C3-গ-খ). The box keeps its place but counts as a NEW part when saved
     * (its stored id is cleared), so a replaced picture never keeps the stored row of the old one. Anything but a picture box: unchanged.
     */
    fun replaceImage(key: String, imageId: String): ConceptEditorState = copy(
        parts = parts.map {
            if (it.key == key && it.kind == ConceptPartKind.IMAGE && it.imageId != imageId) it.copy(imageId = imageId, savedId = "") else it
        },
    )

    fun editText(key: String, text: String): ConceptEditorState = copy(
        parts = parts.map { if (it.key == key && it.kind != ConceptPartKind.IMAGE) it.copy(text = text) else it },
    )

    /** Removes a box; removing the only box leaves one empty body box. */
    fun remove(key: String, replacementKey: String): ConceptEditorState {
        val left = parts.filterNot { it.key == key }
        return when {
            left.size == parts.size -> this
            left.isEmpty() -> copy(parts = listOf(ConceptEditorPart(replacementKey, ConceptPartKind.TEXT)))
            else -> copy(parts = left)
        }
    }

    fun setCategory(id: String?): ConceptEditorState = copy(categoryId = id)

    fun setMode(next: EditorMode): ConceptEditorState = copy(mode = next)

    /** The image ids used by the boxes (for draft picture bookkeeping). */
    fun imageIds(): Set<String> = parts.mapNotNull { it.imageId?.takeIf(String::isNotBlank) }.toSet()

    companion object {
        /** An editor for [concept]; a null concept gives one empty body box and no category. */
        fun open(groupKey: String, concept: Concept?, newKey: () -> String): ConceptEditorState {
            val baseline = baselineOf(concept)
            val boxes = concept?.parts?.map { part ->
                ConceptEditorPart(newKey(), part.kind, part.text.orEmpty(), part.imageId, part.id)
            }.orEmpty().ifEmpty { listOf(ConceptEditorPart(newKey(), ConceptPartKind.TEXT)) }
            return ConceptEditorState(groupKey, boxes, concept?.categoryId, EditorMode.MINIMUM, baseline)
        }

        fun baselineOf(concept: Concept?): ConceptSignature = ConceptSignature(
            ConceptRules.normalizeParts(concept?.parts.orEmpty()).map { it.copy(id = "") },
            concept?.categoryId,
        )
    }
}
