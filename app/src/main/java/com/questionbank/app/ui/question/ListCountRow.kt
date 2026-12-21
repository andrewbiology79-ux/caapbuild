package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.ui.concept.ConceptButton

/**
 * The row under the breadcrumb: "selected", the topic / chapter concept button, and the totals. The totals take the rest of
 * the width, so a long search text wraps instead of running into the button.
 */
@Composable
internal fun ListCountRow(
    selectedText: String,
    totalText: String,
    badge: ConceptBadge?,
    onConcept: (() -> Unit)?,
) {
    Row(
        modifier = Modifier.fillMaxWidth().heightIn(min = 30.dp).padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(selectedText, fontSize = 12.sp, modifier = Modifier.testTag("list_selected_text"))
        if (onConcept != null) ConceptButton(badge, onConcept, Modifier.testTag("container_concept"))
        Text(
            totalText,
            fontSize = 12.sp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.End,
            modifier = Modifier.weight(1f).testTag("list_total_text"),
        )
    }
}
