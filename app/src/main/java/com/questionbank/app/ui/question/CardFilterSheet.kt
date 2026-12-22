package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.search.CardFilter

/** Sheet order: positions in [filterSections]. The question category stays a dropdown only. */
private val SHEET_ORDER = listOf(0, 9, 1, 2, 3, 8, 6, 10, 4, 5, 11, 12, 13, 14)

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun FilterSheetContent(
    sections: List<FilterSection>,
    resultText: String,
    canShow: Boolean,
    onChange: (CardFilter) -> Unit,
    onClearAll: () -> Unit,
    onDismiss: () -> Unit,
) {
    Column(Modifier.fillMaxWidth()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("ফিল্টার", Modifier.weight(1f), style = MaterialTheme.typography.titleMedium)
            TextButton(onClick = onClearAll) { Text("সব মুছুন") }
            TextButton(onClick = onDismiss) { Text("বন্ধ করুন") }
        }
        HorizontalDivider()
        Column(
            Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()).padding(horizontal = 16.dp, vertical = 8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            SHEET_ORDER.forEachIndexed { position, index ->
                val section = sections[index]
                val title = filterDesignSheetSectionTitles[position]
                Column {
                    Text(title, style = MaterialTheme.typography.titleSmall)
                    if (section.choices.isEmpty()) Text("—")
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        section.choices.forEach { choice ->
                            FilterChip(
                                selected = choice.checked,
                                enabled = section.available,
                                // A second tap on a chosen single option clears it.
                                onClick = { onChange(if (!section.several && choice.checked) section.cleared else choice.next) },
                                label = { Text(choice.label) },
                                modifier = Modifier.testTag("sheet_${title}_${choice.label}"),
                            )
                        }
                    }
                }
            }
        }
        HorizontalDivider()
        Button(
            onClick = onDismiss,
            enabled = canShow,
            modifier = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 10.dp),
        ) { Text(resultText) }
    }
}
