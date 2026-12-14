package com.questionbank.app.ui.question

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.PreviewConcept
import com.questionbank.app.ui.concept.ConceptPartView
import com.questionbank.app.ui.format.toBengali

/**
 * The concept line under the cards of one question in the import preview (plan ফ৩). Closed it shows only the headings as plain
 * text, so no formula or picture is drawn; a tap opens the parts. [picture] draws a folder picture by its file name.
 * Read-only, and it never affects "যুক্ত করুন".
 */
@Composable
internal fun ImportConceptRow(concept: PreviewConcept, canAdd: Boolean, notSavedNote: String? = null, picture: @Composable (file: String) -> Unit) {
    when (concept) {
        PreviewConcept.None -> Text("কনসেপ্ট নেই", fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
        PreviewConcept.Dropped -> Text(
            if (canAdd) "কনসেপ্ট ছাড়া যোগ হবে" else "কনসেপ্ট বাদ",
            fontSize = 12.sp,
            fontWeight = FontWeight.SemiBold,
            color = Color(0xFFB26A00),
        )
        is PreviewConcept.Ready -> {
            var open by rememberSaveable { mutableStateOf(false) }
            val headings = concept.parts.filterIsInstance<ImportConceptPart.Heading>().joinToString(" · ") { it.text }
            Surface(
                color = MaterialTheme.colorScheme.surfaceVariant,
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.fillMaxWidth(),
            ) {
                Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Column(Modifier.fillMaxWidth().testTag("import-concept-toggle").clickable { open = !open }) {
                        Text(
                            "${if (open) "▾" else "▸"} কনসেপ্ট (${concept.parts.size.toBengali()}টি অংশ)",
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                        )
                        if (headings.isNotEmpty()) Text(headings, fontSize = 12.sp)
                        // Only where the concept cannot be stored yet (Chapter CQ until plan ফ৪-খ).
                        if (notSavedNote != null) Text(notSavedNote, fontSize = 11.sp, color = Color(0xFFB26A00))
                    }
                    if (open) {
                        Column(Modifier.fillMaxWidth().testTag("import-concept-body"), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            concept.parts.forEach { part ->
                                when (part) {
                                    is ImportConceptPart.Heading -> ConceptText(ConceptPart(ConceptPartKind.HEADING, text = part.text))
                                    is ImportConceptPart.Text -> ConceptText(ConceptPart(ConceptPartKind.TEXT, text = part.value))
                                    is ImportConceptPart.Image -> picture(part.file)
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ConceptText(part: ConceptPart) {
    ConceptPartView(
        part,
        bodyColor = MaterialTheme.colorScheme.onSurface,
        headingColor = MaterialTheme.colorScheme.primary,
        modifier = Modifier,
        images = null,
    )
}
