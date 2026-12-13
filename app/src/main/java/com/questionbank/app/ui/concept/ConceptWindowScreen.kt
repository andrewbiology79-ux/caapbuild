package com.questionbank.app.ui.concept

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptHeading
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptView
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.question.RichLatexText
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette
import kotlinx.coroutines.launch

/** Number of list items before the first concept part (the top block). A heading's list position is this + its part index. */
internal const val CONCEPT_LEADING_ITEMS = 1

/**
 * The full-screen concept window of one card (plan §1.2, step C2). Read only: the buttons that need the editor (add, edit)
 * or the JSON window are shown grey and do nothing yet (steps C3 and C6).
 */
@Composable
fun ConceptWindowScreen(
    viewModel: ConceptWindowViewModel,
    onBack: () -> Unit,
) {
    val state = viewModel.state
    Scaffold(topBar = { AppHeader(title = "কনসেপ্ট", onBack = onBack) }) { padding ->
        Box(Modifier.fillMaxSize().padding(padding)) {
            when (state) {
                ConceptWindowState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ConceptWindowState.Failed -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("কনসেপ্ট লোড করা যায়নি।", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::load) { Text("আবার চেষ্টা করুন") }
                }
                is ConceptWindowState.Ready -> ConceptWindowBody(state.concept, state.category)
            }
        }
    }
}

@Composable
private fun ConceptWindowBody(concept: Concept?, category: ConceptCategory?) {
    val dark = LocalDarkTheme.current
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    val parts = concept?.parts.orEmpty()
    val headings = remember(parts) { ConceptView.headings(parts) }
    val bodyColor = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText
    val headingColor = if (dark) QuestionCardPalette.DarkHeading else QuestionCardPalette.LightHeading
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("concept_window"),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 48.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        item(key = "top") {
            ConceptTopBlock(
                hasConcept = concept != null,
                category = category,
                headings = headings,
                onHeadingClick = { partIndex ->
                    // The heading index: tap a heading and the concept scrolls to exactly that place.
                    scope.launch { listState.animateScrollToItem(CONCEPT_LEADING_ITEMS + partIndex) }
                },
            )
        }
        itemsIndexed(parts, key = { index, _ -> "part-$index" }) { index, part ->
            ConceptPartView(part, bodyColor, headingColor, Modifier.testTag("concept_part_$index"))
        }
    }
}

@Composable
private fun ConceptTopBlock(
    hasConcept: Boolean,
    category: ConceptCategory?,
    headings: List<ConceptHeading>,
    onHeadingClick: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!hasConcept) {
            Text(
                "এই কার্ডে এখনো কনসেপ্ট নেই।",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("concept_empty"),
            )
        } else if (category != null) {
            CategoryChip(category)
        }
        // Add / edit need the concept editor (step C3), so both stay grey for now.
        if (hasConcept) {
            Button(onClick = {}, enabled = false, modifier = Modifier.testTag("concept_edit")) { Text("এডিট") }
        } else {
            Button(onClick = {}, enabled = false, modifier = Modifier.testTag("concept_add")) { Text("যোগ করুন") }
        }
        OutlinedButton(onClick = {}, enabled = false, modifier = Modifier.testTag("concept_json")) {
            Text("JSON পেস্ট করে কনসেপ্ট যোগ — শীঘ্রই")
        }
        Text(
            "কনসেপ্ট এডিটর পরের ধাপে আসবে; তখন এই বোতামগুলো চালু হবে।",
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (headings.isNotEmpty()) HeadingIndex(headings, onHeadingClick)
    }
}

@Composable
private fun CategoryChip(category: ConceptCategory) {
    val rgb = ConceptView.parseRgb(category.color)
    Row(verticalAlignment = Alignment.CenterVertically, modifier = Modifier.testTag("concept_category")) {
        Box(
            Modifier.size(14.dp).background(
                if (rgb != null) conceptColor(rgb) else MaterialTheme.colorScheme.outline,
                CircleShape,
            ),
        )
        Spacer(Modifier.width(8.dp))
        Text(category.name, style = MaterialTheme.typography.titleSmall)
    }
}

@Composable
private fun HeadingIndex(headings: List<ConceptHeading>, onClick: (Int) -> Unit) {
    val dark = LocalDarkTheme.current
    val shape = RoundedCornerShape(10.dp)
    Column(
        modifier = Modifier.fillMaxWidth()
            .border(1.dp, if (dark) QuestionCardPalette.DarkBoardBorder else QuestionCardPalette.LightBoardBorder, shape)
            .padding(vertical = 6.dp)
            .testTag("concept_index"),
    ) {
        Text(
            "সূচি",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
        )
        headings.forEachIndexed { number, heading ->
            Text(
                "${(number + 1).toBengali()}. ${heading.title}",
                modifier = Modifier.fillMaxWidth()
                    .clickable { onClick(heading.partIndex) }
                    .semantics { role = Role.Button }
                    .padding(horizontal = 12.dp, vertical = 9.dp)
                    .testTag("concept_heading_${heading.partIndex}"),
                style = MaterialTheme.typography.bodyMedium,
            )
        }
    }
}

@Composable
private fun ConceptPartView(
    part: ConceptPart,
    bodyColor: androidx.compose.ui.graphics.Color,
    headingColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
) {
    when (part.kind) {
        ConceptPartKind.HEADING -> RichLatexText(
            part.text.orEmpty(),
            modifier.fillMaxWidth().padding(top = 6.dp),
            color = headingColor,
            fontWeight = FontWeight.Bold,
        )
        ConceptPartKind.TEXT -> RichLatexText(part.text.orEmpty(), modifier.fillMaxWidth(), color = bodyColor)
        ConceptPartKind.IMAGE -> Box(
            modifier = modifier.fillMaxWidth().height(72.dp)
                .border(1.dp, MaterialTheme.colorScheme.outlineVariant, RoundedCornerShape(10.dp)),
            contentAlignment = Alignment.Center,
        ) {
            // Pictures are shown from step C3 on (plan step C2: text and formulas only).
            Text("ছবি — পরের ধাপে এখানে দেখা যাবে", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
