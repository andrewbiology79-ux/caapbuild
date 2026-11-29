package com.questionbank.app.ui.paper

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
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
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.DesignOnlyButton
import com.questionbank.app.ui.components.DesignOnlyChip
import com.questionbank.app.ui.components.DesignOnlyField
import com.questionbank.app.ui.components.DesignOnlyNotice
import com.questionbank.app.ui.components.DesignOnlySectionTitle
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.components.SearchGlyph
import com.questionbank.app.ui.components.designOnlyBorder
import com.questionbank.app.ui.components.designOnlyFill
import com.questionbank.app.ui.components.designOnlyStrongText
import com.questionbank.app.ui.components.noFunctionColor

/**
 * The Create window (design from the legacy caapbuild app, "তৈরি (Create)"). DESIGN ONLY: every option, button, field and
 * card is drawn in grey and has no function. The only working entry is the last item of the ⋮ menu, which opens the
 * current working paper builder, so nothing that already works is lost.
 */
data class DesignPaper(val shortName: String, val title: String, val marks: String, val questions: String, val date: String)

/** Options of the Create header ⋮ menu (legacy order). All grey, no function. */
val createDesignMenuLabels: List<String> = listOf(
    "ফোল্ডার থেকে ক্যাটাগরি সিঙ্ক করুন",
    "প্রশ্নপত্র নির্বাচন করুন",
    "পেস্ট করুন",
)

/** The one ⋮ item that works: opens the current paper builder. */
const val CREATE_OPEN_CURRENT_LABEL = "বর্তমান প্রশ্নপত্র নির্মাতা খুলুন (কাজ করে)"

/** Sample cards of the paper list (the list is empty of real data in this design). */
val createDesignPapers: List<DesignPaper> = listOf(
    DesignPaper("মডেল টেস্ট-১", "প্রশ্নপত্রের শিরোনাম এখানে দেখাবে", "৫০", "৭", "২৯ নভেম্বর ২০২৬"),
    DesignPaper("মডেল টেস্ট-২", "আরেকটি প্রশ্নপত্রের শিরোনাম", "৫০", "৬", "২৮ নভেম্বর ২০২৬"),
    DesignPaper("ক্লাস টেস্ট-১", "ক্লাস টেস্টের শিরোনাম", "২৫", "৪", "২৫ নভেম্বর ২০২৬"),
)

/** Category chips above the list ("সব" first, selected). */
val createDesignCategoryChips: List<String> = listOf("সব (৩)", "মডেল টেস্ট (২)", "ক্লাস টেস্ট (১)")

/** The five buttons of the bottom bar in selection mode (legacy order). */
val createDesignActionBarLabels: List<String> = listOf("ক্যাটাগরি", "কপি", "কাট", "PDF", "ডিলিট")

/** Fields of the "new question paper" form: title above the box, sample text inside (legacy texts). */
val createDesignFormFields: List<Pair<String, String>> = listOf(
    "প্রশ্নপত্রের শিরোনাম *" to "যেমন: পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট ২০২৬",
    "ক্যাটাগরি *" to "ক্যাটাগরি বাছাই করুন ▾",
    "বিষয় লাইন (প্রশ্নপত্রের ওপরে)" to "যেমন: বিষয়: পদার্থবিজ্ঞান ১ম পত্র",
    "দ্রষ্টব্য (প্রশ্নপত্রের হেডারের নিচে)" to "যেমন: [ দ্রষ্টব্য: ডান পাশের সংখ্যা প্রশ্নের পূর্ণমান নির্দেশক। ]",
    "সময়" to "যেমন: ২ ঘণ্টা ৩০ মিনিট",
    "পূর্ণমান" to "৫০",
)

@Composable
fun CreateDesignScreen(onOpenCurrent: () -> Unit) {
    var menuOpen by remember { mutableStateOf(false) }
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = "তৈরি (Create)",
            subtitle = "পরীক্ষা ও প্রশ্নপত্র ব্যবস্থাপনা",
            actions = {
                Box {
                    IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                        Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                    }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        createDesignMenuLabels.forEach { label -> NotYetMenuItem(label) }
                        HorizontalDivider()
                        DropdownMenuItem(
                            text = { Text(CREATE_OPEN_CURRENT_LABEL) },
                            onClick = {
                                menuOpen = false
                                onOpenCurrent()
                            },
                        )
                    }
                }
            },
        )
        Box(modifier = Modifier.weight(1f).fillMaxWidth()) {
            Column(
                modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(14.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                DesignOnlyNotice("শুধু ডিজাইন: ধূসর অংশগুলো এখনো কাজ করে না। তালিকার কার্ডগুলো নমুনা।")
                SelectedQuestionsBanner()
                PasteBanner()
                Row(modifier = Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        "তৈরি প্রশ্নপত্রের তালিকা (৩টি)",
                        modifier = Modifier.weight(1f),
                        color = designOnlyStrongText(),
                        fontSize = 12.sp,
                        fontWeight = FontWeight.Bold,
                    )
                    Text("+ নতুন প্রশ্নপত্র", color = noFunctionColor(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                }
                SearchBox()
                Row(modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    createDesignCategoryChips.forEachIndexed { index, label -> DesignOnlyChip(label, selected = index == 0) }
                }
                createDesignPapers.forEach { paper -> PaperCard(paper) }

                DesignOnlySectionTitle("নির্বাচন মোডের নিচের বার (নমুনা)")
                ActionBar()
                DesignOnlySectionTitle("নতুন প্রশ্নপত্র ফর্ম (নমুনা)")
                NewPaperForm()
                Spacer(Modifier.height(88.dp))
            }
            DesignOnlyButton(
                label = "+ নতুন প্রশ্নপত্র",
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun GreyCard(modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val shape = RoundedCornerShape(16.dp)
    Box(
        modifier = modifier
            .fillMaxWidth()
            .clip(shape)
            .background(designOnlyFill())
            .border(1.dp, designOnlyBorder(), shape)
            .padding(12.dp),
    ) { content() }
}

@Composable
private fun SelectedQuestionsBanner() {
    GreyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Box(
                modifier = Modifier.size(40.dp).clip(RoundedCornerShape(12.dp)).background(designOnlyFill(strong = true)),
                contentAlignment = Alignment.Center,
            ) { Text("✓", color = noFunctionColor(), fontSize = 18.sp, fontWeight = FontWeight.Bold) }
            Column(modifier = Modifier.weight(1f)) {
                Text("কোনো প্রশ্ন নির্বাচন করা হয়নি", color = designOnlyStrongText(), fontSize = 12.sp, fontWeight = FontWeight.Bold)
                Text("কালেকশন ট্যাবে গিয়ে প্রশ্ন নির্বাচন করুন", color = noFunctionColor(), fontSize = 11.sp)
            }
            DesignOnlyButton("নির্বাচন করো")
        }
    }
}

@Composable
private fun PasteBanner() {
    GreyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                "২টি প্রশ্নপত্র কপি করা আছে",
                modifier = Modifier.weight(1f),
                color = designOnlyStrongText(),
                fontSize = 12.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            DesignOnlyButton("পেস্ট")
            Text("✕", color = noFunctionColor(), fontSize = 16.sp)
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
        Text("নাম বা শিরোনাম দিয়ে খুঁজুন", color = noFunctionColor(), fontSize = 12.sp)
    }
}

@Composable
private fun PaperCard(paper: DesignPaper) {
    GreyCard {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(
                    paper.shortName,
                    modifier = Modifier
                        .clip(RoundedCornerShape(6.dp))
                        .background(designOnlyFill(strong = true))
                        .padding(horizontal = 8.dp, vertical = 2.dp),
                    color = designOnlyStrongText(),
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                )
                Text(paper.title, color = designOnlyStrongText(), fontSize = 14.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text("◎ ${paper.marks} নম্বর", color = noFunctionColor(), fontSize = 11.sp)
                    Text("▤ ${paper.questions}টি প্রশ্ন", color = noFunctionColor(), fontSize = 11.sp)
                    Text("▦ ${paper.date}", color = noFunctionColor(), fontSize = 11.sp, maxLines = 1)
                }
            }
            Text("দেখুন ›", color = noFunctionColor(), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
        }
    }
}

@Composable
private fun ActionBar() {
    GreyCard {
        Row(modifier = Modifier.fillMaxWidth()) {
            createDesignActionBarLabels.forEach { label ->
                Box(modifier = Modifier.weight(1f).height(48.dp), contentAlignment = Alignment.Center) {
                    Text(label, color = noFunctionColor(), fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1)
                }
            }
        }
    }
}

@Composable
private fun NewPaperForm() {
    GreyCard {
        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Text("নতুন প্রশ্নপত্র তৈরি", color = designOnlyStrongText(), fontSize = 14.sp, fontWeight = FontWeight.Bold)
            createDesignFormFields.forEach { (label, sample) -> DesignOnlyField(label = label, text = sample) }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.fillMaxWidth()) {
                DesignOnlyButton("বাতিল", modifier = Modifier.weight(1f), filled = false)
                DesignOnlyButton("সংরক্ষণ করুন", modifier = Modifier.weight(1f))
            }
        }
    }
}
