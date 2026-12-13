package com.questionbank.app.ui.hierarchy

import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.ui.format.toBengali

/**
 * Pure helpers of the list screens (no Android classes, so they run in plain JVM unit tests).
 */

/** Moves the item at [index] by [delta] places (-1 = up, +1 = down). Out-of-range moves return the list unchanged. */
fun <T> List<T>.moved(index: Int, delta: Int): List<T> {
    val target = index + delta
    if (index !in indices || target !in indices || delta == 0) return this
    val out = toMutableList()
    val item = out.removeAt(index)
    out.add(target, item)
    return out
}

/** The line under a card's name: "২ টি অধ্যায় · ১৪ টি প্রশ্ন" ([childUnit] is null for topics). */
fun countLine(row: HierarchyRow, childUnit: String?): String {
    val parts = ArrayList<String>(2)
    if (childUnit != null) parts += "${row.childCount.toBengali()} টি $childUnit"
    parts += "${row.questionCount.toBengali()} টি প্রশ্ন"
    return parts.joinToString(" · ")
}

/**
 * Text of the dialog shown when delete is refused because the item is not empty (ADR-010).
 * Questions come first in the hint: while any question exists below, deleting the inner items is not possible either.
 */
fun blockedDeleteText(row: HierarchyRow, childUnit: String?): String {
    val what = ArrayList<String>(2)
    if (childUnit != null && row.childCount > 0) what += "${row.childCount.toBengali()} টি $childUnit"
    if (row.questionCount > 0) what += "${row.questionCount.toBengali()} টি প্রশ্ন"
    val hint = when {
        row.questionCount > 0 -> "প্রশ্ন মুছে ফেলার সুবিধা পরের সংস্করণে আসছে।"
        childUnit != null && row.childCount > 0 -> "আগে ভেতরের $childUnit মুছে ফেলুন।"
        else -> ""
    }
    val head = "‘${row.name}’ খালি নয়: এতে ${what.joinToString(" ও ")} আছে, তাই মুছে ফেলা যাবে না।"
    return if (hint.isEmpty()) head else "$head $hint"
}

/**
 * Option texts of the Type CQ subject-list header ⋮ menu (plan v3 step 1), in order. Pure, so a JVM unit test can check them.
 * [SUBJECT_MENU_REORDER_INDEX] (step 1) and [SUBJECT_MENU_JSON_INDEX] (step 3) work; the others are grey until their steps (selection: steps 4-6).
 */
fun subjectHeaderMenuLabels(): List<String> = listOf(
    "JSON পেস্ট করে অধ্যায়-টপিক যোগ",
    "ক্রম পরিবর্তন",
    "একাধিক নির্বাচন করুন",
    "নির্বাচিত ডিলিট করুন",
)

/** Index of "JSON পেস্ট করে অধ্যায়-টপিক যোগ" in [subjectHeaderMenuLabels]. */
const val SUBJECT_MENU_JSON_INDEX = 0

/** Index of "ক্রম পরিবর্তন" in [subjectHeaderMenuLabels]. */
const val SUBJECT_MENU_REORDER_INDEX = 1

/** Index of "একাধিক নির্বাচন করুন" in [subjectHeaderMenuLabels] (plan v6 step 4: works). */
const val SUBJECT_MENU_SELECT_INDEX = 2

/** Index of "নির্বাচিত ডিলিট করুন" in [subjectHeaderMenuLabels] (still grey until step 6). */
const val SUBJECT_MENU_DELETE_INDEX = 3

/** Menu text of the delete option: the plain label, or with the selected count ("নির্বাচিত ডিলিট করুন (৩ টি)") once something is selected. */
fun subjectDeleteMenuLabel(selectedCount: Int): String {
    val base = subjectHeaderMenuLabels()[SUBJECT_MENU_DELETE_INDEX]
    return if (selectedCount > 0) "$base (${selectedCount.toBengali()} টি)" else base
}

/** Header title while the multi-select mode is on: "৩ টি নির্বাচিত". */
fun selectionTitle(selectedCount: Int): String = "${selectedCount.toBengali()} টি নির্বাচিত"

/** Adds [id] to [selected], or removes it when it is already there. */
fun toggleSelected(selected: Set<String>, id: String): Set<String> = if (id in selected) selected - id else selected + id

/** True when the list is not empty and every row is selected. */
fun allSelected(selected: Set<String>, rows: List<HierarchyRow>): Boolean = rows.isNotEmpty() && rows.all { it.id in selected }

/** "সব নির্বাচন" selects every row; when every row is already selected it clears the selection. */
fun toggleSelectAll(selected: Set<String>, rows: List<HierarchyRow>): Set<String> =
    if (allSelected(selected, rows)) emptySet() else rows.map { it.id }.toSet()

/** Drops ids whose row is gone (deleted or renumbered by another action), so the count never names a missing item. */
fun pruneSelection(selected: Set<String>, rows: List<HierarchyRow>): Set<String> {
    val present = rows.mapTo(HashSet()) { it.id }
    return selected.filterTo(LinkedHashSet()) { it in present }
}

/** Label of the header button next to the count: "সব নির্বাচন", or "সব বাদ" when everything is already selected. */
fun selectAllLabel(allSelected: Boolean): String = if (allSelected) "সব বাদ" else "সব নির্বাচন"

// ---- delete with contents (plan v7 step 6) ----

/** Names of the selected rows, in list order (not in the order they were ticked). */
fun selectedNames(rows: List<HierarchyRow>, selected: Set<String>): List<String> = rows.filter { it.id in selected }.map { it.name }

/** "২ টি বিষয়, ১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন". */
fun deleteCountsText(counts: DeleteCounts, hasTopics: Boolean = true): String {
    val topics = if (hasTopics) "${counts.topics.toBengali()} টি টপিক, " else ""
    return "${counts.subjects.toBengali()} টি বিষয়, ${counts.chapters.toBengali()} টি অধ্যায়, $topics${counts.questions.toBengali()} টি প্রশ্ন"
}

/** At most this many names are listed in the confirmation; the rest is summed up ("... আরও ৪ টি"). */
const val DELETE_NAMES_SHOWN = 5

/** Body of the confirmation dialog: the names, the numbers and the warning that only a backup brings them back. */
fun deleteConfirmText(names: List<String>, counts: DeleteCounts, hasTopics: Boolean = true): String {
    val shown = names.take(DELETE_NAMES_SHOWN).joinToString("\n") { "• $it" }
    val more = if (names.size > DELETE_NAMES_SHOWN) "\n… আরও ${(names.size - DELETE_NAMES_SHOWN).toBengali()} টি" else ""
    return "$shown$more\n\n${deleteCountsText(counts, hasTopics)} স্থায়ীভাবে মুছে যাবে।\nএই কাজ আর ফেরানো যাবে না; শুধু ব্যাকআপ থেকে ফেরানো যাবে।"
}

const val DELETE_CONFIRM_TITLE = "মুছে ফেলবেন?"
const val DELETE_COUNTING_TEXT = "গণনা হচ্ছে…"
const val DELETE_RUNNING_TEXT = "মুছে ফেলা হচ্ছে… একটু অপেক্ষা করুন।"
const val DELETE_FAILED_TEXT = "মুছে ফেলা যায়নি, কিছুই মোছা হয়নি।"
const val DELETE_NOT_FOUND_TEXT = "বিষয়গুলো আর নেই, কিছুই মোছা হয়নি।"
const val DELETE_COUNT_FAILED_TEXT = "গণনা করা যায়নি, কিছুই মোছা হয়নি।"

/** Result notice: "২ টি বিষয় ও ভেতরের সব মুছে ফেলা হয়েছে (১৪ টি অধ্যায়, ৯০ টি টপিক, ৪৯ টি প্রশ্ন)।" */
fun deleteDoneText(counts: DeleteCounts, hasTopics: Boolean = true): String {
    val topics = if (hasTopics) "${counts.topics.toBengali()} টি টপিক, " else ""
    return "${counts.subjects.toBengali()} টি বিষয় ও ভেতরের সব মুছে ফেলা হয়েছে (${counts.chapters.toBengali()} টি অধ্যায়, $topics${counts.questions.toBengali()} টি প্রশ্ন)।"
}
