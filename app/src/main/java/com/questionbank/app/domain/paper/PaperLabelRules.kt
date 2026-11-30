package com.questionbank.app.domain.paper

/**
 * Plan 2026-11-30, step A: the short name ("tag") of a question paper is the category name, a dash and a running Bengali
 * number, for example "মডেল টেস্ট-১". The number continues after the highest number already used inside that category
 * (same rule as the old web app). Pure Kotlin, so a JVM test covers it.
 *
 * Only names that really look like "<category>-<number>" count; any other short name (empty, typed by hand, left from a
 * renamed category) is ignored when the next number is chosen.
 */
object PaperLabelRules {
    private const val BENGALI_ZERO = '\u09E6'
    private const val BENGALI_NINE = '\u09EF'

    /** "<category>-<Bengali number>", e.g. format("মডেল টেস্ট", 12) = "মডেল টেস্ট-১২". */
    fun format(categoryName: String, number: Long): String =
        categoryName.trim() + "-" + toBengaliDigits(number.toString())

    /**
     * The number inside [shortName] when it is exactly "<categoryName>-<digits>" (Bengali or Latin digits), else null.
     * "মডেল টেস্ট-১০" -> 10; "মডেল টেস্ট-১x", "মডেল টেস্ট-", "অন্য-১" -> null.
     */
    fun labelNumber(shortName: String, categoryName: String): Long? {
        val prefix = categoryName.trim() + "-"
        val name = shortName.trim()
        if (prefix.length == 1 || !name.startsWith(prefix)) return null
        val rest = toLatinDigits(name.substring(prefix.length)).trim()
        if (rest.isEmpty() || rest.length > 15 || rest.any { it !in '0'..'9' }) return null
        return rest.toLongOrNull()
    }

    /** The label for the next paper of the category: one more than the highest number in [existingShortNames] (1 when none). */
    fun nextLabel(categoryName: String, existingShortNames: Collection<String>): String {
        var max = 0L
        for (name in existingShortNames) {
            val n = labelNumber(name, categoryName) ?: continue
            if (n > max) max = n
        }
        return format(categoryName, max + 1)
    }

    /**
     * The short name after the category was renamed: a name that followed the rule under [oldCategoryName] keeps its number
     * under [newCategoryName]; any other name is returned unchanged.
     */
    fun relabelForRename(shortName: String, oldCategoryName: String, newCategoryName: String): String {
        val n = labelNumber(shortName, oldCategoryName) ?: return shortName
        return format(newCategoryName, n)
    }

    private fun toBengaliDigits(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') BENGALI_ZERO + (c - '0') else c)
        return out.toString()
    }

    private fun toLatinDigits(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in BENGALI_ZERO..BENGALI_NINE) '0' + (c - BENGALI_ZERO) else c)
        return out.toString()
    }
}
