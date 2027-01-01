package com.questionbank.app.ui.question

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
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CheckboxDefaults
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.questionbank.app.data.local.dao.ShortCardDao
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine

data class ShortAnswer(val text: String?, val imageId: String?)
data class ShortQuestion(val id: String, val text: String, val boards: List<String>, val answers: List<ShortAnswer>)
/** questions[0] is the question; the rest are its "অথবা" questions. */
data class ShortCard(val id: String, val rating: Long?, val questions: List<ShortQuestion>)

class ShortCardSource(private val dao: () -> ShortCardDao, private val chapterScope: Boolean) {
    suspend fun save(parentId: String, kind: ListKind, cardId: String?, rating: Long?, questions: List<Triple<String, String, String>>) =
        dao().saveCard(chapterScope, parentId, kind.name, cardId, rating, questions, System.currentTimeMillis())

    suspend fun delete(cardId: String) {
        if (chapterScope) dao().deleteChapterCard(cardId) else dao().deleteTypeCard(cardId)
    }

    fun cards(parentId: String, kind: ListKind): Flow<List<ShortCard>> {
        val d = dao()
        val k = kind.name
        return combine(
            if (chapterScope) d.chapterCards(parentId, k) else d.typeCards(parentId, k),
            if (chapterScope) d.chapterQuestions(parentId, k) else d.typeQuestions(parentId, k),
            if (chapterScope) d.chapterBoards(parentId, k) else d.typeBoards(parentId, k),
            if (chapterScope) d.chapterAnswers(parentId, k) else d.typeAnswers(parentId, k),
        ) { cards, questions, boards, answers ->
            val byCard = questions.groupBy { it.cardId }
            val boardsOf = boards.groupBy { it.questionId }
            val answersOf = answers.groupBy { it.questionId }
            cards.map { card ->
                ShortCard(card.cardId, card.rating, byCard[card.cardId].orEmpty().map { q ->
                    ShortQuestion(
                        q.questionId,
                        q.text,
                        boardsOf[q.questionId].orEmpty().map { "${it.board} ${it.year.toInt().toBengali()}" },
                        answersOf[q.questionId].orEmpty().map { ShortAnswer(it.text, it.imageId) },
                    )
                })
            }
        }
    }
}

@Composable
fun ShortCardList(
    cards: List<ShortCard>,
    kind: ListKind,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    imagePipeline: ImagePipeline,
    imageScope: ImageScope,
    source: ShortCardSource?,
    parentId: String?,
) {
    // null = closed, "" = new card, otherwise the id of the card being edited
    var editing by rememberSaveable(kind, parentId) { mutableStateOf<String?>(null) }
    var deleting by rememberSaveable(kind, parentId) { mutableStateOf<String?>(null) }
    var failed by rememberSaveable { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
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
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        item {
            Column(Modifier.fillMaxWidth().padding(4.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                if (cards.isEmpty()) Text("এখানে এখনো ${kind.label} প্রশ্ন নেই।")
                if (source != null && parentId != null) OutlinedButton(onClick = { failed = false; editing = "" }) { Text("+ ${kind.label} প্রশ্ন") }
            }
        }
        itemsIndexed(cards, key = { _, c -> c.id }) { i, card ->
            ShortQuestionCard(
                i + 1, kind.label, card, card.id in selected, { onToggle(card.id) }, imagePipeline, imageScope,
                onEdit = { failed = false; editing = card.id }, onDelete = { failed = false; deleting = card.id },
            )
        }
    }
    val target = editing
    if (target != null && source != null && parentId != null) {
        val card = cards.firstOrNull { it.id == target }
        // After a rotation the list may not have loaded yet: wait for the card, so its text is not replaced by empty fields.
        if (target.isEmpty() || card != null) ShortCardDialog(
            kind.label, card, failed, busy,
            onDismiss = { editing = null },
            onSave = { rating, questions -> write({ source.save(parentId, kind, card?.id, rating, questions) }) { editing = null } },
        )
    }
    deleting?.let { id ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("কার্ডটি মুছবেন?") },
            text = { Text(if (failed) "মোছা যায়নি। আবার চেষ্টা করুন।" else "প্রশ্ন, \"অথবা\" ও উত্তরসহ মুছে যাবে। ফেরানো যাবে না।") },
            confirmButton = { TextButton(enabled = !busy, onClick = { write({ source?.delete(id) }) { deleting = null } }) { Text("মুছুন") } },
            dismissButton = { TextButton(onClick = { deleting = null }) { Text("বাতিল") } },
        )
    }
}

@Composable
private fun ShortCardDialog(
    mark: String,
    card: ShortCard?,
    failed: Boolean,
    busy: Boolean,
    onDismiss: () -> Unit,
    onSave: (Long?, List<Triple<String, String, String>>) -> Unit,
) {
    val first = card?.questions?.getOrNull(0)
    val second = card?.questions?.getOrNull(1)
    fun answerOf(q: ShortQuestion?) = q?.answers.orEmpty().mapNotNull { it.text }.joinToString("\n")
    var question by rememberSaveable { mutableStateOf(first?.text.orEmpty()) }
    var answer by rememberSaveable { mutableStateOf(answerOf(first)) }
    var orQuestion by rememberSaveable { mutableStateOf(second?.text.orEmpty()) }
    var orAnswer by rememberSaveable { mutableStateOf(answerOf(second)) }
    var rating by rememberSaveable { mutableStateOf(card?.rating?.toInt() ?: 0) }
    AlertDialog(
        onDismissRequest = {},
        title = { Text(if (card == null) "নতুন $mark প্রশ্ন" else "$mark প্রশ্ন সম্পাদনা") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(question, { question = it }, Modifier.fillMaxWidth(), label = { Text("প্রশ্ন") })
                OutlinedTextField(answer, { answer = it }, Modifier.fillMaxWidth(), label = { Text("উত্তর") })
                OutlinedTextField(orQuestion, { orQuestion = it }, Modifier.fillMaxWidth(), label = { Text("অথবা প্রশ্ন (ঐচ্ছিক)") })
                if (orQuestion.isNotBlank()) {
                    OutlinedTextField(orAnswer, { orAnswer = it }, Modifier.fillMaxWidth(), label = { Text("অথবার উত্তর") })
                }
                TextButton(onClick = { rating = (rating + 1) % 6 }) {
                    Text(if (rating == 0) "Rating: নেই" else "Rating: ${rating.toBengali()}★")
                }
                if (failed) Text("সংরক্ষণ করা যায়নি। আবার চেষ্টা করুন।", color = MaterialTheme.colorScheme.error)
            }
        },
        confirmButton = {
            TextButton(
                enabled = !busy && question.isNotBlank(),
                onClick = {
                    val rows = mutableListOf(Triple(first?.id.orEmpty(), question.trim(), answer.trim()))
                    if (orQuestion.isNotBlank()) rows += Triple(second?.id.orEmpty(), orQuestion.trim(), orAnswer.trim())
                    // further "অথবা" questions (none can be made here yet) are kept as they are
                    if (orQuestion.isNotBlank()) card?.questions.orEmpty().drop(2).forEach { rows += Triple(it.id, it.text, answerOf(it)) }
                    onSave(rating.takeIf { it > 0 }?.toLong(), rows)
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
    checked: Boolean,
    onToggle: () -> Unit,
    imagePipeline: ImagePipeline,
    imageScope: ImageScope,
    onEdit: () -> Unit,
    onDelete: () -> Unit,
) {
    var menu by remember { mutableStateOf(false) }
    val dark = LocalDarkTheme.current
    val textColor = if (dark) QuestionCardPalette.DarkBoardText else QuestionCardPalette.LightBoardText
    val muted = if (dark) QuestionCardPalette.DarkMuted else QuestionCardPalette.LightMuted
    val panel = if (dark) QuestionCardPalette.DarkMetaRow else QuestionCardPalette.LightMetaRow
    Card(
        shape = RoundedCornerShape(16.dp),
        border = BorderStroke(1.5.dp, if (dark) QuestionCardPalette.DarkCardBorder else QuestionCardPalette.LightCardBorder),
    ) {
        Row(
            Modifier.fillMaxWidth().background(QuestionCardPalette.Ribbon).padding(start = 12.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text("প্রশ্ন ${number.toBengali()}", Modifier.weight(1f), color = Color.White)
            card.rating?.let { Text("${it.toInt().toBengali()}★", color = Color.White) }
            Checkbox(checked, { onToggle() }, colors = CheckboxDefaults.colors(uncheckedColor = Color.White))
            Box {
                TextButton(onClick = { menu = true }) { Text("⋮", color = Color.White) }
                DropdownMenu(menu, { menu = false }) {
                    DropdownMenuItem(text = { Text("সম্পাদনা") }, onClick = { menu = false; onEdit() })
                    DropdownMenuItem(text = { Text("মুছুন") }, onClick = { menu = false; onDelete() })
                }
            }
        }
        card.questions.forEachIndexed { index, question ->
            var open by rememberSaveable(card.id, index) { mutableStateOf(false) }
            Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (index > 0) {
                    HorizontalDivider()
                    Text("অথবা", color = muted)
                }
                if (question.boards.isNotEmpty()) {
                    Text(question.boards.joinToString(" · "), color = muted, style = MaterialTheme.typography.labelSmall)
                }
                Row {
                    Text("$mark. ", color = textColor)
                    RichLatexText(question.text, Modifier.weight(1f), color = textColor)
                }
                if (question.answers.isNotEmpty()) {
                    OutlinedButton(onClick = { open = !open }) { Text(if (open) "উত্তর লুকাও" else "উত্তর দেখো") }
                    if (open) Column(Modifier.fillMaxWidth().background(panel, RoundedCornerShape(10.dp)).padding(10.dp)) {
                        question.answers.forEach { part ->
                            part.imageId?.let { MediaThumbnail(imagePipeline, it, imageScope) }
                            part.text?.let { RichLatexText(it, Modifier.fillMaxWidth(), color = textColor) }
                        }
                    }
                }
            }
        }
    }
}
