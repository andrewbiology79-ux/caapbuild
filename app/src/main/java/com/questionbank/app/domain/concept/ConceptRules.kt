package com.questionbank.app.domain.concept

import com.questionbank.app.domain.hierarchy.HierarchyName

/** Pure rules of concept content, shared by both scopes. */
object ConceptRules {
    /** Category names: NFC, single spaces, trimmed (the same cleaning as subject and chapter names). */
    fun cleanName(raw: String): String = HierarchyName.clean(raw)

    /**
     * The parts as they will be stored: blank TEXT / HEADING boxes and IMAGE parts without a picture are dropped,
     * a heading becomes one clean line, body text is kept exactly as typed, and a part never carries both text and picture.
     */
    fun normalizeParts(parts: List<ConceptPart>): List<ConceptPart> = parts.mapNotNull { part ->
        when (part.kind) {
            ConceptPartKind.TEXT -> part.text?.takeIf { it.isNotBlank() }?.let { part.copy(text = it, imageId = null) }
            ConceptPartKind.HEADING -> HierarchyName.clean(part.text.orEmpty()).takeIf { it.isNotEmpty() }
                ?.let { part.copy(text = it, imageId = null) }
            ConceptPartKind.IMAGE -> part.imageId?.takeIf { it.isNotBlank() }?.let { part.copy(text = null, imageId = it) }
        }
    }
}
