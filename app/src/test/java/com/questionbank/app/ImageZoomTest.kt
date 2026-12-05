package com.questionbank.app

import com.questionbank.app.ui.question.FitSize
import com.questionbank.app.ui.question.ViewTransform
import com.questionbank.app.ui.question.ZOOM_MAX
import com.questionbank.app.ui.question.ZOOM_MIN
import com.questionbank.app.ui.question.fitSize
import com.questionbank.app.ui.question.panLimit
import com.questionbank.app.ui.question.transformView
import com.questionbank.app.ui.question.viewToPicture
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ImageZoomTest {
    private val pic = FitSize(400f, 400f)

    @Test
    fun pictureIsFittedInsideTheWindowKeepingItsShape() {
        val wide = fitSize(1000f, 400f, 2f)
        assertEquals(800f, wide.width, 0.001f)
        assertEquals(400f, wide.height, 0.001f)
        val narrow = fitSize(300f, 400f, 2f)
        assertEquals(300f, narrow.width, 0.001f)
        assertEquals(150f, narrow.height, 0.001f)
    }

    @Test
    fun centreOfTheWindowIsTheCentreOfThePictureAtZoomOne() {
        val p = viewToPicture(200f, 200f, ViewTransform(), 400f, 400f, pic)
        assertEquals(0.5f, p.x, 1e-5f)
        assertEquals(0.5f, p.y, 1e-5f)
    }

    @Test
    fun pictureCornerAtDoubleZoomIsOutsideTheWindowButStillMapsCorrectly() {
        val p = viewToPicture(0f, 0f, ViewTransform(2f, 0f, 0f), 400f, 400f, pic)
        assertEquals(0.25f, p.x, 1e-5f)
        assertEquals(0.25f, p.y, 1e-5f)
    }

    @Test
    fun theTouchedPointStaysUnderTheFingerWhileZooming() {
        val start = ViewTransform()
        val before = viewToPicture(300f, 250f, start, 400f, 400f, pic)
        val zoomed = transformView(start, 2f, 100f, 50f, 0f, 0f, 400f, 400f, pic)
        val after = viewToPicture(300f, 250f, zoomed, 400f, 400f, pic)
        assertEquals(2f, zoomed.zoom, 1e-5f)
        assertEquals(before.x, after.x, 1e-4f)
        assertEquals(before.y, after.y, 1e-4f)
    }

    @Test
    fun zoomStaysBetweenTheLimitsAndIsVeryDeep() {
        assertEquals(ZOOM_MAX, transformView(ViewTransform(), 1000f, 0f, 0f, 0f, 0f, 400f, 400f, pic).zoom, 1e-5f)
        assertEquals(ZOOM_MIN, transformView(ViewTransform(3f), 0.0001f, 0f, 0f, 0f, 0f, 400f, 400f, pic).zoom, 1e-5f)
        assertTrue(ZOOM_MAX >= 30f)
    }

    @Test
    fun pictureCannotBeMovedAtZoomOneButCanBeWhenZoomedIn() {
        val still = transformView(ViewTransform(), 1f, 0f, 0f, 50f, 50f, 400f, 400f, pic)
        assertEquals(0f, still.panX, 1e-5f)
        assertEquals(0f, still.panY, 1e-5f)
        val moved = transformView(ViewTransform(4f), 1f, 0f, 0f, 30f, -20f, 400f, 400f, pic)
        assertEquals(30f, moved.panX, 1e-5f)
        assertEquals(-20f, moved.panY, 1e-5f)
    }

    @Test
    fun movingStopsBeforeThePictureLeavesTheWindowCompletely() {
        val limit = panLimit(4f, 400f, 400f)
        val far = transformView(ViewTransform(4f), 1f, 0f, 0f, 100000f, 0f, 400f, 400f, pic)
        assertEquals(limit, far.panX, 1e-3f)
        assertTrue(limit < 4f * 400f)
    }
}
