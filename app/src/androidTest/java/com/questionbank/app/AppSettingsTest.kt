package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.settings.AppSettings
import com.questionbank.app.ui.settings.TextSizePolicy
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Theme and text size settings on the Android runtime (v0.2.25): defaults, persistence across a new instance, limits. */
@RunWith(AndroidJUnit4::class)
class AppSettingsTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    private fun clearPrefs() {
        context.getSharedPreferences(AppSettings.PREFS_NAME, Context.MODE_PRIVATE).edit().clear().commit()
    }

    @Before
    fun setUp() = clearPrefs()

    @After
    fun tearDown() = clearPrefs()

    @Test
    fun defaultsAreLightThemeAndSize16() {
        val settings = AppSettings(context)
        assertFalse(settings.darkTheme)
        assertEquals(TextSizePolicy.DEFAULT, settings.textSize)
    }

    @Test
    fun choicesSurviveANewInstance() {
        val first = AppSettings(context)
        first.updateDarkTheme(true)
        first.updateTextSize(22)

        val second = AppSettings(context)
        assertTrue(second.darkTheme)
        assertEquals(22, second.textSize)
    }

    @Test
    fun textSizeStaysInsideTheLimits() {
        val settings = AppSettings(context)
        settings.updateTextSize(500)
        assertEquals(TextSizePolicy.MAX, settings.textSize)
        settings.updateTextSize(-3)
        assertEquals(TextSizePolicy.MIN, settings.textSize)
        assertEquals(TextSizePolicy.MIN, AppSettings(context).textSize)
    }
    // ---- plan 2026-11-30, step A: defaults for a new question paper ----

    @Test
    fun paperDefaultsStartAsTheOldAppsTitleAndNote() {
        val settings = AppSettings(context)
        assertEquals("", settings.defaultPaperTitle)
        assertEquals(AppSettings.DEFAULT_PAPER_TITLE, settings.effectiveDefaultPaperTitle)
        assertEquals(AppSettings.DEFAULT_PAPER_NOTE, settings.defaultPaperNote)
    }

    @Test
    fun paperDurationAndTotalMarksDefaultsComeFromSettingsAndPersist() {
        val settings = AppSettings(context)
        assertEquals(AppSettings.DEFAULT_PAPER_DURATION, settings.defaultPaperDuration)
        assertEquals(AppSettings.DEFAULT_PAPER_TOTAL_MARKS, settings.defaultPaperTotalMarks)
        settings.updateDefaultPaperDuration("৩ ঘণ্টা")
        settings.updateDefaultPaperTotalMarks("৭৫")
        val restored = AppSettings(context)
        assertEquals("৩ ঘণ্টা", restored.defaultPaperDuration)
        assertEquals("৭৫", restored.defaultPaperTotalMarks)
    }

    @Test
    fun chosenPaperTitleAndNoteSurviveANewInstance() {
        AppSettings(context).apply {
            updateDefaultPaperTitle("  রসায়ন ১ম পত্র - সাপ্তাহিক  ")
            updateDefaultPaperNote("আমার দ্রষ্টব্য")
        }
        val second = AppSettings(context)
        assertEquals("রসায়ন ১ম পত্র - সাপ্তাহিক", second.defaultPaperTitle)
        assertEquals("রসায়ন ১ম পত্র - সাপ্তাহিক", second.effectiveDefaultPaperTitle)
        assertEquals("আমার দ্রষ্টব্য", second.defaultPaperNote)
    }

    @Test
    fun anEmptyNoteStaysEmptyButAnEmptyTitleFallsBack() {
        AppSettings(context).apply {
            updateDefaultPaperNote("")
            updateDefaultPaperTitle("")
        }
        val second = AppSettings(context)
        assertEquals("", second.defaultPaperNote) // chosen empty = no note, not the built-in one
        assertEquals(AppSettings.DEFAULT_PAPER_TITLE, second.effectiveDefaultPaperTitle)
    }

    @Test
    fun paperTitleAndNoteAreCutToTheirLimits() {
        val settings = AppSettings(context)
        settings.updateDefaultPaperTitle("ক".repeat(AppSettings.MAX_PAPER_TITLE + 50))
        settings.updateDefaultPaperNote("খ".repeat(AppSettings.MAX_PAPER_NOTE + 50))
        assertEquals(AppSettings.MAX_PAPER_TITLE, settings.defaultPaperTitle.length)
        assertEquals(AppSettings.MAX_PAPER_NOTE, settings.defaultPaperNote.length)
    }

    @Test
    fun paperDurationAndMarksDefaultsAreBounded() {
        val settings = AppSettings(context)
        settings.updateDefaultPaperDuration("ঘ".repeat(AppSettings.MAX_PAPER_DURATION + 10))
        settings.updateDefaultPaperTotalMarks("৭".repeat(AppSettings.MAX_PAPER_TOTAL_MARKS + 10))
        assertEquals(AppSettings.MAX_PAPER_DURATION, settings.defaultPaperDuration.length)
        assertEquals(AppSettings.MAX_PAPER_TOTAL_MARKS, settings.defaultPaperTotalMarks.length)
    }
}
