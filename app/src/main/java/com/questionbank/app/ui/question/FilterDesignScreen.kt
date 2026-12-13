package com.questionbank.app.ui.question

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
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
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.local.SeedData
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.DesignOnlyButton
import com.questionbank.app.ui.components.DesignOnlyChip
import com.questionbank.app.ui.components.DesignOnlyChipSection
import com.questionbank.app.ui.components.DesignOnlyNotice
import com.questionbank.app.ui.components.DesignOnlySegmented
import com.questionbank.app.ui.components.DesignOnlySectionTitle
import com.questionbank.app.ui.components.FilterHeaderButton
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.SearchGlyph
import com.questionbank.app.ui.components.designOnlyBorder
import com.questionbank.app.ui.components.designOnlyFill
import com.questionbank.app.ui.components.designOnlyStrongText
import com.questionbank.app.ui.components.noFunctionColor
import com.questionbank.app.ui.format.toBengali

/**
 * The Filter window (design from the legacy caapbuild app, "Filter"). DESIGN ONLY: the dropdown buttons, the search box, the
 * result card and every option of the filter sheet are drawn in grey and have no function. What works: opening and closing the
 * filter sheet (so the design can be seen), the ⋮ menu itself, and its last item, which opens the current working search.
 */

/** The dropdown buttons of the control bar, in the legacy order ("উৎস" is the small one). */
val filterDesignDropdownLabels: List<String> = listOf("উৎস", "অধ্যায়", "টাইপ", "বোর্ড", "সাল", "রেটিং", "ক্যাটাগরি", "ধরন (ক–ঘ)", "সাজান")

/** Options of the Filter header ⋮ menu (legacy order). All grey, no function. */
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
fun FilterDesignScreen(onOpenCurrent: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    var sheetOpen by rememberSaveable { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = "Filter",
            subtitle = "ডিজাইন নমুনা",
            actions = {
                FilterHeaderButton(activeCount = 0, onClick = { sheetOpen = true })
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                        Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        filterDesignMenuLabels.forEach { label -> NotYetMenuItem(label) }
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
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(14.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            DesignOnlyNotice("শুধু ডিজাইন: ধূসর অংশগুলো এখনো কাজ করে না। উপরের ফিল্টার আইকনে চাপলে ফিল্টার-উইন্ডোর ডিজাইন দেখা যায়।")
            ControlBar()
            OpenDropdownSample()
            SampleResultCard()
            Spacer(Modifier.height(24.dp))
        }
    }
    if (sheetOpen) FilterSheetDesign(onDismiss = { sheetOpen = false })
}

@Composable
private fun ControlBar() {
    Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
        SearchBox()
        Row(
            modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            filterDesignDropdownLabels.forEachIndexed { index, label ->
                DesignOnlyChip(label, compact = index == 0, showArrow = true)
            }
        }
        Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text("০টি ফলাফল", modifier = Modifier.weight(1f), color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text("ফিল্টার মুছুন", color = noFunctionColor(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
    }
}

@Composable
private fun SearchBox() {
    val shape = RoundedCornerShape(12.dp)
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .height(44.dp)
            .clip(shape)
            .background(designOnlyFill())
            .border(1.dp, designOnlyBorder(), shape)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        SearchGlyph(color = noFunctionColor(), iconSize = 18.dp)
        Text("প্রশ্ন, উদ্দীপক বা সমাধান খুঁজুন...", modifier = Modifier.weight(1f), color = noFunctionColor(), fontSize = 12.sp)
        Text("✕", color = noFunctionColor(), fontSize = 14.sp)
    }
}

/** What a dropdown button shows when it is open (legacy panel): title row with "মুছুন" and ✕, then the options, a check on the chosen one. */
@Composable
private fun OpenDropdownSample() {
    val shape = RoundedCornerShape(12.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesignOnlySectionTitle("খোলা ড্রপডাউনের নমুনা (বোর্ড)")
        Column(modifier = Modifier.fillMaxWidth().clip(shape).border(1.dp, designOnlyBorder(), shape)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(designOnlyFill(strong = true)).padding(horizontal = 14.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text("বোর্ড", modifier = Modifier.weight(1f), color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("মুছুন", color = noFunctionColor(), fontSize = 11.sp, fontWeight = FontWeight.Bold)
                Spacer(Modifier.width(12.dp))
                Text("✕", color = noFunctionColor(), fontSize = 14.sp)
            }
            filterDesignBoardLabels().take(4).forEachIndexed { index, name ->
                Row(
                    modifier = Modifier.fillMaxWidth().background(designOnlyFill()).padding(horizontal = 14.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(name, modifier = Modifier.weight(1f), color = noFunctionColor(), fontSize = 12.sp)
                    if (index == 0) Text("✓", color = designOnlyStrongText(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
                }
                if (index < 3) HorizontalDivider(color = designOnlyBorder())
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SampleResultCard() {
    val shape = RoundedCornerShape(16.dp)
    Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
        DesignOnlySectionTitle("ফলাফল কার্ডের নমুনা")
        Column(modifier = Modifier.fillMaxWidth().clip(shape).background(designOnlyFill()).border(1.dp, designOnlyBorder(), shape)) {
            Row(
                modifier = Modifier.fillMaxWidth().background(designOnlyFill(strong = true)).padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                Text("প্রশ্ন ১", color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Box(modifier = Modifier.size(20.dp).border(2.dp, noFunctionColor(), RoundedCornerShape(4.dp)))
                Text(
                    "৩★",
                    modifier = Modifier.clip(RoundedCornerShape(6.dp)).background(designOnlyFill()).padding(horizontal = 6.dp, vertical = 1.dp),
                    color = noFunctionColor(),
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Bold,
                )
                Spacer(Modifier.weight(1f))
                Text("⋮", color = noFunctionColor(), fontSize = 20.sp, fontWeight = FontWeight.Bold)
            }
            Column(modifier = Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf("Type CQ", "টাইপ: টপিকের নাম", "অধ্যায়: অধ্যায়ের নাম", "নম্বর ১").forEach { TagText(it) }
                }
                Text("বিষয়ের নাম", color = noFunctionColor(), fontSize = 10.sp)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    listOf("DHA'26", "RAJ'25").forEach { TagText(it, small = true) }
                }
                HorizontalDivider(color = designOnlyBorder())
                Text("উদ্দীপক", color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("উদ্দীপকের লেখা এখানে দেখাবে", color = noFunctionColor(), fontSize = 12.sp)
                listOf("ক" to "প্রথম প্রশ্নের লেখা এখানে দেখাবে", "খ" to "দ্বিতীয় প্রশ্নের লেখা এখানে দেখাবে").forEachIndexed { index, (letter, text) ->
                    Row(verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(letter, color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                        Text(text, modifier = Modifier.weight(1f), color = noFunctionColor(), fontSize = 12.sp)
                        Text((index + 1).toBengali(), color = noFunctionColor(), fontSize = 11.sp)
                    }
                    DesignOnlyButton("সমাধান দেখো", filled = false)
                }
            }
        }
    }
}

@Composable
private fun TagText(text: String, small: Boolean = false) {
    val shape = if (small) RoundedCornerShape(5.dp) else RoundedCornerShape(50)
    Text(
        text,
        modifier = Modifier
            .clip(shape)
            .background(designOnlyFill())
            .border(1.dp, designOnlyBorder(), shape)
            .padding(horizontal = if (small) 4.dp else 8.dp, vertical = if (small) 1.dp else 2.dp),
        color = noFunctionColor(),
        fontSize = if (small) 9.sp else 11.sp,
        fontWeight = FontWeight.Bold,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
    )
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
