package com.questionbank.app.domain.concept

/** One entry of the heading index at the top of the concept window. [partIndex] is the position in the part list (for scrolling). */
data class ConceptHeading(val partIndex: Int, val title: String)

/** How the concept button of a card looks (plan §1.1). Pure data, so the rule can be tested without a screen. */
enum class ConceptButtonState {
    /** No concept: grey. */
    NONE,

    /** A concept with a category: the category colour. */
    COLORED,

    /** A concept without a category (or whose category was deleted): grey, with a small filled dot. */
    UNCATEGORIZED,
}

/** Pure rules of the concept window and the card button (step C2). */
object ConceptView {
    /** The heading index: every HEADING part in order, with its position in [parts]. Blank headings are skipped. */
    fun headings(parts: List<ConceptPart>): List<ConceptHeading> =
        parts.mapIndexedNotNull { index, part ->
            if (part.kind == ConceptPartKind.HEADING) {
                part.text?.trim()?.takeIf { it.isNotEmpty() }?.let { ConceptHeading(index, it) }
            } else {
                null
            }
        }

    fun buttonState(badge: ConceptBadge?): ConceptButtonState = when {
        badge == null -> ConceptButtonState.NONE
        parseRgb(badge.color) != null -> ConceptButtonState.COLORED
        else -> ConceptButtonState.UNCATEGORIZED
    }

    /**
     * "#RRGGBB" as 0xRRGGBB, or null when [hex] is null or not exactly that form. A colour outside the palette is
     * treated as no colour (plan §3.3: "প্যালেটের বাইরের মান পড়লে ধূসর").
     */
    fun parseRgb(hex: String?): Int? {
        val canonical = hex?.let(ConceptPalette::canonical) ?: return null
        return canonical.substring(1).toIntOrNull(16)
    }

    /** True when text on [rgb] should be black (light background); false when it should be white. */
    fun useDarkTextOn(rgb: Int): Boolean {
        val r = (rgb shr 16) and 0xFF
        val g = (rgb shr 8) and 0xFF
        val b = rgb and 0xFF
        // Perceived brightness (ITU-R BT.601), 0..255. Of the 12 palette colours only yellow (177) and olive (143) come out above the line; the next one, orange, is 116.
        val brightness = (299 * r + 587 * g + 114 * b) / 1000.0
        return brightness > 130.0
    }
}
