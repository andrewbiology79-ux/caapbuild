package com.questionbank.app.ui.question

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Button
import androidx.compose.material3.Surface
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.Breadcrumb
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.components.SearchGlyph
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.format.toBengaliDigits
import com.questionbank.app.ui.theme.HeaderDark
import com.questionbank.app.ui.theme.HeaderLight
import com.questionbank.app.ui.theme.LocalDarkTheme

/** Chapter CQ list uses the same QuestionCard, neutral category models, sort rules and filter sheet as Type CQ. */
@Composable
fun ChapterCqQuestionListScreen(
    viewModel: ChapterCqQuestionListViewModel,
    imagePipeline: ImagePipeline,
    clipboard: CardClipboard,
    selectedKeys: Set<String>,
    selectedTotal: Int,
    onToggleSelected: (String) -> Unit,
    onSelectionChange: (List<String>, Boolean) -> Unit,
    onGroupsChanged: () -> Unit,
    onOpenLegacyWorkspace: () -> Unit,
    onAddQuestion: () -> Unit = {},
    onEditQuestion: (SavedGroup) -> Unit = {},
    onOpenDetail: (SavedGroup) -> Unit = {},
    onBack: () -> Unit,
    onCrumbClick: (Int) -> Unit,
) {
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    val visibleGroups by viewModel.visibleGroups.collectAsStateWithLifecycle()
    val crumbs by viewModel.crumbs.collectAsStateWithLifecycle()
    val boards by viewModel.boardCatalog.collectAsStateWithLifecycle()
    val categories by viewModel.categoryCatalog.collectAsStateWithLifecycle()
    val types by viewModel.questionTypeCatalog.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val clipboardContent by clipboard.content.collectAsStateWithLifecycle()
    val snackbar = remember { SnackbarHostState() }
    val query = viewModel.query
    val filter = viewModel.filter
    val sort = viewModel.sort
    val searchOpen = viewModel.searchOpen
    // Chapter keeps clipboard actions disabled until the full cross-container copy/cut/paste contract is verified.
    val enabledMenuActions = CqScopeSpec.CHAPTER.enabledMenuActions
    var filterOpen by rememberSaveable { mutableStateOf(false) }
    var headerMenuOpen by rememberSaveable { mutableStateOf(false) }
    var confirmDeleteSelected by rememberSaveable { mutableStateOf(false) }

    BackHandler(enabled = searchOpen) { viewModel.closeSearch() }
    LaunchedEffect(groups) { if (groups != null) onGroupsChanged() }
    LaunchedEffect(groups, clipboardContent) {
        val loadedGroups = groups ?: return@LaunchedEffect
        val content = clipboardContent ?: return@LaunchedEffect
        val liveKeys = loadedGroups.mapNotNull(QuestionGroupKey::of).toSet()
        val retained = content.entries.filter { entry ->
            entry.scope != CqScopeSpec.CHAPTER_CQ || entry.containerId != viewModel.chapterId || entry.groupKey in liveKeys
        }
        if (retained.size != content.entries.size) {
            if (retained.isEmpty()) clipboard.clear() else clipboard.put(retained, cut = content.cut)
        }
    }
    LaunchedEffect(viewModel.message) {
        if (viewModel.message.isNotBlank()) {
            snackbar.showSnackbar(viewModel.message)
            viewModel.clearMessage()
        }
    }

    val activeResults = (searchState as? SearchUiState.Results)?.groups.orEmpty()
    val showSearch = (query.isNotBlank() || !filter.isEmpty) && searchState != SearchUiState.Idle
    val shownKeys = remember(visibleGroups) { visibleGroups.mapNotNull(QuestionGroupKey::of) }
    val selectedHereKeys = remember(groups, selectedKeys) {
        groups.orEmpty().mapNotNull(QuestionGroupKey::of).filter { it in selectedKeys }
    }
    val allShownSelected = shownKeys.isNotEmpty() && shownKeys.all { it in selectedKeys }

    if (confirmDeleteSelected) {
        AlertDialog(
            onDismissRequest = { confirmDeleteSelected = false },
            title = { Text("নির্বাচিত কার্ড মুছবেন?") },
            text = { Text("এই অধ্যায়ে নির্বাচিত ${selectedHereKeys.size.toBengali()}টি সম্পূর্ণ প্রশ্ন কার্ড মুছে যাবে। আগে তৈরি প্রশ্নপত্রের সংরক্ষিত snapshot থাকবে; মূল প্রশ্নের সংযোগ বিচ্ছিন্ন হবে।") },
            confirmButton = {
                TextButton(onClick = {
                    confirmDeleteSelected = false
                    viewModel.deleteGroups(selectedHereKeys)
                }) { Text("মুছুন", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("বাতিল") } },
        )
    }

    Scaffold(
        topBar = {
            if (searchOpen) {
                ChapterSearchHeader(
                    query = query,
                    onQueryChange = viewModel::onQueryChange,
                    onClose = viewModel::closeSearch,
                    filterCount = filter.activeCount,
                    onFilter = { filterOpen = true },
                )
            } else {
                AppHeader(
                    title = "প্রশ্ন",
                    onBack = onBack,
                    actions = {
                        FilterHeaderButton(filter.activeCount) { filterOpen = true }
                        IconButton(onClick = viewModel::openSearch, modifier = Modifier.semantics { contentDescription = "খুঁজুন" }) {
                            SearchGlyph()
                        }
                        Box {
                            IconButton(onClick = { headerMenuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                                Text("⋮", color = Color.White, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                            }
                            DropdownMenu(expanded = headerMenuOpen, onDismissRequest = { headerMenuOpen = false }) {
                                DropdownMenuItem(
                                    text = { Text(if (allShownSelected) "সব নির্বাচন বাতিল করুন" else "সব নির্বাচন করুন") },
                                    enabled = shownKeys.isNotEmpty(),
                                    onClick = {
                                        headerMenuOpen = false
                                        onSelectionChange(shownKeys, !allShownSelected)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("নির্বাচিত কপি করুন") },
                                    enabled = "copy" in enabledMenuActions && selectedHereKeys.isNotEmpty(),
                                    onClick = {
                                        headerMenuOpen = false
                                        clipboard.put(selectedHereKeys.map { CardClipboard.Entry("chapter_cq", viewModel.chapterId, it) }, cut = false)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("নির্বাচিত কাট করুন") },
                                    enabled = "cut" in enabledMenuActions && selectedHereKeys.isNotEmpty(),
                                    onClick = {
                                        headerMenuOpen = false
                                        clipboard.put(selectedHereKeys.map { CardClipboard.Entry("chapter_cq", viewModel.chapterId, it) }, cut = true)
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("পেস্ট করুন${clipboardContent?.let { " (${it.entries.size})" }.orEmpty()}") },
                                    enabled = "paste" in enabledMenuActions && clipboardContent?.entries?.any { it.scope == "chapter_cq" } == true,
                                    onClick = {
                                        headerMenuOpen = false
                                        clipboardContent?.let { content -> viewModel.pasteCards(content) { remaining ->
                                            if (remaining.isEmpty()) clipboard.clear() else clipboard.put(remaining, cut = content.cut)
                                        } }
                                    },
                                )
                                DropdownMenuItem(
                                    text = { Text("নির্বাচিত ডিলিট করুন (${selectedHereKeys.size.toBengali()}টি)") },
                                    enabled = selectedHereKeys.isNotEmpty(),
                                    onClick = { headerMenuOpen = false; confirmDeleteSelected = true },
                                )
                            }
                        }
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            Button(onClick = onAddQuestion) { Text("+QA") }
        },
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding)) {
            Breadcrumb(crumbs.map { it.label }, onCrumbClick)
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 3.dp),
                horizontalArrangement = Arrangement.SpaceBetween,
            ) {
                Text("নির্বাচিত: ${selectedTotal.toBengali()}", style = MaterialTheme.typography.labelMedium)
                val totalText = "মোট: ${(groups?.size ?: 0).toBengali()}"
                Text(
                    if (showSearch) "${foundLine(visibleGroups)} / $totalText" else totalText,
                    style = MaterialTheme.typography.labelMedium,
                )
            }
            if (searchOpen && (query.isNotBlank() || !filter.isEmpty)) {
                BoardFilterBar(filter, boards, viewModel::changeFilter, showClear = false)
            }
            when {
                groups == null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
                showSearch -> when (val state = searchState) {
                    SearchUiState.Idle -> Unit
                    SearchUiState.NoTerms -> EmptyMessage("খোঁজার জন্য অক্ষর বা সংখ্যা লিখুন।")
                    is SearchUiState.Failed -> EmptyMessage("খোঁজা যায়নি। আবার চেষ্টা করুন।")
                    is SearchUiState.Results -> if (visibleGroups.isEmpty()) EmptyMessage("কোনো প্রশ্ন পাওয়া যায়নি।") else
                        CqCardList(
                            groups = visibleGroups, boards = boards, categories = categories,
                            onEdit = onEditQuestion, onDelete = viewModel::deleteGroup,
                            onCopy = if ("duplicate" in enabledMenuActions) viewModel::duplicateGroup else null,
                            selectedKeys = selectedKeys, onToggle = onToggleSelected,
                            imagePipeline = imagePipeline,
                            onSetCategories = viewModel::setStimulusCategories,
                            imageScope = CqScopeSpec.CHAPTER.imageScope,
                            onDetail = onOpenDetail,
                        )
                }
                visibleGroups.isEmpty() -> EmptyMessage("এই অধ্যায়ে এখনো কোনো প্রশ্ন নেই।")
                else -> CqCardList(
                    groups = visibleGroups, boards = boards, categories = categories,
                    onEdit = onEditQuestion, onDelete = viewModel::deleteGroup,
                    onCopy = if ("duplicate" in enabledMenuActions) viewModel::duplicateGroup else null,
                    selectedKeys = selectedKeys, onToggle = onToggleSelected,
                    imagePipeline = imagePipeline,
                    onSetCategories = viewModel::setStimulusCategories,
                    imageScope = CqScopeSpec.CHAPTER.imageScope,
                    onDetail = onOpenDetail,
                )
            }
        }
    }

    if (filterOpen) {
        TypeCqFilterSheet(
            filter = filter,
            sort = sort,
            boards = boards,
            categories = categories,
            types = types,
            onFilterChange = viewModel::changeFilter,
            onSortChange = viewModel::changeSort,
            onClearFilter = viewModel::clearFilter,
            onDismiss = { filterOpen = false },
            showQuestionTypeSelector = false,
        )
    }
}

@Composable
private fun ChapterSearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    filterCount: Int,
    onFilter: () -> Unit,
) {
    val container = if (LocalDarkTheme.current) HeaderDark else HeaderLight
    Surface(color = container, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
      Row(
        modifier = Modifier.fillMaxWidth().windowInsetsPadding(WindowInsets.statusBars).padding(horizontal = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "খোঁজা বন্ধ করুন" }) {
            Text("←", color = Color.White, fontSize = 22.sp)
        }
        TextField(
            value = query,
            onValueChange = onQueryChange,
            modifier = Modifier.weight(1f),
            singleLine = true,
            placeholder = { Text("প্রশ্ন বা উদ্দীপক খুঁজুন…") },
            keyboardOptions = androidx.compose.foundation.text.KeyboardOptions(imeAction = ImeAction.Search),
            colors = TextFieldDefaults.colors(
                focusedContainerColor = Color.Transparent,
                unfocusedContainerColor = Color.Transparent,
                focusedIndicatorColor = Color.Transparent,
                unfocusedIndicatorColor = Color.Transparent,
                focusedTextColor = Color.White,
                unfocusedTextColor = Color.White,
                cursorColor = Color.White,
            ),
        )
        if (query.isNotEmpty()) {
            IconButton(onClick = { onQueryChange("") }) { Text("×", color = Color.White, fontSize = 22.sp) }
        }
        FilterHeaderButton(filterCount, onFilter)
      }
    }
}

@Composable
private fun EmptyMessage(text: String) {
    Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
        Text(text, modifier = Modifier.padding(24.dp), style = MaterialTheme.typography.bodyLarge)
    }
}
