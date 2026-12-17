package com.questionbank.app.ui.question

import androidx.activity.compose.BackHandler
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.geometry.Offset
import androidx.compose.foundation.Canvas
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.draw.alpha
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.ExperimentalFoundationApi
import android.widget.Toast
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.clickable
import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.media.ImageScope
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
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.questionbank.app.domain.cqimport.AiNoteMatcher
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.MultiQuestionKey
import com.questionbank.app.domain.cqimport.MultiRemoved
import com.questionbank.app.domain.cqimport.MultiSection
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali

/**
 * The window of "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" (opened from the ⋮ menu of the topic list header). It reads
 * "Multi Create / অধ্যায় / টপিক" and shows the questions topic by topic: the topic's name as a heading, its questions, then the next topic.
 * The cards, the editor, the new-board panel and "যুক্ত করুন" work like in [CqImportPreviewScreen], which is not changed.
 */
@Composable
fun CqMultiImportScreen(
    viewModel: CqMultiImportViewModel,
    imagePipeline: ImagePipeline,
    onBack: () -> Unit,
    onEditQuestion: (topicId: String, index: Int) -> Unit = { _, _ -> },
) {
    val context = LocalContext.current
    val state by viewModel.state.collectAsState()
    val folderMessage by viewModel.folderMessage.collectAsState()
    val legacyNotice by viewModel.legacyNotice.collectAsState()

    var askLeave by rememberSaveable { mutableStateOf(false) }
    val tryBack: () -> Unit = {
        when (viewModel.leaveCheck()) {
            ImportLeave.GO -> onBack()
            ImportLeave.ASK -> askLeave = true
            ImportLeave.WAIT -> Toast.makeText(context, "সংরক্ষণ চলছে, শেষ হওয়া পর্যন্ত অপেক্ষা করুন।", Toast.LENGTH_SHORT).show()
        }
    }
    BackHandler { tryBack() }
    if (askLeave) ImportLeaveDialog(onStay = { askLeave = false }, onLeave = { askLeave = false; onBack() })

    // "রিফ্রেশ" and "ফোল্ডার তৈরি করুন" both read the folders again, so both ask first when changes would be lost.
    var pendingReread by remember { mutableStateOf<(() -> Unit)?>(null) }
    val reread: (() -> Unit) -> Unit = { action -> if (viewModel.refreshLosesChanges()) pendingReread = action else action() }
    pendingReread?.let { action ->
        AlertDialog(
            onDismissRequest = { pendingReread = null },
            title = { Text("ফোল্ডার আবার পড়বেন?") },
            text = { Text("আপনার করা সম্পাদনা, বাদ দেওয়া, বাছাই ও নতুন বোর্ডের সাল হারিয়ে যাবে।") },
            confirmButton = { TextButton(onClick = { pendingReread = null; action() }) { Text("আবার পড়ুন") } },
            dismissButton = { TextButton(onClick = { pendingReread = null }) { Text("থাকুন") } },
        )
    }

    // Coming back from the Settings screen (or the file manager) reads the folders once if nothing is shown yet; a page that is shown stays until "রিফ্রেশ".
    var resumeTick by remember { mutableIntStateOf(0) }
    DisposableEffect(context) {
        val owner = generateSequence(context) { (it as? android.content.ContextWrapper)?.baseContext }.firstOrNull { it is LifecycleOwner } as? LifecycleOwner
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) resumeTick++ }
        owner?.lifecycle?.addObserver(observer)
        onDispose { owner?.lifecycle?.removeObserver(observer) }
    }
    val hasAccess = remember(resumeTick) { ImportStorageAccess.hasAllFilesAccess() }
    LaunchedEffect(resumeTick, hasAccess) { if (hasAccess) viewModel.readIfNothingShown() }

    val pageState = state
    val saving = (pageState as? MultiPageState.Ready)?.saving != null
    Scaffold(
        topBar = {
            AppHeader(title = "একাধিক টপিকে প্রশ্ন", onBack = tryBack) {
                if (hasAccess) {
                    RibbonIcon(null, "ফোল্ডার তৈরি করুন", "ফোল্ডার তৈরি করুন: এই অধ্যায়ের টপিকগুলোর ফোল্ডার বানায়", !saving) { reread(viewModel::createFolders) }
                    RibbonIcon("⟳", "রিফ্রেশ", "রিফ্রেশ: সব টপিকের ফোল্ডার আবার পড়ে", !saving) { reread(viewModel::refresh) }
                }
            }
        },
        // The bar is only the progress of a running save; the button floats over the cards.
        bottomBar = { if (hasAccess && pageState is MultiPageState.Ready && saving) MultiProgressBar(pageState) },
        floatingActionButton = {
            if (hasAccess && pageState is MultiPageState.Ready && !saving && pageState.addable > 0) {
                ExtendedFloatingActionButton(onClick = viewModel::addAll) { Text("+${pageState.addable.toBengali()} প্রশ্ন") }
            }
        },
    ) { innerPadding ->
        Column(Modifier.fillMaxSize().padding(innerPadding)) {
            if (hasAccess) {
                // The result of "ফোল্ডার তৈরি করুন"; takes no room until there is one.
                folderMessage?.let { Text(it, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp)) }
                legacyNotice?.let { LegacyImportNoticeBar(it) }
            }
            Box(Modifier.weight(1f).fillMaxWidth()) {
                when {
                    !hasAccess -> MultiPermissionNeeded { ImportStorageAccess.openSettings(context) }
                    else -> when (val s = state) {
                        MultiPageState.Idle, MultiPageState.Loading -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                        is MultiPageState.Problem -> Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center) {
                            Text(s.message, color = MaterialTheme.colorScheme.error)
                        }
                        is MultiPageState.Ready -> CompositionLocalProvider(LocalMultiImportRating provides { topicId: String, group: SavedGroup, value: Int ->
    importIndexOf(group)?.let { index -> viewModel.pick(topicId, index) { it.withCardRating(group, value) } }
    Unit
}, LocalMultiImportCategories provides { topicId: String, group: SavedGroup, ids: List<String> ->
    importIndexOf(group)?.let { index -> viewModel.pick(topicId, index) { it.withCardCategories(group, ids) } }
    Unit
}) {
MultiReadyBody(
                            s, imagePipeline,
                            onAddBoard = viewModel::addBoard, onMapBoard = viewModel::mapBoard,
                            onDropBoard = viewModel::dropBoard, onUndoBoard = viewModel::undoBoardDecision,
                            onRemoveQuestion = viewModel::removeQuestion, onRestoreQuestion = viewModel::restoreQuestion,
                            onEditQuestion = onEditQuestion, onRevertEdit = viewModel::revertEdit,
                            onDismissResult = viewModel::dismissResult,
                        )
}
                    }
                }
            }
        }
    }
}

/** An icon-only action of the blue header: a tap does it, a long press says what it does. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun RibbonIcon(icon: String?, name: String, help: String, enabled: Boolean, onClick: () -> Unit) {
    val context = LocalContext.current
    Box(
        Modifier
            .size(44.dp)
            .alpha(if (enabled) 1f else 0.4f)
            .combinedClickable(
                onClickLabel = name,
                onLongClickLabel = "কাজ কী",
                onLongClick = { Toast.makeText(context, help, Toast.LENGTH_LONG).show() },
                onClick = { if (enabled) onClick() },
            )
            .semantics { contentDescription = name },
        contentAlignment = Alignment.Center,
    ) { if (icon == null) FolderPlusIcon() else Text(icon, fontSize = 20.sp, color = Color.White) }
}

/** A folder outline with a "+" inside: "make folders". */
@Composable
private fun FolderPlusIcon() {
    Canvas(Modifier.size(24.dp)) {
        val u = size.width / 24f
        val line = 2f * u
        val folder = Path().apply {
            moveTo(2f * u, 5f * u)
            lineTo(9f * u, 5f * u)
            lineTo(11.5f * u, 7.5f * u)
            lineTo(22f * u, 7.5f * u)
            lineTo(22f * u, 20f * u)
            lineTo(2f * u, 20f * u)
            close()
        }
        drawPath(folder, Color.White, style = Stroke(width = line, join = StrokeJoin.Round))
        drawLine(Color.White, Offset(12f * u, 10f * u), Offset(12f * u, 17.5f * u), line, StrokeCap.Round)
        drawLine(Color.White, Offset(8.25f * u, 13.75f * u), Offset(15.75f * u, 13.75f * u), line, StrokeCap.Round)
    }
}

@Composable
private fun MultiPermissionNeeded(onOpenSettings: () -> Unit) {
    Column(Modifier.fillMaxSize().padding(24.dp), verticalArrangement = Arrangement.Center, horizontalAlignment = Alignment.CenterHorizontally) {
        Text("ফোল্ডার পড়তে \"সব ফাইলের অনুমতি\" লাগবে।", style = MaterialTheme.typography.titleMedium)
        Text(
            "সেটিংসে গিয়ে এই অ্যাপের জন্য অনুমতি দিন, তারপর ফিরে এলে ফোল্ডার নিজেই পড়া হবে।",
            modifier = Modifier.padding(top = 8.dp, bottom = 16.dp),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        Button(onClick = onOpenSettings) { Text("সেটিংসে যান") }
    }
}

private data class MultiFormulaCandidate(val field: String, val latex: String, val displayMode: Boolean)

private fun multiFormulaCandidates(group: SavedGroup): List<MultiFormulaCandidate> {
    val fields = buildList {
        if (group.stimulusText.isNotBlank()) add("উদ্দীপক" to group.stimulusText)
        group.subQuestions.forEach { question ->
            val label = question.label?.letter ?: "প্রশ্ন"
            if (question.text.isNotBlank()) add("$label প্রশ্ন" to question.text)
            if (question.shortAnswer.isNotBlank()) add("$label সংক্ষিপ্ত উত্তর" to question.shortAnswer)
            question.solutionParts.forEachIndexed { index, text -> if (text.isNotBlank()) add("$label সমাধান ${index + 1}" to text) }
            question.orderedSolutionParts.forEachIndexed { index, part ->
                part.textContent?.takeIf { it.isNotBlank() }?.let { add("$label সমাধান ${index + 1}" to it) }
            }
        }
    }
    return fields.flatMap { (field, text) ->
        tokenizeLatexText(text).filter { it.math && it.content.isNotBlank() }
            .map { MultiFormulaCandidate(field, it.content, it.block) }
    }.distinctBy { Triple(it.field, it.latex, it.displayMode) }
}

@Composable
private fun MultiReadyBody(
    state: MultiPageState.Ready,
    imagePipeline: ImagePipeline,
    onAddBoard: (String, String, String, List<Int>) -> Unit,
    onMapBoard: (String, String) -> Unit,
    onDropBoard: (String) -> Unit,
    onUndoBoard: (String) -> Unit,
    onRemoveQuestion: (String, Int) -> Unit,
    onRestoreQuestion: (String, Int) -> Unit,
    onEditQuestion: (String, Int) -> Unit,
    onRevertEdit: (String, Int) -> Unit,
    onDismissResult: () -> Unit,
) {
    // Running number over the cards of ONE topic (it starts at 1 under every heading); a question without a stimulus is one card per block.
    val firstNumbers = remember(state.sections) {
        state.sections.associate { section ->
            var next = 1
            section.topic.id to section.items.map { item -> next.also { next += item.cards.size.coerceAtLeast(1) } }
        }
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val formulaColor = MaterialTheme.colorScheme.onSurface.toArgb()
    var formulaWarnings by remember(state.sections) { mutableStateOf<Map<MultiQuestionKey, List<String>>>(emptyMap()) }
    LaunchedEffect(state.sections, density.density, density.fontScale, formulaColor) {
        val byQuestion = linkedMapOf<MultiQuestionKey, List<String>>()
        val fontDp = formulaFontSizeDp(16f, density.fontScale)
        for (section in state.sections) {
            for (item in section.items) {
                val warnings = mutableListOf<String>()
                for (candidate in item.cards.flatMap(::multiFormulaCandidates)) {
                    val key = formulaCacheKey(candidate.latex, fontDp, candidate.displayMode, formulaColor, density.density, density.fontScale)
                    val rendered = FormulaBitmapRenderer.render(context, candidate.latex, fontDp, candidate.displayMode, formulaColor, key)
                    if (rendered == null) {
                        val formula = candidate.latex.replace('\n', ' ').take(140)
                        warnings += "প্রশ্ন ${item.draft.source.index}, ${candidate.field}: RaTeX 0.1.15 সূত্রটি আঁকতে পারেনি [$formula]"
                    }
                }
                if (warnings.isNotEmpty()) byQuestion[MultiQuestionKey(section.topic.id, item.draft.source.index)] = warnings.distinct()
            }
        }
        formulaWarnings = byQuestion
    }
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 88.dp),
        verticalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        item(key = "summary") { MultiSummaryBlock(state, onDismissResult) }
        if (state.skipped.isNotEmpty() || state.unknownFolders.isNotEmpty()) {
            item(key = "skipped") { SkippedPanel(state) }
        }
        if (state.newBoards.isNotEmpty()) {
            item(key = "newBoards") { MultiNewBoardsPanel(state, onAddBoard, onMapBoard, onDropBoard, onUndoBoard) }
        }
        for (section in state.sections) {
            val topicId = section.topic.id
            item(key = "head:$topicId") { SectionHeading(section) }
            if (section.removed.isNotEmpty()) {
                item(key = "removed:$topicId") { MultiRemovedPanel(section.removed, onRestoreQuestion) }
            }
            val numbers = firstNumbers[topicId].orEmpty()
            items(section.items.size, key = { "q:$topicId:${section.items[it].draft.source.index}" }) { i ->
                val item = section.items[i]
                // Every topic has its own pictures: the cards of this topic read them from this topic's folder.
                val rate = LocalMultiImportRating.current
                val tag = LocalMultiImportCategories.current
                CompositionLocalProvider(
                    LocalImportImageFiles provides section.imageFiles,
                    LocalSetImportCategories provides tag?.let { save -> { group: SavedGroup, ids: List<String> -> save(topicId, group, ids) } },
                    LocalSetCardRating provides rate?.let { save -> { group: SavedGroup, value: Int -> save(topicId, group, value) } },
                ) {
                    MultiPreviewItemBlock(
                        item, numbers.getOrElse(i) { 1 }, section, state.boards, imagePipeline,
                        formulaWarnings[MultiQuestionKey(topicId, item.draft.source.index)].orEmpty(),
                        onRemoveQuestion, onEditQuestion, onRevertEdit,
                    )
                }
            }
        }
    }
}

@Composable
private fun MultiSummaryBlock(state: MultiPageState.Ready, onDismissResult: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(multiSummaryLine(state.sections, state.counts), fontWeight = FontWeight.SemiBold)
            val result = state.result
            if (result == null) {
                var help by rememberSaveable { mutableStateOf(false) }
                FoldHeader("কীভাবে যুক্ত হবে", help, { help = !help })
                if (help) Text(
                    "নিচের \"+ প্রশ্ন\" বোতাম চাপলে ✓ চিহ্নিত প্রশ্নগুলো নিজ নিজ টপিকে যোগ হবে; ✖ চিহ্নিতগুলো এখানে থেকে যাবে।",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(multiResultLine(result), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                multiResultTopicLines(result).forEach { Text("• $it", fontSize = 12.sp) }
                multiFailureLines(result).forEach { MultiIssueLine(true, it) }
                multiConceptLines(result).forEach { Text("• $it", fontSize = 12.sp) }
                TextButton(onClick = onDismissResult, contentPadding = PaddingValues(0.dp)) { Text("বার্তা বন্ধ করুন", fontSize = 12.sp) }
            }
        }
    }
}

/** A one-line header that opens and closes what is under it, so the question cards get the screen. */
@Composable
private fun FoldHeader(title: String, open: Boolean, onToggle: () -> Unit, color: Color = Color.Unspecified) {
    Row(
        Modifier.fillMaxWidth().clickable(onClickLabel = if (open) "বন্ধ করুন" else "খুলুন", onClick = onToggle).padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, fontWeight = FontWeight.SemiBold, fontSize = 13.sp, color = color, modifier = Modifier.weight(1f))
        Text(if (open) "▲" else "▼", fontSize = 12.sp, color = color)
    }
}

/** The topics that are not in the preview and why, and the folders that belong to no topic. Nothing here blocks the other topics. */
@Composable
private fun SkippedPanel(state: MultiPageState.Ready) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        var open by rememberSaveable { mutableStateOf(false) }
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            val title = if (state.skipped.isNotEmpty()) "বাদ পড়া টপিক (${state.skipped.size.toBengali()}টি)" else "অচেনা ফোল্ডার (${state.unknownFolders.size.toBengali()}টি)"
            FoldHeader(title, open, { open = !open })
            if (open && state.skipped.isNotEmpty()) {
                state.skipped.forEach { s ->
                    Column {
                        Text(s.topicName, fontWeight = FontWeight.Medium, fontSize = 12.sp)
                        MultiIssueLine(false, s.reason)
                    }
                }
            }
            if (open && state.unknownFolders.isNotEmpty()) {
                MultiIssueLine(
                    false,
                    "এই ফোল্ডারগুলোর নামে এই অধ্যায়ে কোনো টপিক নেই (টপিকের নাম বদলালে এমন হয়), তাই পড়া হয়নি: ${state.unknownFolders.joinToString(", ")}",
                )
            }
        }
    }
}

@Composable
private fun SectionHeading(section: MultiSection) {
    Surface(
        color = MaterialTheme.colorScheme.primaryContainer,
        contentColor = MaterialTheme.colorScheme.onPrimaryContainer,
        shape = RoundedCornerShape(10.dp),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(section.topic.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
            Text("ফাইল: ${section.jsonName} · ${importSummaryLine(section.counts)}", fontSize = 12.sp)
            val (errors, warnings) = section.fileIssues.partition { it.severity == ImportSeverity.ERROR }
            errors.forEach { MultiIssueLine(true, it.message) }
            val noteCount = warnings.size + section.aiNotes.size
            if (noteCount > 0) {
                var open by rememberSaveable { mutableStateOf(false) }
                FoldHeader("ফাইলের নোট (${noteCount.toBengali()}টি)", open, { open = !open })
                if (open) {
                    warnings.forEach { MultiIssueLine(false, it.message) }
                    section.aiNotes.forEach { Text("• $it", fontSize = 12.sp) }
                }
            }
            if (section.items.isEmpty()) Text("যুক্ত করার মতো প্রশ্ন এখানে বাকি নেই।", fontSize = 12.sp)
        }
    }
}

@Composable
private fun MultiPreviewItemBlock(
    item: PreviewItem,
    firstNumber: Int,
    section: MultiSection,
    boards: List<BoardItem>,
    imagePipeline: ImagePipeline,
    formulaWarnings: List<String>,
    onRemove: (String, Int) -> Unit,
    onEdit: (String, Int) -> Unit,
    onRevert: (String, Int) -> Unit,
) {
    val topicId = section.topic.id
    val index = item.draft.source.index
    val red = MaterialTheme.colorScheme.error
    val frame = if (item.canAdd) Modifier else Modifier.border(BorderStroke(2.dp, red), RoundedCornerShape(14.dp)).padding(6.dp)
    Column(
        Modifier.fillMaxWidth().then(frame),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(
                (if (item.canAdd) "✓ ${item.displayName}" else "✖ ${item.displayName} — যুক্ত হবে না") + (if (item.edited) " (সম্পাদিত)" else ""),
                fontSize = 12.sp,
                fontWeight = FontWeight.SemiBold,
                color = if (item.canAdd) MaterialTheme.colorScheme.onSurfaceVariant else red,
                modifier = Modifier.weight(1f),
            )
            val questionNotes = remember(item.draft.source.id, section.aiNotes) { AiNoteMatcher.notesFor(item.draft.source.id, section.aiNotes) }
            AiNoteInfoButton(questionNotes, size = 24)
            TextButton(onClick = { onEdit(topicId, index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("সম্পাদনা", fontSize = 12.sp)
            }
            TextButton(onClick = { onRemove(topicId, index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("বাদ দিন", fontSize = 12.sp)
            }
        }
        item.cards.forEachIndexed { offset, group ->
            QuestionCard(
                number = firstNumber + offset,
                group = group,
                boards = boards,
                imagePipeline = imagePipeline,
                imageScope = ImageScope.TYPE_CQ, // multi-topic import exists only in Type CQ
            )
        }
        ImportConceptRow(item.concept, item.canAdd) { file ->
            MediaFullWidthImage(
                imagePipeline, CqImportDraftAdapter.pendingImageId(file), ImageScope.TYPE_CQ, description = "কনসেপ্টের ছবি",
            )
        }
        item.errors.forEach { MultiIssueLine(true, it) }
        item.warnings.forEach { MultiIssueLine(false, it) }
        formulaWarnings.forEach { MultiIssueLine(false, it) }
        section.duplicates[index]?.let { MultiIssueLine(false, it.message) }
        if (item.edited) {
            TextButton(onClick = { onRevert(topicId, index) }, contentPadding = PaddingValues(0.dp)) {
                Text("মূল ফাইলের মতো করুন", fontSize = 12.sp)
            }
        }
    }
}

/** The bottom bar while the questions are being written (each to its own topic). */
@Composable
private fun MultiProgressBar(state: MultiPageState.Ready) {
    val progress = state.saving
    Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (progress != null) {
                val (done, total) = progress
                Text("সংরক্ষণ হচ্ছে… ${done.toBengali()}/${total.toBengali()}", fontSize = 12.sp)
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun MultiIssueLine(isError: Boolean, message: String) {
    Text(
        (if (isError) "✖ " else "⚠ ") + message,
        fontSize = 12.sp,
        color = if (isError) MaterialTheme.colorScheme.error else Color(0xFFB26A00),
    )
}

/** "নতুন বোর্ড (অ্যাপে নেই)" over every topic: a board that several topics write is ONE row and ONE decision. */
@Composable
private fun MultiNewBoardsPanel(
    state: MultiPageState.Ready,
    onAdd: (String, String, String, List<Int>) -> Unit,
    onMap: (String, String) -> Unit,
    onDrop: (String) -> Unit,
    onUndo: (String) -> Unit,
) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val pending = state.newBoards.count { it.key !in state.decisions }
            var open by rememberSaveable { mutableStateOf(pending > 0) }
            val status = if (pending > 0) "${pending.toBengali()}টি সিদ্ধান্ত বাকি" else "সব ঠিক হয়েছে"
            FoldHeader(
                "নতুন বোর্ড (${state.newBoards.size.toBengali()}টি) · $status", open, { open = !open },
                if (pending > 0) Color(0xFFB26A00) else Color.Unspecified,
            )
            if (open) Text(
                "প্রতিটি বোর্ডের জন্য একটি সিদ্ধান্ত দিন; সব টপিকের জন্য এটি একবারই নেওয়া হয়। সিদ্ধান্ত না দিলে সেই বোর্ডের প্রশ্ন যুক্ত হবে না। শুধু \"যোগ করুন\" চাপলে বোর্ড তালিকায় যোগ হয়।",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.boardMessage?.let { MultiIssueLine(true, it) }
            if (open) state.newBoards.forEach { nb -> MultiNewBoardRow(nb, state, onAdd, onMap, onDrop, onUndo) }
        }
    }
}

@Composable
private fun MultiNewBoardRow(
    nb: NewBoard,
    state: MultiPageState.Ready,
    onAdd: (String, String, String, List<Int>) -> Unit,
    onMap: (String, String) -> Unit,
    onDrop: (String) -> Unit,
    onUndo: (String) -> Unit,
) {
    val decision = state.decisions[nb.key]
    var menuOpen by remember(nb.key) { mutableStateOf(false) }
    var adding by remember(nb.key) { mutableStateOf(false) }
    if (adding) {
        AddImportBoardDialog(nb, onDismiss = { adding = false }) { code, name, years ->
            adding = false
            onAdd(nb.key, code, name, years)
        }
    }
    val candidates = remember(nb.key, state.boards) {
        (nb.ambiguousCodes + nb.archivedCodes).mapNotNull { code -> state.boards.firstOrNull { it.code == code } } +
            CqImportBoards.suggestions(nb.name, state.boards, limit = 5)
    }.distinctBy { it.code }.ifEmpty { state.boards.filter { !it.isArchived } }
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text("${nb.name} — ${nb.questionCount.toBengali()}টি প্রশ্নে", fontWeight = FontWeight.Medium)
        if (nb.ambiguousCodes.isNotEmpty()) Text("একাধিক বোর্ডের সঙ্গে মিলছে; কোনটি, বেছে নিন।", fontSize = 12.sp, color = Color(0xFFB26A00))
        if (nb.archivedCodes.isNotEmpty()) Text("শুধু আর্কাইভ করা বোর্ডের সঙ্গে মিলছে; ব্যবহার করতে \"মেলান\" দিয়ে বাছুন।", fontSize = 12.sp, color = Color(0xFFB26A00))
        when (decision) {
            is BoardDecision.MapTo -> {
                val shown = state.boards.firstOrNull { it.code == decision.code }?.displayName ?: decision.code
                Text("✓ মেলানো হয়েছে: $shown", fontSize = 12.sp)
                TextButton(onClick = { onUndo(nb.key) }, contentPadding = PaddingValues(0.dp)) { Text("বদলান", fontSize = 12.sp) }
            }
            is BoardDecision.Added -> {
                val shown = state.boards.firstOrNull { it.code == decision.code }?.displayName ?: decision.code
                Text("✓ নতুন যোগ হয়েছে: $shown", fontSize = 12.sp)
                Text("কোড: ${decision.code} · সাল: ${decision.years.joinToString { it.toBengali() }}", fontSize = 12.sp)
            }
            BoardDecision.Drop -> {
                Text("✓ বাদ দেওয়া হয়েছে (প্রশ্ন যুক্ত হবে, এই বোর্ড ট্যাগ ছাড়া)", fontSize = 12.sp)
                TextButton(onClick = { onUndo(nb.key) }, contentPadding = PaddingValues(0.dp)) { Text("বদলান", fontSize = 12.sp) }
            }
            null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (nb.ambiguousCodes.isEmpty() && nb.archivedCodes.isEmpty()) {
                    Button(onClick = { adding = true }) { Text("যোগ করুন") }
                }
                Box {
                    OutlinedButton(onClick = { menuOpen = true }, enabled = candidates.isNotEmpty()) { Text("মেলান") }
                    DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                        candidates.forEach { board ->
                            DropdownMenuItem(
                                text = { Text(board.displayName + if (board.isArchived) " (আর্কাইভ)" else "") },
                                onClick = { menuOpen = false; onMap(nb.key, board.code) },
                            )
                        }
                    }
                }
                OutlinedButton(onClick = { onDrop(nb.key) }) { Text("বাদ দিন") }
            }
        }
    }
}

/** The questions of ONE topic that the person left out; each one can be brought back. */
@Composable
private fun MultiRemovedPanel(removed: List<MultiRemoved>, onRestore: (String, Int) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            var open by rememberSaveable { mutableStateOf(false) }
            FoldHeader("বাদ দেওয়া প্রশ্ন (${removed.size.toBengali()}টি)", open, { open = !open })
            if (open) removed.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onRestore(r.key.topicId, r.key.index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text("ফিরিয়ে আনুন", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}
