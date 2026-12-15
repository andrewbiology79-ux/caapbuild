package com.questionbank.app.domain.concept

import com.questionbank.app.ui.format.toBengali

/**
 * What the JSON paste dialog of the concept window decides and says (step C6-খ). Pure Kotlin, so the decisions can be tested on the
 * JVM; the dialog and the ViewModel only call these. Nothing here writes anything.
 */
object ConceptJsonPasteRules {
    /** The answers the person may give for this category state: a missing name may be created or left out, an archived one only left out. */
    fun choicesFor(match: ConceptJsonCategoryMatch?): List<ConceptJsonCategoryChoice> = when (match) {
        is ConceptJsonCategoryMatch.Missing -> listOf(ConceptJsonCategoryChoice.CREATE, ConceptJsonCategoryChoice.WITHOUT)
        is ConceptJsonCategoryMatch.Archived -> listOf(ConceptJsonCategoryChoice.WITHOUT)
        else -> emptyList()
    }

    /** True when the person must pick between [ConceptJsonCategoryChoice.CREATE] and [ConceptJsonCategoryChoice.WITHOUT] before adding. */
    fun mustChoose(match: ConceptJsonCategoryMatch?): Boolean = match is ConceptJsonCategoryMatch.Missing

    /**
     * The choice that goes to [ConceptJsonImporter.apply]. An archived category has one possible answer (without), so no click is
     * needed for it; a missing one needs the person's own pick; the other states need no choice.
     */
    fun effectiveChoice(match: ConceptJsonCategoryMatch?, chosen: ConceptJsonCategoryChoice?): ConceptJsonCategoryChoice? = when (match) {
        is ConceptJsonCategoryMatch.Archived -> ConceptJsonCategoryChoice.WITHOUT
        is ConceptJsonCategoryMatch.Missing -> chosen
        else -> null
    }

    /** A choice left over from an earlier text is dropped when the new category state does not offer it. */
    fun keepChoice(match: ConceptJsonCategoryMatch?, chosen: ConceptJsonCategoryChoice?): ConceptJsonCategoryChoice? =
        chosen?.takeIf { it in choicesFor(match) }

    /** The "যোগ করুন" button: a clean paste, a known category state, a choice where one is needed, and nothing running. */
    fun canSubmit(draft: ConceptJsonDraft?, match: ConceptJsonCategoryMatch?, chosen: ConceptJsonCategoryChoice?, busy: Boolean): Boolean {
        if (busy || draft == null || match == null) return false
        return !mustChoose(match) || chosen != null
    }

    /** "২টি হেডিং, ৩টি লেখা" — the counts of what will be stored. */
    fun countsLine(draft: ConceptJsonDraft): String =
        "${draft.headingCount.toBengali()}টি হেডিং, ${draft.textCount.toBengali()}টি লেখা"

    /** The category line of the preview; null while the state is not known yet. */
    fun categoryLine(match: ConceptJsonCategoryMatch?): String? = when (match) {
        null -> null
        ConceptJsonCategoryMatch.NoneNamed -> "ক্যাটাগরি: নেই (ক্যাটাগরিহীন যোগ হবে)"
        is ConceptJsonCategoryMatch.Found -> "ক্যাটাগরি: ${match.category.name}"
        is ConceptJsonCategoryMatch.Archived -> "ক্যাটাগরি \"${match.category.name}\" আর্কাইভে আছে, তাই এই কনসেপ্ট ক্যাটাগরিহীন যোগ হবে।"
        is ConceptJsonCategoryMatch.Missing -> "ক্যাটাগরি \"${match.name}\" নামে কোনো ক্যাটাগরি নেই। কী করবেন বাছুন:"
    }

    fun choiceLabel(choice: ConceptJsonCategoryChoice, name: String): String = when (choice) {
        ConceptJsonCategoryChoice.CREATE -> "\"$name\" নামে নতুন ক্যাটাগরি বানাও"
        ConceptJsonCategoryChoice.WITHOUT -> "ক্যাটাগরিহীন রাখো"
    }

    const val REPLACE_TITLE = "পুরোনো কনসেপ্ট বদলাবেন?"
    const val REPLACE_TEXT =
        "এই কার্ডে আগে থেকেই একটি কনসেপ্ট আছে। যোগ করলে পুরোনো কনসেপ্ট (লেখা, হেডিং ও ছবিসহ) মুছে নতুনটি বসবে। এটি ফেরানো যাবে না।"
    const val CATEGORY_CHANGED = "ক্যাটাগরির অবস্থা বদলে গেছে। আবার বেছে যোগ করুন।"
    const val CATEGORY_UNREADABLE = "ক্যাটাগরির তালিকা পড়া যায়নি। আবার চেষ্টা করুন।"
    const val PICTURE_HINT = "ছবি JSON দিয়ে আসে না; কনসেপ্ট যোগের পরে এডিটরে ছবি যোগ করুন।"

    /** The short message shown after a successful paste. */
    fun doneText(createdCategoryName: String?): String =
        if (createdCategoryName != null) "কনসেপ্ট যোগ হয়েছে। নতুন ক্যাটাগরি \"$createdCategoryName\" বানানো হয়েছে।" else "কনসেপ্ট যোগ হয়েছে।"
}
