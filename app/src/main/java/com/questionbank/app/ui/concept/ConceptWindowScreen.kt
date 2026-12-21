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
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import kotlinx.coroutines.flow.filterNotNull
import androidx.compose.ui.platform.LocalContext
import com.questionbank.app.domain.concept.ConceptJsonParser
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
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
import com.questionbank.app.ui.question.EdIcon
import com.questionbank.app.ui.question.EdIconGlyph
import com.questionbank.app.ui.question.RichLatexText
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette
import kotlinx.coroutines.launch

/** Number of list items before the first concept part (the top block). A heading's list position is this + its part index. */
internal const val CONCEPT_LEADING_ITEMS = 1

/**
 * The full-screen concept window of one card (plan §1.2, step C2). It only shows the concept; "যোগ করুন" / "এডিট" open the
 * concept editor (step C3-খ, through [onAdd] / [onEdit]). The JSON button (step C6-খ) opens the paste dialog of [viewModel].
 */
@Composable
fun ConceptWindowScreen(
    viewModel: ConceptWindowViewModel,
    onBack: () -> Unit,
    /** Opens the concept editor for a card without a concept (step C3-খ). */
    onAdd: () -> Unit = {},
    /** Opens the concept editor for the stored concept (step C3-খ). */
    onEdit: () -> Unit = {},
    /** The pictures of the card's own scope. */
    images: ConceptImages? = null,
    /** The topic / chapter name, for the title of a topic or chapter concept (null for a card). */
    containerName: String? = null,
) {
    val state = viewModel.state
    // Edit (or add, when the card has no concept yet) and JSON paste live in the blue ribbon as icons only.
    val hasConcept = (state as? ConceptWindowState.Ready)?.concept != null
    val ready = state is ConceptWindowState.Ready
    var askDelete by rememberSaveable { mutableStateOf(false) }
    val context = LocalContext.current
    val snackbar = remember { SnackbarHostState() }
    val paste = viewModel.paste
    // One collector for the whole life of the window: taking the message out must not restart (and so cancel) the snackbar it starts.
    LaunchedEffect(viewModel) {
        snapshotFlow { viewModel.pasteDoneMessage }.filterNotNull().collect { message ->
            viewModel.consumePasteDone()
            snackbar.showSnackbar(message)
        }
    }
    if (paste.open) {
        ConceptJsonPasteDialog(
            ui = paste,
            onTextChange = viewModel::setPasteText,
            onPasteFromClipboard = {
                val pasted = try {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                } catch (_: Exception) {
                    null
                }
                if (pasted != null) viewModel.setPasteText(pasted)
            },
            onCopyExample = {
                try {
                    val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                    clipboard.setPrimaryClip(android.content.ClipData.newPlainText("concept.json", ConceptJsonParser.EXAMPLE))
                } catch (_: Exception) {
                    // The example stays on screen; the person can still select it by hand.
                }
            },
            onChoose = viewModel::chooseCategory,
            onConfirm = viewModel::submitPaste,
            onDismiss = viewModel::closePaste,
        )
    }
    if (paste.askReplace) {
        ConceptJsonReplaceDialog(onConfirm = viewModel::confirmReplace, onCancel = viewModel::cancelReplace)
    }
    if (askDelete) {
        AlertDialog(
            onDismissRequest = { askDelete = false },
            title = { Text("কনসেপ্ট মুছবেন?") },
            text = {
                Text(
                    if (viewModel.isContainer) "এই কনসেপ্ট (লেখা, হেডিং ও ছবিসহ) মুছে যাবে। প্রশ্নগুলো যেমন আছে তেমনই থাকবে। এটি ফেরানো যাবে না।"
                    else "এই কার্ডের কনসেপ্ট (লেখা, হেডিং ও ছবিসহ) মুছে যাবে। প্রশ্ন কার্ডটি যেমন আছে তেমনই থাকবে। এটি ফেরানো যাবে না।",
                )
            },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDelete = false
                        viewModel.delete()
                    },
                    modifier = Modifier.testTag("concept_delete_confirm"),
                ) { Text("মুছুন", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = {
                TextButton(onClick = { askDelete = false }, modifier = Modifier.testTag("concept_delete_cancel")) { Text("বাতিল") }
            },
        )
    }
    if (viewModel.deleteFailed) {
        AlertDialog(
            onDismissRequest = viewModel::dismissDeleteError,
            title = { Text("মোছা যায়নি") },
            text = { Text("কনসেপ্টটি মোছা যায়নি। আবার চেষ্টা করুন।") },
            confirmButton = { TextButton(onClick = viewModel::dismissDeleteError) { Text("ঠিক আছে") } },
        )
    }
    Scaffold(
        snackbarHost = { SnackbarHost(snackbar) },
        topBar = {
            AppHeader(
                title = containerName?.let { "কনসেপ্ট: $it" } ?: "কনসেপ্ট",
                onBack = onBack,
                actions = {
                    if (ready) {
                        ConceptRibbonButton(
                            icon = if (hasConcept) EdIcon.EDIT else EdIcon.PLUS,
                            description = if (hasConcept) "কনসেপ্ট এডিট করুন" else "কনসেপ্ট যোগ করুন",
                            onClick = if (hasConcept) onEdit else onAdd,
                            tag = if (hasConcept) "concept_edit" else "concept_add",
                        )
                        if (hasConcept) {
                            ConceptRibbonButton(
                                icon = EdIcon.TRASH,
                                description = "কনসেপ্ট মুছুন",
                                onClick = { askDelete = true },
                                tag = "concept_delete",
                                enabled = !viewModel.deleting,
                            )
                        }
                        // Step C6-খ: opens the JSON paste dialog (the same button in both scopes).
                        ConceptRibbonButton(
                            icon = EdIcon.JSON,
                            description = "JSON পেস্ট করে কনসেপ্ট যোগ",
                            onClick = viewModel::openPaste,
                            tag = "concept_json",
                            enabled = !viewModel.deleting && !paste.busy,
                        )
                    }
                },
            )
        },
    ) { padding ->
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
                is ConceptWindowState.Ready -> ConceptWindowBody(state.concept, state.category, images, viewModel.isContainer)
            }
        }
    }
}

@Composable
private fun ConceptWindowBody(concept: Concept?, category: ConceptCategory?, images: ConceptImages?, isContainer: Boolean) {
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
                isContainer = isContainer,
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
            ConceptPartView(part, bodyColor, headingColor, Modifier.testTag("concept_part_$index"), images)
        }
    }
}

/** One icon-only button of the blue ribbon. [enabled] false: drawn faded and not clickable. */
@Composable
private fun ConceptRibbonButton(icon: EdIcon, description: String, onClick: () -> Unit, tag: String, enabled: Boolean = true) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.testTag(tag).semantics { contentDescription = description },
    ) {
        EdIconGlyph(icon, if (enabled) Color.White else Color.White.copy(alpha = 0.45f), Modifier.size(22.dp))
    }
}

@Composable
private fun ConceptTopBlock(
    hasConcept: Boolean,
    isContainer: Boolean,
    category: ConceptCategory?,
    headings: List<ConceptHeading>,
    onHeadingClick: (Int) -> Unit,
) {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (!hasConcept) {
            Text(
                if (isContainer) "এখনো কনসেপ্ট নেই।" else "এই কার্ডে এখনো কনসেপ্ট নেই।",
                style = MaterialTheme.typography.bodyLarge,
                modifier = Modifier.testTag("concept_empty"),
            )
        } else if (category != null) {
            CategoryChip(category)
        }
        if (headings.isNotEmpty()) HeadingIndex(headings, onHeadingClick)
    }
}

@Composable
internal fun CategoryChip(category: ConceptCategory) {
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
internal fun ConceptPartView(
    part: ConceptPart,
    bodyColor: androidx.compose.ui.graphics.Color,
    headingColor: androidx.compose.ui.graphics.Color,
    modifier: Modifier,
    images: ConceptImages?,
) {
    when (part.kind) {
        ConceptPartKind.HEADING -> RichLatexText(
            part.text.orEmpty(),
            modifier.fillMaxWidth().padding(top = 6.dp),
            color = headingColor,
            fontWeight = FontWeight.Bold,
        )
        ConceptPartKind.TEXT -> RichLatexText(part.text.orEmpty(), modifier.fillMaxWidth(), color = bodyColor)
        ConceptPartKind.IMAGE -> Box(modifier.fillMaxWidth()) {
            val imageId = part.imageId
            if (images != null && imageId != null) ConceptPicture(images, imageId)
            else Text("ছবি অনুপলব্ধ", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
