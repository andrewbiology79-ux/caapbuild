package com.questionbank.app.ui.question

import kotlinx.coroutines.flow.flowOf
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.zIndex
import androidx.compose.foundation.background
import com.questionbank.app.domain.question.PasteAnchor
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.ui.platform.testTag
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import com.questionbank.app.ui.theme.LocalQuestionBodyTextSize
import com.questionbank.app.ui.theme.QuestionCardPalette
import android.os.Environment
import androidx.compose.runtime.rememberCoroutineScope
import com.questionbank.app.domain.cqexport.CqSelectedExport
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.first
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextField
import androidx.compose.material3.TextFieldDefaults
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.saveable.rememberSaveableStateHolder
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.CardSortRules
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.Breadcrumb
import com.questionbank.app.ui.components.CloseGlyph
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.components.SearchGlyph
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.format.toBengaliDigits
import com.questionbank.app.ui.theme.HeaderDark
import com.questionbank.app.ui.theme.HeaderLight
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.perf.QbPerf

internal fun marksText(marks: Double): String =
    (if (marks % 1.0 == 0.0) marks.toInt().toString() else marks.toString()).toBengaliDigits()

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QuestionListScreen(
    viewModel: QuestionListViewModel,
    savedCount: Int,
    onSavedShown: () -> Unit,
    edited: Boolean,
    onEditedShown: () -> Unit,
    onAdd: () -> Unit,
    onEdit: (SavedGroup) -> Unit,
    onDelete: (SavedGroup) -> Unit,
    onCopy: (SavedGroup) -> Unit,
    imagePipeline: ImagePipeline,
    shortCards: ShortCardSource? = null,
    onBack: () -> Unit,
    onCrumbClick: (Int) -> Unit,
    onCreateFromFolder: (() -> Unit)? = null,
    /** Plan 2026-11-30, step D: the global selection. Keys of this list's selected cards (QuestionGroupKey form). */
    selectedKeys: Set<String> = emptySet(),
    /** How many cards are selected in all lists together (shown in the counter and the menu). */
    selectedTotal: Int = selectedKeys.size,
    onToggleSelected: (String) -> Unit = {},
    /** Selects (on = true) or unselects (on = false) all the given card keys at once ("সব নির্বাচন করুন"). */
    onSelectionChange: (List<String>, Boolean) -> Unit = { _, _ -> },
    /** Called when the cards of this list changed (a card may have been deleted): the selection drops deleted cards. */
    onGroupsChanged: () -> Unit = {},
    /** The copy / cut clipboard (null = the menu options stay grey). */
    clipboard: CardClipboard? = null,
    /** Which CQ container this list shows. Default = Type CQ (today's behaviour). Chapter CQ passes CqScopeSpec.CHAPTER (plan P2b). */
    scopeSpec: CqScopeSpec = CqScopeSpec.TYPE,
    /** Step C2: opens the concept window of a card. Null = no concept button on the cards. */
    onConcept: ((SavedGroup) -> Unit)? = null,
    /** Step C4-খ: opens the all-concepts page of this topic / chapter (the menu option stays grey while null). */
    onAllConcepts: (() -> Unit)? = null,
    /** P2: hides this screen's header (the host hides the bottom bar). */
    barsHidden: Boolean = false,
    /** P2: null = no hide/show icon. */
    onToggleBars: (() -> Unit)? = null,
    /** The card to scroll to when the list opens (from a concept page); [onFocusHandled] is called once it was scrolled to, or is not in the list. */
    focusKey: String? = null,
    onFocusHandled: () -> Unit = {},
    /** Opens the concept of this topic / chapter itself. Null = no button in the count row. */
    onContainerConcept: (() -> Unit)? = null,
    onShortConcept: ((cardId: String) -> Unit)? = null,
) {
    val actions = scopeSpec.enabledMenuActions
    val profile = viewModel.profile
    val imageScope = scopeSpec.imageScope
    val groups by viewModel.groups.collectAsStateWithLifecycle()
    // Measures screen entry to the first database-backed card snapshot (not later refreshes).
    val listOpenStartedNanos = remember(viewModel) { QbPerf.nowNanos() }
    var firstListSnapshotLogged by remember(viewModel) { mutableStateOf(false) }
    LaunchedEffect(groups) {
        val snapshot = groups
        if (!firstListSnapshotLogged && snapshot != null) {
            QbPerf.eventLazy("question_list_open_to_data", QbPerf.elapsedMs(listOpenStartedNanos)) {
                "groups=${snapshot.size} questions=${snapshot.sumOf { it.subQuestions.size }}"
            }
            firstListSnapshotLogged = true
        }
    }
    val crumbs by viewModel.crumbs.collectAsStateWithLifecycle()
    val searchState by viewModel.searchState.collectAsStateWithLifecycle()
    val boardCatalog by viewModel.boardCatalog.collectAsStateWithLifecycle()
    val conceptBadges by viewModel.conceptBadges.collectAsStateWithLifecycle()
    val containerBadge by viewModel.containerConceptBadge.collectAsStateWithLifecycle()
    val categoryCatalog by viewModel.categoryCatalog.collectAsStateWithLifecycle()
    val questionTypeCatalog by viewModel.questionTypeCatalog.collectAsStateWithLifecycle()
    val neutralCategories = remember(categoryCatalog) {
        categoryCatalog.map { CqCategory(it.categoryId, it.name, it.isArchived != 0L, it.description, it.color, it.icon, it.sortOrder) }
    }
    val neutralQuestionTypes = remember(questionTypeCatalog) {
        questionTypeCatalog.map { CqQuestionTypeOption(it.questionTypeId, it.label, it.isActive != 0L, it.code, it.sortOrder) }
    }
    val snackbar = remember { SnackbarHostState() }
    val deleteMessage = viewModel.deleteMessage

    val searchOpen = viewModel.searchOpen
    val query = viewModel.query
    // Search results replace the list only while the text is not empty (or a board / year filter is on) and its first result has arrived; otherwise the normal list stays.
    val filter = viewModel.filter
    // ReviewFix10: the filter works without the search box and stays after the search is closed, so the results show whenever a text or a filter is on.
    val showSearch = (query.isNotBlank() || !filter.isEmpty) && searchState != SearchUiState.Idle
    val sort = viewModel.sort
    var filterSheetOpen by rememberSaveable { mutableStateOf(false) }

    // P3: the chosen button. MCQ, ক and খ have no cards yet, so the CQ actions (filter, search, menu, +QA) are hidden there.
    var kind by rememberSaveable { mutableStateOf(ListKind.CQ) }
    val cqShown = kind == ListKind.CQ
    // Each button keeps its own scroll position and loaded page.
    val kindStates = rememberSaveableStateHolder()
    // A concept page asked for a CQ card.
    LaunchedEffect(focusKey) { if (focusKey != null) kind = ListKind.CQ }

    // Back closes the search first (the innermost handler wins over the navigation Back).
    BackHandler(enabled = searchOpen) { viewModel.closeSearch() }
    // The selection is global (it also holds cards of other topics), so it is not cut down to this list; a deleted card is dropped by the store.
    LaunchedEffect(groups) {
        if (groups != null) onGroupsChanged()
    }

    LaunchedEffect(savedCount) {
        if (savedCount > 0) {
            snackbar.showSnackbar("${savedCount.toBengali()} টি প্রশ্ন সংরক্ষিত হয়েছে ✓")
            onSavedShown()
        }
    }

    LaunchedEffect(edited) {
        if (edited) {
            snackbar.showSnackbar("পরিবর্তন সংরক্ষিত হয়েছে ✓")
            onEditedShown()
        }
    }

    LaunchedEffect(deleteMessage) {
        if (deleteMessage.isNotBlank()) {
            snackbar.showSnackbar(deleteMessage)
            viewModel.clearDeleteMessage()
        }
    }

    val typeOrder = neutralQuestionTypes.map { it.id }
    // Sort only the list actually being displayed. The former normal-list and visible-list paths sorted the same cards twice.
    // K3 (Chapter): the ViewModel searches and sorts on a background thread; the Type list keeps sorting here, as before.
    // Only a profile with backgroundListWork subscribes to the ViewModel's sorted flow; for Type nothing is collected, so no extra work starts.
    val backgroundVisibleFlow = remember(viewModel, profile.backgroundListWork) {
        if (profile.backgroundListWork) viewModel.visibleGroups
        else kotlinx.coroutines.flow.MutableStateFlow<List<SavedGroup>>(emptyList())
    }
    val backgroundVisible by backgroundVisibleFlow.collectAsStateWithLifecycle()
    val inCompositionVisible = remember(showSearch, searchState, groups, sort, typeOrder, profile.backgroundListWork) {
        if (profile.backgroundListWork) emptyList()
        else CardSortRules.sort(if (showSearch) (searchState as? SearchUiState.Results)?.groups.orEmpty() else groups.orEmpty(), sort, typeOrder)
    }
    val visibleGroups = if (profile.backgroundListWork) backgroundVisible else inCompositionVisible
    // While the background sort of a non-empty list has not produced its first result, show the spinner instead of "no questions".
    val sortPending = profile.backgroundListWork && !showSearch && visibleGroups.isEmpty() && groups.orEmpty().isNotEmpty()
    val sortedGroups: List<SavedGroup>? = if ((groups == null && !showSearch) || sortPending) null else visibleGroups
    // "সব নির্বাচন করুন" works on the cards shown now (the search / filter result, or the whole list).
    val shownKeys = remember(visibleGroups) { visibleGroups.mapNotNull { QuestionGroupKey.of(it) } }
    val allShownSelected = shownKeys.isNotEmpty() && shownKeys.all { it in selectedKeys }
    // "নির্বাচিত ডিলিট করুন" removes the selected cards of this topic (the selection may also hold cards of other lists).
    val selectedHereKeys = remember(groups, selectedKeys) {
        groups.orEmpty().mapNotNull { QuestionGroupKey.of(it) }.filter { it in selectedKeys }
    }
    val clip by (clipboard?.content ?: remember { kotlinx.coroutines.flow.MutableStateFlow<CardClipboard.Content?>(null) }).collectAsStateWithLifecycle()
    val topicIdHere = crumbs?.lastOrNull()?.id
    var confirmDeleteSelected by rememberSaveable { mutableStateOf(false) }
    val exportContext = LocalContext.current
    val exportScope = rememberCoroutineScope()
    var exporting by remember { mutableStateOf(false) }
    fun exportSelected() {
        if (!ImportStorageAccess.hasAllFilesAccess()) {
            viewModel.showMessage("ZIP সেভ করতে \"সব ফাইল\" অনুমতি লাগবে। অনুমতি দিয়ে আবার চাপুন।")
            ImportStorageAccess.openSettings(exportContext)
            return
        }
        val chosen = groups.orEmpty().filter { QuestionGroupKey.of(it) in selectedHereKeys }
        val name = (crumbs?.lastOrNull()?.label.orEmpty() + " - প্রশ্ন").trim()
        exporting = true
        exportScope.launch {
            val message = try {
                val saved = withContext(Dispatchers.IO) {
                    @Suppress("DEPRECATION")
                    val downloads = Environment.getExternalStoragePublicDirectory(Environment.DIRECTORY_DOWNLOADS)
                    CqSelectedExport.run(
                        chosen, viewModel::conceptOf, { imagePipeline.fileForImage(it, imageScope) }, downloads, name,
                    )
                }
                val problem = saved.notes.firstOrNull()?.let { " সতর্কতা: $it" }.orEmpty()
                "${saved.questionCount.toBengali()} টি প্রশ্ন সেভ হয়েছে: Download/${saved.file.name}$problem"
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                "ZIP তৈরি হয়নি: ${e.message}"
            } finally {
                exporting = false
            }
            viewModel.showMessage(message)
        }
    }
    // K2 (Chapter): when this list changes, clipboard entries of this very container whose card no longer exists are dropped.
    LaunchedEffect(groups, clip, topicIdHere) {
        if (!profile.keepClipboardInSync || clipboard == null) return@LaunchedEffect
        val loaded = groups ?: return@LaunchedEffect
        val content = clip ?: return@LaunchedEffect
        val here = topicIdHere ?: return@LaunchedEffect
        val liveKeys = loaded.mapNotNull { QuestionGroupKey.of(it) }.toSet()
        val retained = content.entries.filter { it.scope != scopeSpec.scopeId || it.containerId != here || it.groupKey in liveKeys }
        if (retained.size != content.entries.size) {
            if (retained.isEmpty()) clipboard.clear() else clipboard.put(retained, cut = content.cut)
        }
    }
    Scaffold(
        topBar = {
            if (searchOpen) {
                SearchHeader(
                    query = query,
                    onQueryChange = viewModel::onQueryChange,
                    onClose = viewModel::closeSearch,
                    filterCount = filter.activeCount,
                    onFilter = { filterSheetOpen = true },
                )
            } else if (barsHidden) {
                // The status bar keeps the header colour, so its icons stay readable and no card sits under it.
                Box(
                    Modifier.fillMaxWidth()
                        .background(if (LocalDarkTheme.current) HeaderDark else HeaderLight)
                        .windowInsetsPadding(WindowInsets.statusBars),
                )
            } else {
                AppHeader(
                    title = "প্রশ্ন",
                    onBack = onBack,
                    actions = actions@{
                        if (!cqShown) return@actions
                        FilterHeaderButton(activeCount = filter.activeCount, onClick = { filterSheetOpen = true })
                        IconButton(
                            onClick = viewModel::openSearch,
                            modifier = Modifier.semantics { contentDescription = "খুঁজুন" },
                        ) { SearchGlyph() }
                        TypeCqHeaderMenu(
                            selectedCount = selectedTotal,
                            onCreateFromFolder = if ("folder_import" in actions) onCreateFromFolder else null,
                            onSelectAll = if (shownKeys.isEmpty()) null else {
                                { onSelectionChange(shownKeys, !allShownSelected) }
                            },
                            allSelected = allShownSelected,
                            onDeleteSelected = if (selectedHereKeys.isEmpty()) null else {
                                { confirmDeleteSelected = true }
                            },
                            onCopySelected = if ("copy" !in actions || clipboard == null || topicIdHere == null || selectedHereKeys.isEmpty()) null else {
                                {
                                    clipboard.put(selectedHereKeys.map { CardClipboard.Entry(scopeSpec.scopeId, topicIdHere, it) }, cut = false)
                                    viewModel.showMessage("${selectedHereKeys.size.toBengali()} টি কার্ড কপি হয়েছে। অন্য ${profile.containerLocative} গিয়ে পেস্ট করুন।")
                                }
                            },
                            onCutSelected = if ("cut" !in actions || clipboard == null || topicIdHere == null || selectedHereKeys.isEmpty()) null else {
                                {
                                    clipboard.put(selectedHereKeys.map { CardClipboard.Entry(scopeSpec.scopeId, topicIdHere, it) }, cut = true)
                                    viewModel.showMessage("${selectedHereKeys.size.toBengali()} টি কার্ড কাট হয়েছে। অন্য ${profile.containerLocative} গিয়ে পেস্ট করুন।")
                                }
                            },
                            onPaste = if ("paste" !in actions) null else clip?.let { c ->
                                { viewModel.pasteCards(c) { clear -> if (clear) clipboard?.clear() } }
                            },
                            pasteCount = clip?.entries?.size ?: 0,
                            onAllConcepts = if ("concepts" in actions) onAllConcepts else null,
                            onExportSelected = if (selectedHereKeys.isEmpty() || exporting) null else {
                                { exportSelected() }
                            },
                        )
                    },
                )
            }
        },
        snackbarHost = { SnackbarHost(snackbar) },
        floatingActionButton = {
            if (!searchOpen && cqShown) {
                SmallFloatingActionButton(
                    onClick = onAdd,
                    containerColor = MaterialTheme.colorScheme.primary,
                    contentColor = MaterialTheme.colorScheme.onPrimary,
                ) { Text("+QA", fontSize = 14.sp) }
            }
        },
    ) { innerPadding ->
        Box(modifier = Modifier.fillMaxSize().padding(innerPadding)) {
            if (onToggleBars != null && !searchOpen) {
                // Bottom-left, so it never meets +QA; zIndex keeps it above the list that follows.
                SmallFloatingActionButton(
                    onClick = onToggleBars,
                    modifier = Modifier.align(Alignment.BottomStart).padding(16.dp).zIndex(1f)
                        .semantics { contentDescription = if (barsHidden) "বার দেখাও" else "বার লুকাও" },
                    containerColor = MaterialTheme.colorScheme.surface,
                    contentColor = MaterialTheme.colorScheme.primary,
                ) { Text(if (barsHidden) "⤡" else "⤢", fontSize = 20.sp) }
            }
            Column(Modifier.fillMaxSize()) {
                crumbs?.takeIf { it.isNotEmpty() }?.let { path ->
                    Breadcrumb(
                        crumbs = path.map { it.label },
                        onCrumbClick = onCrumbClick,
                        verticalPadding = 1.dp,
                        itemVerticalPadding = 0.dp,
                    )
                }
                // ক and খ cards of this topic / chapter. Their selection is local to the screen until P4-গ.
                // key(): a new topic or kind starts from an empty list, never from the previous kind's cards.
                val shortList = androidx.compose.runtime.key(topicIdHere, kind) {
                    remember {
                        val here = topicIdHere
                        if (here != null && (kind == ListKind.KA || kind == ListKind.KHA)) shortCards?.cards(here, kind) ?: flowOf(emptyList()) else flowOf(emptyList())
                    }.collectAsState(emptyList()).value
                }
                var shortSelected by rememberSaveable { mutableStateOf(emptyList<String>()) }
                val total = if (cqShown) groups?.let(::cardCount) else shortList.size
                val selectedInKind = if (cqShown) selectedHereKeys.size else shortList.count { it.id in shortSelected }
                ListCountRow(
                    kind = kind,
                    onKind = {
                        if (it != ListKind.CQ) viewModel.closeSearch()
                        kind = it
                    },
                    countText = countLabel(selectedInKind, total),
                    countMeaning = countMeaning(selectedInKind, total, selectedTotal),
                    badge = containerBadge,
                    onConcept = onContainerConcept,
                )
                if (showSearch && cqShown) {
                    Text(foundLine(visibleGroups), fontSize = 12.sp, modifier = Modifier.padding(horizontal = 16.dp))
                }
                val toggleSelection: (String) -> Unit = onToggleSelected
                val copyAction: ((SavedGroup) -> Unit)? = if ("duplicate" in actions) onCopy else null
                val saveCategories: (SavedGroup, List<String>, (Boolean) -> Unit) -> Unit = { group, ids, result ->
                    viewModel.setStimulusCategories(group, ids, result)
                }
                androidx.compose.runtime.CompositionLocalProvider(
                    LocalSetCardRating provides viewModel::setRating,
                    LocalCardClipMenu provides if (clipboard == null || topicIdHere == null) null else {
                        { group: SavedGroup ->
                            val key = QuestionGroupKey.of(group).orEmpty()
                            cardClipMenu(
                                clipboard = clipboard,
                                content = clip,
                                entry = CardClipboard.Entry(scopeSpec.scopeId, topicIdHere, key),
                                canCopy = "copy" in actions,
                                canCut = "cut" in actions,
                                canPaste = "paste" in actions,
                                onMessage = viewModel::showMessage,
                                onPaste = { content, after ->
                                    viewModel.pasteCards(content, PasteAnchor(key, after)) { clear -> if (clear) clipboard.clear() }
                                },
                            )
                        }
                    },
                    LocalAddCardCategory provides viewModel::addCategory,
                ) {
                kindStates.SaveableStateProvider(kind.name) {
                if (kind == ListKind.KA || kind == ListKind.KHA) ShortCardList(
                    shortList, boardCatalog, kind, shortSelected.toSet(),
                    { id -> shortSelected = if (id in shortSelected) shortSelected - id else shortSelected + id },
                    imagePipeline, imageScope, shortCards, topicIdHere, viewModel::addBoard, neutralCategories, onShortConcept, viewModel::showMessage,
                )
                else if (!cqShown) Message("${kind.label} প্রশ্ন যোগ করার ব্যবস্থা এখনো চালু হয়নি।")
                else if (showSearch) SearchBody(
                    searchState, boardCatalog, neutralCategories, onEdit, onDelete, copyAction,
                    selectedKeys, toggleSelection, visibleGroups, imagePipeline, saveCategories, imageScope,
                    conceptBadges = conceptBadges, onConcept = onConcept,
                ) else ListBody(
                    sortedGroups, boardCatalog, neutralCategories, onEdit, onDelete, copyAction,
                    selectedKeys, toggleSelection, imagePipeline, saveCategories, imageScope,
                    emptyText = "এই ${profile.containerLocative} এখনো কোনো প্রশ্ন নেই।",
                    conceptBadges = conceptBadges, onConcept = onConcept,
                    focusKey = focusKey, onFocusHandled = onFocusHandled,
                )
                }
                }
            }
        }
    }
    if (confirmDeleteSelected) {
        if (selectedHereKeys.isEmpty()) {
            confirmDeleteSelected = false
        } else {
            val count = selectedHereKeys.size.toBengali()
            AlertDialog(
                onDismissRequest = { confirmDeleteSelected = false },
                title = { Text("নির্বাচিত কার্ড ডিলিট") },
                text = { Text("এই ${profile.genitive} নির্বাচিত $count টি প্রশ্ন কার্ড (উদ্দীপক ও সব উপ-প্রশ্নসহ) মুছে ফেলা হবে। এটি ফেরানো যাবে না।") },
                confirmButton = {
                    TextButton(onClick = {
                        confirmDeleteSelected = false
                        viewModel.deleteGroups(selectedHereKeys)
                    }) { Text("ডিলিট করুন", color = MaterialTheme.colorScheme.error) }
                },
                dismissButton = { TextButton(onClick = { confirmDeleteSelected = false }) { Text("বাতিল") } },
            )
        }
    }
    if (filterSheetOpen) {
        TypeCqFilterSheet(
            filter = filter,
            sort = sort,
            boards = boardCatalog,
            categories = neutralCategories,
            types = neutralQuestionTypes,
            onFilterChange = viewModel::changeFilter,
            onSortChange = viewModel::changeSort,
            onClearFilter = viewModel::clearFilter,
            onDismiss = { filterSheetOpen = false },
        )
    }
}

@Composable
private fun ListBody(
    current: List<SavedGroup>?, boards: List<BoardItem>, categories: List<CqCategory>,
    onEdit: ((SavedGroup) -> Unit)?, onDelete: ((SavedGroup) -> Unit)?,
    onCopy: ((SavedGroup) -> Unit)?, selectedKeys: Set<String>, onToggle: (String) -> Unit,
    imagePipeline: ImagePipeline,
    onSetCategories: (SavedGroup, List<String>, (Boolean) -> Unit) -> Unit,
    imageScope: ImageScope,
    emptyText: String,
    conceptBadges: Map<String, ConceptBadge>,
    onConcept: ((SavedGroup) -> Unit)?,
    focusKey: String? = null,
    onFocusHandled: () -> Unit = {},
) {
    when {
        current == null -> Box(Modifier.fillMaxSize()) { CircularProgressIndicator(modifier = Modifier.align(Alignment.Center)) }
        current.isEmpty() -> Box(Modifier.fillMaxSize()) {
            Text(emptyText, modifier = Modifier.align(Alignment.Center).padding(24.dp), style = MaterialTheme.typography.bodyLarge)
        }
        else -> CqCardList(
            current, boards, categories, onEdit, onDelete, onCopy, selectedKeys, onToggle, imagePipeline, onSetCategories, imageScope,
            conceptBadges = conceptBadges, onConcept = onConcept, focusKey = focusKey, onFocusHandled = onFocusHandled,
        )
    }
}

@Composable
private fun SearchBody(
    state: SearchUiState, boards: List<BoardItem>, categories: List<CqCategory>,
    onEdit: (SavedGroup) -> Unit, onDelete: (SavedGroup) -> Unit,
    onCopy: ((SavedGroup) -> Unit)?, selectedKeys: Set<String>, onToggle: (String) -> Unit, visibleResults: List<SavedGroup>,
    imagePipeline: ImagePipeline,
    onSetCategories: (SavedGroup, List<String>, (Boolean) -> Unit) -> Unit,
    imageScope: ImageScope,
    conceptBadges: Map<String, ConceptBadge>,
    onConcept: ((SavedGroup) -> Unit)?,
) {
    when (state) {
        SearchUiState.Idle -> Unit
        SearchUiState.NoTerms -> Message("খোঁজার জন্য অক্ষর বা সংখ্যা লিখুন।")
        is SearchUiState.Failed -> Message("খোঁজা যায়নি। আবার চেষ্টা করুন।", isError = true)
        is SearchUiState.Results -> if (visibleResults.isEmpty()) Message("কোনো প্রশ্ন পাওয়া যায়নি.") else
            CqCardList(visibleResults, boards, categories, onEdit, onDelete, onCopy, selectedKeys, onToggle, imagePipeline, onSetCategories, imageScope, conceptBadges = conceptBadges, onConcept = onConcept)
    }
}

/** How many cards below the last visible one get their formulas drawn in advance. */
private const val FORMULA_PREFETCH_AHEAD = 5

/** The list must be still this long before the background drawing starts. */
private const val FORMULA_PREFETCH_IDLE_MS = 400L

@Composable
internal fun CqCardList(
    groups: List<SavedGroup>, boards: List<BoardItem>, categories: List<CqCategory>,
    onEdit: ((SavedGroup) -> Unit)?, onDelete: ((SavedGroup) -> Unit)?,
    onCopy: ((SavedGroup) -> Unit)?, selectedKeys: Set<String>, onToggle: (String) -> Unit,
    imagePipeline: ImagePipeline,
    onSetCategories: (SavedGroup, List<String>, (Boolean) -> Unit) -> Unit,
    imageScope: ImageScope,
    onDetail: ((SavedGroup) -> Unit)? = null,
    conceptBadges: Map<String, ConceptBadge> = emptyMap(),
    onConcept: ((SavedGroup) -> Unit)? = null,
    focusKey: String? = null,
    onFocusHandled: () -> Unit = {},
) {
    val pageSize = 40
    var shown by rememberSaveable { mutableStateOf(pageSize) }
    val page = remember(groups, shown) { groups.take(shown) }
    val listState = rememberLazyListState()
    val context = LocalContext.current
    val density = LocalDensity.current
    val dark = LocalDarkTheme.current
    val bodySizeSp = LocalQuestionBodyTextSize.current.toFloat()
    val formulaColor = (if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText).toArgb()
    // While the list is still, draw the formulas of the next cards in the background, so they are ready before the card is scrolled to.
    LaunchedEffect(page, listState, formulaColor, bodySizeSp, density.density, density.fontScale) {
        snapshotFlow { (listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1) + 1 }
            .collectLatest { next ->
                // start only after the list has been still for a moment (a short pause between two swipes is not "still")
                while (true) {
                    snapshotFlow { listState.isScrollInProgress }.first { !it }
                    delay(FORMULA_PREFETCH_IDLE_MS)
                    if (!listState.isScrollInProgress) break
                }
                val texts = ArrayList<String>()
                for (i in next until minOf(next + FORMULA_PREFETCH_AHEAD, page.size)) {
                    val group = page[i]
                    texts += group.stimulusText
                    group.subQuestions.forEach { texts += it.text }
                }
                prefetchFormulas(context, texts, bodySizeSp, formulaColor, density.density, density.fontScale) { listState.isScrollInProgress }
            }
    }
    // A concept page asked for one card: show enough cards to hold it, scroll to it once, then say it was handled. A card that is
    // not in this list (filtered out, deleted) is simply dropped from the request.
    LaunchedEffect(focusKey, groups, page.size) {
        val wanted = focusKey ?: return@LaunchedEffect
        val index = groups.indexOfFirst { (QuestionGroupKey.of(it) ?: it.subQuestions.first().id) == wanted }
        when {
            index < 0 -> onFocusHandled()
            index >= page.size -> {
                shown = index + 1
            }
            else -> {
                listState.scrollToItem(index)
                onFocusHandled()
            }
        }
    }
    LazyColumn(
        state = listState,
        modifier = Modifier.fillMaxSize().testTag("question_list"), contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 2.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        itemsIndexed(
            page,
            key = { _, group -> QuestionGroupKey.of(group) ?: group.subQuestions.first().id },
            contentType = { _, _ -> "question-card" },
        ) { index, group ->
            val key = QuestionGroupKey.of(group).orEmpty()
            QuestionCard(
                number = index + 1,
                group = group,
                boards = boards,
                categories = categories,
                imagePipeline = imagePipeline,
                imageScope = imageScope,
                onSetStimulusCategories = { ids, result -> onSetCategories(group, ids, result) },
                selected = key in selectedKeys,
                onToggleSelected = { onToggle(key) },
                onEdit = onEdit?.let { action -> { action(group) } },
                onDelete = onDelete?.let { action -> { action(group) } },
                onCopy = onCopy?.let { action -> { action(group) } },
                onDetail = onDetail?.let { action -> { action(group) } },
                conceptBadge = conceptBadges[key],
                onConcept = onConcept?.let { action -> { action(group) } },
            )
        }
        if (shown < groups.size) item(key = "load-more", contentType = "load-more") {
            TextButton(onClick = { shown = (shown + pageSize).coerceAtMost(groups.size) }, modifier = Modifier.fillMaxWidth()) {
                Text("আরও ${minOf(pageSize, groups.size - shown).toBengali()} টি দেখুন")
            }
        }
    }
}

/** Header while searching: back arrow (closes the search), the text box with the keyboard open at once, a clear button, and the Filter button. */
@Composable
private fun SearchHeader(
    query: String,
    onQueryChange: (String) -> Unit,
    onClose: () -> Unit,
    filterCount: Int,
    onFilter: () -> Unit,
) {
    val container = if (LocalDarkTheme.current) HeaderDark else HeaderLight
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { focus.requestFocus() }
    Surface(color = container, contentColor = Color.White, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier
                .windowInsetsPadding(WindowInsets.statusBars)
                .height(56.dp)
                .padding(horizontal = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onClose, modifier = Modifier.semantics { contentDescription = "খোঁজা বন্ধ করুন" }) {
                Text("←", fontSize = 22.sp, color = Color.White)
            }
            TextField(
                value = query,
                onValueChange = onQueryChange,
                modifier = Modifier.weight(1f).focusRequester(focus),
                singleLine = true,
                placeholder = { Text("প্রশ্ন বা উদ্দীপক খুঁজুন...", fontSize = 14.sp) },
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                colors = TextFieldDefaults.colors(
                    focusedContainerColor = Color.Transparent,
                    unfocusedContainerColor = Color.Transparent,
                    focusedIndicatorColor = Color.Transparent,
                    unfocusedIndicatorColor = Color.Transparent,
                    focusedTextColor = Color.White,
                    unfocusedTextColor = Color.White,
                    cursorColor = Color.White,
                    focusedPlaceholderColor = Color(0xFFDCE3FF),
                    unfocusedPlaceholderColor = Color(0xFFDCE3FF),
                ),
            )
            if (query.isNotEmpty()) {
                IconButton(onClick = { onQueryChange("") }, modifier = Modifier.semantics { contentDescription = "লেখা মুছুন" }) {
                    CloseGlyph()
                }
            }
            FilterHeaderButton(activeCount = filterCount, onClick = onFilter)
        }
    }
}

@Composable
private fun Message(text: String, isError: Boolean = false) {
    Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
        Text(
            text,
            color = if (isError) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
