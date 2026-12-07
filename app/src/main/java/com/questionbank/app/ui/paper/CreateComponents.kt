package com.questionbank.app.ui.paper

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.FilterChip
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.ui.components.CloseGlyph
import com.questionbank.app.ui.components.SearchGlyph
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.paper.CreateCategoryChip
import com.questionbank.app.domain.paper.CreateListRules
import com.questionbank.app.domain.paper.NewPaperTexts
import com.questionbank.app.domain.paper.SelectedQuestionTexts

@Composable
internal fun CreateSearchField(
    value: String,
    onValueChange: (String) -> Unit,
    autoFocus: Boolean = false,
) {
    val keyboard = LocalSoftwareKeyboardController.current
    val focusRequester = remember { FocusRequester() }
    LaunchedEffect(autoFocus) { if (autoFocus) runCatching { focusRequester.requestFocus() } }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        modifier = Modifier.fillMaxWidth().focusRequester(focusRequester),
        singleLine = true,
        shape = RoundedCornerShape(16.dp),
        placeholder = { Text(CREATE_SEARCH_HINT, fontSize = 13.sp) },
        leadingIcon = {
            SearchGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant, iconSize = 20.dp)
        },
        trailingIcon = {
            if (value.isNotEmpty()) {
                IconButton(
                    onClick = { onValueChange("") },
                    modifier = Modifier.semantics { contentDescription = "সার্চ মুছুন" },
                ) {
                    CloseGlyph(color = MaterialTheme.colorScheme.onSurfaceVariant, iconSize = 16.dp)
                }
            }
        },
        keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
        keyboardActions = KeyboardActions(onSearch = { keyboard?.hide() }),
        textStyle = MaterialTheme.typography.bodyMedium,
    )
}

/** The search button of the Create header ribbon; it opens the search field (and closes it, clearing the text). */
@Composable
internal fun CreateHeaderSearchButton(open: Boolean, onToggle: () -> Unit) {
    IconButton(
        onClick = onToggle,
        modifier = Modifier.semantics { contentDescription = if (open) "সার্চ বন্ধ করুন" else "খুঁজুন" },
    ) {
        if (open) CloseGlyph(color = Color.White, iconSize = 20.dp) else SearchGlyph(color = Color.White, iconSize = 22.dp)
    }
}

@Composable
internal fun CreateCategoryChips(
    chips: List<CreateCategoryChip>,
    selectedCategoryId: String?,
    onSelect: (String?) -> Unit,
) {
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        chips.forEach { chip ->
            FilterChip(
                selected = chip.categoryId == selectedCategoryId,
                onClick = { onSelect(chip.categoryId) },
                label = {
                    Text(
                        CreateListRules.chipLabel(chip),
                        fontSize = 12.sp,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                },
                modifier = Modifier.heightIn(min = 48.dp),
            )
        }
    }
}

@Composable
internal fun CreatePasteBanner(
    text: String,
    destination: String,
    canPaste: Boolean,
    onPaste: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.secondaryContainer,
        tonalElevation = 1.dp,
    ) {
        Row(
            modifier = Modifier.padding(start = 14.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Box(
                modifier = Modifier.size(38.dp).clip(RoundedCornerShape(12.dp)).background(MaterialTheme.colorScheme.primary.copy(alpha = 0.12f)),
                contentAlignment = Alignment.Center,
            ) { CreateGlyph("copy", MaterialTheme.colorScheme.primary, Modifier.size(20.dp)) }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(text, color = MaterialTheme.colorScheme.onSecondaryContainer, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(destination, color = MaterialTheme.colorScheme.onSecondaryContainer.copy(alpha = 0.78f), fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Button(onClick = onPaste, enabled = canPaste, modifier = Modifier.heightIn(min = 48.dp)) {
                Text("পেস্ট", fontSize = 12.sp)
            }
            IconButton(onClick = onClear, modifier = Modifier.semantics { contentDescription = "ক্লিপবোর্ড খালি করুন" }) {
                CloseGlyph(color = MaterialTheme.colorScheme.onSecondaryContainer, iconSize = 16.dp)
            }
        }
    }
}

@Composable
internal fun CreateSelectedQuestionsBanner(
    count: Int,
    totalMarks: Double,
    onGoToCollection: () -> Unit,
    onCreate: () -> Unit,
    onDeselectAll: () -> Unit,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.primaryContainer,
        tonalElevation = 1.dp,
    ) {
        Column(modifier = Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Box(
                    modifier = Modifier.size(42.dp).clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) {
                    CreateGlyph(
                        if (count > 0) "check" else "paper",
                        MaterialTheme.colorScheme.onPrimary,
                        Modifier.size(20.dp),
                    )
                }
                Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(SelectedQuestionTexts.title(count), color = MaterialTheme.colorScheme.onPrimaryContainer, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                    Text(SelectedQuestionTexts.hint(count), color = MaterialTheme.colorScheme.onPrimaryContainer.copy(alpha = 0.86f), fontSize = 12.sp)
                    if (count > 0) {
                        Text(
                            NewPaperTexts.totalMarks(totalMarks),
                            color = MaterialTheme.colorScheme.onPrimaryContainer,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Medium,
                        )
                    }
                }
            }
            if (count <= 0) {
                Button(onClick = onGoToCollection, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("প্রশ্ন বাছাই করুন")
                }
            } else {
                Button(onClick = onCreate, modifier = Modifier.fillMaxWidth().heightIn(min = 48.dp)) {
                    Text("নির্বাচিত প্রশ্ন দিয়ে তৈরি করুন", maxLines = 2)
                }
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    androidx.compose.material3.TextButton(onClick = onDeselectAll, modifier = Modifier.heightIn(min = 48.dp)) {
                        Text("নির্বাচন বাতিল", color = MaterialTheme.colorScheme.onPrimaryContainer, maxLines = 1)
                    }
                }
            }
        }
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun CreatePaperCard(
    paper: PaperCardSummary,
    selecting: Boolean,
    selected: Boolean,
    onClick: () -> Unit,
    onLongClick: () -> Unit,
) {
    val shape = RoundedCornerShape(16.dp)
    val borderColor = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.outlineVariant
    Surface(
        modifier = Modifier
            .fillMaxWidth()
            .clip(shape)
            .border(if (selected) 1.8.dp else 1.dp, borderColor, shape)
            .combinedClickable(onClick = onClick, onLongClick = onLongClick)
            .semantics {
                if (selecting) stateDescription = if (selected) "নির্বাচিত" else "নির্বাচিত নয়"
                role = Role.Button
            },
        shape = shape,
        color = if (selected) MaterialTheme.colorScheme.primaryContainer.copy(alpha = 0.48f) else MaterialTheme.colorScheme.surface,
        tonalElevation = if (selected) 1.dp else 0.dp,
    ) {
        Row(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            if (selecting) {
                Checkbox(
                    checked = selected,
                    onCheckedChange = { onClick() },
                    modifier = Modifier.size(48.dp),
                )
            }
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(5.dp)) {
                if (paper.shortName.isNotBlank()) {
                    Text(
                        paper.shortName,
                        modifier = Modifier.clip(RoundedCornerShape(7.dp))
                            .background(MaterialTheme.colorScheme.primaryContainer)
                            .padding(horizontal = 9.dp, vertical = 3.dp),
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        fontSize = 11.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Text(
                    paper.title,
                    color = MaterialTheme.colorScheme.onSurface,
                    fontSize = 15.sp,
                    fontWeight = FontWeight.SemiBold,
                    lineHeight = 21.sp,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                val subject = paper.subjectLine.trim()
                if (subject.isNotEmpty() && !subject.equals(paper.title.trim(), ignoreCase = true)) {
                    Text(subject, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                }
                val marksText = CreateListRules.marksText(paper.totalMarks)
                val metadata = buildString {
                    if (marksText != null) append("পূর্ণমান: $marksText  ·  ")
                    append("প্রশ্ন: ${CreateListRules.questionCountText(paper.questionCount)}টি")
                }
                Text(metadata, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
                Text("তৈরি: ${CreateListRules.dateText(paper.createdAt)}", color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            if (!selecting) {
                CreateGlyph("chevron_right", MaterialTheme.colorScheme.onSurfaceVariant, Modifier.size(20.dp))
            }
        }
    }
}

@Composable
internal fun CreateEmptyState(
    title: String,
    description: String,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.56f),
    ) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            CreateGlyph("document", MaterialTheme.colorScheme.primary, Modifier.size(34.dp))
            Text(title, color = MaterialTheme.colorScheme.onSurface, fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
            Text(description, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 12.sp)
            if (actionLabel != null && onAction != null) {
                androidx.compose.material3.TextButton(onClick = onAction, modifier = Modifier.heightIn(min = 48.dp)) {
                    Text(actionLabel)
                }
            }
        }
    }
}

@Composable
internal fun CreateSelectionActionBar(
    hasSelection: Boolean,
    onCategory: () -> Unit,
    onCopy: () -> Unit,
    onCut: () -> Unit,
    onPdf: () -> Unit,
    onDelete: () -> Unit,
) {
    data class Action(val label: String, val glyph: String, val callback: () -> Unit, val destructive: Boolean = false)
    val actions = listOf(
        Action("ক্যাটাগরি", "category", onCategory),
        Action("কপি", "copy", onCopy),
        Action("কাট", "cut", onCut),
        Action("PDF", "pdf", onPdf),
        Action("ডিলিট", "delete", onDelete, destructive = true),
    )
    Surface(
        color = MaterialTheme.colorScheme.surface,
        tonalElevation = 3.dp,
        shadowElevation = 5.dp,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 4.dp, vertical = 6.dp)) {
            actions.forEach { action ->
                val tint = when {
                    !hasSelection -> MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f)
                    action.destructive -> MaterialTheme.colorScheme.error
                    else -> MaterialTheme.colorScheme.primary
                }
                Column(
                    modifier = Modifier.weight(1f)
                        .heightIn(min = 58.dp)
                        .clip(RoundedCornerShape(12.dp))
                        .clickable(enabled = hasSelection, role = Role.Button, onClick = action.callback)
                        .semantics {
                            contentDescription = action.label
                            if (!hasSelection) stateDescription = "নিষ্ক্রিয়"
                        }
                        .padding(horizontal = 2.dp, vertical = 4.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    CreateGlyph(action.glyph, tint, Modifier.size(21.dp))
                    Text(
                        action.label,
                        color = tint,
                        fontSize = 11.sp,
                        lineHeight = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                        textAlign = androidx.compose.ui.text.style.TextAlign.Center,
                    )
                }
            }
        }
    }
}
