package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import android.graphics.Paint
import android.graphics.pdf.PdfDocument
import android.graphics.pdf.PdfRenderer
import android.os.ParcelFileDescriptor
import android.text.Layout
import android.text.StaticLayout
import android.text.TextPaint
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.paper.PdfLayoutRules
import com.questionbank.app.ui.paper.PdfFormula
import com.questionbank.app.ui.paper.PdfFormulaRenderer
import java.io.File
import java.io.FileOutputStream
import org.junit.Assert.assertEquals
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-12-01, step H-1, the first job ("ঝুঁকি যাচাই"): do formulas (LaTeX) and Bengali text come out right in a PDF drawn on a
 * canvas? Draws a test page with Bengali text and formulas, writes it as a real PDF, opens it again with PdfRenderer and looks at the
 * pixels. The page is also copied to the app's external files folder (pdf-risk-check/risk.pdf) so it can be opened and looked at.
 */
@RunWith(AndroidJUnit4::class)
class PdfFormulaBanglaRiskTest {
    private val context: Context = ApplicationProvider.getApplicationContext()

    /** Draws a formula; a failure says WHY (the renderer's reason), so the CI report tells what is wrong. */
    private fun render(latex: String, fontPt: Float, displayMode: Boolean, maxWidthPt: Float? = null): PdfFormula {
        val outcome = runBlocking { PdfFormulaRenderer.renderDetailed(context, latex, fontPt, displayMode, maxWidthPt = maxWidthPt) }
        if (outcome.formula == null) fail("no bitmap for [$latex]: ${outcome.reason}")
        return outcome.formula!!
    }

    private fun inkCount(bitmap: Bitmap, left: Int, top: Int, right: Int, bottom: Int): Int {
        var count = 0
        val l = left.coerceIn(0, bitmap.width)
        val r = right.coerceIn(0, bitmap.width)
        val t = top.coerceIn(0, bitmap.height)
        val b = bottom.coerceIn(0, bitmap.height)
        val row = IntArray(r - l)
        for (y in t until b) {
            bitmap.getPixels(row, 0, r - l, l, y, r - l, 1)
            for (p in row) if (Color.red(p) < 200 || Color.green(p) < 200 || Color.blue(p) < 200) count++
        }
        return count
    }

    private fun alphaCount(bitmap: Bitmap): Int {
        var count = 0
        val row = IntArray(bitmap.width)
        for (y in 0 until bitmap.height) {
            bitmap.getPixels(row, 0, bitmap.width, 0, y, bitmap.width, 1)
            for (p in row) if (Color.alpha(p) > 40) count++
        }
        return count
    }

    @Test fun formulaBecomesABitmapWithInkAndASensibleSize() {
        val formula = render("\\frac{a+b}{c}", 12f, displayMode = false)
        assertTrue("the formula bitmap has (almost) no ink", alphaCount(formula.bitmap) > 100)
        assertTrue("height ${formula.heightPt} pt is not about one to four lines of 12 pt", formula.heightPt in 9f..48f)
        assertTrue("width ${formula.widthPt} pt is not sensible", formula.widthPt in 6f..80f)
    }

    @Test fun formulaSizeFollowsTheFontSize() {
        val small = render("x^2+y^2=z^2", 12f, displayMode = false)
        val big = render("x^2+y^2=z^2", 24f, displayMode = false)
        val ratio = big.widthPt / small.widthPt
        assertTrue("doubling the font made the formula $ratio times wider", ratio in 1.8f..2.2f)
    }

    @Test fun formulaIsAboutAsTallAsTheTextNextToIt() {
        // the letter x of the formula must be about as big as the body text of the same size (the same size as in the preview)
        val formula = render("x", 12f, displayMode = false)
        assertTrue("a single x is ${formula.heightPt} pt high at 12 pt", formula.heightPt in 3f..24f)
    }

    @Test fun displayFormulaIsAtLeastAsTallAsTheInlineOne() {
        val tex = "\\sum_{i=1}^{n} \\frac{i}{n}"
        val inline = render(tex, 12f, displayMode = false)
        val display = render(tex, 12f, displayMode = true)
        assertTrue(display.heightPt >= inline.heightPt - 0.5f)
    }

    @Test fun aTooWideFormulaIsMadeToFit() {
        val tex = "a+b+c+d+e+f+g+h+i+j+k+l+m+n+o+p+q+r+s+t+u+v+w+x+y+z+a+b+c+d+e+f+g+h+i+j+k+l+m+n+o+p+q+r+s+t"
        val free = render(tex, 12f, displayMode = false)
        assertTrue("test formula must be wider than the page to prove anything", free.widthPt > PdfLayoutRules.CONTENT_WIDTH_PT)
        val fitted = render(tex, 12f, displayMode = false, maxWidthPt = PdfLayoutRules.CONTENT_WIDTH_PT)
        assertEquals(PdfLayoutRules.CONTENT_WIDTH_PT, fitted.widthPt, 0.5f)
        assertEquals(free.heightPt * (fitted.widthPt / free.widthPt), fitted.heightPt, 0.5f)
    }

    @Test fun aBrokenFormulaNeverCrashes() {
        // either no bitmap (the caller prints the source) or a bitmap; never an exception
        runBlocking {
            PdfFormulaRenderer.renderDetailed(context, "\\frac{", 12f, displayMode = false)
            PdfFormulaRenderer.renderDetailed(context, "\\unknowncommand{x}", 12f, displayMode = true)
            assertTrue(PdfFormulaRenderer.render(context, "", 12f, displayMode = false) == null)
            assertTrue(PdfFormulaRenderer.render(context, "   ", 12f, displayMode = false) == null)
        }
    }

    @Test fun theDeviceHasTheBengaliGlyphsTheTextNeeds() {
        val paint = Paint()
        for (c in listOf("ক", "খ", "গ", "ঘ", "১", "২", "।", "ম", "া")) {
            assertTrue("no Bengali glyph for $c on this device", paint.hasGlyph(c))
        }
    }

    @Test fun aRealPdfWithBengaliTextAndFormulasHasInkWhereItBelongs() {
        val font = PdfLayoutRules.fontPt(100)
        val margin = PdfLayoutRules.MARGIN_PT
        val width = PdfLayoutRules.CONTENT_WIDTH_PT.toInt()
        val textPaint = TextPaint(Paint.ANTI_ALIAS_FLAG).apply {
            color = Color.BLACK
            textSize = font
        }
        val text = "১। একটি বৃত্তের ব্যাসার্ধ ৫ সেমি। বৃত্তটির ক্ষেত্রফল নির্ণয় কর। (ক্ষ, জ্ঞ, দ্ধ, ন্ত্র যুক্তাক্ষরসহ)"
        val layout = StaticLayout.Builder.obtain(text, 0, text.length, textPaint, width)
            .setAlignment(Layout.Alignment.ALIGN_NORMAL)
            .setLineSpacing(0f, PdfLayoutRules.LINE_SPACING)
            .build()
        val fraction = render("A = \\pi r^2 = \\frac{22}{7} \\times 5^2", font, displayMode = true)
        val textTop = margin
        val formulaTop = textTop + layout.height + 20f

        val pdfFile = File(context.cacheDir, "pdf_risk_check.pdf")
        val document = PdfDocument()
        try {
            val page = document.startPage(PdfDocument.PageInfo.Builder(PdfLayoutRules.PAGE_WIDTH_PT, PdfLayoutRules.PAGE_HEIGHT_PT, 1).create())
            val canvas = page.canvas
            canvas.save()
            canvas.translate(margin, textTop)
            layout.draw(canvas)
            canvas.restore()
            val dest = android.graphics.RectF(margin, formulaTop, margin + fraction.widthPt, formulaTop + fraction.heightPt)
            canvas.drawBitmap(fraction.bitmap, null, dest, Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
            document.finishPage(page)
            FileOutputStream(pdfFile).use { document.writeTo(it) }
        } finally {
            document.close()
        }
        assertTrue(pdfFile.length() > 500)

        // keep a copy where it can be pulled off the device and looked at (best effort)
        runCatching {
            val dir = File(context.getExternalFilesDir(null), "pdf-risk-check").apply { mkdirs() }
            pdfFile.copyTo(File(dir, "risk.pdf"), overwrite = true)
        }

        val scale = 2f
        ParcelFileDescriptor.open(pdfFile, ParcelFileDescriptor.MODE_READ_ONLY).use { fd ->
            PdfRenderer(fd).use { renderer ->
                assertEquals(1, renderer.pageCount)
                renderer.openPage(0).use { pdfPage ->
                    assertEquals(PdfLayoutRules.PAGE_WIDTH_PT, pdfPage.width)
                    assertEquals(PdfLayoutRules.PAGE_HEIGHT_PT, pdfPage.height)
                    val bitmap = Bitmap.createBitmap((pdfPage.width * scale).toInt(), (pdfPage.height * scale).toInt(), Bitmap.Config.ARGB_8888)
                    bitmap.eraseColor(Color.WHITE)
                    pdfPage.render(bitmap, null, null, PdfRenderer.Page.RENDER_MODE_FOR_DISPLAY)

                    val textInk = inkCount(bitmap, (margin * scale).toInt(), (textTop * scale).toInt(), ((margin + width) * scale).toInt(), ((textTop + layout.height) * scale).toInt())
                    val formulaInk = inkCount(bitmap, (margin * scale).toInt(), (formulaTop * scale).toInt(), ((margin + fraction.widthPt) * scale).toInt() + 2, ((formulaTop + fraction.heightPt) * scale).toInt() + 2)
                    val belowInk = inkCount(bitmap, 0, ((formulaTop + fraction.heightPt + 30f) * scale).toInt(), bitmap.width, bitmap.height)
                    val rightMarginInk = inkCount(bitmap, ((margin + width + 4f) * scale).toInt(), 0, bitmap.width, bitmap.height)
                    assertTrue("the Bengali text left almost no ink: $textInk", textInk > 300)
                    assertTrue("the formula left almost no ink in the PDF: $formulaInk", formulaInk > 150)
                    assertEquals("something was drawn below the formula", 0, belowInk)
                    assertEquals("something was drawn into the right margin", 0, rightMarginInk)
                }
            }
        }
    }
}
