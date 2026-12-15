package com.questionbank.app.ui.concept

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptJsonCategoryChoice
import com.questionbank.app.domain.concept.ConceptJsonCategoryMatch
import com.questionbank.app.domain.concept.ConceptJsonParser
import com.questionbank.app.domain.concept.ConceptJsonPasteRules

/**
 * "JSON পেস্ট করে কনসেপ্ট যোগ" (plan step C6-খ). Shows the example (a tap copies it), the paste box, what the paste says (counts,
 * category state, warnings) and the category question when the named category does not exist. It writes nothing itself: every
 * action goes to the window's ViewModel through the lambdas. The same dialog serves both scopes.
 */
@Composable
fun ConceptJsonPasteDialog(
    ui: ConceptJsonPasteUi,
    onTextChange: (String) -> Unit,
    onPasteFromClipboard: () -> Unit,
    onCopyExample: () -> Unit,
    onChoose: (ConceptJsonCategoryChoice) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    var copied by remember { mutableStateOf(false) }
    AlertDialog(
        onDismissRequest = { if (!ui.busy) onDismiss() },
        title = { Text("JSON পেস্ট করে কনসেপ্ট যোগ") },
        text = {
            Column(
                modifier = Modifier.heightIn(max = 480.dp).verticalScroll(rememberScrollState()).testTag("concept_json_dialog"),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                Text(
                    if (copied) "✓ উদাহরণ কপি হয়েছে" else "উদাহরণ (চাপলে কপি হবে):",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Surface(
                    shape = RoundedCornerShape(8.dp),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clickable(role = Role.Button, onClickLabel = "উদাহরণ কপি করুন") {
                            onCopyExample()
                            copied = true
                        }
                        .testTag("concept_json_example"),
                ) {
                    Text(
                        ConceptJsonParser.EXAMPLE,
                        modifier = Modifier.padding(8.dp),
                        fontFamily = FontFamily.Monospace,
                        fontSize = 11.sp,
                        lineHeight = 15.sp,
                    )
                }
                Text(
                    ConceptJsonPasteRules.PICTURE_HINT,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedTextField(
                    value = ui.text,
                    onValueChange = onTextChange,
                    enabled = !ui.busy,
                    minLines = 5,
                    maxLines = 8,
                    modifier = Modifier.fillMaxWidth().testTag("concept_json_input"),
                    placeholder = { Text("এখানে JSON পেস্ট করুন") },
                )
                Row {
                    TextButton(onClick = onPasteFromClipboard, enabled = !ui.busy, modifier = Modifier.testTag("concept_json_clipboard")) {
                        Text("ক্লিপবোর্ড থেকে পেস্ট")
                    }
                }
                ui.error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("concept_json_error")) }
                ui.draft?.let { draft ->
                    Text(
                        ConceptJsonPasteRules.countsLine(draft),
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.testTag("concept_json_counts"),
                    )
                    ConceptJsonPasteRules.categoryLine(ui.match)?.let {
                        Text(it, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.testTag("concept_json_category"))
                    }
                    val missing = ui.match as? ConceptJsonCategoryMatch.Missing
                    if (missing != null) {
                        for (choice in ConceptJsonPasteRules.choicesFor(missing)) {
                            ChoiceRow(
                                label = ConceptJsonPasteRules.choiceLabel(choice, missing.name),
                                selected = ui.choice == choice,
                                enabled = !ui.busy,
                                tag = if (choice == ConceptJsonCategoryChoice.CREATE) "concept_json_choice_create" else "concept_json_choice_without",
                                onClick = { onChoose(choice) },
                            )
                        }
                    }
                    draft.warnings.forEach {
                        Text("⚠ $it", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
                ui.problem?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("concept_json_problem")) }
            }
        },
        confirmButton = {
            TextButton(onClick = onConfirm, enabled = ui.canSubmit, modifier = Modifier.testTag("concept_json_confirm")) {
                Text(if (ui.busy) "যোগ হচ্ছে..." else "যোগ করুন")
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !ui.busy, modifier = Modifier.testTag("concept_json_cancel")) { Text("বাতিল") }
        },
    )
}

@Composable
private fun ChoiceRow(label: String, selected: Boolean, enabled: Boolean, tag: String, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onClick)
            .testTag(tag),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Text(label, modifier = Modifier.padding(start = 8.dp), style = MaterialTheme.typography.bodyMedium)
    }
}

/** Asked before a paste replaces the concept the card already has (the old pictures go with it). */
@Composable
fun ConceptJsonReplaceDialog(onConfirm: () -> Unit, onCancel: () -> Unit) {
    AlertDialog(
        onDismissRequest = onCancel,
        title = { Text(ConceptJsonPasteRules.REPLACE_TITLE) },
        text = { Text(ConceptJsonPasteRules.REPLACE_TEXT) },
        confirmButton = {
            TextButton(onClick = onConfirm, modifier = Modifier.testTag("concept_json_replace_confirm")) {
                Text("বদলান", color = MaterialTheme.colorScheme.error)
            }
        },
        dismissButton = {
            TextButton(onClick = onCancel, modifier = Modifier.testTag("concept_json_replace_cancel")) { Text("বাতিল") }
        },
    )
}
