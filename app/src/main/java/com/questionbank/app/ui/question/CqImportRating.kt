package com.questionbank.app.ui.question

import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.staticCompositionLocalOf
import kotlinx.coroutines.launch
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.SavedGroup

/** Multi-topic preview: (topicId, card, rating). Provided by the screen, read per topic. */
internal val LocalMultiImportRating = staticCompositionLocalOf<((String, SavedGroup, Int) -> Unit)?> { null }

/** File position of the question a preview card was built from ("import:3" or "import:3:ক"). */
internal fun importIndexOf(group: SavedGroup): Int? =
    (group.stimulusId ?: group.subQuestions.firstOrNull()?.id)
        ?.removePrefix(CqImportPreview.ID_PREFIX)?.substringBefore(':')?.toIntOrNull()

/** The draft with the rating picked on [group]: the stimulus rating, or the sole question's rating. */
internal fun DraftText.withCardRating(group: SavedGroup, rating: Int): DraftText {
    if (group.stimulusId != null) return copy(stimulusRating = rating)
    val row = group.subQuestions.firstOrNull()?.label?.ordinal ?: return this
    return copy(ratings = List(4) { if (it == row) rating else ratings.getOrNull(it) })
}

/** Category list and save action of the import previews; empty/null everywhere else. */
internal val LocalImportCategories = staticCompositionLocalOf<List<com.questionbank.app.domain.cq.CqCategory>> { emptyList() }
internal val LocalSetImportCategories = staticCompositionLocalOf<((SavedGroup, List<String>) -> Unit)?> { null }
internal val LocalMultiImportCategories = staticCompositionLocalOf<((String, SavedGroup, List<String>) -> Unit)?> { null }

internal fun DraftText.withCardCategories(group: SavedGroup, ids: List<String>): DraftText {
    if (group.stimulusId != null) return copy(stimulusCategoryIds = ids)
    val row = group.subQuestions.firstOrNull()?.label?.ordinal ?: return this
    return copy(categoryIdsByLabel = List(4) { if (it == row) ids else categoryIdsByLabel?.getOrNull(it).orEmpty() })
}

@androidx.compose.runtime.Composable
internal fun ImportCategoryScope(
    flow: kotlinx.coroutines.flow.Flow<List<com.questionbank.app.data.local.entity.TypeCqQuestionCategoriesEntity>>,
    add: suspend (String, String) -> Boolean,
    content: @androidx.compose.runtime.Composable () -> Unit,
) {
    val rows by remember { flow }.collectAsState(emptyList())
    val scope = rememberCoroutineScope()
    androidx.compose.runtime.CompositionLocalProvider(
        LocalImportCategories provides rows.map {
            com.questionbank.app.domain.cq.CqCategory(it.categoryId, it.name, it.isArchived != 0L, it.description, it.color, it.icon, it.sortOrder)
        },
        LocalAddCardCategory provides { name: String, color: String -> scope.launch { runCatching { add(name.trim(), color) } }; Unit },
        content = content,
    )
}
