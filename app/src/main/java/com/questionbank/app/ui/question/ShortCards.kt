package com.questionbank.app.ui.question

import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Card
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.listSaver
import androidx.compose.runtime.saveable.rememberSaveable
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.cqimport.ShortCardPlan
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.conceptDraftImageIds
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.ui.concept.ConceptButton
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.CardDefaults
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.QuestionCardRules
import com.questionbank.app.ui.components.IconMenuItem
import com.questionbank.app.ui.components.MenuIcons
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.data.local.dao.ShortCardDao
import com.questionbank.app.data.repository.ShortCardClipboard
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import kotlinx.coroutines.flow.MutableStateFlow
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class ShortAnswer(val text: String?, val imageId: String?)
data class ShortQuestion(val id: String, val text: String, val boards: List<BoardTag>, val answers: List<ShortAnswer>)
/** questions[0] is the question; the rest are its "অথবা" questions. */
data class ShortCard(val id: String, val rating: Long?, val questions: List<ShortQuestion>, val categoryIds: List<String> = emptyList(), val concept: ConceptBadge? = null)

class ShortCardSource(private val dao: () -> ShortCardDao, private val chapterScope: Boolean, val clipboard: ShortCardClipboard = ShortCardClipboard()) {
    fun copy(cardId: String, kind: ListKind, cut: Boolean) = clipboard.put(ShortCardClipboard.Entry(chapterScope, kind.name, cardId, cut))

    /** Why [entry] cannot be pasted in the [kind] list of this scope, or null when it can. */
    fun pasteBlocked(entry: ShortCardClipboard.Entry?, kind: ListKind): String? = when {
        entry == null -> "আগে কার্ড কপি বা কাট করুন"
        entry.chapter != chapterScope || entry.kind != kind.name -> "অন্য ধরনের কার্ড এখানে পেস্ট হবে না"
        else -> null
    }

    /** Pastes the clipboard card; false when the card or the anchor is gone. A cut is spent, a copy can be pasted again. */
    suspend fun paste(parentId: String, kind: ListKind, anchorId: String?, after: Boolean): Boolean {
        val entry = clipboard.content.value?.takeIf { pasteBlocked(it, kind) == null } ?: return false
        val pasted = dao().pasteCard(chapterScope, entry.cardId, entry.cut, parentId, kind.name, anchorId, after, System.currentTimeMillis())
        if (pasted && entry.cut) clipboard.clear()
        return pasted
    }

    suspend fun save(parentId: String, kind: ListKind, cardId: String?, rating: Long?, questions: List<Triple<String, String, String>>, tags: List<List<BoardTag>>) =
        dao().saveCard(chapterScope, parentId, kind.name, cardId, rating, questions, System.currentTimeMillis(), tags)

    suspend fun import(parentId: String, cards: List<ShortCardPlan>) =
        dao().importCards(chapterScope, parentId, cards, System.currentTimeMillis())

    /** Changes only the rating; questions, answers and board tags are not rewritten. */
    suspend fun setRating(cardId: String, rating: Int) {
        val now = System.currentTimeMillis()
        if (chapterScope) dao().updateChapterCard(cardId, rating.toLong(), now) else dao().updateTypeCard(cardId, rating.toLong(), now)
    }

    /** One link at a time, so quick taps in the dropdown do not overwrite each other. */
    suspend fun setCategory(cardId: String, categoryId: String, on: Boolean) {
        val now = System.currentTimeMillis()
        if (chapterScope) {
            if (on) dao().addChapterCategory(cardId, categoryId, now) else dao().removeChapterCategory(cardId, categoryId)
        } else {
            if (on) dao().addTypeCategory(cardId, categoryId, now) else dao().removeTypeCategory(cardId, categoryId)
        }
    }

    /** Also removes the card's concept draft, then the pictures that nothing else uses. */
    suspend fun delete(cardId: String, imagePipeline: ImagePipeline, imageScope: ImageScope) {
        val scopeSpec = if (chapterScope) CqScopeSpec.CHAPTER else CqScopeSpec.TYPE
        val draftKey = scopeSpec.conceptDraftKey(QuestionGroupKey.ofShortCard(cardId))
        imagePipeline.runMutationWithImageCleanup(
            imageScope,
            {
                val stored = if (chapterScope) dao().chapterCardImageIds(cardId) else dao().typeCardImageIds(cardId)
                (stored + conceptDraftImageIds(listOfNotNull(dao().draftJson(draftKey)))).distinct()
            },
            { dao().deleteCardAndDraft(chapterScope, cardId, draftKey) },
        )
        clipboard.remove(cardId)
    }

    fun cards(parentId: String, kind: ListKind): Flow<List<ShortCard>> {
        val d = dao()
        val k = kind.name
        val rows = combine(
            if (chapterScope) d.chapterCards(parentId, k) else d.typeCards(parentId, k),
            if (chapterScope) d.chapterQuestions(parentId, k) else d.typeQuestions(parentId, k),
            if (chapterScope) d.chapterBoards(parentId, k) else d.typeBoards(parentId, k),
            if (chapterScope) d.chapterAnswers(parentId, k) else d.typeAnswers(parentId, k),
            if (chapterScope) d.chapterCategories(parentId, k) else d.typeCategories(parentId, k),
        ) { cards, questions, boards, answers, categories ->
            val categoriesOf = categories.groupBy({ it.cardId }, { it.categoryId })
            val byCard = questions.groupBy { it.cardId }
            val boardsOf = boards.groupBy { it.questionId }
            val answersOf = answers.groupBy { it.questionId }
            cards.map { card ->
                ShortCard(card.cardId, card.rating, byCard[card.cardId].orEmpty().map { q ->
                    ShortQuestion(
                        q.questionId,
                        q.text,
                        boardsOf[q.questionId].orEmpty().map { BoardTag(it.boardCode, it.year.toInt()) },
                        answersOf[q.questionId].orEmpty().map { ShortAnswer(it.text, it.imageId) },
                    )
                }, categoriesOf[card.cardId].orEmpty())
            }
        }
        return combine(rows, if (chapterScope) d.chapterConcepts(parentId, k) else d.typeConcepts(parentId, k)) { cards, concepts ->
            val conceptOf = concepts.associateBy { it.cardId }
            cards.map { card -> card.copy(concept = conceptOf[card.id]?.let { ConceptBadge(it.conceptId, it.categoryId, it.color) }) }
        }
    }
}

@Composable
fun ShortCardList(
    cards: List<ShortCard>,
    boards: List<BoardItem>,
    kind: ListKind,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    imagePipeline: ImagePipeline,
    imageScope: ImageScope,
    source: ShortCardSource?,
    parentId: String?,
    onAddBoard: suspend (String, String) -> AddBoardResult,
    categories: List<CqCategory>,
    onConcept: ((String) -> Unit)?,
    onMessage: (String) -> Unit,
) {
    // null = closed, "" = new card, otherwise the id of the card being edited
    var editing by rememberSaveable(kind, parentId) { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable(kind, parentId) { mutableStateOf<String?>(null) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var importing by rememberSaveable(kind, parentId) { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun write(block: suspend () -> Unit, done: () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        scope.launch {
            try {
                block()
                done()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                failed = true
            } finally {
                busy = false
            }
        }
    }
    val noClip = remember { MutableStateFlow<ShortCardClipboard.Entry?>(null) }
    val clip by (source?.clipboard?.content ?: noClip).collectAsStateWithLifecycle()
    val pasteBlocked = source?.pasteBlocked(clip, kind)
    fun paste(anchorId: String?, after: Boolean) {
        val from = source ?: return
        val parent = parentId ?: return
        var pasted = false
        write({ pasted = from.paste(parent, kind, anchorId, after) }) {
            onMessage(if (pasted) "কার্ড পেস্ট হয়েছে।" else "কার্ড পেস্ট করা যায়নি। আবার কপি বা কাট করে চেষ্টা করুন।")
        }
    }
    Box(Modifier.fillMaxSize()) {
    // The bottom space keeps the last card clear of the floating add button.
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), contentPadding = PaddingValues(bottom = 80.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (cards.isEmpty()) Text("এখানে এখনো ${kind.label} প্রশ্ন নেই।")
                if (failed && editing == null && deleting == null) Text("সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।", color = MaterialTheme.colorScheme.error)
                if (source != null && parentId != null) TextButton(enabled = !busy, onClick = { failed = false; importing = true }) { Text("JSON থেকে যোগ") }
                // Also the way into an empty list, which has no card menu to paste from.
                if (source != null && parentId != null && clip != null && pasteBlocked == null) TextButton(enabled = !busy, onClick = { paste(null, true) }) { Text("শেষে পেস্ট করুন") }
            }
        }
        itemsIndexed(cards, key = { _, c -> c.id }) { i, card ->
            ShortQuestionCard(
                i + 1, kind.label, card, boards, card.id in selected, { onToggle(card.id) }, imagePipeline, imageScope,
                onRating = source?.let { s -> { value: Int -> write({ s.setRating(card.id, value) }) {} } },
                categories = categories,
                onCategory = source?.let { s -> { categoryId: String ->
                    // Not through write(): that drops a tap while another save is running.
                    scope.launch {
                        failed = false
                        try {
                            s.setCategory(card.id, categoryId, categoryId !in card.categoryIds)
                        } catch (e: CancellationException) {
                            throw e
                        } catch (_: Exception) {
                            failed = true
                        }
                    }
                } },
                onConcept = onConcept?.let { open -> { open(card.id) } },
                isCut = clip?.let { it.cut && it.cardId == card.id } == true,
                onCopy = source?.let { s -> { cut: Boolean ->
                    s.copy(card.id, kind, cut)
                    onMessage(if (cut) "কার্ডটি কাট হয়েছে। যেখানে বসাতে চান সেখানে পেস্ট করুন।" else "কার্ডটি কপি হয়েছে। যেখানে বসাতে চান সেখানে পেস্ট করুন।")
                } },
                onCancelCut = { source?.clipboard?.remove(card.id) },
                pasteBlocked = if (clip?.cut == true && clip?.cardId == card.id) "কাট করা কার্ডের পাশে পেস্ট হয় না" else pasteBlocked,
                onPaste = { after -> paste(card.id, after) },
                onEdit = { failed = false; editing = card.id }, onDelete = { failed = false; deleting = card.id },
            )
        }
    }
    if (source != null && parentId != null) SmallFloatingActionButton(
        onClick = { failed = false; editing = "" },
        modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
        containerColor = MaterialTheme.colorScheme.primary,
        contentColor = MaterialTheme.colorScheme.onPrimary,
    ) { Text("+${kind.label}", fontSize = 14.sp) }
    }
    if (importing && source != null && parentId != null) ShortImportDialog(
        boards, onAddBoard, failed, busy,
        onDismiss = { importing = false },
        onImport = { plans ->
            write({ source.import(parentId, plans) }) {
                importing = false
                onMessage("${plans.size.toBengali()}টি কার্ড যোগ হয়েছে।")
            }
        },
    )
    val target = editing
    if (target != null && source != null && parentId != null) {
        val card = cards.firstOrNull { it.id == target }
        // After a rotation the list may not have loaded yet: wait for the card, so its text is not replaced by empty fields.
        if (target.isEmpty() || card != null) ShortCardDialog(
            kind.label, card, boards, onAddBoard, failed, busy,
            onDismiss = { editing = null },
            onSave = { rating, questions, tags -> write({ source.save(parentId, kind, card?.id, rating, questions, tags) }) { editing = null } },
        )
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("কার্ডটি মুছবেন?") },
            text = { Text(if (failed) "মোছা যায়নি। আবার চেষ্টা করুন।" else "প্রশ্ন, \"অথবা\" ও উত্তরসহ মুছে যাবে। ফেরানো যাবে না।") },
            confirmButton = { TextButton(enabled = !busy, onClick = { write({ source?.delete(id, imagePipeline, imageScope) }) { deleting = null } }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("বাতিল") } },
        )
    }
}

private data class ShortEntry(val id: String = "", val text: String = "", val answer: String = "", val boards: List<BoardTag> = emptyList())

// Four strings per entry (boards as "year|code" lines), so the dialog's text survives a screen rotation.
private val entriesSaver = listSaver<List<ShortEntry>, String>(
    save = { list -> list.flatMap { e -> listOf(e.id, e.text, e.answer, e.boards.joinToString("\n") { "${it.year}|${it.boardCode}" }) } },
    restore = { saved ->
        saved.chunked(4).map { (id, text, answer, boards) ->
            ShortEntry(id, text, answer, boards.lines().filter { it.isNotEmpty() }.map { BoardTag(it.substringAfter('|'), it.substringBefore('|').toInt()) })
        }
    },
)

@Composable
private fun ShortCardDialog(
    mark: String,
    card: ShortCard?,
    boards: List<BoardItem>,
    onAddBoard: suspend (String, String) -> AddBoardResult,
    failed: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long?, List<Triple<String, String, String>>, List<List<BoardTag>>) -> Unit,
) {
    fun answerOf(q: ShortQuestion) = q.answers.mapNotNull { it.text }.joinToString("\n")
    // entries[0] is the question; every later one is an "অথবা" question.
    var entries by rememberSaveable(stateSaver = entriesSaver) {
        mutableStateOf(card?.questions.orEmpty().map { ShortEntry(it.id, it.text, answerOf(it), it.boards) }.ifEmpty { listOf(ShortEntry()) })
    }
    var rating by rememberSaveable { mutableStateOf(card?.rating?.toInt() ?: 0) }
    fun change(index: Int, value: ShortEntry) {
        entries = entries.mapIndexed { i, old -> if (i == index) value else old }
    }
    FullPageDialog(
        onDismissRequest = {},
        title = { Text(if (card == null) "নতুন $mark প্রশ্ন" else "$mark প্রশ্ন সম্পাদনা") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                entries.forEachIndexed { index, entry ->
                    val isOr = index > 0
                    if (isOr) HorizontalDivider()
                    OutlinedTextField(entry.text, { change(index, entry.copy(text = it)) }, Modifier.fillMaxWidth(), label = { Text(if (isOr) "অথবা প্রশ্ন" else "প্রশ্ন") })
                    BoardTagsEditor(if (isOr) "অথবার বোর্ড" else "বোর্ড", entry.boards, boards, !busy, { change(index, entry.copy(boards = it)) }, onAddBoard)
                    OutlinedTextField(entry.answer, { change(index, entry.copy(answer = it)) }, Modifier.fillMaxWidth(), label = { Text(if (isOr) "অথবার উত্তর" else "উত্তর") })
                    if (isOr) TextButton(enabled = !busy, onClick = { entries = entries.filterIndexed { i, _ -> i != index } }) { Text("এই অথবা বাদ দিন") }
                }
                TextButton(enabled = !busy, onClick = { entries = entries + ShortEntry() }) { Text("+ অথবা প্রশ্ন") }
                TextButton(onClick = { rating = (rating + 1) % 6 }) {
                    Text(if (rating == 0) "Rating: ${QuestionCardRules.DEFAULT_RATING.toBengali()}★ (ডিফল্ট)" else "Rating: ${rating.toBengali()}★")
                }
                if (failed) Text("সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                // An "অথবা" with an answer or a board but no question would be dropped silently, so it blocks saving.
                enabled = !busy && entries.first().text.isNotBlank() && entries.none { it.text.isBlank() && (it.answer.isNotBlank() || it.boards.isNotEmpty()) },
                onClick = {
                    val kept = entries.filter { it.text.isNotBlank() }
                    onSave(rating.takeIf { it > 0 }?.toLong(), kept.map { Triple(it.id, it.text.trim(), it.answer.trim()) }, kept.map { it.boards })
                },
            ) { Text("সংরক্ষণ") }
        },
        dismissButton = { TextButton(enabled = !busy, onClick = onDismiss) { Text("বাতিল") } },
    )
}

@Composable
private fun ShortQuestionCard(
    number: Int,
    mark: String,
    card: ShortCard,
    boards: List<BoardItem>,
    checked: Boolean,
    onToggle: () -> Unit,
    imagePipeline: ImagePipeline,
    imageScope: ImageScope,
    onRating: ((Int) -> Unit)?,
    categories: List<CqCategory>,
    onCategory: ((String) -> Unit)?,
    onConcept: (() -> Unit)?,
    isCut: Boolean,
    onCopy: ((cut: Boolean) -> Unit)?,
    onCancelCut: () -> Unit,
    pasteBlocked: String?,
    onPaste: (after: Boolean) -> Unit,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val dark = LocalDarkTheme.current
    val textColor = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText
    val muted = if (dark) QuestionCardPalette.DarkMuted else QuestionCardPalette.LightMuted
    Card(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surface),
        elevation = CardDefaults.cardElevation(defaultElevation = 1.dp),
        border = BorderStroke(1.5.dp, if (dark) QuestionCardPalette.DarkCardBorder else QuestionCardPalette.LightCardBorder),
    ) {
        Row(
            Modifier.fillMaxWidth().height(36.dp).background(QuestionCardPalette.Ribbon).padding(start = 8.dp, end = 5.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("প্রশ্ন ${number.toBengali()}", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 12.sp, maxLines = 1)
            Spacer(Modifier.width(3.dp))
            CardSelectBox(checked, onToggle)
            Spacer(Modifier.width(5.dp))
            CardCategoryDropdown(
                categories = categories,
                selectedIds = card.categoryIds,
                enabled = onCategory != null,
                placeholder = "ক্যাটাগরি",
                modifier = Modifier.weight(1f),
                onToggle = { onCategory?.invoke(it) },
            )
            Spacer(Modifier.width(5.dp))
            CardRatingMenu(card.rating?.toInt() ?: QuestionCardRules.DEFAULT_RATING, onRating)
            Spacer(Modifier.width(5.dp))
            Box {
                CardMenuButton { menu = true }
                DropdownMenu(menu, { menu = false }) {
                    IconMenuItem("প্রশ্ন সম্পাদনা", MenuIcons.Edit) { menu = false; onEdit() }
                    if (onCopy != null) {
                        IconMenuItem("কপি", MenuIcons.Copy) { menu = false; onCopy(false) }
                        if (isCut) IconMenuItem("কাট বাতিল", MenuIcons.CancelCut) { menu = false; onCancelCut() }
                        else IconMenuItem("কাট", MenuIcons.Cut) { menu = false; onCopy(true) }
                    }
                    listOf(true, false).forEach { after ->
                        val label = if (after) "এর পরে পেস্ট" else "এর আগে পেস্ট"
                        val icon = if (after) MenuIcons.PasteAfter else MenuIcons.PasteBefore
                        if (pasteBlocked == null) IconMenuItem(label, icon) { menu = false; onPaste(after) }
                        else NotYetMenuItem(label, icon, pasteBlocked)
                    }
                    IconMenuItem("মুছুন", MenuIcons.Delete, MaterialTheme.colorScheme.error) { menu = false; onDelete() }
                }
            }
        }
        // As on a CQ card: the first question's board tags sit in the light row under the ribbon.
        val topTags = card.questions.firstOrNull()?.boards.orEmpty()
        if (topTags.isNotEmpty()) {
            TagChipRow(
                topTags, boards,
                Modifier.fillMaxWidth()
                    .background(if (dark) QuestionCardPalette.DarkPaperRow else QuestionCardPalette.LightPaperRow)
                    .padding(horizontal = 10.dp, vertical = 4.dp),
            )
        }
        Column(Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            card.questions.forEachIndexed { index, question ->
                var open by rememberSaveable(card.id, index) { mutableStateOf(false) }
                Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
                    if (index > 0) {
                        HorizontalDivider(color = if (dark) QuestionCardPalette.DarkQuestionDivider else QuestionCardPalette.LightQuestionDivider)
                        Row(Modifier.fillMaxWidth()) {
                            Text("অথবা", color = muted)
                            Spacer(Modifier.width(8.dp))
                            TagChipRow(question.boards, boards, Modifier.weight(1f))
                        }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text("$mark.", Modifier.widthIn(min = 14.dp), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.Bold, color = textColor)
                        RichLatexText(question.text, Modifier.weight(1f), color = textColor)
                    }
                    val hasAnswer = question.answers.isNotEmpty()
                    CardAnswerButton(open, hasAnswer, "উত্তর দেখো", "উত্তর লুকাও") { open = !open }
                    if (open && hasAnswer) Column(Modifier.cardAnswerPanel(dark), verticalArrangement = Arrangement.spacedBy(7.dp)) {
                        question.answers.forEach { part ->
                            part.imageId?.let { MediaThumbnail(imagePipeline, it, imageScope) }
                            part.text?.let { RichLatexText(it, Modifier.fillMaxWidth(), color = textColor) }
                        }
                    }
                }
            }
            // As on a CQ card: the concept button sits at the bottom right.
            if (onConcept != null) Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                ConceptButton(card.concept, onConcept)
            }
        }
    }
}
