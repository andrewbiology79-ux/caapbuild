package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.ui.concept.ConceptButton

/**
 * The row under the breadcrumb (P3): the topic / chapter concept button, a divider, the CQ / MCQ / ক / খ buttons and
 * "selected/total". The buttons take the middle and scroll sideways if they do not fit; the numbers stay at the right.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun ListCountRow(
    kind: ListKind,
    onKind: (ListKind) -> Unit,
    countText: String,
    countMeaning: String,
    badge: ConceptBadge?,
    onConcept: (() -> Unit)?,
) {
    var meaningShown by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 36.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (onConcept != null) {
            ConceptButton(badge, onConcept, Modifier.testTag("container_concept"))
            Box(Modifier.width(1.dp).height(20.dp).background(MaterialTheme.colorScheme.outlineVariant))
        }
        Row(
            modifier = Modifier.weight(1f).horizontalScroll(rememberScrollState()),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            ListKind.entries.forEach { item ->
                val chosen = item == kind
                Box(
                    modifier = Modifier
                        .heightIn(min = 30.dp)
                        .clip(RoundedCornerShape(8.dp))
                        .background(if (chosen) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant)
                        .selectable(selected = chosen, role = Role.Tab) { onKind(item) }
                        .testTag("list_kind_${item.name}")
                        .padding(horizontal = 11.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        item.label,
                        fontSize = 13.sp,
                        maxLines = 1,
                        color = if (chosen) MaterialTheme.colorScheme.onPrimary else MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
        Box {
            Text(
                countText,
                fontSize = 12.sp,
                maxLines = 1,
                modifier = Modifier
                    .testTag("list_count_text")
                    .combinedClickable(onClick = {}, onLongClickLabel = "পুরো অর্থ দেখাও", onLongClick = { meaningShown = true })
                    .padding(vertical = 8.dp),
            )
            DropdownMenu(expanded = meaningShown, onDismissRequest = { meaningShown = false }) {
                Text(countMeaning, fontSize = 13.sp, modifier = Modifier.padding(horizontal = 12.dp))
            }
        }
    }
}
