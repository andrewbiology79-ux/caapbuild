package com.questionbank.app.ui.question

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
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
data class ShortQuestion(val text: String, val boards: List<String>, val answers: List<ShortAnswer>)
/** questions[0] is the question; the rest are its "অথবা" questions. */
data class ShortCard(val id: String, val rating: Long?, val questions: List<ShortQuestion>)

class ShortCardSource(private val dao: () -> ShortCardDao, private val chapterScope: Boolean) {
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
                        q.text,
                        boardsOf[q.questionId].orEmpty().map { "${it.board} ${it.year.toInt().toBengali()}" },
                        answersOf[q.questionId].orEmpty().map { ShortAnswer(it.text, it.imageId) },
                    )
                })
            }
        }
    }
}

/** Temporary, in memory only (nothing is written): lets the card design be checked before P4-গ adds real questions. */
private fun sampleCard(mark: String) = ShortCard(
    "sample",
    2,
    listOf(
        ShortQuestion("নমুনা: ত্বরণ কাকে বলে?", listOf("ঢাকা ২০২৩"), listOf(ShortAnswer("সময়ের সাথে বেগ পরিবর্তনের হারকে ত্বরণ বলে। \$a = \\frac{v-u}{t}\$", null))),
        ShortQuestion("নমুনা: মন্দন কাকে বলে?", listOf("রাজশাহী ২০২২"), listOf(ShortAnswer("বেগ হ্রাসের হারকে মন্দন বলে।", null))),
    ).let { if (mark == "ক") it else it.map { q -> q.copy(text = q.text.replace("কাকে বলে?", "ব্যাখ্যা করো।")) } },
)

@Composable
fun ShortCardList(
    cards: List<ShortCard>,
    kind: ListKind,
    selected: Set<String>,
    onToggle: (String) -> Unit,
    imagePipeline: ImagePipeline,
    imageScope: ImageScope,
) {
    var sample by rememberSaveable { mutableStateOf(false) }
    val shown = if (cards.isEmpty() && sample) listOf(sampleCard(kind.label)) else cards
    LazyColumn(Modifier.fillMaxSize().padding(horizontal = 8.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        if (cards.isEmpty()) item {
            Column(Modifier.fillMaxWidth().padding(12.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("${kind.label} প্রশ্ন নেই। যোগ করার ব্যবস্থা এখনো চালু হয়নি।")
                OutlinedButton(onClick = { sample = !sample }) { Text(if (sample) "নমুনা লুকাও" else "নমুনা কার্ড দেখো") }
            }
        }
        itemsIndexed(shown, key = { _, c -> c.id }) { i, card ->
            ShortQuestionCard(i + 1, kind.label, card, card.id in selected, { onToggle(card.id) }, imagePipeline, imageScope)
        }
    }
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
) {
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
