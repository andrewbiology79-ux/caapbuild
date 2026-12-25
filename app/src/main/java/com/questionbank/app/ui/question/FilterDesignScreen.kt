package com.questionbank.app.ui.question

import com.questionbank.app.data.repository.SavedCqPartStore
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.MenuIcons
import com.questionbank.app.ui.components.IconMenuItem
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.PasteAnchor
import com.questionbank.app.domain.cq.CqScopeSpec
import androidx.compose.material3.AlertDialog
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.data.repository.SelectedQuestionStore
import com.questionbank.app.domain.search.FilterScope
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import androidx.compose.foundation.clickable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.media.ImagePipeline
import kotlinx.coroutines.flow.Flow
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.local.SeedData
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.format.toBengali

/**
 * The Filter tab: search, result count, "ফিল্টার মুছুন", result cards, the ten dropdowns, the filter sheet, selection,
 * rating, delete, copy and cut. Saved filters and PDF were dropped from the plan.
 */

/** The dropdown buttons of the control bar, in the legacy order ("উৎস" is the small one). */
val filterDesignDropdownLabels: List<String> = listOf("উৎস", "বিষয়", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান")

/** Options of the Filter header ⋮ menu. */
val filterDesignMenuLabels: List<String> = listOf(
    "প্রশ্ন সার্চ",
    "সব সিলেক্ট করুন",
    "উল্টো সিলেক্ট",
    "সিলেকশন মুছুন",
    "রেটিং বদলান",
    "কপি করুন",
    "কাট করুন",
    "ডিলিট করুন",
)

val filterDesignSortLabels: List<String> = listOf("স্বাভাবিক ক্রম", "রেটিং: বেশি → কম", "রেটিং: কম → বেশি", "নম্বর: বেশি → কম", "টাইপ (ক → ঘ)")
val filterDesignQuestionTypes: List<String> = listOf("ক", "খ", "গ", "ঘ")
val filterDesignRatings: List<String> = (5 downTo 1).map { "★".repeat(it) }
val filterDesignMarks: List<String> = (1..4).map { it.toBengali() }
val filterDesignYears: List<String> = (2026 downTo 2020).map { it.toBengali() }

/** The board names of the filter sheet are the real built-in boards of the app (same list as the board catalog seed). */
fun filterDesignBoardLabels(): List<String> = SeedData.builtinBoards.map { it.name }

/** Titles of the filter sheet sections, top to bottom (legacy order). */
val filterDesignSheetSectionTitles: List<String> = listOf(
    "উৎস", "সাজান", "বিষয়", "অধ্যায়", "টাইপ / টপিক (Type CQ)", "প্রশ্নের ধরন", "রেটিং", "নম্বর", "বোর্ড", "সাল",
    "যে ক্যাটাগরিতে ব্যবহৃত হয়েছে", "বোর্ডে এসেছে কিনা", "উদ্দীপক", "সমাধান",
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun FilterDesignScreen(
    viewModel: CardFilterViewModel,
    selectionStore: SelectedQuestionStore? = null,
    boardsFlow: Flow<List<BoardItem>>,
    typeCategoriesFlow: Flow<List<CqCategory>>,
    chapterCategoriesFlow: Flow<List<CqCategory>>,
    imagePipeline: ImagePipeline,
    onDetail: (FilterResultItem) -> Unit,
    onEdit: (FilterResultItem) -> Unit,
    clipboard: CardClipboard? = null,
    /** The question store of one result card: needed for "ডুপ্লিকেট" and "আগে / পরে পেস্ট" on a result card. */
    cardRepository: ((FilterCard) -> TypeCqQuestionRepository)? = null,
    savedCqParts: SavedCqPartStore? = null,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val boards by boardsFlow.collectAsState(initial = emptyList())
    val typeCategories by typeCategoriesFlow.collectAsState(initial = emptyList())
    val chapterCategories by chapterCategoriesFlow.collectAsState(initial = emptyList())
    val filter = viewModel.filter
    val selectedItems = selectionStore?.items?.collectAsState()?.value.orEmpty()
    val selected = remember(selectedItems) { selectedItems.toSet() }
    val scope = rememberCoroutineScope()
    var action by remember { mutableStateOf<FilterAction?>(null) }
    var message by remember { mutableStateOf<String?>(null) }
    var clip by remember { mutableStateOf<FilterClip?>(null) }
    val clipContent = clipboard?.content?.collectAsState()?.value
    fun pasteBeside(content: CardClipboard.Content, item: FilterResultItem, after: Boolean) {
        val repository = cardRepository?.invoke(item.card) ?: return
        val type = item.card.scope == FilterScope.TYPE_CQ
        viewModel.launchWrite {
            val report = pasteCardsInto(
                repository = repository,
                content = content,
                bookmarks = savedCqParts,
                scopeId = if (type) CqScopeSpec.TYPE_CQ else CqScopeSpec.CHAPTER_CQ,
                containerId = item.card.containerId,
                anchor = PasteAnchor(item.card.groupKey, after),
                liveKeys = content.entries.map { it.groupKey }.toSet(),
                containerLocative = if (type) "টপিকে" else "অধ্যায়ে",
                cutSourceKept = "; সেগুলো আগের জায়গায়ও আছে।",
                sortedNote = "",
            )
            message = report.message
            if (report.clearClipboard) clipboard?.clear()
            selectionStore?.requestPrune()
        }
    }
    fun duplicate(item: FilterResultItem) {
        val repository = cardRepository?.invoke(item.card) ?: return
        viewModel.launchWrite {
            val saved = repository.duplicateGroup(item.card.containerId, item.card.groupKey) is SaveResult.Saved
            message = if (saved) "প্রশ্ন কার্ডের সম্পূর্ণ কপি তৈরি হয়েছে।" else "কপি তৈরি করা যায়নি। আবার চেষ্টা করুন।"
        }
    }
    fun putOnClipboard(request: FilterClip, chosen: FilterScope) {
        val entries = clipboardEntries(request.cards, chosen)
        clipboard?.put(entries, cut = request.cut)
        val place = if (chosen == FilterScope.TYPE_CQ) "টপিকে" else "অধ্যায়ে"
        message = "${entries.size.toBengali()}টি কার্ড ${if (request.cut) "কাট" else "কপি"} হয়েছে। অন্য $place গিয়ে পেস্ট করুন।"
    }
    val failedText = "কাজটি সম্পূর্ণ করা যায়নি। আবার চেষ্টা করুন।"
    val finished: (Boolean) -> Unit = { done ->
        if (!done) message = failedText
        selectionStore?.requestPrune()
    }
    val ready = filter.source != null && filter.subjects.isNotEmpty()
    var searchOpen by rememberSaveable { mutableStateOf(false) }
    var focusSearch by remember { mutableStateOf(false) }
    fun openSearch() {
        searchOpen = true
        focusSearch = true
    }
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = "Filter",
            titleContent = if (!searchOpen) null else {
                {
                    BasicTextField(
                        value = filter.query,
                        onValueChange = viewModel::setQuery,
                        singleLine = true,
                        textStyle = TextStyle(color = Color.White, fontSize = 15.sp),
                        cursorBrush = SolidColor(Color.White),
                        modifier = Modifier.weight(1f).focusRequester(searchFocus).testTag("filter_search"),
                        decorationBox = { field ->
                            if (filter.query.isEmpty()) Text("প্রশ্ন, উদ্দীপক বা সমাধান খুঁজুন...", color = Color.White.copy(alpha = 0.7f), fontSize = 13.sp, maxLines = 1)
                            field()
                        },
                    )
                    LaunchedEffect(focusSearch) {
                        if (focusSearch) {
                            searchFocus.requestFocus()
                            focusSearch = false
                        }
                    }
                }
            },
            actions = {
                IconButton(
                    onClick = {
                        if (searchOpen) {
                            viewModel.setQuery("")
                            searchOpen = false
                        } else openSearch()
                    },
                    modifier = Modifier.semantics { contentDescription = if (searchOpen) "সার্চ বন্ধ করুন" else "সার্চ" },
                ) { if (searchOpen) Text("✕", color = Color.White, fontSize = 18.sp) else Text("🔍", fontSize = 17.sp) }
                FilterHeaderButton(activeCount = filter.activeCount, onClick = { sheetOpen = true })
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                        Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        IconMenuItem(filterDesignMenuLabels.first(), MenuIcons.Search) {
                            menuOpen = false
                            openSearch()
                        }
                        filterDesignMenuLabels.drop(1).forEach { label ->
                            val selectAll = label == "সব সিলেক্ট করুন"
                            val invert = label == "উল্টো সিলেক্ট"
                            val clear = label == "সিলেকশন মুছুন"
                            val copy = label == "কপি করুন"
                            val cutCards = label == "কাট করুন"
                            val delete = label == "ডিলিট করুন"
                            val icon = when {
                                selectAll -> MenuIcons.SelectAll
                                invert -> MenuIcons.Invert
                                clear -> MenuIcons.Deselect
                                copy -> MenuIcons.Copy
                                cutCards -> MenuIcons.Cut
                                delete -> MenuIcons.Delete
                                else -> MenuIcons.Star
                            }
                            val enabled = selectionStore != null && (!(copy || cutCards) || clipboard != null) && when {
                                    clear -> selected.isNotEmpty()
                                    selectAll || invert -> ready
                                    else -> ready && selected.isNotEmpty()
                                }
                            val tint = if (delete) MaterialTheme.colorScheme.error else Color.Unspecified
                            if (!enabled) {
                                NotYetMenuItem(
                                    label, icon,
                                    when {
                                        !ready -> "আগে উৎস ও বিষয় নির্বাচন করুন"
                                        selected.isEmpty() -> "আগে কার্ড নির্বাচন করুন"
                                        else -> "এখানে ব্যবহার করা যায় না"
                                    },
                                )
                            } else IconMenuItem(label, icon, tint) {
                                    menuOpen = false
                                    val store = selectionStore ?: return@IconMenuItem
                                    if (clear) store.clear()
                                    else scope.launch {
                                        if (selectAll || invert) {
                                            val matching = viewModel.matchingRefs() ?: return@launch
                                            if (selectAll) store.setAll(matching, true)
                                            else {
                                                val (on, off) = matching.partition { it in store.items.value }
                                                store.setAll(on, false)
                                                store.setAll(off, true)
                                            }
                                            return@launch
                                        }
                                        val cards = viewModel.selectedMatching(selected)
                                        val hidden = (selected.size - (cards?.size ?: 0)).coerceAtLeast(0)
                                        if (cards == null) message = failedText
                                        else if (cards.isEmpty()) message = "নির্বাচিত কোনো কার্ড এই ফিল্টারে নেই।"
                                        else if (copy || cutCards) {
                                            val request = FilterClip(cutCards, cards, hidden)
                                            val scopes = cards.map { it.scope }.distinct()
                                            // A plain copy needs no question; a cut, two scopes or hidden cards do.
                                            if (copy && hidden == 0 && scopes.size == 1) putOnClipboard(request, scopes.single())
                                            else clip = request
                                        } else action = FilterAction(delete, cards, hidden)
                                    }
                            }
                        }
                    }
                }
            },
        )
        Column(
            modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            FilterDropdownRow(filter, viewModel.options, boards, typeCategories, chapterCategories, viewModel::update)
            if (ready) Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    if (viewModel.state.loading) "খোঁজা হচ্ছে…" else "${viewModel.state.total.toBengali()}টি ফলাফল" + if (selected.isEmpty()) "" else " · ${selected.size.toBengali()}টি নির্বাচিত",
                    modifier = Modifier.weight(1f),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    "ফিল্টার মুছুন",
                    color = MaterialTheme.colorScheme.primary,
                    style = MaterialTheme.typography.labelLarge,
                    modifier = Modifier.clickable(onClick = viewModel::clearFilters).padding(vertical = 4.dp),
                )
            }
        }
        if (ready) {
            CardFilterResults(
                viewModel, boards, typeCategories, chapterCategories, imagePipeline, onDetail, onEdit,
                modifier = Modifier.weight(1f).fillMaxWidth(),
                selected = selected,
                onToggleSelected = selectionStore?.let { store -> store::toggle },
                onSetRating = { card, rating -> viewModel.rate(listOf(card), rating, finished) },
                onDuplicate = if (cardRepository == null) null else ::duplicate,
                onDelete = { item -> viewModel.delete(listOf(item.card), finished) },
                clipMenu = if (clipboard == null) null else {
                    { item ->
                        cardClipMenu(
                            clipboard = clipboard,
                            content = clipContent,
                            entry = clipboardEntries(listOf(item.card), item.card.scope).single(),
                            canCopy = true,
                            canCut = true,
                            canPaste = cardRepository != null,
                            onMessage = { message = it },
                            onPaste = { content, after -> pasteBeside(content, item, after) },
                        )
                    }
                },
            )
        } else {
            Text("প্রথমে উৎস ও বিষয় নির্বাচন করুন।", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
        }
    }
    action?.let { current ->
        FilterActionDialog(
            current,
            onRate = { rating -> action = null; viewModel.rate(current.cards, rating, finished) },
            onDelete = { action = null; viewModel.delete(current.cards, finished) },
            onDismiss = { action = null },
        )
    }
    clip?.let { request ->
        FilterClipDialog(
            request,
            onChoose = { chosen -> clip = null; putOnClipboard(request, chosen) },
            onDismiss = { clip = null },
        )
    }
    message?.let { text ->
        AlertDialog(
            onDismissRequest = { message = null },
            text = { Text(text) },
            confirmButton = { TextButton(onClick = { message = null }) { Text("ঠিক আছে") } },
        )
    }
    if (sheetOpen) ModalBottomSheet(
        onDismissRequest = { sheetOpen = false },
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        FilterSheetContent(
            sections = filterSections(filter, viewModel.options, boards, typeCategories, chapterCategories),
            resultText = when {
                !ready -> "উৎস ও বিষয় নির্বাচন করুন"
                viewModel.state.loading -> "খোঁজা হচ্ছে…"
                else -> "${viewModel.state.total.toBengali()}টি ফলাফল দেখুন"
            },
            canShow = ready,
            onChange = viewModel::update,
            onClearAll = viewModel::clearFilters,
            onDismiss = { sheetOpen = false },
        )
    }
}
