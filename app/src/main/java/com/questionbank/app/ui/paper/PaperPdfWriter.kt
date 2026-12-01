package com.questionbank.app.ui.paper

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.domain.paper.PdfAtom
import com.questionbank.app.domain.paper.PdfBlock
import com.questionbank.app.domain.paper.PdfContent
import com.questionbank.app.domain.paper.PdfGroup
import com.questionbank.app.domain.paper.PdfLayoutRules
import com.questionbank.app.domain.paper.PdfLineBreaker
import com.questionbank.app.domain.paper.PdfPagination
import com.questionbank.app.domain.paper.PdfSlice
import com.questionbank.app.domain.paper.PdfTextStyle
import com.questionbank.app.ui.question.LatexRenderRun
import com.questionbank.app.ui.question.LatexSegment
import com.questionbank.app.ui.question.buildRenderRuns
import com.questionbank.app.ui.question.tokenizeLatexText
import java.io.File
import java.io.FileInputStream
import java.io.OutputStream
import java.security.MessageDigest
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext

/** A piece of the PDF that is never cut (a text line, a formula, a picture) with the code that draws it at [y] of the content area. */
internal class PdfDrawSlice(val height: Float, val gapAfter: Float, val draw: (Canvas, Float) -> Unit) {
    fun withGap(gap: Float) = PdfDrawSlice(height, gap, draw)
}

/**
 * Plan 2026-12-01, step H-1b: draws a whole question paper into a PDF (A4, margin 42 pt). The text decides WHAT is printed
 * ([com.questionbank.app.domain.paper.PdfPaperContent]), the line rule decides where lines break
 * ([PdfLineBreaker]) and the page rule where pages break ([PdfPagination]); this class measures, lays out and draws.
 *
 * Text is laid out line by line with its own word wrap, so a formula can stand inside a line of text: words (measured with the
 * Paint), spaces and formula bitmaps ([PdfFormulaRenderer], 288 dpi) are atoms of the line. A formula the renderer cannot read
 * prints its source text ($...$) instead. A display formula ($$...$$) stands on its own centred line. Pictures are read the
 * safe way of the old exporter (path inside the paper's own folder, sha256, bounded decoding); a missing or damaged picture
 * stops the PDF with a clear message rather than printing a paper with a hole in it.
 */
internal object PaperPdfWriter {
    private const val STIMULUS_PAD = 5f
    private const val STIMULUS_BG = 0xFFF1F3F5.toInt()
    private const val INDENT_PT = 14f
    private const val IMAGE_GAP = 4f
    private const val FORMULA_RISE = 0.3f // the formula's centre sits this many font sizes above the baseline

    private class Metrics(val fontPt: Float, val bold: Boolean, val italic: Boolean, val centered: Boolean, val indent: Float, val boxed: Boolean)

    private sealed class Piece(val width: Float) {
        class Word(val text: String, width: Float) : Piece(width)
        class Space(width: Float) : Piece(width)
        class Formula(val formula: PdfFormula, width: Float) : Piece(width)
        object Break : Piece(0f)
    }

    private class ResolvedImage(val file: File, val widthPx: Int, val heightPx: Int)

    suspend fun write(
        context: Context,
        content: PdfContent,
        images: Map<String, PaperImagesEntity>,
        zoomPercent: Int,
        out: OutputStream,
    ) = withContext(Dispatchers.Default) {
        val formulas = HashMap<String, PdfFormula?>()
        val resolved = HashMap<String, ResolvedImage>()
        val bitmaps = ArrayList<Bitmap>()
        try {
            val ctx = LayoutContext(context, images, zoomPercent, formulas, resolved)
            val groups = ArrayList<List<PdfDrawSlice>>()
            groups += layoutBlocks(ctx, content.top, PdfLayoutRules.questionGapPt(zoomPercent))
            content.questions.forEach { groups += layoutBlocks(ctx, it, PdfLayoutRules.questionGapPt(zoomPercent)) }
            groups += layoutBlocks(ctx, content.footer, 0f)
            formulas.values.forEach { f -> f?.bitmap?.let { bitmaps += it } }

            val pdfGroups = groups.map { slices -> PdfGroup(slices.map { PdfSlice(it.height, it.gapAfter) }) }
            val placements = PdfPagination.paginate(pdfGroups, PdfLayoutRules.CONTENT_HEIGHT_PT.toFloat())
            val pageCount = PdfPagination.pageCount(placements)
            val byPage = placements.groupBy { it.page }
            val document = PdfDocument()
            try {
                for (page in 0 until pageCount) {
                    ensureActive()
                    val pdfPage = document.startPage(
                        PdfDocument.PageInfo.Builder(PdfLayoutRules.PAGE_WIDTH_PT, PdfLayoutRules.PAGE_HEIGHT_PT, page + 1).create()
                    )
                    val canvas = pdfPage.canvas
                    canvas.save()
                    canvas.translate(PdfLayoutRules.MARGIN_PT, PdfLayoutRules.MARGIN_PT)
                    canvas.clipRect(0f, 0f, PdfLayoutRules.CONTENT_WIDTH_PT, PdfLayoutRules.CONTENT_HEIGHT_PT.toFloat())
                    byPage[page].orEmpty().forEach { p -> groups[p.groupIndex][p.sliceIndex].draw(canvas, p.y) }
                    canvas.restore()
                    document.finishPage(pdfPage)
                }
                document.writeTo(out)
                out.flush()
            } finally {
                document.close()
            }
        } finally {
            bitmaps.forEach { if (!it.isRecycled) it.recycle() }
        }
    }

    private class LayoutContext(
        val context: Context,
        val images: Map<String, PaperImagesEntity>,
        val zoom: Int,
        val formulas: MutableMap<String, PdfFormula?>,
        val resolved: MutableMap<String, ResolvedImage>,
    )

    private suspend fun layoutBlocks(ctx: LayoutContext, blocks: List<PdfBlock>, groupGap: Float): List<PdfDrawSlice> {
        val out = ArrayList<PdfDrawSlice>()
        blocks.forEach { block ->
            ensureActiveSafe()
            val slices = when (block) {
                is PdfBlock.Text -> layoutText(ctx, block)
                is PdfBlock.Image -> layoutImage(ctx, block.imageId)
            }
            if (slices.isEmpty()) return@forEach
            // a gap under the whole block (the lines inside a block have none)
            val gap = PdfLayoutRules.paragraphGapPt(ctx.zoom)
            out += slices.dropLast(1)
            out += slices.last().withGap(gap)
        }
        if (out.isNotEmpty() && groupGap > 0f) out[out.lastIndex] = out.last().withGap(groupGap)
        return out
    }

    private suspend fun ensureActiveSafe() {
        kotlin.coroutines.coroutineContext.ensureActive()
    }

    // ---- text ----

    private fun metricsFor(style: PdfTextStyle, zoom: Int): Metrics {
        val body = PdfLayoutRules.fontPt(zoom)
        return when (style) {
            PdfTextStyle.TITLE -> Metrics(PdfLayoutRules.titleFontPt(zoom), true, false, true, 0f, false)
            PdfTextStyle.TEACHER_TAG -> Metrics(body, true, false, true, 0f, false)
            PdfTextStyle.BODY -> Metrics(body, false, false, false, 0f, false)
            PdfTextStyle.BOLD -> Metrics(body, true, false, false, 0f, false)
            PdfTextStyle.STIMULUS -> Metrics(body, false, false, false, 0f, true)
            PdfTextStyle.ANSWER -> Metrics(body, false, false, false, INDENT_PT, false)
            PdfTextStyle.SOLUTION_HEADING -> Metrics(body, true, false, false, 0f, false)
            PdfTextStyle.SOLUTION -> Metrics(body, false, false, false, INDENT_PT, false)
            PdfTextStyle.NOTE -> Metrics(body * 0.92f, false, true, false, 0f, false)
        }
    }

    private fun paintFor(m: Metrics): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = m.fontPt
        typeface = Typeface.create(
            Typeface.DEFAULT,
            when {
                m.bold && m.italic -> Typeface.BOLD_ITALIC
                m.bold -> Typeface.BOLD
                m.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            },
        )
    }

    private suspend fun layoutText(ctx: LayoutContext, block: PdfBlock.Text): List<PdfDrawSlice> {
        val m = metricsFor(block.style, ctx.zoom)
        val paint = paintFor(m)
        val pad = if (m.boxed) STIMULUS_PAD else 0f
        val availWidth = PdfLayoutRules.CONTENT_WIDTH_PT - m.indent - 2 * pad
        val slices = ArrayList<PdfDrawSlice>()
        val runs = buildRenderRuns(tokenizeLatexText(block.text))
        runs.forEach { run ->
            when (run) {
                is LatexRenderRun.Block -> {
                    val formula = renderFormula(ctx, run.formula, m.fontPt, true, availWidth)
                    if (formula != null) {
                        slices += formulaSlice(formula, m, pad)
                    } else {
                        slices += wrapLine(ctx, listOf(LatexSegment("$$" + run.formula + "$$", false)), m, paint, availWidth, pad)
                    }
                }
                is LatexRenderRun.Inline -> run.lines.forEach { line ->
                    if (line.isEmpty()) slices += blankSlice(m)
                    else slices += wrapLine(ctx, line, m, paint, availWidth, pad)
                }
            }
        }
        if (m.boxed && slices.isNotEmpty()) {
            // a little air above the first and under the last line of the box
            slices[0] = padded(slices[0], STIMULUS_PAD, 0f)
            slices[slices.lastIndex] = padded(slices.last(), 0f, STIMULUS_PAD)
        }
        return slices
    }

    private fun padded(slice: PdfDrawSlice, top: Float, bottom: Float): PdfDrawSlice {
        val inner = slice
        return PdfDrawSlice(inner.height + top + bottom, inner.gapAfter) { canvas, y ->
            // the box background covers the extra air as well
            drawBox(canvas, y, inner.height + top + bottom)
            inner.draw(canvas, y + top)
        }
    }

    private fun drawBox(canvas: Canvas, y: Float, height: Float) {
        val bg = Paint().apply { color = STIMULUS_BG; style = Paint.Style.FILL }
        canvas.drawRect(0f, y, PdfLayoutRules.CONTENT_WIDTH_PT, y + height, bg)
    }

    private fun blankSlice(m: Metrics): PdfDrawSlice {
        val h = PdfLayoutRules.lineHeightPt(m.fontPt)
        return PdfDrawSlice(h, 0f) { canvas, y -> if (m.boxed) drawBox(canvas, y, h) }
    }

    private fun formulaSlice(formula: PdfFormula, m: Metrics, pad: Float): PdfDrawSlice {
        val h = maxOf(PdfLayoutRules.lineHeightPt(m.fontPt), formula.heightPt + 4f)
        val avail = PdfLayoutRules.CONTENT_WIDTH_PT - m.indent - 2 * pad
        return PdfDrawSlice(h, 0f) { canvas, y ->
            if (m.boxed) drawBox(canvas, y, h)
            val x = m.indent + pad + (avail - formula.widthPt) / 2f
            val top = y + (h - formula.heightPt) / 2f
            drawFormula(canvas, formula, x, top)
        }
    }

    private fun drawFormula(canvas: Canvas, formula: PdfFormula, x: Float, top: Float) {
        if (formula.bitmap.isRecycled) return
        val paint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG)
        canvas.drawBitmap(formula.bitmap, null, RectF(x, top, x + formula.widthPt, top + formula.heightPt), paint)
    }

    private suspend fun renderFormula(ctx: LayoutContext, latex: String, fontPt: Float, display: Boolean, maxWidthPt: Float): PdfFormula? {
        val key = "$display|$fontPt|$maxWidthPt|$latex"
        if (ctx.formulas.containsKey(key)) return ctx.formulas[key]
        val formula = PdfFormulaRenderer.render(ctx.context, latex, fontPt, display, Color.BLACK, maxWidthPt)
        ctx.formulas[key] = formula
        return formula
    }

    private suspend fun wrapLine(
        ctx: LayoutContext,
        segments: List<LatexSegment>,
        m: Metrics,
        paint: Paint,
        availWidth: Float,
        pad: Float,
    ): List<PdfDrawSlice> {
        val spaceWidth = paint.measureText(" ")
        val pieces = ArrayList<Piece>()
        for (segment in segments) {
            if (segment.math) {
                val formula = renderFormula(ctx, segment.content, m.fontPt, false, availWidth)
                if (formula != null) {
                    pieces += Piece.Formula(formula, formula.widthPt)
                } else {
                    addText("$" + segment.content + "$", paint, spaceWidth, availWidth, pieces)
                }
            } else {
                addText(segment.content, paint, spaceWidth, availWidth, pieces)
            }
        }
        val atoms = pieces.map {
            when (it) {
                is Piece.Space -> PdfAtom(it.width, isSpace = true)
                is Piece.Break -> PdfAtom(0f, isBreak = true)
                else -> PdfAtom(it.width)
            }
        }
        val lines = PdfLineBreaker.breakLines(atoms, availWidth)
        val fm = paint.fontMetrics
        val ascent = -fm.ascent
        val descent = fm.descent
        val nominal = PdfLayoutRules.lineHeightPt(m.fontPt)
        return lines.map { line ->
            val items = pieces.subList(line.from, line.to).toList()
            var above = ascent
            var below = descent
            items.forEach { piece ->
                if (piece is Piece.Formula) {
                    val half = piece.formula.heightPt / 2f
                    above = maxOf(above, half + FORMULA_RISE * m.fontPt)
                    below = maxOf(below, half - FORMULA_RISE * m.fontPt)
                }
            }
            val contentHeight = above + below
            val height = maxOf(nominal, contentHeight + 2f)
            val baseline = (height - contentHeight) / 2f + above
            val startX = m.indent + pad + if (m.centered) (availWidth - line.width) / 2f else 0f
            PdfDrawSlice(height, 0f) { canvas, y ->
                if (m.boxed) drawBox(canvas, y, height)
                var x = startX
                items.forEach { piece ->
                    when (piece) {
                        is Piece.Word -> {
                            canvas.drawText(piece.text, x, y + baseline, paint)
                            x += piece.width
                        }
                        is Piece.Space -> x += piece.width
                        is Piece.Formula -> {
                            val centre = y + baseline - FORMULA_RISE * m.fontPt
                            drawFormula(canvas, piece.formula, x, centre - piece.formula.heightPt / 2f)
                            x += piece.width
                        }
                        Piece.Break -> Unit
                    }
                }
            }
        }
    }

    /** Words, single spaces and forced breaks of a plain text; a word wider than a line is cut into pieces that fit. */
    private fun addText(text: String, paint: Paint, spaceWidth: Float, availWidth: Float, pieces: MutableList<Piece>) {
        val parts = text.split('\n')
        parts.forEachIndexed { index, part ->
            if (index > 0) pieces += Piece.Break
            Regex("\\s+|\\S+").findAll(part).forEach { match ->
                val token = match.value
                if (token[0].isWhitespace()) {
                    pieces += Piece.Space(spaceWidth)
                } else {
                    var rest = token
                    while (rest.isNotEmpty()) {
                        val fit = paint.breakText(rest, true, availWidth, null).coerceAtLeast(1)
                        val chunk = rest.substring(0, minOf(fit, rest.length))
                        pieces += Piece.Word(chunk, paint.measureText(chunk))
                        rest = rest.substring(chunk.length)
                    }
                }
            }
        }
    }

    // ---- pictures ----

    private fun layoutImage(ctx: LayoutContext, imageId: String): List<PdfDrawSlice> {
        val image = ctx.resolved.getOrPut(imageId) { resolveImage(ctx, imageId) }
        val maxHeight = PdfLayoutRules.CONTENT_HEIGHT_PT / 2f
        val scale = minOf(PdfLayoutRules.CONTENT_WIDTH_PT / image.widthPx, maxHeight / image.heightPx, 1f)
        val w = image.widthPx * scale
        val h = image.heightPx * scale
        val slice = PdfDrawSlice(h + IMAGE_GAP, 0f) { canvas, y ->
            val bitmap = decodeBounded(image.file, (w * PdfFormulaRenderer.PX_PER_PT).toInt(), (h * PdfFormulaRenderer.PX_PER_PT).toInt())
            if (bitmap != null) {
                try {
                    canvas.drawBitmap(bitmap, null, RectF(0f, y, w, y + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
                } finally {
                    bitmap.recycle()
                }
            }
        }
        return listOf(slice)
    }

    private fun resolveImage(ctx: LayoutContext, imageId: String): ResolvedImage {
        val asset = ctx.images[imageId] ?: error("ছবির তথ্য পাওয়া যায়নি ($imageId)")
        val paperRoot = File(ctx.context.filesDir, "paper_media").canonicalFile
        val file = File(ctx.context.filesDir, asset.relativePath).canonicalFile
        check(file.path.startsWith(paperRoot.path + File.separator)) { "ছবির পথ ঠিক নেই ($imageId)" }
        check(file.isFile) { "ছবির ফাইল পাওয়া যায়নি ($imageId)" }
        check(sha256(file) == asset.sha256) { "ছবির ফাইল নষ্ট হয়েছে ($imageId)" }
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        check(bounds.outWidth > 0 && bounds.outHeight > 0) { "ছবি পড়া যায়নি ($imageId)" }
        return ResolvedImage(file, bounds.outWidth, bounds.outHeight)
    }

    private fun sha256(file: File): String {
        val digest = MessageDigest.getInstance("SHA-256")
        FileInputStream(file).use { input ->
            val buffer = ByteArray(64 * 1024)
            while (true) {
                val count = input.read(buffer)
                if (count < 0) break
                digest.update(buffer, 0, count)
            }
        }
        return digest.digest().joinToString("") { "%02x".format(it) }
    }

    /** Decodes the picture no bigger than needed: the sample size keeps at least the wanted pixels (288 dpi at the printed size). */
    private fun decodeBounded(file: File, wantedWidthPx: Int, wantedHeightPx: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        BitmapFactory.decodeFile(file.absolutePath, bounds)
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        var sample = 1
        while (bounds.outWidth / (sample * 2) >= wantedWidthPx && bounds.outHeight / (sample * 2) >= wantedHeightPx) sample *= 2
        return BitmapFactory.decodeFile(file.absolutePath, BitmapFactory.Options().apply { inSampleSize = sample })
    }
}
