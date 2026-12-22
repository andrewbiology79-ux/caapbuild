package com.questionbank.app.ui.question

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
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
    val ready = filter.source != null && filter.subjects.isNotEmpty()
    fun shown(scope: FilterScope) = filter.source == null || filter.source == scope

    val source = listOf("Type CQ" to FilterScope.TYPE_CQ, "Chapter CQ" to FilterScope.CHAPTER_CQ)
        .map { (label, scope) -> Choice(label, filter.source == scope, CardFilterRules.withSource(filter, scope)) }
    // Several subjects may be chosen; chapters and topics go when the last one is unchecked.
    val subjects = options.chapters.filter { it.ref.scope == filter.source }.distinctBy { it.subject }
        .map { Choice(it.subjectName, it.subject in filter.subjects,
            filter.subjects.toggled(it.subject).let { next ->
                if (next.isEmpty()) filter.copy(subjects = next, chapters = emptySet(), topicIds = emptySet())
                else CardFilterRules.reconcile(filter.copy(subjects = next), options)
            }) }
    val chapters = options.chapters.filter { ready && shown(it.ref.scope) && it.subject in filter.subjects }
        .map { Choice(it.name, it.ref in filter.chapters,
            CardFilterRules.withChapters(filter, filter.chapters.toggled(it.ref), options)) }
    val subjectChapters = options.chapters.filter { it.subject in filter.subjects }.map { it.ref }.toSet()
    val topics = options.topics.filter { topic ->
        shown(FilterScope.TYPE_CQ) && topic.chapter in subjectChapters && (filter.chapters.isEmpty() || topic.chapter in filter.chapters)
    }.map { Choice(it.name, it.id in filter.topicIds, filter.copy(topicIds = filter.topicIds.toggled(it.id))) }
    val boardChoices = boards.map {
        Choice(it.displayName, it.code in filter.boardCodes, filter.copy(boardCodes = filter.boardCodes.toggled(it.code)))
    }
    val years = options.years.map { Choice(it.toString().toBengaliDigits(), it in filter.years, filter.copy(years = filter.years.toggled(it))) }
    val ratings = (5 downTo 1).map { Choice("★".repeat(it), it in filter.ratings, filter.copy(ratings = filter.ratings.toggled(it))) }
    val categories = (typeCategories.map { FilterRef(FilterScope.TYPE_CQ, it.id) to it } +
        chapterCategories.map { FilterRef(FilterScope.CHAPTER_CQ, it.id) to it })
        .filter { (ref, category) -> shown(ref.scope) && (!category.archived || ref in filter.categories) }
        .map { (ref, category) ->
            Choice(category.name, ref in filter.categories,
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
            CardFilterRules.cleared(filter), onChange)
        Dropdown(names[1], filter.subjects.size, subjects, true,
            filter.copy(subjects = emptySet(), chapters = emptySet(), topicIds = emptySet()), onChange)
        Dropdown(names[2], filter.chapters.size, chapters, true,
            CardFilterRules.withChapters(filter, emptySet(), options), onChange, ready)
        Dropdown(names[3], filter.topicIds.size, topics, true, filter.copy(topicIds = emptySet()), onChange, ready)
        Dropdown(names[4], filter.boardCodes.size, boardChoices, true, filter.copy(boardCodes = emptySet()), onChange, ready)
        Dropdown(names[5], filter.years.size, years, true, filter.copy(years = emptySet()), onChange, ready)
        Dropdown(names[6], filter.ratings.size, ratings, true, filter.copy(ratings = emptySet()), onChange, ready)
        Dropdown(names[7], filter.categories.size, categories, true, filter.copy(categories = emptySet()), onChange, ready)
        Dropdown(names[8], filter.labels.size, labels, true, filter.copy(labels = emptySet()), onChange, ready)
        Dropdown(names[9], if (filter.sort == FilterSort.DEFAULT) 0 else 1, sorts, false,
            filter.copy(sort = FilterSort.DEFAULT), onChange, ready)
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
    available: Boolean = true,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        val active = selected > 0
        val usable = available && (choices.isNotEmpty() || active)
        val colors = MaterialTheme.colorScheme
        val shape = RoundedCornerShape(50)
        // A plain clickable box: FilterChip reserves 48dp, which left a gap under the row.
        Text(
            if (several && active) "$name (${selected.toBengali()}) ▾" else "$name ▾",
            color = when {
                active -> colors.onPrimary
                usable -> colors.onSurface
                else -> colors.onSurface.copy(alpha = 0.38f)
            },
            style = MaterialTheme.typography.labelLarge,
            modifier = Modifier.testTag("filter_dropdown_$name")
                .clip(shape)
                .background(if (active) colors.primary else colors.surface)
                .border(1.dp, if (active) colors.primary else colors.outlineVariant, shape)
                .clickable(enabled = usable) { open = true }
                .padding(horizontal = 14.dp, vertical = 8.dp),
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
