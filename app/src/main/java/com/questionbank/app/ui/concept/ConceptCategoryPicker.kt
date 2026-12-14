package com.questionbank.app.ui.concept

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptView
import com.questionbank.app.ui.format.toBengali
import kotlinx.coroutines.launch

/**
 * The single-choice concept category picker of the editor (plan §1.4, §1.6). It knows concept categories only, never
 * question categories (§1.8). [categories] has no archived ones; [current] may be archived and is then still shown.
 * [create] returns null when the category was made (and chosen), otherwise the message to show.
 */
@Composable
internal fun EdConceptCategoryDropdown(
    categories: List<ConceptCategory>,
    current: ConceptCategory?,
    enabled: Boolean,
    onChoose: (String?) -> Unit,
    create: suspend (name: String, color: String) -> String?,
    /** Opens the management page; null hides the entry. */
    onManage: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    var adding by rememberSaveable { mutableStateOf(false) }
    Box {
        OutlinedButton(
            onClick = { open = true },
            enabled = enabled,
            modifier = Modifier.fillMaxWidth().testTag("concept_ed_category"),
        ) {
            if (current != null) CategoryChip(current) else Text("ক্যাটাগরি বাছুন (ঐচ্ছিক)")
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(
                text = { Text("ক্যাটাগরি ছাড়া") },
                onClick = { open = false; onChoose(null) },
                modifier = Modifier.testTag("concept_cat_none"),
            )
            categories.forEach { category ->
                DropdownMenuItem(
                    text = { CategoryChip(category) },
                    onClick = { open = false; onChoose(category.id) },
                    modifier = Modifier.testTag("concept_cat_${category.id}"),
                )
            }
            DropdownMenuItem(
                text = { Text("＋ নতুন ক্যাটাগরি") },
                onClick = { open = false; adding = true },
                modifier = Modifier.testTag("concept_cat_new"),
            )
            if (onManage != null) {
                DropdownMenuItem(
                    text = { Text("ক্যাটাগরি পরিচালনা") },
                    onClick = { open = false; onManage() },
                    modifier = Modifier.testTag("concept_cat_manage"),
                )
            }
        }
    }
    if (adding) ConceptCategoryDialog("নতুন কনসেপ্ট ক্যাটাগরি", "যোগ করুন", submit = create, onClose = { adding = false })
}

@Composable
internal fun ConceptCategoryDialog(
    title: String,
    confirm: String,
    initialName: String = "",
    initialColor: Int = 0,
    submit: suspend (String, String) -> String?,
    onClose: () -> Unit,
) {
    var name by rememberSaveable { mutableStateOf(initialName) }
    var colorIndex by rememberSaveable { mutableIntStateOf(initialColor) }
    var error by remember { mutableStateOf<String?>(null) }
    var working by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    AlertDialog(
        onDismissRequest = { if (!working) onClose() },
        title = { Text(title) },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it; error = null },
                    label = { Text("নাম") },
                    singleLine = true,
                    isError = error != null,
                    modifier = Modifier.fillMaxWidth().testTag("concept_cat_name"),
                )
                ConceptPalette.colors.withIndex().chunked(6).forEach { row ->
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        row.forEach { (index, hex) ->
                            val chosen = index == colorIndex
                            val rgb = ConceptView.parseRgb(hex)
                            Box(
                                Modifier.size(34.dp)
                                    .border(2.dp, if (chosen) MaterialTheme.colorScheme.onSurface else MaterialTheme.colorScheme.surface, CircleShape)
                                    .border(5.dp, MaterialTheme.colorScheme.surface, CircleShape)
                                    .background(if (rgb != null) conceptColor(rgb) else MaterialTheme.colorScheme.outline, CircleShape)
                                    .clickable { colorIndex = index }
                                    .semantics {
                                        contentDescription = "রং ${(index + 1).toBengali()}"
                                        selected = chosen
                                    }
                                    .testTag("concept_cat_color_$index"),
                            )
                        }
                    }
                }
                error?.let { Text(it, color = MaterialTheme.colorScheme.error, modifier = Modifier.testTag("concept_cat_error")) }
            }
        },
        confirmButton = {
            TextButton(
                enabled = !working && name.isNotBlank(),
                onClick = {
                    working = true
                    scope.launch {
                        error = submit(name, ConceptPalette.colors[colorIndex])
                        working = false
                        if (error == null) onClose()
                    }
                },
                modifier = Modifier.testTag("concept_cat_ok"),
            ) { Text(confirm) }
        },
        dismissButton = { TextButton(onClick = onClose, enabled = !working) { Text("বাতিল") } },
    )
}
