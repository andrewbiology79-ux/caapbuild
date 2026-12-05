package com.questionbank.app.domain.paper

import com.questionbank.app.domain.model.PaperCardSummary
import java.util.Calendar
import java.util.TimeZone

/** A paper category as the Create list needs it (the ViewModel maps the database row to this). */
data class CreateCategory(val categoryId: String, val name: String, val isSystem: Boolean)

/** One category chip above the Create list. [categoryId] null is the "সব" (all) chip. */
data class CreateCategoryChip(val categoryId: String?, val name: String, val count: Int)

/**
 * Plan 2026-11-30, step B: the pure rules of the Create list (chips with counts, which chip is really selected, the cards
 * that are shown, and the Bengali texts of a card). No Android classes, so a JVM test covers all of it.
 */
object CreateListRules {
    private val BENGALI_MONTHS = listOf(
        "জানুয়ারি", "ফেব্রুয়ারি", "মার্চ", "এপ্রিল", "মে", "জুন",
        "জুলাই", "আগস্ট", "সেপ্টেম্বর", "অক্টোবর", "নভেম্বর", "ডিসেম্বর",
    )

    /**
     * "সব" first, then every category in the given order, each with the number of [cards] it holds. A category without papers is
     * kept (so a new category can be seen) except the permanent uncategorized one, which would only add noise.
     */
    fun chips(categories: List<CreateCategory>, cards: List<PaperCardSummary>): List<CreateCategoryChip> {
        val countOf = cards.groupingBy { it.categoryId }.eachCount()
        val out = ArrayList<CreateCategoryChip>(categories.size + 1)
        out.add(CreateCategoryChip(null, "সব", cards.size))
        for (category in categories) {
            val count = countOf[category.categoryId] ?: 0
            if (count == 0 && category.isSystem) continue
            out.add(CreateCategoryChip(category.categoryId, category.name, count))
        }
        return out
    }

    /** The selected chip's category id, or null ("সব") when that category has no chip any more (deleted, or the system one emptied). */
    fun effectiveSelection(selectedCategoryId: String?, chips: List<CreateCategoryChip>): String? =
        if (selectedCategoryId != null && chips.any { it.categoryId == selectedCategoryId }) selectedCategoryId else null

    /** The cards of the selected category; every card for null. The order of [cards] (newest first) is kept. */
    fun visibleCards(cards: List<PaperCardSummary>, selectedCategoryId: String?): List<PaperCardSummary> =
        if (selectedCategoryId == null) cards else cards.filter { it.categoryId == selectedCategoryId }

    /** "সব (৩)" or "মডেল টেস্ট (২)". */
    fun chipLabel(chip: CreateCategoryChip): String = "${chip.name} (${bengali(chip.count.toString())})"

    /** "তৈরি প্রশ্নপত্রের তালিকা (৩টি)". */
    fun listTitle(count: Int): String = "তৈরি প্রশ্নপত্রের তালিকা (${bengali(count.toString())}টি)"

    /** "৫০" for 50.0, "২৫.৫" for 25.5; null when the paper has no total marks yet. */
    fun marksText(totalMarks: Double?): String? {
        if (totalMarks == null || totalMarks.isNaN() || totalMarks.isInfinite()) return null
        val plain = if (totalMarks % 1.0 == 0.0) totalMarks.toLong().toString() else totalMarks.toString()
        return bengali(plain)
    }

    /** "৭" (the number of whole CQs of the paper). */
    fun questionCountText(count: Int): String = bengali(count.toString())

    /** "২৯ নভেম্বর ২০২৬" in [zone] (the phone's zone by default). */
    fun dateText(millis: Long, zone: TimeZone = TimeZone.getDefault()): String {
        val calendar = Calendar.getInstance(zone)
        calendar.timeInMillis = millis
        val day = calendar.get(Calendar.DAY_OF_MONTH)
        val month = BENGALI_MONTHS[calendar.get(Calendar.MONTH)]
        val year = calendar.get(Calendar.YEAR)
        return "${bengali(day.toString())} $month ${bengali(year.toString())}"
    }

    private fun bengali(text: String): String {
        val out = StringBuilder(text.length)
        for (c in text) out.append(if (c in '0'..'9') '\u09E6' + (c - '0') else c)
        return out.toString()
    }
}
