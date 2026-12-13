package com.questionbank.app.domain.concept

/** Kinds of a concept part. Deliberately separate from EditorPartKind: old solution drafts must never read a HEADING. */
enum class ConceptPartKind { TEXT, IMAGE, HEADING }

/** One ordered part. TEXT / HEADING carry [text]; IMAGE carries [imageId]. A blank [id] means "new part". */
data class ConceptPart(
    val kind: ConceptPartKind,
    val text: String? = null,
    val imageId: String? = null,
    val id: String = "",
)

/** The concept of one card. [groupKey] is the card key of QuestionGroupKey ("s-<stimulusId>" or "q-<questionId>"). */
data class Concept(
    val id: String,
    val groupKey: String,
    val categoryId: String?,
    val parts: List<ConceptPart>,
    val createdAt: Long,
    val updatedAt: Long,
)

data class ConceptCategory(
    val id: String,
    val name: String,
    val color: String,
    val sortOrder: Long,
    val archived: Boolean,
)

/** What a card needs for its concept button. [color] is null without a category; an archived category keeps its colour. */
data class ConceptBadge(
    val conceptId: String,
    val categoryId: String?,
    val color: String?,
)

/** The 12 fixed category colours (plan §3.3). */
object ConceptPalette {
    val colors: List<String> = listOf(
        "#2E7D32", "#1565C0", "#C62828", "#E65100", "#6A1B9A", "#00695C",
        "#AD1457", "#4E342E", "#283593", "#F9A825", "#9E9D24", "#455A64",
    )

    /** The stored spelling of [color], or null when it is not one of the palette colours. */
    fun canonical(color: String): String? = colors.firstOrNull { it.equals(color.trim(), ignoreCase = true) }
}

sealed interface ConceptCategoryResult {
    data class Done(val category: ConceptCategory) : ConceptCategoryResult
    data object Blank : ConceptCategoryResult
    data object TooLong : ConceptCategoryResult
    /** Another category already has this name; [archived] tells the screen that it is hidden in the archive. */
    data class Duplicate(val archived: Boolean) : ConceptCategoryResult
    data object BadColor : ConceptCategoryResult
    data object NotFound : ConceptCategoryResult
    data class Failed(val message: String) : ConceptCategoryResult
}

sealed interface ConceptSaveResult {
    data class Saved(val conceptId: String) : ConceptSaveResult
    /** No heading, text or picture is left after blank boxes are dropped. */
    data object Empty : ConceptSaveResult
    data object CardMissing : ConceptSaveResult
    data object CategoryMissing : ConceptSaveResult
    data object ImageMissing : ConceptSaveResult
    data class Failed(val message: String) : ConceptSaveResult
}
