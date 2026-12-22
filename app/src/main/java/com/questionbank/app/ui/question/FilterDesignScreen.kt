package com.questionbank.app.ui.question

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
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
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
import com.questionbank.app.ui.components.DesignOnlyButton
import com.questionbank.app.ui.components.DesignOnlyChipSection
import com.questionbank.app.ui.components.DesignOnlyNotice
import com.questionbank.app.ui.components.DesignOnlySegmented
import com.questionbank.app.ui.components.DesignOnlySectionTitle
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.noFunctionColor
import com.questionbank.app.ui.format.toBengali

/**
 * The Filter tab (design from the legacy caapbuild app). Working: the search box, the result count, "ফিল্টার মুছুন", the
 * result cards (plan F2), the nine dropdown buttons (F3) and the ⋮ items "প্রশ্ন সার্চ" and the old search page. Still grey:
 * every option of the filter sheet (F4) and the other ⋮ items (F5, F6).
 */

/** The dropdown buttons of the control bar, in the legacy order ("উৎস" is the small one). */
val filterDesignDropdownLabels: List<String> = listOf("উৎস", "বিষয়", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান")

/** Options of the Filter header ⋮ menu (legacy order). Only the first works; the others are grey. */
val filterDesignMenuLabels: List<String> = listOf(
    "প্রশ্ন সার্চ",
    "এই ফিল্টার সংরক্ষণ করুন",
    "সংরক্ষিত ফিল্টার",
    "সংরক্ষিত ফিল্টার মুছুন",
    "সব সিলেক্ট করুন",
    "উল্টো সিলেক্ট",
    "সিলেকশন মুছুন",
    "PDF বানান",
    "রেটিং বদলান",
    "কপি করুন",
    "কাট করুন",
    "ডিলিট করুন",
)

/** The one ⋮ item that works: opens the current global search. */
const val FILTER_OPEN_CURRENT_LABEL = "বর্তমান সার্চ খুলুন (কাজ করে)"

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
    boardsFlow: Flow<List<BoardItem>>,
    typeCategoriesFlow: Flow<List<CqCategory>>,
    chapterCategoriesFlow: Flow<List<CqCategory>>,
    imagePipeline: ImagePipeline,
    onDetail: (FilterResultItem) -> Unit,
    onEdit: (FilterResultItem) -> Unit,
    onOpenCurrent: () -> Unit,
) {
    var menuOpen by remember { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    val searchFocus = remember { FocusRequester() }
    val boards by boardsFlow.collectAsState(initial = emptyList())
    val typeCategories by typeCategoriesFlow.collectAsState(initial = emptyList())
    val chapterCategories by chapterCategoriesFlow.collectAsState(initial = emptyList())
    val filter = viewModel.filter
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
                        DropdownMenuItem(
                            text = { Text(filterDesignMenuLabels.first()) },
                            onClick = {
                                menuOpen = false
                                openSearch()
                            },
                        )
                        filterDesignMenuLabels.drop(1).forEach { label -> NotYetMenuItem(label) }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(FILTER_OPEN_CURRENT_LABEL) },
                            onClick = {
                                menuOpen = false
                                onOpenCurrent()
                            },
                        )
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
                    if (viewModel.state.loading) "খোঁজা হচ্ছে…" else "${viewModel.state.total.toBengali()}টি ফলাফল",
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
            )
        } else {
            Text("প্রথমে উৎস ও বিষয় নির্বাচন করুন।", Modifier.fillMaxWidth().padding(24.dp), textAlign = TextAlign.Center)
        }
    }
    if (sheetOpen) FilterSheetDesign(onDismiss = { sheetOpen = false })
}

/** The bottom-sheet filter window (legacy "ফিল্টার" sheet): every section and option is grey; only "বন্ধ করুন" works. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun FilterSheetDesign(onDismiss: () -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("ফিল্টার", modifier = Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
                Text("সব মুছুন", color = noFunctionColor(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
            }
            HorizontalDivider()
            Column(
                modifier = Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 12.dp),
                verticalArrangement = Arrangement.spacedBy(16.dp),
            ) {
                DesignOnlyNotice("সব অপশন ধূসর: এখনো কাজ করে না। সেগুলো পরে ডাটার সাথে জোড়া হবে।")
                DesignOnlySegmented("উৎস", listOf("সব", "Type CQ", "Chapter CQ"), selectedIndex = 0)
                DesignOnlyChipSection("সাজান", filterDesignSortLabels, selected = setOf(0))
                DesignOnlyChipSection("বিষয়", listOf("বিষয় ১", "বিষয় ২", "বিষয় ৩"), hint = "নমুনা")
                DesignOnlyChipSection("অধ্যায়", listOf("অধ্যায় ১", "অধ্যায় ২", "অধ্যায় ৩"), hint = "নমুনা")
                DesignOnlyChipSection("টাইপ / টপিক (Type CQ)", listOf("টপিক ১", "টপিক ২"), hint = "নমুনা")
                DesignOnlyChipSection("প্রশ্নের ধরন", filterDesignQuestionTypes)
                DesignOnlyChipSection("রেটিং", filterDesignRatings)
                DesignOnlyChipSection("নম্বর", filterDesignMarks)
                DesignOnlyChipSection("বোর্ড", filterDesignBoardLabels())
                DesignOnlyChipSection("সাল", filterDesignYears, hint = "নমুনা")
                DesignOnlyChipSection("যে ক্যাটাগরিতে ব্যবহৃত হয়েছে", listOf("ক্যাটাগরি ১", "ক্যাটাগরি ২"), hint = "নমুনা")
                DesignOnlySegmented("বোর্ডে এসেছে কিনা", listOf("সব", "এসেছে", "আসেনি"), selectedIndex = 0)
                DesignOnlySegmented("উদ্দীপক", listOf("সব", "আছে", "নেই"), selectedIndex = 0)
                DesignOnlySegmented("সমাধান", listOf("সব", "আছে", "নেই"), selectedIndex = 0)
            }
            HorizontalDivider()
            DesignOnlyButton(
                label = "০টি ফলাফল দেখুন",
                modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
            )
        }
    }
}
