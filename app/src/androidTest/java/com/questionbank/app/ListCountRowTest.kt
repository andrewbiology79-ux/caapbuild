package com.questionbank.app

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.longClick
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.ui.question.ListCountRow
import com.questionbank.app.ui.question.ListKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Plan T4: the topic / chapter concept button in the count row, also on a narrow screen with a large font. */
@RunWith(AndroidJUnit4::class)
class ListCountRowTest {
    @get:Rule val composeRule = createComposeRule()

    @Test
    fun buttonFitsBetweenTheTextsAndFollowsTheBadge() {
        var badge by mutableStateOf<ConceptBadge?>(null)
        var clicks = 0
        composeRule.setContent {
            val density = LocalDensity.current
            CompositionLocalProvider(LocalDensity provides Density(density.density, 1.6f)) {
                Box(Modifier.width(320.dp)) {
                    ListCountRow(ListKind.CQ, {}, "১২৩/৪৫৬", "নির্বাচিত: ১২৩ · মোট: ৪৫৬", badge) { clicks++ }
                }
            }
        }
        composeRule.onNodeWithContentDescription("কনসেপ্ট (এখনো নেই)").assertIsDisplayed()
        composeRule.onNodeWithTag("container_concept").performClick()
        val button = composeRule.onNodeWithTag("container_concept").fetchSemanticsNode().boundsInRoot
        val tab = composeRule.onNodeWithTag("list_kind_CQ").fetchSemanticsNode().boundsInRoot
        val count = composeRule.onNodeWithTag("list_count_text").assertIsDisplayed().fetchSemanticsNode().boundsInRoot
        assertTrue(button.right <= tab.left)
        assertTrue(tab.left < count.left)
        composeRule.runOnIdle { badge = ConceptBadge("k", "cat", "#C62828") }
        composeRule.onNodeWithContentDescription("কনসেপ্ট (আছে)").assertIsDisplayed()
        assertEquals(1, clicks)
    }

    @Test
    fun tapChoosesAndLongPressExplains() {
        var chosen = ListKind.CQ
        composeRule.setContent { ListCountRow(chosen, { chosen = it }, "০/১১", "নির্বাচিত: ০ · মোট: ১১", null, null) }
        composeRule.onNodeWithTag("list_kind_KHA").performClick()
        assertEquals(ListKind.KHA, chosen)
        composeRule.onNodeWithTag("list_count_text").performTouchInput { longClick() }
        composeRule.onNodeWithText("নির্বাচিত: ০ · মোট: ১১").assertIsDisplayed()
    }

    @Test
    fun noButtonWithoutAnAction() {
        composeRule.setContent { ListCountRow(ListKind.CQ, {}, "০/০", "নির্বাচিত: ০ · মোট: ০", null, null) }
        composeRule.onNodeWithTag("container_concept").assertDoesNotExist()
    }
}
