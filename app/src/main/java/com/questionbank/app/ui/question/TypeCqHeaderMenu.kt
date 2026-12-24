package com.questionbank.app.ui.question

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.sp
import com.questionbank.app.ui.components.IconMenuItem
import com.questionbank.app.ui.components.MenuIcons
import com.questionbank.app.ui.components.NotYetMenuItem
import com.questionbank.app.ui.format.toBengali

/** The option texts of the header three-dot menu, in the order of the legacy app (ReviewFix10). Pure, so a JVM unit test can check them. */
fun typeCqHeaderMenuLabels(selectedCount: Int, allSelected: Boolean = false, pasteCount: Int = 0): List<String> {
    val n = selectedCount.toBengali()
    return listOf(
        "JSON পেস্ট করে প্রশ্ন যোগ",
        if (allSelected) "সব নির্বাচন বাতিল করুন" else "সব নির্বাচন করুন",
        "নির্বাচিত কপি করুন (${n}টি)",
        "নির্বাচিত কাট করুন (${n}টি)",
        if (pasteCount > 0) "পেস্ট করুন (${pasteCount.toBengali()}টি)" else "পেস্ট করুন",
        "নির্বাচিত ডিলিট করুন (${n}টি)",
        "ফোল্ডার থেকে প্রশ্ন তৈরি কর",
        "অ্যাপ থেকে ফোল্ডারে সিঙ্ক করুন",
        "সব কনসেপ্ট দেখুন",
        "নির্বাচিত ZIP করুন (${n}টি)",
    )
}

/** Icons of [typeCqHeaderMenuLabels], in the same order. */
fun typeCqHeaderMenuIcons(allSelected: Boolean = false): List<ImageVector> = listOf(
    MenuIcons.JsonAdd,
    if (allSelected) MenuIcons.Deselect else MenuIcons.SelectAll,
    MenuIcons.Copy,
    MenuIcons.Cut,
    MenuIcons.Paste,
    MenuIcons.Delete,
    MenuIcons.FolderAdd,
    MenuIcons.FolderSync,
    MenuIcons.Concept,
    MenuIcons.Zip,
)

/** Index of the "ফোল্ডার থেকে প্রশ্ন তৈরি কর" option in [typeCqHeaderMenuLabels] (plan 2026-11-29, step 1). */
const val CREATE_FROM_FOLDER_MENU_INDEX = 6

/** Index of "সব নির্বাচন করুন" in [typeCqHeaderMenuLabels]. */
const val SELECT_ALL_MENU_INDEX = 1

/** Index of "নির্বাচিত ডিলিট করুন" in [typeCqHeaderMenuLabels]. */
const val DELETE_SELECTED_MENU_INDEX = 5

/** Index of "সব কনসেপ্ট দেখুন" in [typeCqHeaderMenuLabels] (step C4-খ; added last so the older indexes stay). */
const val ALL_CONCEPTS_MENU_INDEX = 8

/** Index of "নির্বাচিত ZIP করুন" (JSON + pictures; added last so the older indexes stay). */
const val EXPORT_SELECTED_MENU_INDEX = 9

/** Indexes of "নির্বাচিত কপি করুন", "নির্বাচিত কাট করুন" and "পেস্ট করুন" in [typeCqHeaderMenuLabels]. */
const val COPY_MENU_INDEX = 2
const val CUT_MENU_INDEX = 3
const val PASTE_MENU_INDEX = 4

/**
 * Three-dot menu of the Type CQ list header (ReviewFix10, plan D1-D6). Every option is only listed for now: grey, disabled, no function,
 * except "সব নির্বাচন করুন", "নির্বাচিত ডিলিট করুন" and "ফোল্ডার থেকে প্রশ্ন তৈরি কর", which work as soon as [onCreateFromFolder] is given (plan 2026-11-29, step 1; the window itself
 * is built in the later steps). While it is null the option stays grey like the others.
 * [selectedCount] is the number of selected cards, shown in the options that will work on the selection.
 */
@Composable
fun TypeCqHeaderMenu(
    selectedCount: Int,
    onCreateFromFolder: (() -> Unit)? = null,
    /** "সব নির্বাচন করুন": selects every shown card (or clears them when all are already selected). Null = grey. */
    onSelectAll: (() -> Unit)? = null,
    /** True when every shown card is already selected (the option then reads "সব নির্বাচন বাতিল করুন"). */
    allSelected: Boolean = false,
    /** "নির্বাচিত ডিলিট করুন": asks to delete the selected cards of this list. Null (nothing selected here) = grey. */
    onDeleteSelected: (() -> Unit)? = null,
    /** "নির্বাচিত কপি করুন" / "নির্বাচিত কাট করুন": put the selected cards of this list on the clipboard. Null (nothing selected here) = grey. */
    onCopySelected: (() -> Unit)? = null,
    onCutSelected: (() -> Unit)? = null,
    /** "পেস্ট করুন": pastes the clipboard cards into this topic. Null (clipboard empty) = grey. [pasteCount] is shown in its label. */
    onPaste: (() -> Unit)? = null,
    pasteCount: Int = 0,
    /** "সব কনসেপ্ট দেখুন": opens the all-concepts page of this topic / chapter (step C4-খ). Null = grey. */
    onAllConcepts: (() -> Unit)? = null,
    /** "নির্বাচিত ZIP করুন": the selected cards as JSON + pictures into the Download folder. Null = grey. */
    onExportSelected: (() -> Unit)? = null,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        IconButton(onClick = { open = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            val icons = typeCqHeaderMenuIcons(allSelected)
            typeCqHeaderMenuLabels(selectedCount, allSelected, pasteCount).forEachIndexed { index, label ->
                val action: (() -> Unit)? = when (index) {
                    CREATE_FROM_FOLDER_MENU_INDEX -> onCreateFromFolder
                    SELECT_ALL_MENU_INDEX -> onSelectAll
                    DELETE_SELECTED_MENU_INDEX -> onDeleteSelected
                    COPY_MENU_INDEX -> onCopySelected
                    CUT_MENU_INDEX -> onCutSelected
                    PASTE_MENU_INDEX -> onPaste
                    ALL_CONCEPTS_MENU_INDEX -> onAllConcepts
                    EXPORT_SELECTED_MENU_INDEX -> onExportSelected
                    else -> null
                }
                if (action != null) {
                    val tint = if (index == DELETE_SELECTED_MENU_INDEX) MaterialTheme.colorScheme.error else Color.Unspecified
                    IconMenuItem(label, icons[index], tint) {
                        open = false
                        action()
                    }
                } else {
                    val reason = when (index) {
                        SELECT_ALL_MENU_INDEX -> "এখানে কোনো কার্ড নেই"
                        DELETE_SELECTED_MENU_INDEX, COPY_MENU_INDEX, CUT_MENU_INDEX -> "আগে এই তালিকার কার্ড নির্বাচন করুন"
                        EXPORT_SELECTED_MENU_INDEX -> "আগে কার্ড নির্বাচন করুন, বা চলতি ZIP শেষ হতে দিন"
                        PASTE_MENU_INDEX -> "আগে কার্ড কপি বা কাট করুন"
                        CREATE_FROM_FOLDER_MENU_INDEX, ALL_CONCEPTS_MENU_INDEX -> "এখানে ব্যবহার করা যায় না"
                        else -> null // no function yet
                    }
                    NotYetMenuItem(label, icons[index], reason)
                }
            }
        }
    }
}
