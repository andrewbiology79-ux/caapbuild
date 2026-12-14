package com.questionbank.app.ui.profile

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.data.settings.AppSettings
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.components.GroupCard
import com.questionbank.app.ui.components.GroupLabel
import com.questionbank.app.ui.components.NavRow
import com.questionbank.app.ui.components.RowDivider
import com.questionbank.app.ui.components.SectionIcon
import com.questionbank.app.ui.components.SwitchRow
import com.questionbank.app.ui.components.rememberAppVersionName
import com.questionbank.app.ui.format.toBengali

/**
 * Profile tab (design 39.3): a hub. It only opens other pages and holds one quick switch (dark theme); everything that is
 * adjusted (reading text, editor mode, search, accessibility, logs, app information) lives in Settings.
 *
 * Order, top to bottom: who the app is, the owner's data (categories, reference data, media), backup, then the app itself.
 */
@Composable
fun ProfileScreen(
    settings: AppSettings,
    backupStatus: String,
    onOpenCategories: () -> Unit,
    onOpenReferences: () -> Unit,
    onOpenBackup: () -> Unit,
    onOpenMedia: () -> Unit,
    onOpenSettings: () -> Unit,
    onOpenConcepts: () -> Unit,
    onOpenTypeConceptCategories: () -> Unit,
    onOpenChapterConceptCategories: () -> Unit,
) {
    val versionName = rememberAppVersionName()
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(title = "প্রোফাইল (Profile)", subtitle = "ডেটা, ব্যাকআপ ও অ্যাপের পছন্দ")
        Column(
            modifier = Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            IdentityCard(versionName)

            GroupLabel("প্রশ্নপত্র ও ডেটা")
            GroupCard {
                NavRow(SectionIcon.CATEGORY, "ক্যাটাগরি পরিচালনা", "প্রশ্নপত্রের ক্যাটাগরি তৈরি, নাম পরিবর্তন, সাজানো ও মুছে ফেলা", onOpenCategories)
                RowDivider()
                NavRow(SectionIcon.REFERENCE, "রেফারেন্স ডেটা", "প্রশ্নের শ্রেণি (Question type), বোর্ড ও ক্যাটাগরির তালিকা", onOpenReferences)
                RowDivider()
                NavRow(SectionIcon.REFERENCE, "কনসেপ্ট দেখুন", "Type CQ ও Chapter CQ-র কনসেপ্ট, অধ্যায়/টপিক ও ক্যাটাগরি ধরে বাছাই করে", onOpenConcepts)
                RowDivider()
                NavRow(SectionIcon.CATEGORY, "কনসেপ্ট ক্যাটাগরি — Type CQ", "কনসেপ্টের ক্যাটাগরির নাম, রং, ক্রম ও আর্কাইভ", onOpenTypeConceptCategories)
                RowDivider()
                NavRow(SectionIcon.CATEGORY, "কনসেপ্ট ক্যাটাগরি — Chapter CQ", "কনসেপ্টের ক্যাটাগরির নাম, রং, ক্রম ও আর্কাইভ", onOpenChapterConceptCategories)
                RowDivider()
                NavRow(SectionIcon.MEDIA, "ছবি ও মিডিয়া", "ছবি আমদানি, যাচাই, Rotate/Crop, Export ও নিরাপদ মুছে ফেলা", onOpenMedia)
            }

            GroupLabel("ব্যাকআপ")
            GroupCard {
                NavRow(SectionIcon.BACKUP, "ব্যাকআপ ও রিস্টোর", backupStatus, onOpenBackup)
            }

            GroupLabel("অ্যাপ")
            GroupCard {
                NavRow(
                    SectionIcon.SETTINGS,
                    "সেটিংস",
                    "পড়ার লেখা, Editor, Search, Accessibility, লগ ও অ্যাপ তথ্য",
                    onOpenSettings,
                )
                RowDivider()
                SwitchRow(
                    title = "ডার্ক থিম",
                    subtitle = if (settings.darkTheme) "এখন ডার্ক থিম চালু" else "এখন লাইট থিম চালু",
                    checked = settings.darkTheme,
                    onCheckedChange = settings::updateDarkTheme,
                    switchDescription = "ডার্ক থিম চালু বা বন্ধ",
                )
            }

        }
    }
}

/** Top card: the app's name and version, in the brand colours. */
@Composable
private fun IdentityCard(versionName: String) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant),
        elevation = CardDefaults.cardElevation(defaultElevation = 0.dp),
    ) {
        Row(
            modifier = Modifier.padding(16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            Box(
                modifier = Modifier.size(54.dp).clip(RoundedCornerShape(16.dp)).background(MaterialTheme.colorScheme.primary),
                contentAlignment = Alignment.Center,
            ) { Text("QB", color = MaterialTheme.colorScheme.onPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold) }
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text("Question Bank", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text("প্রশ্নব্যাংক", style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onPrimaryContainer)
                Text(
                    "সংস্করণ $versionName",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onPrimaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}
