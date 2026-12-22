package com.questionbank.app.ui.question

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.CardFilterRules
import com.questionbank.app.domain.search.FilterOptions
import com.questionbank.app.domain.search.FilterRef
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.domain.search.FilterSort
import com.questionbank.app.ui.format.toBengali

/** One line of a dropdown. */
private class Choice(val label: String, val checked: Boolean, val next: CardFilter)

private fun <T> Set<T>.toggled(value: T): Set<T> = if (value in this) this - value else this + value

/**
 * The nine dropdown buttons of the Filter tab (plan F3), in the order of [filterDesignDropdownLabels]. "উৎস" and "সাজান" take
 * one choice; the others take several and stay open while choosing. "মুছুন" empties that dropdown only.
 */
@Composable
internal fun FilterDropdownRow(
    filter: CardFilter,
    options: FilterOptions,
    boards: List<BoardItem>,
    typeCategories: List<CqCategory>,
    chapterCategories: List<CqCategory>,
    onChange: (CardFilter) -> Unit,
) {
    fun scopeName(scope: FilterScope) = if (scope == FilterScope.TYPE_CQ) "Type" else "Chapter"
    fun shown(scope: FilterScope) = filter.source == null || filter.source == scope

    val source = listOf<Pair<String, FilterScope?>>("সব" to null, "Type CQ" to FilterScope.TYPE_CQ, "Chapter CQ" to FilterScope.CHAPTER_CQ)
        .map { (label, scope) -> Choice(label, filter.source == scope, CardFilterRules.withSource(filter, scope)) }
    val chapters = options.chapters.filter { shown(it.ref.scope) && (filter.subjects.isEmpty() || it.subject in filter.subjects) }
        .map { Choice("${scopeName(it.ref.scope)}: ${it.subjectName} › ${it.name}", it.ref in filter.chapters,
            CardFilterRules.withChapters(filter, filter.chapters.toggled(it.ref), options)) }
    val topics = options.topics.filter { topic ->
        shown(FilterScope.TYPE_CQ) && (filter.chapters.isEmpty() || topic.chapter in filter.chapters)
    }.map { Choice("${it.chapterName} › ${it.name}", it.id in filter.topicIds, filter.copy(topicIds = filter.topicIds.toggled(it.id))) }
    val boardChoices = boards.map {
        Choice(it.displayName, it.code in filter.boardCodes, filter.copy(boardCodes = filter.boardCodes.toggled(it.code)))
    }
    val years = options.years.map { Choice(it.toString().toBengaliDigits(), it in filter.years, filter.copy(years = filter.years.toggled(it))) }
    val ratings = (5 downTo 1).map { Choice("★".repeat(it), it in filter.ratings, filter.copy(ratings = filter.ratings.toggled(it))) }
    val categories = (typeCategories.map { FilterRef(FilterScope.TYPE_CQ, it.id) to it } +
        chapterCategories.map { FilterRef(FilterScope.CHAPTER_CQ, it.id) to it })
        .filter { (ref, category) -> shown(ref.scope) && (!category.archived || ref in filter.categories) }
        .map { (ref, category) ->
            Choice("${scopeName(ref.scope)}: ${category.name}", ref in filter.categories,
                filter.copy(categories = filter.categories.toggled(ref)))
        }
    val labels = CqLabel.entries.map {
        Choice(it.letter, it.letter in filter.labels, filter.copy(labels = filter.labels.toggled(it.letter)))
    }
    val sorts = FilterSort.entries.mapIndexed { i, sort ->
        Choice(filterDesignSortLabels[i], filter.sort == sort, filter.copy(sort = sort))
    }

    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val names = filterDesignDropdownLabels
        Dropdown(names[0], if (filter.source == null) 0 else 1, source, false,
            CardFilterRules.withSource(filter, null), onChange)
        Dropdown(names[1], filter.chapters.size, chapters, true,
            CardFilterRules.withChapters(filter, emptySet(), options), onChange)
        Dropdown(names[2], filter.topicIds.size, topics, true, filter.copy(topicIds = emptySet()), onChange)
        Dropdown(names[3], filter.boardCodes.size, boardChoices, true, filter.copy(boardCodes = emptySet()), onChange)
        Dropdown(names[4], filter.years.size, years, true, filter.copy(years = emptySet()), onChange)
        Dropdown(names[5], filter.ratings.size, ratings, true, filter.copy(ratings = emptySet()), onChange)
        Dropdown(names[6], filter.categories.size, categories, true, filter.copy(categories = emptySet()), onChange)
        Dropdown(names[7], filter.labels.size, labels, true, filter.copy(labels = emptySet()), onChange)
        Dropdown(names[8], if (filter.sort == FilterSort.DEFAULT) 0 else 1, sorts, false,
            filter.copy(sort = FilterSort.DEFAULT), onChange)
    }
}

private fun String.toBengaliDigits(): String = map { if (it in '0'..'9') '০' + (it - '0') else it }.joinToString("")

/** A button with its menu. With no choice to offer (for example "টাইপ" for Chapter CQ) the button is disabled. */
@Composable
private fun Dropdown(
    name: String,
    selected: Int,
    choices: List<Choice>,
    several: Boolean,
    cleared: CardFilter,
    onChange: (CardFilter) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        FilterChip(
            selected = selected > 0,
            onClick = { open = true },
            enabled = choices.isNotEmpty() || selected > 0,
            label = { Text(if (several && selected > 0) "$name (${selected.toBengali()}) ▾" else "$name ▾") },
            modifier = Modifier.testTag("filter_dropdown_$name"),
        )
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("মুছুন") },
                enabled = selected > 0,
                onClick = { open = false; onChange(cleared) },
            )
            HorizontalDivider()
            choices.forEach { choice ->
                DropdownMenuItem(
                    text = { Text(choice.label) },
                    trailingIcon = if (choice.checked) { { Text("✓") } } else null,
                    onClick = {
                        if (!several) open = false
                        onChange(choice.next)
                    },
                )
            }
        }
    }
}
