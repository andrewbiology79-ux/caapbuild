package com.questionbank.app.domain.cq

/**
 * Colours a Type_CQ / Chapter_CQ question (stimulus) category can have. This is separate from the concept
 * category palette on purpose: the two kinds of category share no rows. The empty string means "no colour".
 */
object CategoryPalette {
    val colors: List<String> = listOf(
        "#2E7D32", "#1565C0", "#C62828", "#E65100", "#6A1B9A", "#00695C",
        "#AD1457", "#4E342E", "#283593", "#F9A825", "#9E9D24", "#455A64",
    )

    /** The stored spelling of [color]; "" for no colour; null when it is neither a palette colour nor blank. */
    fun canonical(color: String): String? {
        val c = color.trim()
        if (c.isEmpty()) return ""
        return colors.firstOrNull { it.equals(c, ignoreCase = true) }
    }

    /** RGB int (0xRRGGBB) of a stored colour, or null when the category has no (valid) colour. */
    fun rgb(color: String?): Int? {
        val c = canonical(color.orEmpty()).orEmpty()
        return if (c.isEmpty()) null else c.substring(1).toIntOrNull(16)
    }

    /** True when text on [rgb] should be black (light background). */
    fun useDarkTextOn(rgb: Int): Boolean {
        val r = (rgb shr 16) and 0xFF; val g = (rgb shr 8) and 0xFF; val b = rgb and 0xFF
        return (0.299 * r + 0.587 * g + 0.114 * b) > 160
    }
}
