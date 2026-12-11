package com.questionbank.app.ui.question

import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.cq.CqQuestionTypeOption
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.CardSort

/** The text of a sort option chip. Pure, so a JVM unit test can check it. */
fun cardSortLabel(sort: CardSort): String = when (sort) {
    CardSort.DEFAULT -> "ডিফল্ট ক্রম"
    CardSort.RATING_DESC -> "রেটিং বেশি আগে"
    CardSort.MARKS_DESC -> "মোট নম্বর বেশি আগে"
    CardSort.QUESTION_TYPE -> "প্রশ্নের ধরন"
}

/**
 * The filter panel of the Type CQ list (ReviewFix10, plan E2): a bottom sheet with the sort order, board, year, দাগের ক্যাটাগরি,
 * উদ্দীপকের ক্যাটাগরি, rating and question type, and a button that clears every FILTER (the sort order stays). Every change applies at
 * once; the filter works without the search box, and stays when the search is closed.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TypeCqFilterSheet(
    filter: BoardFilter,
    sort: CardSort,
    boards: List<BoardItem>,
    categories: List<CqCategory>,
    types: List<CqQuestionTypeOption>,
    onFilterChange: (BoardFilter) -> Unit,
    onSortChange: (CardSort) -> Unit,
    onClearFilter: () -> Unit,
    onDismiss: () -> Unit,
    showQuestionTypeSelector: Boolean = true,
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
    ) {
        Column(modifier = Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(bottom = 24.dp)) {
            Text(
                "ফিল্টার ও সাজান",
                style = MaterialTheme.typography.titleMedium,
                modifier = Modifier.padding(horizontal = 16.dp, vertical = 4.dp),
            )
            SheetLabel("সাজান")
            Row(
                modifier = Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(horizontal = 12.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                CardSort.entries.forEach { option ->
                    FilterChip(selected = sort == option, onClick = { onSortChange(option) }, label = { Text(cardSortLabel(option)) })
                }
            }
            SheetLabel("বোর্ড ও সাল")
            BoardFilterBar(filter = filter, boards = boards, onChange = onFilterChange, showClear = false)
            SheetLabel("ক্যাটাগরি, রেটিং ও ধরন")
            QuestionFilterBar(filter = filter, categories = categories, types = types, onChange = onFilterChange, showQuestionTypeSelector = showQuestionTypeSelector)
            Row(modifier = Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 8.dp), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onClearFilter, enabled = !filter.isEmpty) { Text("সব ফিল্টার মুছুন") }
            }
        }
    }
}

@Composable
private fun SheetLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 2.dp),
    )
}
