package com.questionbank.app.ui.question

import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.QuestionCardRules
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.ui.components.IconMenuItem
import com.questionbank.app.ui.components.MenuIcons
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.concept.ConceptButton
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette

/** Creates a category from the card's dropdown; absent where the dropdown is read only. */
val LocalAddCardCategory = androidx.compose.runtime.staticCompositionLocalOf<((String, String) -> Unit)?> { null }

/** Provided by the saved-card list; absent in import previews, so their badge stays read only. */
val LocalSetCardRating = androidx.compose.runtime.staticCompositionLocalOf<((SavedGroup, Int) -> Unit)?> { null }

/** The clipboard part of one card's menu. A null action = that option is grey here. */
data class CardClipMenu(
    val isCut: Boolean,
    val copy: (() -> Unit)?,
    val cut: (() -> Unit)?,
    val cancelCut: () -> Unit,
    /** true = paste after this card. */
    val paste: ((Boolean) -> Unit)?,
    /** Shown under the grey paste options. */
    val pasteBlocked: String,
)

/** Given by the pages that have the clipboard (question lists, Filter tab). */
val LocalCardClipMenu = androidx.compose.runtime.staticCompositionLocalOf<((SavedGroup) -> CardClipMenu)?> { null }

/** One visual card represents a complete stimulus/question group. */
@Composable
fun QuestionCard(
    number: Int,
    group: SavedGroup,
    boards: List<BoardItem> = emptyList(),
    imagePipeline: ImagePipeline? = null,
    imageScope: ImageScope,
    selected: Boolean = false,
    onToggleSelected: ((Boolean) -> Unit)? = null,
    onEdit: (() -> Unit)? = null,
    onDelete: (() -> Unit)? = null,
    onCopy: (() -> Unit)? = null,
    onDetail: (() -> Unit)? = null,
    categories: List<CqCategory> = emptyList(),
    onSetStimulusCategories: ((List<String>, (Boolean) -> Unit) -> Unit)? = null,
    /** The card's concept button colour (step C2). Null = the card has no concept (grey button). */
    conceptBadge: ConceptBadge? = null,
    /** Opens the concept window. Null = no concept button on this card (import previews). */
    onConcept: (() -> Unit)? = null,
    /** Saves a rating picked from the badge. Null = the badge is read only (import previews). */
    onSetRating: ((Int) -> Unit)? = null,
    /** Independently bookmarked ক/খ sub-question ids. */
    savedPartQuestionIds: Set<String> = emptySet(),
    /** Toggles one ক/খ bookmark; absent in read-only/import previews. */
    onToggleSavedPart: ((SavedSubQuestion) -> Unit)? = null,
) {
    val dark = LocalDarkTheme.current
    val shownCategories = categories.ifEmpty { LocalImportCategories.current }
    val importSet = LocalSetImportCategories.current
    val saveCategories = onSetStimulusCategories ?: importSet?.let { save ->
        { ids: List<String>, done: (Boolean) -> Unit -> save(group, ids); done(true) }
    }
    val listSetRating = LocalSetCardRating.current
    val setRating: ((Int) -> Unit)? = onSetRating ?: listSetRating?.let { save -> { value: Int -> save(group, value) } }
    val clipMenu = LocalCardClipMenu.current?.invoke(group)
    var menuOpen by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    var showReference by remember(group.referenceText) { mutableStateOf(false) }
    val categoryTargetKey = group.stimulusId ?: group.subQuestions.singleOrNull()?.id.orEmpty()
    val storedCategoryIds = if (group.stimulusId != null) {
        group.stimulusCategoryIds
    } else {
        group.subQuestions.singleOrNull()?.categoryIds.orEmpty()
    }
    var selectedCategoryIds by remember(categoryTargetKey) { mutableStateOf(storedCategoryIds) }
    var lastPersistedCategoryIds by remember(categoryTargetKey) { mutableStateOf(storedCategoryIds) }
    LaunchedEffect(storedCategoryIds) {
        if (storedCategoryIds != lastPersistedCategoryIds) {
            lastPersistedCategoryIds = storedCategoryIds
            selectedCategoryIds = storedCategoryIds
        }
    }

    if (confirmDelete) {
        AlertDialog(
            onDismissRequest = { confirmDelete = false },
            title = { Text("প্রশ্ন কার্ড মুছবেন?") },
            text = { Text("এই কার্ডের অন্তর্ভুক্ত সব প্রশ্ন মুছে যাবে। আগে তৈরি প্রশ্নপত্রে সংরক্ষিত snapshot থাকবে; মূল প্রশ্নের সংযোগ বিচ্ছিন্ন হবে।") },
            confirmButton = { TextButton(onClick = { confirmDelete = false; onDelete?.invoke() }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { confirmDelete = false }) { Text("বাতিল") } },
        )
    }
    if (showReference) {
        AlertDialog(
            onDismissRequest = { showReference = false },
            text = {
                if (group.referenceText.isBlank()) {
                    Text("কোনো রেফারেন্স লেখা নেই")
                } else {
                    RichLatexText(
                        group.referenceText,
                        Modifier.fillMaxWidth(),
                        color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
                    )
                }
            },
            confirmButton = { TextButton(onClick = { showReference = false }) { Text("বন্ধ") } },
        )
    }

    Card(
        modifier = Modifier.fillMaxWidth().alpha(if (clipMenu?.isCut == true) 0.55f else 1f),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.5.dp, if (dark) QuestionCardPalette.DarkCardBorder else QuestionCardPalette.LightCardBorder),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth()
                    .height(36.dp)
                    .background(QuestionCardPalette.Ribbon)
                    .padding(start = 8.dp, end = 5.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    "প্রশ্ন ${number.toBengali()}",
                    color = Color.White,
                    fontWeight = FontWeight.Bold,
                    fontSize = 12.sp,
                    maxLines = 1,
                )
                if (onToggleSelected != null) {
                    Spacer(Modifier.width(3.dp))
                    Box(
                        modifier = Modifier.size(width = 44.dp, height = 36.dp)
                            .clickable { onToggleSelected(!selected) }
                            .semantics {
                                role = Role.Checkbox
                                toggleableState = if (selected) ToggleableState.On else ToggleableState.Off
                                contentDescription = "প্রশ্ন নির্বাচন"
                            },
                        contentAlignment = Alignment.Center,
                    ) {
                        Box(
                            Modifier.size(20.dp)
                                .background(
                                    color = if (selected) Color.White else Color.Transparent,
                                    shape = RoundedCornerShape(4.dp),
                                )
                                .border(2.dp, Color.White, RoundedCornerShape(4.dp)),
                            contentAlignment = Alignment.Center,
                        ) {
                            if (selected) {
                                Text("✓", color = QuestionCardPalette.Ribbon, fontWeight = FontWeight.Bold, fontSize = 14.sp)
                            }
                        }
                    }
                }
                StimulusCategoryDropdown(
                    categories = shownCategories,
                    selectedIds = selectedCategoryIds,
                    enabled = saveCategories != null,
                    // Recheck item 7: a card without a stimulus edits the question's own category, so the hint says so.
                    placeholder = if (group.stimulusId != null) "উদ্দীপক ক্যাটাগরি" else "দাগের ক্যাটাগরি",
                    modifier = Modifier.weight(1f),
                    onToggle = { categoryId ->
                        val next = if (categoryId in selectedCategoryIds) {
                            selectedCategoryIds - categoryId
                        } else {
                            selectedCategoryIds + categoryId
                        }
                        selectedCategoryIds = next
                        saveCategories?.invoke(next) { saved ->
                            if (saved) {
                                lastPersistedCategoryIds = next
                            } else if (selectedCategoryIds == next) {
                                // Do not roll back a newer tap while its serialized save is still pending.
                                selectedCategoryIds = lastPersistedCategoryIds
                            }
                        }
                    },
                )
                Spacer(Modifier.width(4.dp))
                Box {
                    var ratingOpen by remember { mutableStateOf(false) }
                    Box(Modifier.clickable(enabled = setRating != null) { ratingOpen = true }) {
                        TypeCqRatingBadge(QuestionCardRules.rating(group))
                    }
                    DropdownMenu(expanded = ratingOpen, onDismissRequest = { ratingOpen = false }) {
                        val current = QuestionCardRules.rating(group)
                        (1..5).forEach { value ->
                            DropdownMenuItem(
                                text = {
                                    Text(
                                        "${value.toBengali()}★ · ${com.questionbank.app.domain.question.RatingRules.name(value)}",
                                        fontWeight = if (value == current) FontWeight.Bold else FontWeight.Normal,
                                    )
                                },
                                onClick = { ratingOpen = false; setRating?.invoke(value) },
                            )
                        }
                    }
                }
                if (onEdit != null || onDelete != null || onCopy != null || onDetail != null || group.stimulusId != null) {
                    Spacer(Modifier.width(5.dp))
                    Box {
                        Box(
                            modifier = Modifier.size(width = 44.dp, height = 36.dp)
                                .clickable { menuOpen = true }
                                .semantics {
                                    role = Role.Button
                                    contentDescription = "আরও বিকল্প"
                                },
                            contentAlignment = Alignment.Center,
                        ) {
                            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            if (onDetail != null) {
                                IconMenuItem("বিস্তারিত খুলুন", MenuIcons.Open) { menuOpen = false; onDetail() }
                            }
                            if (onEdit != null) {
                                IconMenuItem("প্রশ্ন সম্পাদনা", MenuIcons.Edit) { menuOpen = false; onEdit() }
                            }
                            if (group.stimulusId != null) {
                                IconMenuItem("রেফারেন্স দেখুন", MenuIcons.Reference) { menuOpen = false; showReference = true }
                            } else {
                                NotYetMenuItem("রেফারেন্স দেখুন", MenuIcons.Reference, "এই প্রশ্নে উদ্দীপক নেই")
                            }
                            val unavailable = "এই পাতায় ব্যবহার করা যায় না"
                            val copy = clipMenu?.copy
                            if (copy != null) {
                                IconMenuItem("সম্পূর্ণ গ্রুপ কপি", MenuIcons.Copy) { menuOpen = false; copy() }
                            } else {
                                NotYetMenuItem("সম্পূর্ণ গ্রুপ কপি", MenuIcons.Copy, unavailable)
                            }
                            if (onCopy != null) {
                                IconMenuItem("ডুপ্লিকেট", MenuIcons.Duplicate) { menuOpen = false; onCopy() }
                            }
                            val cut = clipMenu?.cut
                            if (clipMenu?.isCut == true) {
                                IconMenuItem("কাট বাতিল", MenuIcons.CancelCut) { menuOpen = false; clipMenu.cancelCut() }
                            } else if (cut != null) {
                                IconMenuItem("কাট", MenuIcons.Cut) { menuOpen = false; cut() }
                            } else {
                                NotYetMenuItem("কাট", MenuIcons.Cut, unavailable)
                            }
                            listOf(true, false).forEach { after ->
                                val label = if (after) "এর পরে পেস্ট" else "এর আগে পেস্ট"
                                val icon = if (after) MenuIcons.PasteAfter else MenuIcons.PasteBefore
                                val paste = clipMenu?.paste
                                if (paste != null) {
                                    IconMenuItem(label, icon) { menuOpen = false; paste(after) }
                                } else {
                                    NotYetMenuItem(label, icon, clipMenu?.pasteBlocked ?: unavailable)
                                }
                            }
                            if (onDelete != null) {
                                IconMenuItem("সম্পূর্ণ গ্রুপ মুছুন", MenuIcons.Delete, MaterialTheme.colorScheme.error) {
                                    menuOpen = false; confirmDelete = true
                                }
                            }
                        }
                    }
                }
            }

            if (clipMenu?.isCut == true) {
                Text(
                    "কাট করা · পেস্ট করলে সরে যাবে",
                    modifier = Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.errorContainer)
                        .padding(horizontal = 10.dp, vertical = 3.dp),
                    color = MaterialTheme.colorScheme.onErrorContainer,
                    fontSize = 11.sp,
                )
            }

            val topTags = cardTopTags(group)
            if (group.paperUsages.isNotEmpty() || topTags.isNotEmpty()) {
                val metadataDivider = MaterialTheme.colorScheme.outlineVariant
                CompositionLocalProvider(LocalLayoutDirection provides LayoutDirection.Ltr) {
                    Row(
                        modifier = Modifier.fillMaxWidth()
                            .background(if (dark) QuestionCardPalette.DarkPaperRow else QuestionCardPalette.LightPaperRow)
                            .drawBehind {
                                drawLine(
                                    color = metadataDivider,
                                    start = Offset(0f, size.height),
                                    end = Offset(size.width, size.height),
                                    strokeWidth = 1.dp.toPx(),
                                )
                            }
                            .padding(horizontal = 10.dp, vertical = 4.dp),
                        verticalAlignment = Alignment.Top,
                    ) {
                        when {
                            group.paperUsages.isNotEmpty() && topTags.isNotEmpty() -> {
                                PaperAndBoardRow(
                                    paper = { PaperCategoryChipRow(group.paperUsages) },
                                    boardTags = sortedCardBoardTags(topTags, boards),
                                    modifier = Modifier.fillMaxWidth(),
                                )
                            }
                            group.paperUsages.isNotEmpty() -> PaperCategoryChipRow(group.paperUsages, Modifier.weight(1f))
                            else -> TagChipRow(topTags, boards, Modifier.fillMaxWidth())
                        }
                    }
                }
            }

            val upperImages = group.stimulusImages.filter { it.placement.equals("TOP", true) }.sortedBy { it.position }
            val lowerImages = group.stimulusImages.filterNot { it.placement.equals("TOP", true) }.sortedBy { it.position }
            Column(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 10.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (upperImages.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        upperImages.forEach { image ->
                            if (imagePipeline != null) {
                                StimulusImageFrame(imagePipeline, image.imageId, imageScope, dark, image.width, image.height)
                            } else {
                                StimulusImageUnavailableFrame(dark, image.width, image.height)
                            }
                        }
                    }
                }
                if (group.stimulusText.isNotBlank()) {
                    RichLatexText(
                        group.stimulusText,
                        Modifier.fillMaxWidth(),
                        color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
                    )
                }
                if (lowerImages.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        lowerImages.forEach { image ->
                            if (imagePipeline != null) {
                                StimulusImageFrame(imagePipeline, image.imageId, imageScope, dark, image.width, image.height)
                            } else {
                                StimulusImageUnavailableFrame(dark, image.width, image.height)
                            }
                        }
                    }
                }
                if (group.subQuestions.isNotEmpty()) {
                    Column(
                        modifier = Modifier.fillMaxWidth().padding(top = 4.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        // The legacy card has one separator above the sub-question section, not between every sub-question.
                        androidx.compose.material3.HorizontalDivider(
                            color = if (dark) QuestionCardPalette.DarkQuestionDivider else QuestionCardPalette.LightQuestionDivider,
                        )
                        group.subQuestions.forEach { question ->
                            QuestionCardSubQuestion(
                                question = question,
                                boards = boards,
                                imagePipeline = imagePipeline,
                                imageScope = imageScope,
                                showQuestionBoards = group.stimulusId != null,
                                isSaved = question.id in savedPartQuestionIds,
                                onToggleSaved = if (question.label == CqLabel.KA || question.label == CqLabel.KHA) {
                                    onToggleSavedPart?.let { action -> { action(question) } }
                                } else null,
                            )
                        }
                    }
                }
            }
            // Step C2: the concept button sits in the bottom-right corner of every saved card.
            if (onConcept != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                    horizontalArrangement = Arrangement.End,
                ) {
                    ConceptButton(conceptBadge, onConcept)
                }
            }
        }
    }
}

@Composable
private fun StimulusCategoryDropdown(
    categories: List<CqCategory>,
    selectedIds: List<String>,
    enabled: Boolean,
    placeholder: String,
    modifier: Modifier = Modifier,
    onToggle: (String) -> Unit,
) {
    val scrollState = rememberScrollState()
    var expanded by remember { mutableStateOf(false) }
    val addCategory = LocalAddCardCategory.current
    var newName by remember { mutableStateOf<String?>(null) }
    var newColor by remember { mutableStateOf("") }
    newName?.let { typed ->
        AlertDialog(
            onDismissRequest = { newName = null },
            title = { Text("নতুন যোগ করুন") },
            text = {
                Column {
                    androidx.compose.material3.OutlinedTextField(value = typed, onValueChange = { newName = it }, label = { Text("নাম") }, singleLine = true)
                    com.questionbank.app.ui.components.CategoryColorPicker(newColor, { newColor = it })
                    if (categories.any { it.name.trim().equals(typed.trim(), ignoreCase = true) }) {
                        Text("এই নামে ক্যাটাগরি আগে থেকেই আছে, সেভ হবে না।", color = MaterialTheme.colorScheme.error, fontSize = 12.sp)
                    }
                }
            },
            confirmButton = {
                TextButton(enabled = typed.isNotBlank() && categories.none { it.name.trim().equals(typed.trim(), ignoreCase = true) }, onClick = { newName = null; addCategory?.invoke(typed, newColor) }) { Text("সংরক্ষণ") }
            },
            dismissButton = { TextButton(onClick = { newName = null }) { Text("বাতিল") } },
        )
    }
    val names = selectedIds.mapNotNull { id -> categories.firstOrNull { it.id == id }?.name }
    val label = names.joinToString(", ")
    val visibleOptions = categories.filter { !it.archived || it.id in selectedIds }
    // The field takes the colour of the first selected category that has one; text flips to dark on light colours.
    val pickedRgb = selectedIds.firstNotNullOfOrNull { id ->
        com.questionbank.app.domain.cq.CategoryPalette.rgb(categories.firstOrNull { it.id == id }?.color)
    }
    val fieldBackground = pickedRgb?.let { Color(0xFF000000L or (it.toLong() and 0xFFFFFFL)) } ?: Color.White.copy(alpha = 0.13f)
    val onField = if (pickedRgb != null && com.questionbank.app.domain.cq.CategoryPalette.useDarkTextOn(pickedRgb)) Color(0xFF1B1B1B) else Color.White

    Box(modifier.height(32.dp)) {
        Row(
            modifier = Modifier.fillMaxWidth().fillMaxHeight()
                .clip(RoundedCornerShape(6.dp))
                .background(fieldBackground)
                .clickable(enabled = enabled) { expanded = true }
                .padding(start = 7.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                text = label.ifBlank { placeholder },
                modifier = Modifier.weight(1f).horizontalScroll(scrollState),
                color = if (label.isBlank()) Color.White.copy(alpha = 0.68f) else onField,
                fontSize = 10.sp,
                maxLines = 1,
                softWrap = false,
            )
            Text("▾", color = onField.copy(alpha = 0.9f), fontSize = 13.sp)
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (visibleOptions.isEmpty()) {
                DropdownMenuItem(
                    text = { Text("এখনো কোনো ক্যাটাগরি নেই") },
                    onClick = {},
                    enabled = false,
                )
            }
            if (addCategory != null) {
                DropdownMenuItem(text = { Text("+ নতুন ক্যাটাগরি") }, onClick = { expanded = false; newName = ""; newColor = "" })
            }
            visibleOptions.forEach { category ->
                val checked = category.id in selectedIds
                // An archived category cannot be newly selected, but an existing link may be removed.
                val itemEnabled = enabled && (!category.archived || checked)
                DropdownMenuItem(
                    text = {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            androidx.compose.material3.Checkbox(
                                checked = checked,
                                enabled = itemEnabled,
                                onCheckedChange = null,
                            )
                            com.questionbank.app.ui.components.CategoryColorDot(category.color, Modifier.padding(horizontal = 6.dp))
                            Text(
                                if (category.archived) "${category.name} (আর্কাইভড)" else category.name,
                                color = if (itemEnabled) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                        }
                    },
                    onClick = { if (itemEnabled) onToggle(category.id) },
                    enabled = itemEnabled,
                )
            }
        }
    }
}

/**
 * Paper-category chips on one line (scrolls sideways when too long). The box wraps its content so the
 * width is the natural chip width (capped by the parent) and [PaperAndBoardRow] can see how much room is left.
 */
@Composable
private fun PaperCategoryChipRow(usages: List<com.questionbank.app.domain.question.PaperUsage>, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val scrollState = rememberScrollState()
    val scrollable = scrollState.maxValue > 0
    Box(
        modifier = modifier
            .drawBehind {
                val maxScroll = scrollState.maxValue
                val viewport = scrollState.viewportSize
                if (maxScroll > 0 && viewport > 0 && size.width > 0f) {
                    val centerY = size.height - 1.dp.toPx()
                    val trackWidth = size.width
                    val thumbWidth = (trackWidth * viewport.toFloat() / (viewport + maxScroll))
                        .coerceAtLeast(16.dp.toPx())
                        .coerceAtMost(trackWidth)
                    val progress = (scrollState.value.toFloat() / maxScroll).coerceIn(0f, 1f)
                    val thumbStart = (trackWidth - thumbWidth) * progress
                    val trackColor = if (dark) QuestionCardPalette.DarkPaperChipBorder else QuestionCardPalette.LightPaperChipBorder
                    val thumbColor = if (dark) QuestionCardPalette.DarkPaperChipText else QuestionCardPalette.LightPaperChipText
                    drawLine(trackColor, Offset(0f, centerY), Offset(trackWidth, centerY), 1.dp.toPx(), cap = StrokeCap.Round)
                    drawLine(thumbColor, Offset(thumbStart, centerY), Offset(thumbStart + thumbWidth, centerY), 1.dp.toPx(), cap = StrokeCap.Round)
                }
            }
            .padding(bottom = if (scrollable) 3.dp else 0.dp),
    ) {
        Row(
            modifier = Modifier.horizontalScroll(scrollState),
            horizontalArrangement = Arrangement.spacedBy(5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            usages.forEach { usage ->
                val chipShape = RoundedCornerShape(6.dp)
                val chipColor = if (dark) QuestionCardPalette.DarkPaperChipText else QuestionCardPalette.LightPaperChipText
                Row(
                    modifier = Modifier
                        .clip(chipShape)
                        .background(if (dark) QuestionCardPalette.DarkPaperChip else QuestionCardPalette.LightPaperChip)
                        .border(
                            1.dp,
                            if (dark) QuestionCardPalette.DarkPaperChipBorder else QuestionCardPalette.LightPaperChipBorder,
                            chipShape,
                        )
                        .padding(horizontal = 6.dp, vertical = 2.dp),
                    horizontalArrangement = Arrangement.spacedBy(3.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    AwardMark(chipColor)
                    Text(
                        usage.categoryName,
                        color = chipColor,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                    )
                }
            }
        }
    }
}

/**
 * Metadata row (card top, and each sub-question's solution button): the leading item ("paper": paper-category chips or the button) stays on ONE line at the left; board chips flow right-to-left,
 * starting in the space to the right of the paper chips. When that first line is full, the remaining
 * board chips wrap onto the lines BELOW and use the FULL width (so they fill the empty space under the
 * paper chips instead of stacking in a narrow right-hand column). Every line stays right-aligned.
 */
@Composable
private fun PaperAndBoardRow(
    paper: @Composable () -> Unit,
    boardTags: List<com.questionbank.app.domain.question.BoardTag>,
    modifier: Modifier = Modifier,
    firstLineChipTop: Dp = 0.dp,
) {
    Layout(
        content = {
            paper()
            boardTags.forEach { BoardTagChip(it) }
        },
        modifier = modifier,
    ) { measurables, constraints ->
        val total = constraints.maxWidth
        val paperGap = 8.dp.roundToPx()
        val chipGap = 3.dp.roundToPx()
        val lineGap = 3.dp.roundToPx()
        val chipTop = firstLineChipTop.roundToPx()
        val loose = Constraints(0, total, 0, constraints.maxHeight)
        val paperPlaceable = measurables[0].measure(loose)
        val chips = measurables.drop(1).map { it.measure(loose) }

        // Split chips into lines: line 0 shares the row with the paper chips, later lines use the full width.
        val firstLimit = (total - paperPlaceable.width - paperGap).coerceAtLeast(0)
        val lines = mutableListOf<List<androidx.compose.ui.layout.Placeable>>()
        var current = mutableListOf<androidx.compose.ui.layout.Placeable>()
        var currentWidth = 0
        var limit = firstLimit
        for (chip in chips) {
            val needed = if (current.isEmpty()) chip.width else currentWidth + chipGap + chip.width
            val fits = needed <= limit || (current.isEmpty() && limit == total)
            if (fits) {
                current.add(chip)
                currentWidth = needed
            } else {
                lines.add(current) // may be an empty first line (paper only)
                current = mutableListOf(chip)
                currentWidth = chip.width
                limit = total
            }
        }
        if (current.isNotEmpty()) lines.add(current)

        val lineHeights = lines.mapIndexed { index, line ->
            val chipsHeight = line.maxOfOrNull { it.height } ?: 0
            if (index == 0) maxOf(paperPlaceable.height, if (line.isEmpty()) 0 else chipsHeight + chipTop) else chipsHeight
        }
        val firstLineHeight = if (lines.isEmpty()) paperPlaceable.height else lineHeights[0]
        val height = if (lines.isEmpty()) firstLineHeight
        else lineHeights.sum() + lineGap * (lines.size - 1)

        layout(total, height) {
            paperPlaceable.place(0, 0)
            var y = 0
            lines.forEachIndexed { index, line ->
                var x = total
                line.forEach { chip ->
                    x -= chip.width
                    chip.place(x, if (index == 0) y + chipTop else y)
                    x -= chipGap
                }
                y += lineHeights[index] + lineGap
            }
        }
    }
}

@Composable
private fun EyeMark(color: Color) {
    Canvas(Modifier.size(width = 12.dp, height = 9.dp)) {
        val eye = Path().apply {
            moveTo(size.width * 0.08f, size.height * 0.5f)
            cubicTo(size.width * 0.28f, size.height * 0.05f, size.width * 0.72f, size.height * 0.05f, size.width * 0.92f, size.height * 0.5f)
            cubicTo(size.width * 0.72f, size.height * 0.95f, size.width * 0.28f, size.height * 0.95f, size.width * 0.08f, size.height * 0.5f)
            close()
        }
        drawPath(eye, color = color, style = Stroke(width = 1.dp.toPx()))
        drawCircle(color = color, radius = 1.4.dp.toPx(), center = Offset(size.width / 2f, size.height / 2f))
    }
}

@Composable
private fun AwardMark(color: Color) {
    Canvas(Modifier.size(12.dp)) {
        val stroke = 1.dp.toPx()
        val center = Offset(size.width / 2f, size.height * 0.34f)
        val radius = size.minDimension * 0.25f
        drawCircle(color = color, radius = radius, center = center, style = Stroke(width = stroke))
        val ribbons = Path().apply {
            moveTo(center.x - radius * 0.62f, center.y + radius * 0.72f)
            lineTo(center.x - radius * 0.95f, size.height * 0.94f)
            lineTo(center.x, size.height * 0.77f)
            lineTo(center.x + radius * 0.95f, size.height * 0.94f)
            lineTo(center.x + radius * 0.62f, center.y + radius * 0.72f)
        }
        drawPath(ribbons, color = color, style = Stroke(width = stroke))
    }
}

@Composable
private fun StimulusImageFrame(
    imagePipeline: ImagePipeline,
    imageId: String,
    imageScope: ImageScope,
    dark: Boolean,
    width: Long,
    height: Long,
) {
    val shape = RoundedCornerShape(12.dp)
    Box(
        Modifier.fillMaxWidth()
            .clip(shape)
            .background(if (dark) QuestionCardPalette.DarkBoardBackground else QuestionCardPalette.LightBoardBackground)
            .border(
                1.dp,
                if (dark) QuestionCardPalette.DarkBoardBorder else QuestionCardPalette.LightBoardBorder,
                shape,
            ),
    ) {
        MediaFullWidthImage(imagePipeline, imageId, imageScope, width, height)
    }
}

@Composable
private fun StimulusImageUnavailableFrame(dark: Boolean, width: Long, height: Long) {
    val shape = RoundedCornerShape(12.dp)
    val placeholder = boundedStimulusImageAspectRatio(width, height)?.let { ratio ->
        Modifier.fillMaxWidth().aspectRatio(ratio)
    } ?: Modifier.fillMaxWidth().height(96.dp)
    Box(
        placeholder
            .clip(shape)
            .background(if (dark) QuestionCardPalette.DarkBoardBackground else QuestionCardPalette.LightBoardBackground)
            .border(
                1.dp,
                if (dark) QuestionCardPalette.DarkBoardBorder else QuestionCardPalette.LightBoardBorder,
                shape,
            ),
        contentAlignment = Alignment.Center,
    ) {
        Text("ছবি অনুপলব্ধ", style = MaterialTheme.typography.labelSmall)
    }
}

@Composable
private fun QuestionCardSubQuestion(
    question: com.questionbank.app.domain.question.SavedSubQuestion,
    boards: List<BoardItem>,
    imagePipeline: ImagePipeline?,
    imageScope: ImageScope,
    showQuestionBoards: Boolean,
    isSaved: Boolean,
    onToggleSaved: (() -> Unit)?,
) {
    val dark = LocalDarkTheme.current
    var showSolution by remember(question.id) { mutableStateOf(false) }
    val hasSolution = question.orderedSolutionParts.isNotEmpty() || question.solutionParts.any(String::isNotBlank)
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        // Legacy layout: the letter ("গ.") sits in a narrow left column and the question text starts right beside it;
        // wrapped lines stay in the text column. The marks ("৩ নম্বর") are not shown on the card.
        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(3.dp),
            verticalAlignment = Alignment.Top,
        ) {
            Text(
                question.label?.letter?.let { "$it." } ?: "প্রশ্ন",
                modifier = Modifier.widthIn(min = 14.dp),
                style = MaterialTheme.typography.labelLarge,
                fontWeight = FontWeight.Bold,
                color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
            )
            RichLatexText(
                question.text,
                Modifier.weight(1f),
                color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
            )
            if (onToggleSaved != null) {
                Box(
                    modifier = Modifier.size(30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .clickable(onClick = onToggleSaved)
                        .semantics {
                            role = Role.Button
                            contentDescription = if (isSaved) "${question.label?.letter} দাগের প্রশ্ন সেভ করা আছে; সরাতে চাপুন"
                                else "${question.label?.letter} দাগের প্রশ্ন সেভ করুন"
                        },
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        if (isSaved) "★" else "☆",
                        color = if (isSaved) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 21.sp,
                    )
                }
            }
        }
        // The board chips start beside the button; more lines go under it, across the full width, each right-aligned.
        PaperAndBoardRow(
            paper = {
                val buttonShape = RoundedCornerShape(8.dp)
                Box(
                    modifier = Modifier.height(28.dp)
                        .background(
                            color = when {
                                !hasSolution -> if (dark) QuestionCardPalette.DarkDisabledSolution else QuestionCardPalette.LightDisabledSolution
                                dark -> QuestionCardPalette.DarkSolutionButton
                                else -> QuestionCardPalette.LightSolutionButton
                            },
                            shape = buttonShape,
                        )
                        .border(
                            1.dp,
                            if (dark) QuestionCardPalette.DarkSolutionBorder else QuestionCardPalette.LightSolutionBorder,
                            buttonShape,
                        )
                        .clickable(enabled = hasSolution) { showSolution = !showSolution }
                        .semantics {
                            role = Role.Button
                            contentDescription = if (showSolution) "সমাধান লুকাও" else "সমাধান দেখো"
                        }
                        .padding(horizontal = 10.dp, vertical = 4.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    val solutionTextColor = when {
                        !hasSolution -> if (dark) QuestionCardPalette.DarkMuted else QuestionCardPalette.LightMuted
                        dark -> QuestionCardPalette.DarkSolutionText
                        else -> QuestionCardPalette.LightSolutionText
                    }
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        EyeMark(solutionTextColor)
                        Text(
                            if (showSolution) "সমাধান লুকাও" else "সমাধান দেখো",
                            color = solutionTextColor,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                            maxLines = 1,
                        )
                    }
                }
            },
            boardTags = if (showQuestionBoards) sortedCardBoardTags(question.boards, boards) else emptyList(),
            modifier = Modifier.fillMaxWidth(),
            // The first chip line is level with the button (button 28dp, chip ~18dp -> ~5dp offset).
            firstLineChipTop = 5.dp,
        )
        if (showSolution && hasSolution) {
            Column(
                Modifier.fillMaxWidth()
                    .background(
                        if (dark) QuestionCardPalette.DarkSolutionPanel else QuestionCardPalette.LightSolutionPanel,
                        RoundedCornerShape(9.dp),
                    )
                    .border(
                        1.dp,
                        if (dark) QuestionCardPalette.DarkSolutionPanelBorder else QuestionCardPalette.LightSolutionPanelBorder,
                        RoundedCornerShape(9.dp),
                    )
                    .padding(10.dp),
                verticalArrangement = Arrangement.spacedBy(7.dp),
            ) {
                val ordered = question.orderedSolutionParts.sortedBy { it.position }
                if (ordered.isNotEmpty()) {
                    ordered.forEach { part ->
                        if (part.partType == "IMAGE") {
                            val id = part.imageId
                            if (id != null && imagePipeline != null) {
                                MediaThumbnail(imagePipeline, id, imageScope)
                            } else {
                                Text("সমাধানের ছবি অনুপলব্ধ", style = MaterialTheme.typography.labelSmall)
                            }
                        } else if (!part.textContent.isNullOrBlank()) {
                            RichLatexText(
                                part.textContent,
                                Modifier.fillMaxWidth(),
                                color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
                            )
                        }
                    }
                } else {
                    question.solutionParts.forEach {
                        RichLatexText(
                            it,
                            Modifier.fillMaxWidth(),
                            color = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText,
                        )
                    }
                }
            }
        }
    }
}

/** Shared compact badge retains the existing text format for Chapter CQ. */
@Composable
internal fun RatingBadge(rating: Int) {
    RatingBadgeContent(ratingText(rating))
}

/** Type CQ uses the five-star label shown in the legacy Collection card. */
@Composable
private fun TypeCqRatingBadge(rating: Int) {
    RatingBadgeContent(typeCqRatingText(rating))
}

@Composable
private fun RatingBadgeContent(label: String) {
    val dark = LocalDarkTheme.current
    val shape = RoundedCornerShape(6.dp)
    Text(
        label,
        modifier = Modifier
            .background(
                if (dark) QuestionCardPalette.DarkRatingBackground else QuestionCardPalette.LightRatingBackground,
                shape,
            )
            .border(
                1.dp,
                if (dark) QuestionCardPalette.DarkRatingBorder else QuestionCardPalette.LightRatingBorder,
                shape,
            )
            .padding(horizontal = 6.dp, vertical = 1.dp),
        color = if (dark) QuestionCardPalette.DarkRatingText else QuestionCardPalette.LightRatingText,
        fontWeight = FontWeight.SemiBold,
        fontSize = 10.sp,
        maxLines = 1,
    )
}
