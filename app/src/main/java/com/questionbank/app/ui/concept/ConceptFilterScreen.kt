package com.questionbank.app.ui.concept

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.concept.ConceptCategoryChoice
import com.questionbank.app.domain.concept.ConceptFilter
import com.questionbank.app.domain.concept.ConceptFilterOption
import com.questionbank.app.domain.concept.ConceptFilterScope
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.ui.components.AppHeader

/**
 * The Profile concept window (step C5-খ, plan §1.7): ONE scrolling line of dropdowns for the side (Chapter CQ / Type CQ), the subject,
 * the chapter, for Type CQ the topic, and the category; every choice is optional, the list shows the concepts of the whole side
 * until something narrows it; below them the same rows as the all-concepts page (closed at first, "সব খুলুন",
 * heading scroll, "প্রশ্ন N" opens the full card through [onOpenCard] with the current filter and the card key).
 * [imagesFor] gives the pictures of the side that is shown.
 */
@Composable
fun ConceptFilterScreen(
    viewModel: ConceptFilterViewModel,
    onBack: () -> Unit,
    /** The side and the row whose number was tapped (the row knows its subject and container). */
    onOpenCard: (ConceptFilterScope, ConceptPageCard) -> Unit = { _, _ -> },
    imagesFor: (ConceptFilterScope) -> ConceptImages? = { null },
) {
    val filter by viewModel.filter.collectAsState()
    val page = viewModel.page
    val cards = (page as? ConceptFilterPage.Ready)?.cards.orEmpty()
    Scaffold(
        topBar = {
            AppHeader(
                title = "কনসেপ্ট দেখুন",
                onBack = onBack,
                actions = {
                    if (cards.isNotEmpty()) PageMenu(allOpen = viewModel.open.allOpen(cards), onToggleAll = viewModel::toggleAll)
                },
            )
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            FilterPanel(viewModel, filter)
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when (page) {
                    ConceptFilterPage.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                    ConceptFilterPage.Failed -> Column(
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                    ) {
                        Text("কনসেপ্ট লোড করা যায়নি।", color = MaterialTheme.colorScheme.error)
                        TextButton(onClick = viewModel::start) { Text("আবার চেষ্টা করুন") }
                    }
                    is ConceptFilterPage.Ready -> when {
                        page.total == 0 -> Message("এখানে এখনো কোনো কনসেপ্ট নেই।", "concept_filter_empty")
                        page.cards.isEmpty() -> Message("বাছা ক্যাটাগরিতে কোনো কনসেপ্ট নেই।", "concept_filter_category_empty")
                        else -> PageList(
                            page.cards, viewModel.open, viewModel::toggle,
                            { key -> page.cards.firstOrNull { it.groupKey == key }?.let { onOpenCard(filter.scope, it) } },
                            imagesFor(filter.scope),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun BoxScope.Message(text: String, tag: String) {
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag(tag),
    )
}

@Composable
private fun FilterPanel(viewModel: ConceptFilterViewModel, filter: ConceptFilter) {
    val options = viewModel.options
    val type = filter.scope == ConceptFilterScope.TYPE_CQ
    // One line, left to right, scrolled sideways when it does not fit.
    Row(
        modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp, vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        FilterDropdown(
            tag = "concept_filter_scope",
            label = "পর্দা",
            valueText = if (type) "Type CQ" else "Chapter CQ",
            items = listOf(
                FilterItem("chapter", "Chapter CQ") { viewModel.chooseScope(ConceptFilterScope.CHAPTER_CQ) },
                FilterItem("type", "Type CQ") { viewModel.chooseScope(ConceptFilterScope.TYPE_CQ) },
            ),
        )
        FilterDropdown(
            tag = "concept_filter_subject",
            label = "বিষয়",
            valueText = nameOf(options.subjects, filter.subjectId, "সব বিষয়"),
            items = if (options.subjects.isEmpty()) emptyList() else
                listOf(FilterItem(ALL, "সব বিষয়") { viewModel.chooseSubject(null) }) +
                    options.subjects.map { s -> FilterItem(s.id, s.name) { viewModel.chooseSubject(s.id) } },
        )
        FilterDropdown(
            tag = "concept_filter_chapter",
            label = "অধ্যায়",
            valueText = if (filter.subjectId == null) "আগে বিষয় বাছুন" else nameOf(options.chapters, filter.chapterId, "সব অধ্যায়"),
            items = if (filter.subjectId == null || options.chapters.isEmpty()) emptyList() else
                listOf(FilterItem(ALL, "সব অধ্যায়") { viewModel.chooseChapter(null) }) +
                    options.chapters.map { c -> FilterItem(c.id, c.name) { viewModel.chooseChapter(c.id) } },
        )
        if (type) {
            FilterDropdown(
                tag = "concept_filter_topic",
                label = "টপিক",
                valueText = if (filter.chapterId == null) "আগে অধ্যায় বাছুন" else nameOf(options.topics, filter.topicId, "সব টপিক"),
                items = if (filter.chapterId == null || options.topics.isEmpty()) emptyList() else
                    listOf(FilterItem(ALL, "সব টপিক") { viewModel.chooseTopic(null) }) +
                        options.topics.map { t -> FilterItem(t.id, t.name) { viewModel.chooseTopic(t.id) } },
            )
        }
        FilterDropdown(
            tag = "concept_filter_category",
            label = "ক্যাটাগরি",
            valueText = when (val choice = filter.category) {
                ConceptCategoryChoice.All -> "সব ক্যাটাগরি"
                ConceptCategoryChoice.None -> "ক্যাটাগরিহীন"
                is ConceptCategoryChoice.Specific -> options.categories.firstOrNull { it.id == choice.categoryId }?.name ?: "সব ক্যাটাগরি"
            },
            items = buildList {
                add(FilterItem("all", "সব ক্যাটাগরি") { viewModel.chooseCategory(ConceptCategoryChoice.All) })
                add(FilterItem("none", "ক্যাটাগরিহীন") { viewModel.chooseCategory(ConceptCategoryChoice.None) })
                options.categories.forEach { c -> add(FilterItem(c.id, c.name) { viewModel.chooseCategory(ConceptCategoryChoice.Specific(c.id)) }) }
            },
        )
    }
}

/** The "everything" item of the subject, chapter and topic dropdowns (clears that choice and the ones below it). */
private const val ALL = "__all"

private fun nameOf(list: List<ConceptFilterOption>, id: String?, placeholder: String): String =
    id?.let { chosen -> list.firstOrNull { it.id == chosen }?.name } ?: placeholder

private class FilterItem(val id: String, val text: String, val onSelect: () -> Unit)

/** One dropdown of the filter; with no items it is a plain, non-clickable field (its text says why). */
@Composable
private fun FilterDropdown(tag: String, label: String, valueText: String, items: List<FilterItem>) {
    var expanded by remember { mutableStateOf(false) }
    val enabled = items.isNotEmpty()
    Box(Modifier.width(150.dp)) {
        Column(
            modifier = Modifier.fillMaxWidth()
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(8.dp))
                .then(if (enabled) Modifier.clickable { expanded = true }.semantics { role = Role.DropdownList } else Modifier)
                .padding(horizontal = 10.dp, vertical = 6.dp)
                .testTag(tag),
        ) {
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                if (enabled) "$valueText ▾" else valueText,
                style = MaterialTheme.typography.bodyMedium,
                color = if (enabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        DropdownMenu(expanded = expanded && enabled, onDismissRequest = { expanded = false }) {
            items.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.text) },
                    onClick = {
                        expanded = false
                        item.onSelect()
                    },
                    modifier = Modifier.testTag("${tag}_item_${item.id}"),
                )
            }
        }
    }
}
