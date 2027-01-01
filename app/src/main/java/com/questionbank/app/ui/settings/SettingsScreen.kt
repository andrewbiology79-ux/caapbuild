package com.questionbank.app.ui.settings

import androidx.compose.foundation.BorderStroke
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.widget.Toast
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.height
import androidx.compose.material3.FilterChip
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import com.questionbank.app.ActivityLog
import com.questionbank.app.AppSourceInfo
import com.questionbank.app.EditorLog
import com.questionbank.app.ui.components.GroupCard
import com.questionbank.app.ui.components.GroupLabel
import com.questionbank.app.ui.components.SwitchRow
import com.questionbank.app.ui.components.rememberAppVersionName
import com.questionbank.app.ui.question.EditorMode
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.FilledTonalIconButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Slider
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.settings.AppSettings
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.question.RichLatexText

/** Sample shown at the top of the page so every change is visible at once (uses "<br>", a display formula and wrapping prose). */
private const val SAMPLE_TEXT =
    "মডেলের ২য় কক্ষপথের ক্ষেত্রে রৈখিক বেগ নির্ণয়ের জন্য নিচের ধাপগুলো অনুসরণ করা হলো। এই লেখাটি কয়েক লাইনে ভেঙে লাইন স্পেসিং বোঝাতে সাহায্য করে।\n" +
        "\$v_2 = \\dfrac{2.1889 \\times 10^6}{n}\$ <br> \$= \\dfrac{2.1889 \\times 10^6}{2}\$ <br> \$= 1.09445 \\times 10^6\\ \\text{ms}^{-1}\$\n" +
        "\$\$f = \\dfrac{v_2}{2\\pi r_2}\$\$\n" +
        "সবশেষে ফলাফল লেখা হলো।"

/**
 * Settings page opened from the Profile tab, in three tabs: "পড়ার লেখা" (reading text), "পছন্দ" (theme, contrast, editor mode, search,
 * image policy) and "লগ ও তথ্য" (the two logs and app information).
 * Tab 1: a live preview stays pinned at the top while four reading-text options
 * (line spacing, the gap between "<br>" lines, the gap around display formulas, body font size) are adjusted below, each
 * with a slider, minus / plus steppers, the current value and a reset-to-default action. Values apply at once everywhere the
 * question text is shown and are remembered (see [AppSettings]). The rules for ranges and steps live in [SpacingPolicy] and
 * [TextSizePolicy]; this file only draws them.
 */
@Composable
fun SettingsScreen(settings: AppSettings, onBack: () -> Unit) {
    var tab by rememberSaveable { mutableIntStateOf(0) }
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(title = "সেটিংস (Settings)", subtitle = "পড়ার লেখা, পছন্দ, লগ ও অ্যাপ তথ্য", onBack = onBack)
        SettingsTabs(selected = tab, onSelect = { tab = it })
        when (tab) {
            0 -> ReadingTextTab(settings)
            1 -> PreferencesTab(settings)
            else -> DiagnosticsTab()
        }
    }
}

private val TAB_TITLES = listOf("পড়ার লেখা", "পছন্দ", "লগ ও তথ্য")

/** Three equal tabs under the header; the open one is blue with an underline. */
@Composable
private fun SettingsTabs(selected: Int, onSelect: (Int) -> Unit) {
    Column(Modifier.fillMaxWidth().background(MaterialTheme.colorScheme.surface)) {
        Row(Modifier.fillMaxWidth()) {
            TAB_TITLES.forEachIndexed { index, title ->
                val on = index == selected
                Column(
                    modifier = Modifier.weight(1f).clickable(role = Role.Tab) { onSelect(index) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text(
                        title,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = if (on) FontWeight.Bold else FontWeight.Normal,
                        color = if (on) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.padding(vertical = 13.dp),
                    )
                    Box(Modifier.fillMaxWidth().height(3.dp).background(if (on) MaterialTheme.colorScheme.primary else Color.Transparent))
                }
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
    }
}

/** Tab 1: live preview pinned on top, four reading-text options scroll below it. */
@Composable
private fun ReadingTextTab(settings: AppSettings) {
    val allDefault = settings.lineSpacingPercent == SpacingPolicy.LINE_DEFAULT &&
        settings.breakGapDp == SpacingPolicy.BREAK_GAP_DEFAULT &&
        settings.blockGapDp == SpacingPolicy.BLOCK_GAP_DEFAULT &&
        settings.textSize == TextSizePolicy.DEFAULT
    Column(modifier = Modifier.fillMaxSize()) {
        PreviewCard(modifier = Modifier.padding(start = 16.dp, top = 12.dp, end = 16.dp))
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 16.dp, top = 8.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            SectionLabel("লেখা দেখানোর ধরন")
            SettingCard(
                number = "১",
                title = "লাইন স্পেসিং",
                value = settings.lineSpacingPercent,
                min = SpacingPolicy.LINE_MIN,
                max = SpacingPolicy.LINE_MAX,
                default = SpacingPolicy.LINE_DEFAULT,
                snap = 5,
                format = { "${it.toBengali()}%" },
                onStep = { settings.updateLineSpacing(SpacingPolicy.stepLine(settings.lineSpacingPercent, it)) },
                onSet = { settings.updateLineSpacing(it) },
                description = "একই অনুচ্ছেদের সাধারণ লেখার এক লাইন থেকে পরের লাইনের দূরত্ব (ফন্ট সাইজের শতাংশ)। প্রশ্ন কার্ড, বিস্তারিত, সার্চ ও এডিটরের প্রিভিউতে প্রযোজ্য; এডিটরের টাইপ করার ঘর বদলায় না।",
            )
            SettingCard(
                number = "২",
                title = "<br> ফাঁক",
                value = settings.breakGapDp,
                min = SpacingPolicy.BREAK_GAP_MIN,
                max = SpacingPolicy.BREAK_GAP_MAX,
                default = SpacingPolicy.BREAK_GAP_DEFAULT,
                snap = 1,
                format = { "${it.toBengali()} dp" },
                onStep = { settings.updateBreakGap(SpacingPolicy.stepBreakGap(settings.breakGapDp, it)) },
                onSet = { settings.updateBreakGap(it) },
                description = "লেখায় <br> চিহ্ন দিয়ে ভাঙা দুই লাইনের মাঝের ফাঁক। <br> নেই এমন লেখায় কিছুই বদলায় না।",
            )
            SettingCard(
                number = "৩",
                title = "\$\$...\$\$ স্পেসিং",
                value = settings.blockGapDp,
                min = SpacingPolicy.BLOCK_GAP_MIN,
                max = SpacingPolicy.BLOCK_GAP_MAX,
                default = SpacingPolicy.BLOCK_GAP_DEFAULT,
                snap = 1,
                format = { "${it.toBengali()} dp" },
                onStep = { settings.updateBlockGap(SpacingPolicy.stepBlockGap(settings.blockGapDp, it)) },
                onSet = { settings.updateBlockGap(it) },
                description = "ব্লক সূত্র (\$\$...\$\$) এবং তার আগের-পরের লেখার মাঝের দূরত্ব। সূত্রের ভেতরের নিজস্ব ফাঁক এতে বদলায় না।",
            )
            SectionLabel("লেখার আকার")
            SettingCard(
                number = "৪",
                title = "মূল অ্যাপের ফন্ট সাইজ",
                value = settings.textSize,
                min = TextSizePolicy.MIN,
                max = TextSizePolicy.MAX,
                default = TextSizePolicy.DEFAULT,
                snap = 1,
                format = { it.toBengali() },
                onStep = { settings.updateTextSize(TextSizePolicy.step(settings.textSize, it)) },
                onSet = { settings.updateTextSize(it) },
                description = "প্রশ্ন, উদ্দীপক, সংক্ষিপ্ত উত্তর ও সমাধানের মূল লেখায় এটি প্রযোজ্য; বাটন ও লেবেলের আকার অপরিবর্তিত থাকে।",
            )
            OutlinedButton(
                onClick = {
                    settings.updateLineSpacing(SpacingPolicy.LINE_DEFAULT)
                    settings.updateBreakGap(SpacingPolicy.BREAK_GAP_DEFAULT)
                    settings.updateBlockGap(SpacingPolicy.BLOCK_GAP_DEFAULT)
                    settings.updateTextSize(TextSizePolicy.DEFAULT)
                },
                enabled = !allDefault,
                modifier = Modifier.fillMaxWidth(),
            ) { Text("সব সেটিংস ডিফল্টে ফিরিয়ে আনুন") }
        }
    }
}

/** Pinned preview: stays visible while the options below scroll, so every change can be judged at once. */
@Composable
private fun PreviewCard(modifier: Modifier = Modifier) {
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(horizontal = 14.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Box(Modifier.size(8.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary))
                Text("লাইভ প্রিভিউ", style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                Text("— পরিবর্তন সঙ্গে সঙ্গে দেখা যাবে", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Column(Modifier.heightIn(max = 190.dp).verticalScroll(rememberScrollState())) {
                RichLatexText(SAMPLE_TEXT, Modifier.fillMaxWidth())
            }
        }
    }
}

@Composable
private fun SectionLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.primary,
        modifier = Modifier.padding(start = 4.dp, top = 4.dp),
    )
}

/**
 * One option: numbered badge + title + current value, then [-] slider [+], the min / max labels, a short description and
 * a reset action. [snap] is the slider step (5 for line spacing, otherwise 1); [onStep] receives -1 or +1 and [onSet] a whole value.
 */
@Composable
private fun SettingCard(
    number: String,
    title: String,
    value: Int,
    min: Int,
    max: Int,
    default: Int,
    snap: Int,
    format: (Int) -> String,
    onStep: (Int) -> Unit,
    onSet: (Int) -> Unit,
    description: String,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Column(modifier = Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Box(
                    modifier = Modifier.size(28.dp).clip(CircleShape).background(MaterialTheme.colorScheme.primary),
                    contentAlignment = Alignment.Center,
                ) { Text(number, color = MaterialTheme.colorScheme.onPrimary, fontSize = 13.sp, fontWeight = FontWeight.Bold) }
                Text(title, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                Surface(shape = RoundedCornerShape(50), color = MaterialTheme.colorScheme.primaryContainer) {
                    Text(
                        format(value),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.onPrimaryContainer,
                        modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp),
                    )
                }
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                FilledTonalIconButton(
                    onClick = { onStep(-1) },
                    enabled = value > min,
                    modifier = Modifier.size(40.dp).semantics { contentDescription = "$title কমান" },
                ) { Text("−", fontSize = 20.sp) }
                Slider(
                    value = value.toFloat(),
                    onValueChange = { raw ->
                        val snapped = if (snap > 1) Math.round(raw / snap) * snap else Math.round(raw)
                        if (snapped != value) onSet(snapped)
                    },
                    valueRange = min.toFloat()..max.toFloat(),
                    steps = ((max - min) / snap - 1).coerceAtLeast(0),
                    modifier = Modifier.weight(1f).padding(horizontal = 6.dp),
                )
                FilledTonalIconButton(
                    onClick = { onStep(1) },
                    enabled = value < max,
                    modifier = Modifier.size(40.dp).semantics { contentDescription = "$title বাড়ান" },
                ) { Text("+", fontSize = 20.sp) }
            }
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 46.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(format(min), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Text(format(max), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("ডিফল্ট: ${format(default)}", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Spacer(Modifier.weight(1f))
                TextButton(onClick = { onSet(default) }, enabled = value != default) { Text("ডিফল্টে ফিরুন") }
            }
        }
    }
}

/** Tab 2: how the app looks and behaves. */
@Composable
private fun PreferencesTab(settings: AppSettings) {
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GroupLabel("চেহারা ও Accessibility")
        GroupCard {
            SwitchRow(
                title = "ডার্ক থিম",
                subtitle = "অন্ধকার পরিবেশে চোখের জন্য আরামদায়ক রং।",
                checked = settings.darkTheme,
                onCheckedChange = settings::updateDarkTheme,
                switchDescription = "ডার্ক থিম চালু বা বন্ধ",
            )
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            SwitchRow(
                title = "High contrast",
                subtitle = "লেখা ও পটভূমির পার্থক্য বাড়ায়। Screen reader, keyboard focus ও touch-target-এর পূর্ণ যাচাই এখনো বাকি।",
                checked = settings.highContrast,
                onCheckedChange = settings::updateHighContrast,
                switchDescription = "High contrast mode চালু বা বন্ধ",
            )
        }

        Spacer(Modifier.height(6.dp))
        GroupLabel("ফোল্ডার থেকে সিঙ্ক")
        GroupCard {
            SwitchRow(
                title = "ফোল্ডার থেকে সিঙ্ক",
                subtitle = "বিষয় তালিকার ⋮ মেনুতে অপশনটি দেখায়।",
                checked = settings.folderSyncEnabled,
                onCheckedChange = settings::updateFolderSyncEnabled,
                switchDescription = "ফোল্ডার থেকে সিঙ্ক চালু বা বন্ধ",
            )
        }

        Spacer(Modifier.height(6.dp))
        GroupLabel("প্রশ্ন সম্পাদনা (Editor)")
        GroupCard {
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Text("ডিফল্ট মোড", style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.Medium)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(
                        selected = settings.defaultEditorMode == EditorMode.MINIMUM,
                        onClick = { settings.updateDefaultEditorMode(EditorMode.MINIMUM) },
                        label = { Text("Minimum") },
                    )
                    FilterChip(
                        selected = settings.defaultEditorMode == EditorMode.FULL,
                        onClick = { settings.updateDefaultEditorMode(EditorMode.FULL) },
                        label = { Text("Full Editor") },
                    )
                }
                Text(
                    "নতুন প্রশ্ন তৈরির সময় এই মোডটি প্রাথমিকভাবে নির্বাচন হবে। আগে থেকে থাকা draft-এর নিজস্ব মোড অক্ষুণ্ণ থাকবে।",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        Spacer(Modifier.height(6.dp))
        GroupLabel("ছবির সংরক্ষণ নীতি")
        GroupCard {
            Text(
                "JPEG · সর্বোচ্চ ২০৪৮ px · quality ৮৮। প্রশ্নপত্রে যোগ হওয়া ছবি আলাদা paper_media কপিতে থাকে; মূল প্রশ্ন মুছলেও paper snapshot-এর ছবি রাখা হয়।",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(16.dp),
            )
        }
    }
}

/** Tab 3: the two log files and the app information. */
@Composable
private fun DiagnosticsTab() {
    val context = LocalContext.current
    val versionName = rememberAppVersionName()
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        GroupLabel("লগ (সমস্যা খোঁজার জন্য)")
        LogCard(
            title = "অ্যাক্টিভিটি লগ (Activity log)",
            description = "কোন স্ক্রিনে কোথায় ট্যাপ করেছেন, কী লিখেছেন (দৈর্ঘ্য ও সামান্য অংশ), কোন বাটন চেপেছেন এবং সেভে কী হয়েছে — সব সময়ক্রমে লেখা হয়।",
            location = ActivityLog.location(),
            onCopy = {
                val text = ActivityLog.read(150_000)
                copyText(context, "activity_log", text)
                toast(context, if (text.isEmpty()) "লগ খালি" else "লগ কপি হয়েছে")
            },
            onClear = {
                ActivityLog.clear()
                toast(context, "লগ মুছে ফেলা হয়েছে")
            },
        )
        LogCard(
            title = "এডিটর লগ (Editor log)",
            description = "শুধু প্রশ্ন তৈরি ও এডিটের এডিটরের কাজ: কী বদলেছেন, সেভে কী পাঠানো হয়েছে, ডাটাবেসের প্রতিটি যাচাই PASS/FAIL এবং শেষ ফল। লেখা পুরো নয়, দৈর্ঘ্য, ফাঁকা অংশ ও হ্যাশসহ সামান্য অংশ লেখা হয়।",
            location = EditorLog.location(),
            onCopy = {
                val text = EditorLog.read(150_000)
                copyText(context, "editor_log", text)
                toast(context, if (text.isEmpty()) "এডিটর লগ খালি" else "এডিটর লগ কপি হয়েছে")
            },
            onClear = {
                EditorLog.clear()
                toast(context, "এডিটর লগ মুছে ফেলা হয়েছে")
            },
        )

        Spacer(Modifier.height(6.dp))
        GroupLabel("অ্যাপ তথ্য")
        GroupCard {
            InfoRow("অ্যাপ", "Question Bank (প্রশ্নব্যাংক)")
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("সংস্করণ", versionName)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("সোর্স ZIP ফাইল", AppSourceInfo.SOURCE_ZIP)
            HorizontalDivider(color = MaterialTheme.colorScheme.outlineVariant)
            InfoRow("প্ল্যান টেক্সট ফাইল", AppSourceInfo.PLAN_TEXT)
        }
    }
}

@Composable
private fun LogCard(title: String, description: String, location: String, onCopy: () -> Unit, onClear: () -> Unit) {
    GroupCard {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(title, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
            Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text("ফাইল: $location", style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onCopy) { Text("লগ কপি করুন") }
                OutlinedButton(onClick = onClear) { Text("লগ মুছুন") }
            }
        }
    }
}

@Composable
private fun InfoRow(label: String, value: String) {
    Row(
        modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 11.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.width(120.dp))
        Text(value, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
    }
}

private fun copyText(context: Context, label: String, text: String) {
    val clipboard = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
    clipboard.setPrimaryClip(ClipData.newPlainText(label, text))
}

private fun toast(context: Context, message: String) {
    Toast.makeText(context, message, Toast.LENGTH_SHORT).show()
}
