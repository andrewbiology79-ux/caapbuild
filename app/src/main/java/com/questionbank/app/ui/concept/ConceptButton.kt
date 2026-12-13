package com.questionbank.app.ui.concept

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptButtonState
import com.questionbank.app.domain.concept.ConceptView
import com.questionbank.app.ui.theme.LocalDarkTheme
import com.questionbank.app.ui.theme.QuestionCardPalette

/** An opaque colour from "0xRRGGBB". */
internal fun conceptColor(rgb: Int): Color = Color(0xFF000000L or (rgb.toLong() and 0xFFFFFFL))

/**
 * The "কনসেপ্ট" button in the bottom-right corner of a question card (plan §1.1).
 * No concept: grey. Concept with a category: the category colour. Concept without a (usable) category: grey with a small filled dot.
 * Light on purpose: it reads only the badge that the list already holds, never the concept itself.
 */
@Composable
fun ConceptButton(badge: ConceptBadge?, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val dark = LocalDarkTheme.current
    val state = ConceptView.buttonState(badge)
    val rgb = if (state == ConceptButtonState.COLORED) ConceptView.parseRgb(badge?.color) else null
    val background = when {
        rgb != null -> conceptColor(rgb)
        dark -> QuestionCardPalette.DarkDisabledSolution
        else -> QuestionCardPalette.LightDisabledSolution
    }
    val textColor = when {
        rgb != null -> if (ConceptView.useDarkTextOn(rgb)) Color(0xFF1B1F2A) else Color.White
        dark -> QuestionCardPalette.DarkMuted
        else -> QuestionCardPalette.LightMuted
    }
    val borderColor = if (rgb != null) background else if (dark) QuestionCardPalette.DarkSolutionBorder else QuestionCardPalette.LightSolutionBorder
    val shape = RoundedCornerShape(8.dp)
    val description = when (state) {
        ConceptButtonState.NONE -> "কনসেপ্ট (এখনো নেই)"
        ConceptButtonState.COLORED -> "কনসেপ্ট (আছে)"
        ConceptButtonState.UNCATEGORIZED -> "কনসেপ্ট (আছে, ক্যাটাগরি নেই)"
    }
    Box(
        modifier = modifier
            .height(28.dp)
            .clip(shape)
            .background(background, shape)
            .border(1.dp, borderColor, shape)
            .clickable(onClick = onClick)
            .semantics {
                role = Role.Button
                contentDescription = description
            }
            .padding(horizontal = 10.dp),
        contentAlignment = Alignment.Center,
    ) {
        Row(horizontalArrangement = Arrangement.spacedBy(5.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("কনসেপ্ট", color = textColor, fontSize = 12.sp, maxLines = 1)
            if (state == ConceptButtonState.UNCATEGORIZED) {
                // "there is a concept, but no category colour": a small filled dot
                Box(Modifier.size(7.dp).background(textColor, CircleShape))
            }
        }
    }
}
