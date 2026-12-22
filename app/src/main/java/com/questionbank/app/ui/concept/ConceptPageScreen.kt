package com.questionbank.app.ui.concept

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPageItem
import com.questionbank.app.domain.concept.ConceptPageList
import com.questionbank.app.domain.concept.ConceptPageOpen
import com.questionbank.app.domain.concept.ConceptView
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette
import kotlinx.coroutines.launch

/**
 * The all-concepts page of one topic (Type CQ) or chapter (Chapter CQ), step C4-খ (plan §1.5): one row per card that has a
 * concept, in card order, every row closed at first. A closed row shows the number "প্রশ্ন N", the category colour and the
 * headings; tapping the row opens it, and an open row shows its heading index and its parts. Tapping "প্রশ্ন N" opens the full
 * card ([onOpenCard], with the card key). The topic's / chapter's own concept is the first row; tapping its name opens its
 * concept window (same callback, with its "t-" / "c-" key). The list is lazy and only open rows have parts, so a closed row costs no formula.
 */
@Composable
fun ConceptPageScreen(
    viewModel: ConceptPageViewModel,
    onBack: () -> Unit,
    onOpenCard: (String) -> Unit = {},
    /** The pictures of the page's own scope. */
    images: ConceptImages? = null,
) {
    val state = viewModel.state
    val cards = (state as? ConceptPageState.Ready)?.cards.orEmpty()
    val allOpen = viewModel.open.allOpen(cards)
    Scaffold(
        topBar = {
            AppHeader(
                title = "সব কনসেপ্ট",
                onBack = onBack,
                actions = {
                    if (cards.isNotEmpty()) PageMenu(allOpen = allOpen, onToggleAll = viewModel::toggleAll)
                },
            )
        },
    ) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                ConceptPageState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ConceptPageState.Failed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("কনসেপ্ট লোড করা যায়নি।", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::start) { Text("আবার চেষ্টা করুন") }
                }
                is ConceptPageState.Ready ->
                    if (state.cards.isEmpty()) {
                        Text(
                            "এখানে এখনো কোনো কনসেপ্ট নেই।",
                            style = MaterialTheme.typography.bodyLarge,
                            modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag("concept_page_empty"),
                        )
                    } else {
                        PageList(state.cards, viewModel.open, viewModel::toggle, onOpenCard, images)
                    }
            }
        }
    }
}

/** One extra line of the ⋮ menu of a concept page. */
internal class PageMenuItem(val text: String, val tag: String, val onClick: () -> Unit)

/** The ⋮ menu: "সব খুলুন / সব বন্ধ করুন" (only when [onToggleAll] is given) and any [extraItems]. */
@Composable
internal fun PageMenu(allOpen: Boolean, onToggleAll: (() -> Unit)?, extraItems: List<PageMenuItem> = emptyList()) {
    var expanded by remember { mutableStateOf(false) }
    Box {
        IconButton(
            onClick = { expanded = true },
            modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }.testTag("concept_page_menu"),
        ) {
            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (onToggleAll != null) {
                DropdownMenuItem(
                    text = { Text(if (allOpen) "সব বন্ধ করুন" else "সব খুলুন") },
                    onClick = {
                        expanded = false
                        onToggleAll()
                    },
                    modifier = Modifier.testTag("concept_page_toggle_all"),
                )
            }
            extraItems.forEach { item ->
                DropdownMenuItem(
                    text = { Text(item.text) },
                    onClick = {
                        expanded = false
                        item.onClick()
                    },
                    modifier = Modifier.testTag(item.tag),
                )
            }
        }
    }
}

/** The lazy list of rows, shared by the all-concepts page and the Profile concept window (state and toggling come from the caller). */
@Composable
internal fun PageList(
    cards: List<ConceptPageCard>,
    open: ConceptPageOpen,
    onToggle: (String) -> Unit,
    onOpenCard: (String) -> Unit,
    images: ConceptImages?,
) {
    val dark = LocalDarkTheme.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val rows = remember(cards, open) { ConceptPageList.flatten(cards, open) }
    val bodyColor = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText
    val headingColor = if (dark) QuestionCardPalette.DarkHeading else QuestionCardPalette.LightHeading
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("concept_page"),
        contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        items(rows, key = { it.key }) { item ->
            when (item) {
                is ConceptPageItem.Header -> RowHeader(
                    card = item.card,
                    open = item.open,
                    onToggle = { onToggle(item.card.groupKey) },
                    onOpenCard = { onOpenCard(item.card.groupKey) },
                    onHeadingClick = { partIndex ->
                        // The heading index: tap a heading and the page scrolls to exactly that part of this row.
                        val target = ConceptPageList.indexOfPart(rows, item.card.groupKey, partIndex)
                        if (target >= 0) scope.launch { listState.animateScrollToItem(target) }
                    },
                )
                is ConceptPageItem.Part -> Box(Modifier.padding(start = 14.dp, end = 4.dp)) {
                    ConceptPartView(
                        part = item.part,
                        bodyColor = bodyColor,
                        headingColor = headingColor,
                        modifier = Modifier.testTag("concept_page_part_${item.card.groupKey}_${item.partIndex}"),
                        images = images,
                    )
                }
            }
        }
    }
}

/** "প্রশ্ন N" for a card; the topic's / chapter's own concept is named instead (it has no card number). */
private fun rowTitle(card: ConceptPageCard): String = when (QuestionGroupKey.parse(card.groupKey)) {
    is QuestionGroupKey.Parsed.Topic -> "টাইপের কনসেপ্ট"
    is QuestionGroupKey.Parsed.Chapter -> "অধ্যায়ের কনসেপ্ট"
    else -> "প্রশ্ন ${card.number.toBengali()}"
}

@Composable
private fun RowHeader(
    card: ConceptPageCard,
    open: Boolean,
    onToggle: () -> Unit,
    onOpenCard: () -> Unit,
    onHeadingClick: (Int) -> Unit,
) {
    val dark = LocalDarkTheme.current
    val shape = RoundedCornerShape(10.dp)
    val border = if (dark) QuestionCardPalette.DarkBoardBorder else QuestionCardPalette.LightBoardBorder
    val rgb = ConceptView.parseRgb(card.color)
    val stripe = if (rgb != null) conceptColor(rgb) else MaterialTheme.colorScheme.outline
    Row(
        modifier = Modifier.fillMaxWidth()
            .height(IntrinsicSize.Min)
            .border(1.dp, border, shape)
            .testTag("concept_page_row_${card.groupKey}"),
    ) {
        // The category colour of the row (a deleted or missing category: grey, like the card's concept button).
        Box(
            Modifier.width(8.dp).fillMaxHeight()
                .background(stripe, RoundedCornerShape(topStart = 10.dp, bottomStart = 10.dp))
                .testTag("concept_page_color_${card.groupKey}"),
        )
        // No clickable is nested in another one (so each keeps its own semantics node): the number opens the full card, the
        // category / arrow part and the closed summary toggle the row, and each heading of an open row scrolls.
        Column(
            modifier = Modifier.weight(1f).padding(horizontal = 12.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            val title = card.containerTitle
            if (title != null) {
                // Only in the Profile concept window, where rows of many chapters / topics are listed together.
                Text(
                    title,
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.testTag("concept_page_path_${card.groupKey}"),
                )
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    rowTitle(card),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.Bold,
                    color = MaterialTheme.colorScheme.primary,
                    modifier = Modifier
                        .clickable(onClick = onOpenCard)
                        .semantics { role = Role.Button }
                        .padding(end = 10.dp, top = 6.dp, bottom = 6.dp)
                        .testTag("concept_page_number_${card.groupKey}"),
                )
                Row(
                    modifier = Modifier.weight(1f)
                        .clickable(onClick = onToggle)
                        .semantics { role = Role.Button }
                        .padding(vertical = 6.dp)
                        .testTag("concept_page_toggle_${card.groupKey}"),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    val categoryName = card.categoryName
                    if (categoryName != null) {
                        Text(
                            categoryName,
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                        )
                    } else {
                        Box(Modifier.weight(1f))
                    }
                    Text(if (open) "▾" else "▸", fontSize = 16.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            if (!open) {
                // Closed: plain text only, so no formula is drawn for a row nobody opened. Tapping it opens the row.
                val summary = ConceptPageList.closedSummary(card.headings)
                Text(
                    summary.ifEmpty { "হেডিং নেই" },
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (summary.isEmpty()) MaterialTheme.colorScheme.onSurfaceVariant else MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.fillMaxWidth()
                        .clickable(onClick = onToggle)
                        .semantics { role = Role.Button }
                        .padding(bottom = 6.dp)
                        .testTag("concept_page_summary_${card.groupKey}"),
                )
            } else {
                card.headings.forEachIndexed { number, heading ->
                    Text(
                        "${(number + 1).toBengali()}. ${heading.title}",
                        modifier = Modifier.fillMaxWidth()
                            .clickable { onHeadingClick(heading.partIndex) }
                            .semantics { role = Role.Button }
                            .padding(vertical = 6.dp)
                            .testTag("concept_page_heading_${card.groupKey}_${heading.partIndex}"),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}
