package com.questionbank.app.ui.concept

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.unit.dp
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.format.toBengali
import kotlinx.coroutines.launch

/** "কনসেপ্ট ক্যাটাগরি" of one scope; [scopeName] is shown in the header so the two lists are not mixed up. */
@Composable
fun ConceptCategoryManageScreen(viewModel: ConceptCategoryManageViewModel, scopeName: String, onBack: () -> Unit) {
    var adding by remember { mutableStateOf(false) }
    var editing by remember { mutableStateOf<ConceptCategory?>(null) }
    var deleting by remember { mutableStateOf<Pair<ConceptCategory, Int>?>(null) }
    val scope = rememberCoroutineScope()
    val active = viewModel.categories.filterNot { it.archived }
    val archived = viewModel.categories.filter { it.archived }
    val askDelete: (ConceptCategory) -> Unit = { category ->
        scope.launch { deleting = category to viewModel.conceptCount(category.id) }
    }

    Scaffold(topBar = { AppHeader(title = "কনসেপ্ট ক্যাটাগরি — $scopeName", onBack = onBack) }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding),
            contentPadding = PaddingValues(16.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item {
                Button(onClick = { adding = true }, modifier = Modifier.testTag("concept_manage_add")) { Text("＋ নতুন ক্যাটাগরি") }
                viewModel.error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                if (viewModel.categories.isEmpty()) Text("এখনো কোনো ক্যাটাগরি নেই।", modifier = Modifier.padding(top = 12.dp))
            }
            items(active, key = { it.id }) { category ->
                Column {
                    CategoryChip(category)
                    Row {
                        TextButton({ viewModel.move(category.id, -1) }, enabled = category != active.first(), modifier = Modifier.testTag("concept_up_${category.id}")) { Text("ওপরে") }
                        TextButton({ viewModel.move(category.id, 1) }, enabled = category != active.last()) { Text("নিচে") }
                    }
                    Row {
                        TextButton({ editing = category }, modifier = Modifier.testTag("concept_edit_${category.id}")) { Text("বদলান") }
                        TextButton({ viewModel.setArchived(category.id, true) }, modifier = Modifier.testTag("concept_archive_${category.id}")) { Text("আর্কাইভ") }
                        TextButton({ askDelete(category) }, modifier = Modifier.testTag("concept_delete_${category.id}")) { Text("মুছুন") }
                    }
                    HorizontalDivider()
                }
            }
            if (archived.isNotEmpty()) {
                item { Text("আর্কাইভ", style = MaterialTheme.typography.titleSmall, modifier = Modifier.padding(top = 12.dp)) }
                items(archived, key = { it.id }) { category ->
                    Column {
                        CategoryChip(category)
                        Row {
                            TextButton({ viewModel.setArchived(category.id, false) }, modifier = Modifier.testTag("concept_restore_${category.id}")) { Text("ফেরান") }
                            TextButton({ askDelete(category) }) { Text("মুছুন") }
                        }
                        HorizontalDivider()
                    }
                }
            }
        }
    }

    if (adding) {
        ConceptCategoryDialog("নতুন কনসেপ্ট ক্যাটাগরি", "যোগ করুন", submit = viewModel::add, onClose = { adding = false })
    }
    editing?.let { category ->
        ConceptCategoryDialog(
            "ক্যাটাগরি বদলান", "সংরক্ষণ",
            initialName = category.name,
            initialColor = ConceptPalette.colors.indexOfFirst { it.equals(category.color, ignoreCase = true) }.coerceAtLeast(0),
            submit = { name, color -> viewModel.edit(category.id, name, color) },
            onClose = { editing = null },
        )
    }
    deleting?.let { (category, count) ->
        AlertDialog(
            onDismissRequest = { deleting = null },
            title = { Text("\"${category.name}\" মুছবেন?") },
            text = { Text("${count.toBengali()}টি কনসেপ্ট এই ক্যাটাগরিতে আছে। কনসেপ্টগুলো মুছবে না, ক্যাটাগরিহীন (ধূসর) হবে।") },
            confirmButton = {
                TextButton({ viewModel.delete(category.id); deleting = null }, modifier = Modifier.testTag("concept_delete_confirm")) { Text("মুছুন") }
            },
            dismissButton = { TextButton({ deleting = null }) { Text("বাতিল") } },
        )
    }
}
