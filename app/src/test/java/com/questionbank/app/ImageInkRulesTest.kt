package com.questionbank.app

import com.questionbank.app.ui.question.INK_COLORS
import com.questionbank.app.ui.question.InkPoint
import com.questionbank.app.ui.question.InkStroke
import com.questionbank.app.ui.question.inkWidthPx
import com.questionbank.app.ui.question.rotateInkLeft
import com.questionbank.app.ui.question.rotateInkRight
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageInkRulesTest {
    private fun stroke(vararg p: Pair<Float, Float>) = InkStroke(p.map { InkPoint(it.first, it.second) }, INK_COLORS.first(), 0.01f)

    @Test
    fun turningRightMovesTopLeftToTopRight() {
        val turned = rotateInkRight(listOf(stroke(0f to 0f, 1f to 0f)))
        assertEquals(listOf(InkPoint(1f, 0f), InkPoint(1f, 1f)), turned[0].points)
    }

    @Test
    fun turningLeftMovesTopLeftToBottomLeft() {
        val turned = rotateInkLeft(listOf(stroke(0f to 0f, 1f to 0f)))
        assertEquals(listOf(InkPoint(0f, 1f), InkPoint(0f, 0f)), turned[0].points)
    }

    @Test
    fun leftUndoesRightAndFourTurnsAreNoChange() {
        val original = listOf(stroke(0.2f to 0.7f, 0.5f to 0.1f))
        assertEquals(original, rotateInkLeft(rotateInkRight(original)))
        var turned = original
        repeat(4) { turned = rotateInkRight(turned) }
        assertEquals(original[0].points.map { it.x to it.y }.map { (a, b) -> a.toDouble() to b.toDouble() },
            turned[0].points.map { it.x.toDouble() to it.y.toDouble() })
    }

    @Test
    fun penWidthFollowsTheLongerSideAndIsNeverBelowOnePixel() {
        assertEquals(10f, inkWidthPx(0.01f, 1000f, 400f), 0.001f)
        assertEquals(10f, inkWidthPx(0.01f, 400f, 1000f), 0.001f)
        assertEquals(1f, inkWidthPx(0.0001f, 100f, 100f), 0.001f)
        assertTrue(INK_COLORS.isNotEmpty())
    }
}
