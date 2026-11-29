package com.questionbank.app.ui.question

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali

/** The one-line summary of the preview, e.g. "১২টি প্রশ্ন · ৩টিতে ভুল · ২টিতে সতর্কতা" (plan 6.3). */
internal fun importSummaryLine(c: PreviewCounts): String = buildString {
    append("${c.total.toBengali()}টি প্রশ্ন")
    if (c.blocked > 0) append(" · ${c.blocked.toBengali()}টিতে ভুল")
    if (c.warned > 0) append(" · ${c.warned.toBengali()}টিতে সতর্কতা")
    if (c.fileWarnings > 0) append(" · ফাইলে ${c.fileWarnings.toBengali()}টি সতর্কতা")
}

/**
 * Step 5 of the plan 2026-11-29: the preview page of "ফোল্ডার থেকে প্রশ্ন তৈরি কর". The cards are the existing [QuestionCard]; their
 * pictures come from the import folder through [LocalImportImageFiles]. Read-only: editing (step 6), the new-board panel (5ক) and
 * "যুক্ত করুন" (step 7) are not here yet, and nothing is written to the database.
 */
@Composable
fun CqImportPreviewScreen(
    viewModel: CqImportViewModel,
    imagePipeline: ImagePipeline,
    onBack: () -> Unit,
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()

    // Coming back from the Settings screen (or the file manager) reads the folder again.
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val owner = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.firstOrNull { it is LifecycleOwner } as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumeTick++ }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val hasAccess = remember(resumeTick) { ImportStorageAccess.hasAllFilesAccess() }
    LaunchedEffect(resumeTick, hasAccess) { if (hasAccess) viewModel.refresh() }

    Scaffold(topBar = { AppHeader(title = "ফোল্ডার থেকে প্রশ্ন", onBack = onBack) }) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                !hasAccess -> PermissionNeeded { ImportStorageAccess.openSettings(context) }
                else -> when (val s = state) {
                    ImportPageState.Idle, ImportPageState.Loading ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is ImportPageState.Problem -> ProblemBody(s.message, onRetry = viewModel::refresh)
                    is ImportPageState.Choose -> ChooseBody(s.names, onPick = viewModel::choose)
                    is ImportPageState.Ready -> ReadyBody(s, imagePipeline, onOtherFile = viewModel::chooseAgain)
                }
            }
        }
    }
}

@Composable
private fun PermissionNeeded(onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ফোল্ডার পড়তে \"সব ফাইলের অনুমতি\" লাগবে।", style = MaterialTheme.typography.titleMedium)
        Text(
            "সেটিংসে গিয়ে এই অ্যাপের জন্য অনুমতি দিন, তারপর ফিরে এলে ফোল্ডার নিজেই আবার পড়া হবে।",
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onOpenSettings) { Text("সেটিংসে যান") }
    }
}

@Composable
private fun ProblemBody(message: String, onRetry: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text(message, color = MaterialTheme.colorScheme.error)
        OutlinedButton(onClick = onRetry, modifier = Modifier.padding(top = 16.dp)) { Text("আবার চেষ্টা করুন") }
    }
}

@Composable
private fun ChooseBody(names: List<String>, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxSize().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("ফোল্ডারে ${names.size.toBengali()}টি JSON ফাইল আছে। কোনটি দিয়ে প্রশ্ন তৈরি হবে?", style = MaterialTheme.typography.titleSmall)
        names.forEach { name -> OutlinedButton(onClick = { onPick(name) }, modifier = Modifier.fillMaxWidth()) { Text(name) } }
    }
}

@Composable
private fun ReadyBody(state: ImportPageState.Ready, imagePipeline: ImagePipeline, onOtherFile: () -> Unit) {
    // Running number over the cards, so a question without a stimulus (one card per block) still counts every card.
    val firstNumber = remember(state.items) {
        var next = 1
        state.items.map { item -> next.also { next += item.cards.size.coerceAtLeast(1) } }
    }
    CompositionLocalProvider(LocalImportImageFiles provides state.imageFiles) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "summary") { SummaryBlock(state, onOtherFile) }
            items(state.items.size, key = { state.items[it].draft.source.index }) { i ->
                PreviewItemBlock(state.items[i], firstNumber[i], state, imagePipeline)
            }
        }
    }
}

@Composable
private fun SummaryBlock(state: ImportPageState.Ready, onOtherFile: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(importSummaryLine(state.counts), fontWeight = FontWeight.SemiBold)
            Text("ফাইল: ${state.jsonName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Text(
                "এটি শুধু প্রিভিউ — ডাটাবেসে এখনো কিছুই লেখা হয়নি।",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.fileIssues.forEach { IssueLine(it.severity == ImportSeverity.ERROR, it.message) }
            if (state.aiNotes.isNotEmpty()) {
                Text("এআই-এর নোট:", fontSize = 12.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(top = 4.dp))
                state.aiNotes.forEach { Text("• $it", fontSize = 12.sp) }
            }
            TextButton(onClick = onOtherFile, contentPadding = PaddingValues(0.dp)) { Text("ফোল্ডার আবার পড়ুন / অন্য ফাইল বাছুন", fontSize = 12.sp) }
        }
    }
}

@Composable
private fun PreviewItemBlock(item: PreviewItem, firstNumber: Int, state: ImportPageState.Ready, imagePipeline: ImagePipeline) {
    val red = MaterialTheme.colorScheme.error
    val frame = if (item.canAdd) Modifier else Modifier.border(BorderStroke(2.dp, red), RoundedCornerShape(14.dp)).padding(6.dp)
    Column(
        Modifier.fillMaxWidth().then(frame),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                if (item.canAdd) "✓ ${item.displayName}" else "✖ ${item.displayName} — যুক্ত হবে না",
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (item.canAdd) MaterialTheme.colorScheme.onSurfaceVariant else red,
            )
        }
        item.cards.forEachIndexed { offset, group ->
            QuestionCard(
                number = firstNumber + offset,
                group = group,
                boards = state.boards,
                imagePipeline = imagePipeline,
            )
        }
        item.errors.forEach { IssueLine(true, it) }
        item.warnings.forEach { IssueLine(false, it) }
    }
}

@Composable
private fun IssueLine(isError: Boolean, message: String) {
    Text(
        (if (isError) "✖ " else "⚠ ") + message,
        fontSize = 12.sp,
        color = if (isError) MaterialTheme.colorScheme.error else Color(0xFFB26A00),
    )
}
