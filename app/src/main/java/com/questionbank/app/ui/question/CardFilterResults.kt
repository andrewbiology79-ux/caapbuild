package com.questionbank.app.ui.question

import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.search.FilterCard
import com.questionbank.app.domain.paper.SelectedQuestionRef
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.cq.CqCategory
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope

/** The result area of the Filter tab: loading, error, empty, or the question cards of both scopes. */
@Composable
internal fun CardFilterResults(
    viewModel: CardFilterViewModel,
    boards: List<BoardItem>,
    typeCategories: List<CqCategory>,
    chapterCategories: List<CqCategory>,
    imagePipeline: ImagePipeline?,
    onDetail: (FilterResultItem) -> Unit,
    onEdit: (FilterResultItem) -> Unit,
    modifier: Modifier = Modifier,
    selected: Set<SelectedQuestionRef> = emptySet(),
    onToggleSelected: ((SelectedQuestionRef) -> Unit)? = null,
    onSetRating: ((FilterCard, Int) -> Unit)? = null,
    onDuplicate: ((FilterResultItem) -> Unit)? = null,
    onDelete: ((FilterResultItem) -> Unit)? = null,
    clipMenu: ((FilterResultItem) -> CardClipMenu)? = null,
) {
    val state = viewModel.state
    val listState = rememberLazyListState()
    var shownGeneration by rememberSaveable { mutableStateOf(viewModel.generation) }
    LaunchedEffect(viewModel.generation) {
        if (shownGeneration != viewModel.generation) {
            listState.scrollToItem(0)
            shownGeneration = viewModel.generation
        }
    }
    Column(modifier) {
        if (state.loading && state.items.isNotEmpty()) LinearProgressIndicator(Modifier.fillMaxWidth())
        when {
            state.failed -> Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                Text("ফলাফল আনা যায়নি।", color = MaterialTheme.colorScheme.error)
                TextButton(onClick = viewModel::retry) { Text("আবার চেষ্টা করুন") }
            }
            state.items.isEmpty() && state.loading -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
            state.items.isEmpty() -> Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text("কোনো প্রশ্ন পাওয়া যায়নি।", color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> LazyColumn(
                state = listState,
                modifier = Modifier.fillMaxSize().testTag("filter_results"),
                contentPadding = PaddingValues(start = 14.dp, end = 14.dp, top = 4.dp, bottom = 96.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                itemsIndexed(
                    state.items,
                    key = { _, item -> "${item.card.scope}:${item.card.groupKey}" },
                    contentType = { _, _ -> "question-card" },
                ) { index, item ->
                    val type = item.card.scope == FilterScope.TYPE_CQ
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(
                            listOfNotNull(
                                if (type) "Type Wise" else "Chapter Wise",
                                item.card.subjectName,
                                item.card.chapterName,
                                item.card.containerName.takeIf { type },
                            ).joinToString(" › "),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        androidx.compose.runtime.CompositionLocalProvider(
                            LocalCardClipMenu provides clipMenu?.let { build -> { _: SavedGroup -> build(item) } },
                        ) {
                            QuestionCard(
                                number = index + 1,
                                onSetRating = onSetRating?.let { set -> { rating: Int -> set(item.card, rating) } },
                                selected = item.card.selectionRef() in selected,
                                onToggleSelected = onToggleSelected?.let { toggle -> { _: Boolean -> toggle(item.card.selectionRef()) } },
                                group = item.group,
                                boards = boards,
                                categories = if (type) typeCategories else chapterCategories,
                                imagePipeline = imagePipeline,
                                imageScope = if (type) ImageScope.TYPE_CQ else ImageScope.CHAPTER_CQ,
                                onSetStimulusCategories = { ids, result -> viewModel.setCategories(item, ids, result) },
                                onDetail = { onDetail(item) },
                                onEdit = { onEdit(item) },
                                onCopy = onDuplicate?.let { action -> { action(item) } },
                                onDelete = onDelete?.let { action -> { action(item) } },
                            )
                        }
                    }
                }
                if (state.hasMore) item(key = "load-more", contentType = "load-more") {
                    TextButton(onClick = viewModel::loadMore, enabled = !state.loading, modifier = Modifier.fillMaxWidth()) {
                        Text("আরও দেখুন")
                    }
                }
            }
        }
    }
}
