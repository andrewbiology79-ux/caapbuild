package com.questionbank.app.ui.question

import com.questionbank.app.perf.QbPerf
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
import com.questionbank.app.domain.cqimport.AiInstructionFile
import com.questionbank.app.domain.cqimport.AiNoteMatcher
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.NewBoard
import com.questionbank.app.domain.cqimport.PreviewCounts
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.question.SavedGroup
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
    onEditQuestion: (Int) -> Unit = {},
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

    // Step 7ক: the instruction + sample JSON for another AI. The button is in the header so it is there in every state, also when the
    // folder is empty or has no JSON yet (which is exactly when the person needs the file).
    var showAiDialog by remember { mutableStateOf(false) }
    if (showAiDialog) AiInstructionDialog(hasAccess = hasAccess, onClose = { showAiDialog = false })

    val pageState = state
    Scaffold(
        topBar = {
            AppHeader(
                title = "ফোল্ডার থেকে প্রশ্ন",
                onBack = onBack,
                actions = {
                    TextButton(onClick = { showAiDialog = true }) { Text("এআই নির্দেশ", fontSize = 12.sp, color = Color.White) }
                },
            )
        },
        bottomBar = { if (hasAccess && pageState is ImportPageState.Ready) AddBar(pageState, onAdd = viewModel::addAll) },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding)) {
            when {
                !hasAccess -> PermissionNeeded { ImportStorageAccess.openSettings(context) }
                else -> when (val s = state) {
                    ImportPageState.Idle, ImportPageState.Loading ->
                        CircularProgressIndicator(Modifier.align(Alignment.Center))
                    is ImportPageState.Problem -> ProblemBody(s.message, onRetry = viewModel::refresh)
                    is ImportPageState.Choose -> ChooseBody(s.names, onPick = viewModel::choose)
                    is ImportPageState.Ready -> ReadyBody(
                        s, imagePipeline, onOtherFile = viewModel::chooseAgain,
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

private data class ImportFormulaCandidate(val field: String, val latex: String, val displayMode: Boolean)

private fun importFormulaCandidates(group: SavedGroup): List<ImportFormulaCandidate> {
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
            .map { ImportFormulaCandidate(field, it.content, it.block) }
    }.distinctBy { Triple(it.field, it.latex, it.displayMode) }
}

@Composable
private fun ReadyBody(
    state: ImportPageState.Ready,
    imagePipeline: ImagePipeline,
    onOtherFile: () -> Unit,
    onAddBoard: (String) -> Unit,
    onMapBoard: (String, String) -> Unit,
    onDropBoard: (String) -> Unit,
    onUndoBoard: (String) -> Unit,
    onRemoveQuestion: (Int) -> Unit,
    onRestoreQuestion: (Int) -> Unit,
    onEditQuestion: (Int) -> Unit,
    onRevertEdit: (Int) -> Unit,
    onDismissResult: () -> Unit,
) {
    // Running number over the cards, so a question without a stimulus (one card per block) still counts every card.
    val firstNumber = remember(state.items) {
        var next = 1
        state.items.map { item -> next.also { next += item.cards.size.coerceAtLeast(1) } }
    }
    val context = LocalContext.current
    val density = LocalDensity.current
    val formulaColor = MaterialTheme.colorScheme.onSurface.toArgb()
    var formulaWarnings by remember(state.items) { mutableStateOf<Map<Int, List<String>>>(emptyMap()) }
    LaunchedEffect(state.items, density.density, density.fontScale, formulaColor) {
        val byQuestion = linkedMapOf<Int, List<String>>()
        val fontDp = formulaFontSizeDp(16f, density.fontScale)
        for (item in state.items) {
            val candidates = item.cards.flatMap(::importFormulaCandidates)
            val warnings = mutableListOf<String>()
            for (candidate in candidates) {
                val key = formulaCacheKey(candidate.latex, fontDp, candidate.displayMode, formulaColor, density.density, density.fontScale)
                val rendered = FormulaBitmapRenderer.render(context, candidate.latex, fontDp, candidate.displayMode, formulaColor, key)
                if (rendered == null) {
                    val formula = candidate.latex.replace('\n', ' ').take(140)
                    warnings += "প্রশ্ন ${item.draft.source.index}, ${candidate.field}: RaTeX 0.1.15 সূত্রটি আঁকতে পারেনি [$formula]"
                }
            }
            if (warnings.isNotEmpty()) byQuestion[item.draft.source.index] = warnings.distinct()
        }
        formulaWarnings = byQuestion
        QbPerf.eventLazy("import_formula_validation") { "questions=${state.items.size} warnings=${byQuestion.values.sumOf { it.size }}" }
    }
    CompositionLocalProvider(LocalImportImageFiles provides state.imageFiles) {
        LazyColumn(
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 32.dp),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
            item(key = "summary") { SummaryBlock(state, onOtherFile, onDismissResult) }
            if (state.newBoards.isNotEmpty()) {
                item(key = "newBoards") { NewBoardsPanel(state, onAddBoard, onMapBoard, onDropBoard, onUndoBoard) }
            }
            if (state.removed.isNotEmpty()) {
                item(key = "removed") { RemovedPanel(state.removed, onRestoreQuestion) }
            }
            items(state.items.size, key = { state.items[it].draft.source.index }) { i ->
                PreviewItemBlock(
                    state.items[i], firstNumber[i], state, imagePipeline,
                    formulaWarnings[state.items[i].draft.source.index].orEmpty(),
                    onRemoveQuestion, onEditQuestion, onRevertEdit,
                )
            }
        }
    }
}

@Composable
private fun SummaryBlock(state: ImportPageState.Ready, onOtherFile: () -> Unit, onDismissResult: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(importSummaryLine(state.counts), fontWeight = FontWeight.SemiBold)
            Text("ফাইল: ${state.jsonName}", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
            val result = state.result
            if (result == null) {
                Text(
                    "নিচের \"যুক্ত করুন\" চাপলে ✓ চিহ্নিত প্রশ্নগুলো এই টপিকে যোগ হবে; ✖ চিহ্নিতগুলো এখানে থেকে যাবে।",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else {
                Text(importResultLine(result), fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary)
                importFailureLines(result).forEach { IssueLine(true, it) }
                TextButton(onClick = onDismissResult, contentPadding = PaddingValues(0.dp)) { Text("বার্তা বন্ধ করুন", fontSize = 12.sp) }
            }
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
private fun PreviewItemBlock(
    item: PreviewItem,
    firstNumber: Int,
    state: ImportPageState.Ready,
    imagePipeline: ImagePipeline,
    formulaWarnings: List<String>,
    onRemove: (Int) -> Unit,
    onEdit: (Int) -> Unit,
    onRevert: (Int) -> Unit,
) {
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
            // The AI's notes for this question only (the full list stays at the top of the page): red "i" to the left of "সম্পাদনা".
            val questionNotes = remember(item.draft.source.id, state.aiNotes) { AiNoteMatcher.notesFor(item.draft.source.id, state.aiNotes) }
            AiNoteInfoButton(questionNotes, size = 24)
            TextButton(onClick = { onEdit(item.draft.source.index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("সম্পাদনা", fontSize = 12.sp)
            }
            TextButton(onClick = { onRemove(item.draft.source.index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                Text("বাদ দিন", fontSize = 12.sp)
            }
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
        formulaWarnings.forEach { IssueLine(false, it) }
        state.duplicates[item.draft.source.index]?.let { IssueLine(false, it.message) }
        if (item.edited) {
            TextButton(onClick = { onRevert(item.draft.source.index) }, contentPadding = PaddingValues(0.dp)) {
                Text("মূল ফাইলের মতো করুন", fontSize = 12.sp)
            }
        }
    }
}

/** Step 7-2: the bottom bar. "যুক্ত করুন" is the one button that writes the questions; it is grey when nothing can be added or while a run goes. */
@Composable
private fun AddBar(state: ImportPageState.Ready, onAdd: () -> Unit) {
    val addable = state.items.count { it.canAdd }
    val progress = state.saving
    androidx.compose.material3.Surface(tonalElevation = 3.dp, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            if (progress != null) {
                val (done, total) = progress
                Text("সংরক্ষণ হচ্ছে… ${done.toBengali()}/${total.toBengali()}", fontSize = 12.sp)
                androidx.compose.material3.LinearProgressIndicator(
                    progress = { if (total == 0) 0f else done.toFloat() / total },
                    modifier = Modifier.fillMaxWidth(),
                )
            } else {
                Button(onClick = onAdd, enabled = addable > 0, modifier = Modifier.fillMaxWidth()) {
                    Text(if (addable > 0) "যুক্ত করুন (${addable.toBengali()}টি প্রশ্ন)" else "যুক্ত করার মতো প্রশ্ন নেই")
                }
            }
        }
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

/** Step 5ক of the plan 2026-11-29: "নতুন বোর্ড (অ্যাপে নেই)": one row per written board that is not (or not clearly) in the catalog. */
@Composable
private fun NewBoardsPanel(
    state: ImportPageState.Ready,
    onAdd: (String) -> Unit,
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
            Text("নতুন বোর্ড (অ্যাপে নেই)", fontWeight = FontWeight.SemiBold)
            Text(
                "প্রতিটি বোর্ডের জন্য একটি সিদ্ধান্ত দিন। সিদ্ধান্ত না দিলে সেই বোর্ডের প্রশ্ন যুক্ত হবে না। শুধু \"যোগ করুন\" চাপলে বোর্ড তালিকায় যোগ হয়।",
                fontSize = 12.sp,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            state.boardMessage?.let { IssueLine(true, it) }
            state.newBoards.forEach { nb -> NewBoardRow(nb, state, onAdd, onMap, onDrop, onUndo) }
        }
    }
}

@Composable
private fun NewBoardRow(
    nb: NewBoard,
    state: ImportPageState.Ready,
    onAdd: (String) -> Unit,
    onMap: (String, String) -> Unit,
    onDrop: (String) -> Unit,
    onUndo: (String) -> Unit,
) {
    val decision = state.decisions[nb.key]
    var menuOpen by remember(nb.key) { mutableStateOf(false) }
    // Candidates for "মেলান": the boards that fit more than one way, the archived ones that fit, then near names. Archived ones are marked.
    val candidates = remember(nb.key, state.boards) {
        (nb.ambiguousCodes + nb.archivedCodes).mapNotNull { code -> state.boards.firstOrNull { it.code == code } } +
            CqImportBoards.suggestions(nb.name, state.boards, limit = 5)
    }.distinctBy { it.code }.ifEmpty { state.boards.filter { !it.isArchived } } // nothing close: offer every active board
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
            BoardDecision.Drop -> {
                Text("✓ বাদ দেওয়া হয়েছে (প্রশ্ন যুক্ত হবে, এই বোর্ড ট্যাগ ছাড়া)", fontSize = 12.sp)
                TextButton(onClick = { onUndo(nb.key) }, contentPadding = PaddingValues(0.dp)) { Text("বদলান", fontSize = 12.sp) }
            }
            null -> Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
                if (nb.ambiguousCodes.isEmpty() && nb.archivedCodes.isEmpty()) {
                    Button(onClick = { onAdd(nb.name) }) { Text("যোগ করুন") }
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

/** Step 6 of the plan 2026-11-29 (6.6): the questions the person left out; each one can be brought back. */
@Composable
private fun RemovedPanel(removed: List<RemovedItem>, onRestore: (Int) -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(12.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant),
    ) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text("বাদ দেওয়া প্রশ্ন (${removed.size.toBengali()}টি) — এগুলো যুক্ত হবে না", fontWeight = FontWeight.SemiBold, fontSize = 13.sp)
            removed.forEach { r ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(r.name, fontSize = 12.sp, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onRestore(r.index) }, contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)) {
                        Text("ফিরিয়ে আনুন", fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

/**
 * Step 7ক of the plan 2026-11-30 (12.1): \"এআই-এর জন্য নির্দেশ ও নমুনা JSON\". Three ways to hand the shipped file to another AI: save it into the
 * import folder, copy the text, or share the text. Nothing here touches the database or the questions on the page.
 */
@Composable
private fun AiInstructionDialog(hasAccess: Boolean, onClose: () -> Unit) {
    val context = LocalContext.current
    val text = remember { AiInstructionAccess.loadText(context) }
    var message by remember { mutableStateOf<Pair<Boolean, String>?>(null) }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text("এআই-এর জন্য নির্দেশ ও নমুনা JSON", fontSize = 16.sp) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    "প্রশ্নের ছবি বা পিডিএফ অন্য এআইকে দেওয়ার সময় সঙ্গে এই ফাইলটি দিন। এতে এআই-এর জন্য নিয়ম ও একটি নমুনা আছে; এআই ঠিক এই গঠনে JSON বানাবে এবং কোন ছবি কী নামে রাখতে হবে তার তালিকাও দেবে।",
                    fontSize = 13.sp,
                )
                Text(
                    "ফাইলটি ফোল্ডারে রাখলে এটি নিজেই একটি বৈধ JSON — তখন নমুনা প্রশ্ন তৈরি হবে (পরীক্ষার কাজে লাগে)। নিজের JSON-এর সঙ্গে এটি থাকলে ফাইল বাছার তালিকা আসবে।",
                    fontSize = 12.sp,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (text == null) {
                    IssueLine(true, "অ্যাপের ভেতরের ফাইলটি পড়া যায়নি।")
                } else {
                    Button(
                        onClick = {
                            val r = AiInstructionFile.saveTo(CqImportFolder.defaultFolder(), text)
                            message = AiInstructionFile.isOk(r) to AiInstructionFile.message(r)
                        },
                        enabled = hasAccess,
                        modifier = Modifier.fillMaxWidth(),
                    ) { Text("\"00. Create QA\" ফোল্ডারে সংরক্ষণ") }
                    if (!hasAccess) {
                        Text("সংরক্ষণ করতে \"সব ফাইলের অনুমতি\" লাগবে।", fontSize = 12.sp, color = MaterialTheme.colorScheme.error)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        OutlinedButton(
                            onClick = {
                                message = if (AiInstructionAccess.copy(context, text)) true to "কপি করা হয়েছে।" else false to "কপি করা যায়নি।"
                            },
                            modifier = Modifier.weight(1f),
                        ) { Text("কপি করুন") }
                        OutlinedButton(
                            onClick = { if (!AiInstructionAccess.share(context, text)) message = false to "শেয়ার করা যায়নি।" },
                            modifier = Modifier.weight(1f),
                        ) { Text("শেয়ার করুন") }
                    }
                }
                message?.let { (ok, msg) -> IssueLine(!ok, msg) }
            }
        },
        confirmButton = { TextButton(onClick = onClose) { Text("বন্ধ করুন") } },
    )
}
