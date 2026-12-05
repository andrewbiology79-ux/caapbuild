package com.questionbank.app

import com.questionbank.app.ui.question.ImageFilters
import com.questionbank.app.ui.question.applyAutoTone
import com.questionbank.app.ui.question.applyBwHighContrast
import com.questionbank.app.ui.question.applyContrast
import com.questionbank.app.ui.question.applySharpen
import com.questionbank.app.ui.question.bwHighContrastCurve
import com.questionbank.app.ui.question.contrastFactor
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageFiltersTest {
    private fun grey(v: Int, alpha: Int = 0xFF) = (alpha shl 24) or (v shl 16) or (v shl 8) or v
    private fun red(p: Int) = (p shr 16) and 255
    private fun green(p: Int) = (p shr 8) and 255
    private fun blue(p: Int) = p and 255

    @Test
    fun noFilterMeansNoChange() {
        assertTrue(ImageFilters().isNone)
        assertTrue(!ImageFilters(sharpen = 1f).isNone)
        assertEquals(1f, contrastFactor(0f), 1e-5f)
    }

    @Test
    fun contrastPushesLightUpAndDarkDownAndKeepsAlpha() {
        val pixels = intArrayOf(grey(200, 0x80), grey(60), grey(128))
        applyContrast(pixels, 50f)
        assertTrue(red(pixels[0]) > 200)
        assertTrue(red(pixels[1]) < 60)
        assertEquals(128, red(pixels[2]))
        assertEquals(0x80, pixels[0] ushr 24)
    }

    @Test
    fun negativeContrastFlattensTowardsGrey() {
        val pixels = intArrayOf(grey(220), grey(40))
        applyContrast(pixels, -50f)
        assertTrue(red(pixels[0]) < 220)
        assertTrue(red(pixels[1]) > 40)
    }

    @Test
    fun zeroContrastLeavesPixelsAlone() {
        val pixels = intArrayOf(grey(10), grey(250))
        applyContrast(pixels, 0f)
        assertEquals(grey(10), pixels[0])
        assertEquals(grey(250), pixels[1])
    }

    @Test
    fun autoToneStretchesToTheFullRangeAndStrengthZeroDoesNothing() {
        val pixels = IntArray(1000) { if (it < 500) grey(60) else grey(180) }
        val untouched = pixels.copyOf()
        applyAutoTone(untouched, 0f)
        assertEquals(grey(60), untouched[0])
        applyAutoTone(pixels, 100f)
        assertEquals(0, red(pixels[0]))
        assertEquals(255, red(pixels[999]))
    }

    @Test
    fun halfAutoToneIsHalfWay() {
        val pixels = IntArray(1000) { if (it < 500) grey(60) else grey(180) }
        applyAutoTone(pixels, 50f)
        assertEquals(30, red(pixels[0]))
        assertEquals(218f, red(pixels[999]).toFloat(), 1f)
    }

    @Test
    fun sharpenKeepsFlatAreasAndBrightensABrightDotOnDark() {
        val flat = IntArray(25) { grey(100) }
        applySharpen(flat, 5, 5, 100f)
        assertTrue(flat.all { it == grey(100) })

        val dot = IntArray(9) { grey(100) }
        dot[4] = grey(150)
        applySharpen(dot, 3, 3, 100f)
        assertTrue(red(dot[4]) > 150)
        assertEquals(green(dot[4]), blue(dot[4]))
    }

    @Test
    fun sharpenStrengthZeroChangesNothing() {
        val dot = IntArray(9) { grey(100) }
        dot[4] = grey(150)
        val copy = dot.copyOf()
        applySharpen(dot, 3, 3, 0f)
        assertTrue(dot.contentEquals(copy))
    }

    @Test
    fun blackAndWhiteCurveIsAnSCurveFromBlackToWhite() {
        val curve = bwHighContrastCurve(128, 100f)
        assertEquals(0, curve[0])
        assertEquals(255, curve[255])
        assertTrue(curve[100] < 30)
        assertTrue(curve[160] > 225)
        for (i in 1..255) assertTrue(curve[i] >= curve[i - 1])
    }

    @Test
    fun gentleBlackAndWhiteCurveStaysCloseToTheOriginalGrey() {
        val curve = bwHighContrastCurve(128, 1f)
        assertEquals(0, curve[0])
        assertEquals(255, curve[255])
        assertEquals(128f, curve[128].toFloat(), 12f)
    }

    @Test
    fun blackAndWhiteHighContrastMakesGreyPixelsAndSeparatesDarkFromLight() {
        val pixels = IntArray(1000) { if (it < 500) grey(20) else grey(230) }
        applyBwHighContrast(pixels, 100f)
        val dark = pixels[0]
        val light = pixels[999]
        assertEquals(red(dark), green(dark))
        assertEquals(green(dark), blue(dark))
        assertTrue(red(dark) < 60)
        assertTrue(red(light) > 240)
    }
}
