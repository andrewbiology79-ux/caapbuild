package com.questionbank.app.domain.concept

import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException

/** How the "category" name of a pasted JSON relates to the categories of the card's own scope. */
sealed interface ConceptJsonCategoryMatch {
    /** The JSON names no category. */
    data object NoneNamed : ConceptJsonCategoryMatch

    /** An active category has this name. */
    data class Found(val category: ConceptCategory) : ConceptJsonCategoryMatch

    /** The only category with this name is archived: it is never reused silently and never shown in a list. */
    data class Archived(val category: ConceptCategory) : ConceptJsonCategoryMatch

    /** No category has this name: the person decides ([ConceptJsonCategoryChoice]); nothing is created by itself. */
    data class Missing(val name: String) : ConceptJsonCategoryMatch
}

/** The person's answer when the named category is [ConceptJsonCategoryMatch.Missing] (or archived: only [WITHOUT] is possible). */
enum class ConceptJsonCategoryChoice { CREATE, WITHOUT }

object ConceptJsonCategories {
    /** Names are compared the way the category repository compares them: cleaned, exact. */
    fun match(name: String?, all: List<ConceptCategory>): ConceptJsonCategoryMatch {
        val clean = name?.let(ConceptRules::cleanName)?.takeIf { it.isNotEmpty() } ?: return ConceptJsonCategoryMatch.NoneNamed
        val hit = all.firstOrNull { it.name == clean } ?: return ConceptJsonCategoryMatch.Missing(clean)
        return if (hit.archived) ConceptJsonCategoryMatch.Archived(hit) else ConceptJsonCategoryMatch.Found(hit)
    }

    /** The colour of a category created by the paste: the first palette colour no category uses yet (else the first colour). It can be changed later. */
    fun nextFreeColor(all: List<ConceptCategory>): String =
        ConceptPalette.colors.firstOrNull { color -> all.none { it.color.equals(color, ignoreCase = true) } } ?: ConceptPalette.colors.first()
}

sealed interface ConceptJsonOutcome {
    /** [createdCategory] is true when the paste created the category. */
    data class Added(val conceptId: String, val createdCategory: Boolean) : ConceptJsonOutcome

    /** The category is missing or archived and the person has not chosen yet; nothing was written. */
    data class NeedsChoice(val match: ConceptJsonCategoryMatch) : ConceptJsonOutcome

    data object CardMissing : ConceptJsonOutcome
    data object Empty : ConceptJsonOutcome

    /** Nothing was written (a category made for this paste is removed again). */
    data class Failed(val message: String) : ConceptJsonOutcome
}

/**
 * Applies a parsed concept JSON to ONE card through the repository of the card's own scope (so a Type CQ paste never touches Chapter
 * CQ categories or concepts). The concept is saved through [ConceptRepository.save], the same door as the editor. A category that
 * is missing is created only when the person chose so; if the save then fails, that new category is deleted again.
 */
class ConceptJsonImporter(private val repository: ConceptRepository) {
    /** True when the card already has a concept: the screen asks before replacing it (the old pictures go with it). */
    suspend fun cardHasConcept(groupKey: String): Boolean = repository.load(groupKey) != null

    /** How the category of [draft] relates to the scope's categories (archived ones included). */
    suspend fun matchCategory(draft: ConceptJsonDraft): ConceptJsonCategoryMatch =
        ConceptJsonCategories.match(draft.categoryName, repository.allCategories())

    suspend fun apply(groupKey: String, draft: ConceptJsonDraft, choice: ConceptJsonCategoryChoice?): ConceptJsonOutcome {
        try {
            if (!repository.cardExists(groupKey)) return ConceptJsonOutcome.CardMissing
            val all = repository.allCategories()
            var createdId: String? = null
            val categoryId: String? = when (val match = ConceptJsonCategories.match(draft.categoryName, all)) {
                ConceptJsonCategoryMatch.NoneNamed -> null
                is ConceptJsonCategoryMatch.Found -> match.category.id
                is ConceptJsonCategoryMatch.Archived ->
                    if (choice == ConceptJsonCategoryChoice.WITHOUT) null else return ConceptJsonOutcome.NeedsChoice(match)
                is ConceptJsonCategoryMatch.Missing -> when (choice) {
                    null -> return ConceptJsonOutcome.NeedsChoice(match)
                    ConceptJsonCategoryChoice.WITHOUT -> null
                    ConceptJsonCategoryChoice.CREATE -> when (val made = repository.addCategory(match.name, ConceptJsonCategories.nextFreeColor(all))) {
                        is ConceptCategoryResult.Done -> made.category.id.also { createdId = it }
                        is ConceptCategoryResult.Duplicate ->
                            // Someone made it between the check and now: use it when it is active, else go without.
                            repository.allCategories().firstOrNull { it.name == match.name && !it.archived }?.id
                        is ConceptCategoryResult.Failed -> return ConceptJsonOutcome.Failed("ক্যাটাগরি বানানো যায়নি: ${made.message}")
                        else -> return ConceptJsonOutcome.Failed("ক্যাটাগরি বানানো যায়নি।")
                    }
                }
            }
            val result = repository.save(groupKey, draft.parts, categoryId)
            val failure: ConceptJsonOutcome? = when (result) {
                is ConceptSaveResult.Saved -> null
                ConceptSaveResult.Empty -> ConceptJsonOutcome.Empty
                ConceptSaveResult.CardMissing -> ConceptJsonOutcome.CardMissing
                ConceptSaveResult.CategoryMissing -> ConceptJsonOutcome.Failed("ক্যাটাগরিটি আর পাওয়া যাচ্ছে না। আবার চেষ্টা করুন।")
                ConceptSaveResult.ImageMissing -> ConceptJsonOutcome.Failed("কনসেপ্টের কোনো ছবি পাওয়া যায়নি। আবার চেষ্টা করুন।")
                is ConceptSaveResult.Failed -> ConceptJsonOutcome.Failed(result.message)
            }
            if (failure != null) {
                createdId?.let { runCatching { repository.deleteCategory(it) } }
                return failure
            }
            return ConceptJsonOutcome.Added((result as ConceptSaveResult.Saved).conceptId, createdCategory = createdId != null)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (e: Exception) {
            return ConceptJsonOutcome.Failed(e.message ?: "অপ্রত্যাশিত সমস্যা")
        }
    }

    companion object {
        /** One Bengali sentence for a result that is not [ConceptJsonOutcome.Added] and not [ConceptJsonOutcome.NeedsChoice]. */
        fun problemText(outcome: ConceptJsonOutcome): String = when (outcome) {
            ConceptJsonOutcome.CardMissing -> "কার্ডটি আর পাওয়া যাচ্ছে না। কিছু সংরক্ষণ হয়নি।"
            ConceptJsonOutcome.Empty -> "কোনো হেডিং বা লেখা নেই। কিছু সংরক্ষণ হয়নি।"
            is ConceptJsonOutcome.Failed -> "কনসেপ্ট সংরক্ষণ করা যায়নি: ${outcome.message}"
            is ConceptJsonOutcome.Added -> "কনসেপ্ট যোগ হয়েছে।"
            is ConceptJsonOutcome.NeedsChoice -> "আগে ক্যাটাগরির বিষয়ে সিদ্ধান্ত দিন।"
        }
    }
}
