package com.questionbank.app.ui.hierarchy

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.HierarchyItem
import com.questionbank.app.domain.hierarchy.HierarchyJsonImport
import com.questionbank.app.domain.hierarchy.HierarchyJsonPreview
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.Breadcrumb
import com.questionbank.app.ui.format.bengaliSerial
import com.questionbank.app.ui.format.toBengali

/** Texts that differ between the subject, chapter and topic lists. [childUnit] is null for topics (nothing below a topic but questions). */
data class HierarchyLabels(
    val title: String,
    val addButton: String,
    val dialogTitle: String,
    val renameTitle: String,
    val totalLabel: String,
    val childUnit: String?,
)

private fun problemText(problem: HierarchyProblem?): String? = when (problem) {
    null -> null
    HierarchyProblem.BLANK -> "নাম খালি রাখা যাবে না।"
    HierarchyProblem.TOO_LONG -> "নাম ${HierarchyName.MAX_LENGTH.toBengali()} অক্ষরের বেশি হতে পারবে না।"
    HierarchyProblem.DUPLICATE -> "এই নামে আগেই আছে।"
    HierarchyProblem.NOT_FOUND -> "আইটেমটি আর নেই। ফিরে গিয়ে আবার চেষ্টা করুন।"
    HierarchyProblem.FAILED -> "সংরক্ষণ করা যায়নি।"
}

/**
 * Subject / chapter / topic list (plan 39.3, UI-02 and UI-03): breadcrumb, total counter, cards with serial, counts,
 * rename and delete in a 3-dot menu, and a reorder mode with up/down arrows that saves the order once, on "সংরক্ষণ".
 * [onCrumbClick] gets the index in [breadcrumb][rootCrumb + ancestors]; the last crumb is the current list and is not tappable.
 * [rootCrumb] null = no "বিষয় তালিকা" part; when no crumb is left at all (the Type CQ subject list) the breadcrumb row is not drawn.
 * [showHeaderMenu] true (Type CQ subject list only, plan v3 step 1) puts a ⋮ menu in the header and moves the "ক্রম পরিবর্তন" button into it.
 */
@Composable
fun HierarchyListScreen(
    viewModel: HierarchyListViewModel,
    labels: HierarchyLabels,
    onItemClick: ((HierarchyItem) -> Unit)?,
    onBack: (() -> Unit)?,
    onCrumbClick: (Int) -> Unit = {},
    rootCrumb: String? = "বিষয় তালিকা",
    onManageReferences: (() -> Unit)? = null,
    showHeaderMenu: Boolean = false,
    /** Topic list only: puts a ⋮ menu in the header with the multi-topic import ("Multi Create"). Null = no menu (every other list). */
    onMultiCreate: (() -> Unit)? = null,
    onFolderSync: (() -> Unit)? = null,
) {
    val listState by viewModel.items.collectAsState()
    val ancestors by viewModel.ancestors.collectAsState()
    val problem by viewModel.problem.collectAsState()
    val message by viewModel.message.collectAsState()

    var showAdd by rememberSaveable { mutableStateOf(false) }
    var addText by rememberSaveable { mutableStateOf("") }
    var renameId by rememberSaveable { mutableStateOf<String?>(null) }
    var renameText by rememberSaveable { mutableStateOf("") }
    var deleteId by rememberSaveable { mutableStateOf<String?>(null) }
    // Non-null = reorder mode; holds the order being edited. Lost on rotation (the saved database order shows again).
    var working by remember { mutableStateOf<List<HierarchyRow>?>(null) }
    // Multi-select mode (plan v6 step 4, Type CQ subject list only): null = off, otherwise the ids ticked so far. Nothing is deleted yet (step 6).
    // Lost on rotation like the reorder mode.
    var selected by remember { mutableStateOf<Set<String>?>(null) }
    // Delete of the selected subjects with everything inside (plan v7 step 6). The ids are fixed when the menu item is tapped.
    var deleteIds by remember { mutableStateOf<List<String>?>(null) }
    var deleteNames by remember { mutableStateOf<List<String>>(emptyList()) }
    var deleteCounts by remember { mutableStateOf<DeleteCounts?>(null) }
    var deleting by remember { mutableStateOf(false) }
    val snackbar = remember { SnackbarHostState() }
    // JSON paste dialog (Type CQ subject list only). The text is not saved on rotation: a big paste must not overflow the saved state.
    var showJson by rememberSaveable { mutableStateOf(false) }
    var jsonText by remember { mutableStateOf("") }
    var jsonSaving by remember { mutableStateOf(false) }
    val context = LocalContext.current

    LaunchedEffect(message) {
        val text = message
        if (text != null) {
            snackbar.showSnackbar(text)
            viewModel.clearMessage()
        }
    }

    // Back leaves reorder mode without saving (the innermost handler wins over the app-level exit question).
    BackHandler(enabled = working != null) { working = null }
    // Back closes the multi-select mode first (plan v6 step 4); the next Back leaves the screen as usual.
    BackHandler(enabled = selected != null) { selected = null }
    // While the delete runs nothing can be left or cancelled.
    BackHandler(enabled = deleting) { }

    // A row that vanished (deleted elsewhere) must not stay counted as selected.
    LaunchedEffect(listState) {
        val rows = listState
        val now = selected
        if (rows != null && now != null) {
            val kept = pruneSelection(now, rows)
            if (kept.size != now.size) selected = kept
        }
    }

    Scaffold(
        topBar = {
            val picked = selected
            AppHeader(
                title = if (picked != null) selectionTitle(picked.size) else labels.title,
                subtitle = ancestors.lastOrNull(),
                // In the multi-select mode the back arrow closes the mode (same as the Back key).
                onBack = if (picked != null) ({ selected = null }) else onBack,
                actions = {
                    if (!showHeaderMenu && onMultiCreate != null && picked == null) {
                        TopicHeaderMenu(onMultiCreate = onMultiCreate)
                    }
                    if (showHeaderMenu) {
                        val rows = listState.orEmpty()
                        if (picked != null) {
                            TextButton(
                                onClick = { selected = toggleSelectAll(picked, rows) },
                                enabled = rows.isNotEmpty(),
                            ) { Text(selectAllLabel(allSelected(picked, rows)), color = Color.White) }
                        }
                        SubjectHeaderMenu(
                            onFolderSync = if (working == null && picked == null) onFolderSync else null,
                            canReorder = working == null && picked == null && rows.size > 1,
                            onReorder = { working = listState },
                            onPasteJson = if (viewModel.canImportJson && working == null && picked == null) {
                                { showJson = true }
                            } else {
                                null
                            },
                            onSelectMode = if (working == null && picked == null && rows.isNotEmpty()) {
                                { selected = emptySet() }
                            } else {
                                null
                            },
                            selectedCount = picked?.size ?: 0,
                            onDeleteSelected = if (viewModel.canDeleteContents && picked != null && picked.isNotEmpty() && working == null && !deleting) {
                                {
                                    val ids = rows.filter { it.id in picked }.map { it.id }
                                    deleteNames = selectedNames(rows, picked)
                                    deleteCounts = null
                                    deleteIds = ids
                                    viewModel.loadDeleteCounts(ids) { counts ->
                                        if (counts == null) deleteIds = null else deleteCounts = counts
                                    }
                                }
                            } else {
                                null
                            },
                        )
                    }
                },
            )
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (working == null && selected == null) {
                ExtendedFloatingActionButton(
                    onClick = {
                        addText = ""
                        viewModel.clearProblem()
                        showAdd = true
                    },
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Text(labels.addButton) }
            }
        },
    ) { innerPadding ->
        val current = listState
        Column(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (onManageReferences != null) {
                Row(Modifier.fillMaxWidth().padding(horizontal = 12.dp), horizontalArrangement = Arrangement.End) {
                    TextButton(onClick = onManageReferences) { Text("রেফারেন্স ডেটা ⚙") }
                }
            }
            val crumbs = listOfNotNull(rootCrumb) + ancestors
            if (crumbs.isNotEmpty()) {
                Breadcrumb(crumbs = crumbs, onCrumbClick = onCrumbClick)
            }

            if (current != null) {
                Row(
                    modifier = Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.SpaceBetween,
                ) {
                    Text(
                        "${labels.totalLabel}: ${current.size.toBengali()} টি",
                        style = MaterialTheme.typography.labelLarge,
                    )
                    val editing = working
                    if (editing == null) {
                        if (!showHeaderMenu && current.size > 1) {
                            TextButton(onClick = { working = current }) { Text("ক্রম পরিবর্তন") }
                        }
                    } else {
                        Row {
                            TextButton(onClick = { working = null }) { Text("বাতিল") }
                            TextButton(onClick = {
                                viewModel.reorder(editing.map { it.id }) { working = null }
                            }) { Text("ক্রম সংরক্ষণ") }
                        }
                    }
                }
            }

            Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
                val shown = working ?: current
                when {
                    shown == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                    shown.isEmpty() -> Text(
                        "এখনো কিছু যোগ করা হয়নি।",
                        modifier = Modifier.align(Alignment.Center).padding(24.dp),
                        style = MaterialTheme.typography.bodyLarge,
                    )
                    else -> LazyColumn(
                        modifier = Modifier.fillMaxSize(),
                        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 96.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        itemsIndexed(shown, key = { _, row -> row.id }) { index, row ->
                            HierarchyCard(
                                serial = index + 1,
                                row = row,
                                childUnit = labels.childUnit,
                                reorderMode = working != null,
                                selectMode = selected != null,
                                isSelected = selected?.contains(row.id) == true,
                                onToggleSelect = { selected = selected?.let { toggleSelected(it, row.id) } },
                                canMoveUp = index > 0,
                                canMoveDown = index < shown.lastIndex,
                                onClick = onItemClick?.let { click -> { click(HierarchyItem(row.id, row.name)) } },
                                onMoveUp = { working = shown.moved(index, -1) },
                                onMoveDown = { working = shown.moved(index, +1) },
                                onRename = {
                                    renameText = row.name
                                    viewModel.clearProblem()
                                    renameId = row.id
                                },
                                onDelete = { deleteId = row.id },
                            )
                        }
                    }
                }
            }
        }
    }

    val pendingDelete = deleteIds
    if (pendingDelete != null) {
        val counts = deleteCounts
        if (deleting) {
            AlertDialog(
                onDismissRequest = {},
                properties = DialogProperties(dismissOnBackPress = false, dismissOnClickOutside = false),
                title = { Text(DELETE_CONFIRM_TITLE) },
                text = {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        CircularProgressIndicator(modifier = Modifier.size(28.dp))
                        Spacer(Modifier.width(16.dp))
                        Text(DELETE_RUNNING_TEXT)
                    }
                },
                confirmButton = {},
            )
        } else {
            AlertDialog(
                onDismissRequest = { deleteIds = null },
                title = { Text(DELETE_CONFIRM_TITLE) },
                text = {
                    if (counts == null) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            CircularProgressIndicator(modifier = Modifier.size(28.dp))
                            Spacer(Modifier.width(16.dp))
                            Text(DELETE_COUNTING_TEXT)
                        }
                    } else {
                        Text(deleteConfirmText(deleteNames, counts, viewModel.hasTopics))
                    }
                },
                confirmButton = {
                    TextButton(
                        enabled = counts != null,
                        onClick = {
                            deleting = true
                            viewModel.deleteWithContents(pendingDelete) { done ->
                                deleting = false
                                deleteIds = null
                                deleteCounts = null
                                if (done) selected = null
                            }
                        },
                    ) { Text("মুছে ফেলুন", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleteIds = null }) { Text("বাতিল") } },
            )
        }
    }

    if (showJson) {
        val existing = remember(listState) { listState?.map { it.name }.orEmpty().toSet() }
        val preview = remember(jsonText, existing) { HierarchyJsonImport.preview(jsonText, existing) }
        val additionalWarnings = remember(preview) {
            (preview as? HierarchyJsonPreview.Ready)?.let { viewModel.importPreviewWarnings(it.subjects) }.orEmpty()
        }
        HierarchyJsonDialog(
            text = jsonText,
            onTextChange = { jsonText = it },
            preview = preview,
            additionalWarnings = additionalWarnings,
            saving = jsonSaving,
            onPaste = {
                val clipboard = context.getSystemService(android.content.Context.CLIPBOARD_SERVICE) as android.content.ClipboardManager
                val pasted = clipboard.primaryClip?.takeIf { it.itemCount > 0 }?.getItemAt(0)?.coerceToText(context)?.toString()
                if (pasted != null) jsonText = pasted
            },
            onConfirm = {
                val ready = preview as? HierarchyJsonPreview.Ready
                if (ready != null && !jsonSaving) {
                    jsonSaving = true
                    viewModel.importJson(ready.subjects) { saved ->
                        jsonSaving = false
                        if (saved) {
                            showJson = false
                            jsonText = ""
                        }
                    }
                }
            },
            onDismiss = {
                showJson = false
                jsonText = ""
            },
        )
    }

    if (showAdd) {
        NameDialog(
            title = labels.dialogTitle,
            confirmLabel = "যোগ করুন",
            text = addText,
            onTextChange = {
                addText = it
                if (problem != null) viewModel.clearProblem()
            },
            problem = problem,
            onConfirm = { viewModel.add(addText) { showAdd = false } },
            onDismiss = { showAdd = false },
        )
    }

    val renameRow = listState?.firstOrNull { it.id == renameId }
    if (renameId != null && renameRow != null) {
        NameDialog(
            title = labels.renameTitle,
            confirmLabel = "সংরক্ষণ",
            text = renameText,
            onTextChange = {
                renameText = it
                if (problem != null) viewModel.clearProblem()
            },
            problem = problem,
            onConfirm = { viewModel.rename(renameRow.id, renameText) { renameId = null } },
            onDismiss = { renameId = null },
        )
    }

    val deleteRow = listState?.firstOrNull { it.id == deleteId }
    var conceptCheck by remember { mutableStateOf<Pair<String, Boolean>?>(null) }
    LaunchedEffect(deleteId) { conceptCheck = deleteId?.let { it to viewModel.hasConcept(it) } }
    if (deleteId != null && deleteRow != null) {
        if (deleteRow.isEmpty) {
            AlertDialog(
                onDismissRequest = { deleteId = null },
                title = { Text("মুছে ফেলবেন?") },
                text = {
                    val warning = if (conceptCheck == (deleteRow.id to true)) "\nএর কনসেপ্টও মুছে যাবে।" else ""
                    Text("‘${deleteRow.name}’ স্থায়ীভাবে মুছে যাবে।$warning")
                },
                confirmButton = {
                    TextButton(enabled = conceptCheck?.first == deleteRow.id, onClick = {
                        deleteId = null
                        viewModel.delete(deleteRow.id)
                    }) { Text("মুছে ফেলুন", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { deleteId = null }) { Text("বাতিল") } },
            )
        } else {
            AlertDialog(
                onDismissRequest = { deleteId = null },
                title = { Text("মুছে ফেলা যাবে না") },
                text = { Text(blockedDeleteText(deleteRow, labels.childUnit)) },
                confirmButton = { TextButton(onClick = { deleteId = null }) { Text("ঠিক আছে") } },
            )
        }
    }
}

@Composable
private fun NameDialog(
    title: String,
    confirmLabel: String,
    text: String,
    onTextChange: (String) -> Unit,
    problem: HierarchyProblem?,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(title) },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = onTextChange,
                singleLine = true,
                isError = problem != null,
                supportingText = { problemText(problem)?.let { Text(it) } },
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}


@Composable
private fun HierarchyCard(
    serial: Int,
    row: HierarchyRow,
    childUnit: String?,
    reorderMode: Boolean,
    selectMode: Boolean,
    isSelected: Boolean,
    onToggleSelect: () -> Unit,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onClick: (() -> Unit)?,
    onMoveUp: () -> Unit,
    onMoveDown: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    Card(modifier = Modifier.fillMaxWidth()) {
        val rowModifier = if (selectMode) {
            // In the multi-select mode a tap on the card ticks or unticks it (it does not open the item).
            Modifier.fillMaxWidth().clickable(onClick = onToggleSelect)
        } else if (!reorderMode && onClick != null) {
            Modifier.fillMaxWidth().clickable(onClick = onClick)
        } else {
            Modifier.fillMaxWidth()
        }
        Row(
            modifier = rowModifier.padding(start = 12.dp, top = 10.dp, bottom = 10.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Box(
                modifier = Modifier.size(44.dp).background(MaterialTheme.colorScheme.primary, RoundedCornerShape(12.dp)),
                contentAlignment = Alignment.Center,
            ) {
                Text(bengaliSerial(serial), color = MaterialTheme.colorScheme.onPrimary, fontWeight = FontWeight.Bold)
            }
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    row.name,
                    style = MaterialTheme.typography.titleMedium,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                Text(
                    countLine(row, childUnit),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            if (selectMode) {
                Checkbox(
                    checked = isSelected,
                    onCheckedChange = { onToggleSelect() },
                    modifier = Modifier.semantics { contentDescription = if (isSelected) "নির্বাচিত" else "নির্বাচন করুন" },
                )
            } else if (reorderMode) {
                IconButton(
                    onClick = onMoveUp,
                    enabled = canMoveUp,
                    modifier = Modifier.semantics { contentDescription = "উপরে সরান" },
                ) { Text("▲", fontSize = 18.sp) }
                IconButton(
                    onClick = onMoveDown,
                    enabled = canMoveDown,
                    modifier = Modifier.semantics { contentDescription = "নিচে সরান" },
                ) { Text("▼", fontSize = 18.sp) }
            } else {
                if (onClick != null) {
                    Text("›", fontSize = 22.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                var menuOpen by remember { mutableStateOf(false) }
                Box {
                    IconButton(
                        onClick = { menuOpen = true },
                        modifier = Modifier.semantics { contentDescription = "আরও" },
                    ) { Text("⋮", fontSize = 20.sp) }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        DropdownMenuItem(
                            text = { Text("নাম পরিবর্তন") },
                            onClick = {
                                menuOpen = false
                                onRename()
                            },
                        )
                        DropdownMenuItem(
                            text = { Text("মুছে ফেলুন", color = MaterialTheme.colorScheme.error) },
                            onClick = {
                                menuOpen = false
                                onDelete()
                            },
                        )
                    }
                }
            }
        }
    }
}
