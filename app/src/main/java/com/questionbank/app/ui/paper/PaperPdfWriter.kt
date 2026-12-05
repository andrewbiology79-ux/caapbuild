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
import com.questionbank.app.domain.paper.PdfColumnPagination
import com.questionbank.app.domain.paper.PdfContent
import com.questionbank.app.domain.paper.PdfGroup
import com.questionbank.app.domain.paper.PdfKeepRules
import com.questionbank.app.domain.paper.PdfLayoutRules
import com.questionbank.app.domain.paper.PdfLineBreaker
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

/**
 * A piece of the PDF that is never cut (a text line, a formula, a picture) with the code that draws it at [y] of its column.
 * [keepWithNext]: the column break rule never puts a break right after this piece ([PdfColumnPagination]).
 */
internal class PdfDrawSlice(val height: Float, val gapAfter: Float, val keepWithNext: Boolean = false, val draw: (Canvas, Float) -> Unit) {
    fun withGap(gap: Float) = PdfDrawSlice(height, gap, keepWithNext, draw)
    fun withKeep(keep: Boolean) = PdfDrawSlice(height, gapAfter, keep, draw)
}

/**
 * Plan 2026-12-02, step J: draws a whole question paper into a PDF in the design of the sample paper (A4, margin 42 pt). The text
 * decides WHAT is printed ([com.questionbank.app.domain.paper.PdfPaperContent]), the line rule decides where lines break
 * ([PdfLineBreaker]) and the column rule where columns and pages break ([PdfColumnPagination], with the keep flags of
 * [PdfKeepRules]); this class measures, lays out and draws.
 *
 * Design: the header (title, subject, time at the left and full marks at the right, note, thick rule) spans the first page; under
 * it the questions flow in two columns with a thin divider between them. A question number or part label (bold) stands at the left
 * of the first line and the following lines hang under the text; the marks of a part stand bold at the right edge of its first
 * line. A thin grey line separates the questions. The page number ("— পৃষ্ঠা ১ / ৩ —") is under the columns and "— সমাপ্ত —"
 * closes the last column.
 *
 * Text is laid out line by line with its own word wrap, so a formula can stand inside a line of text: words (measured with the
 * Paint), spaces and formula bitmaps ([PdfFormulaRenderer], 288 dpi) are atoms of the line. A formula the renderer cannot read
 * prints its source text ($...$) instead. A display formula ($$...$$) stands on its own centred line. Pictures are read the
 * safe way of the old exporter (path inside the paper's own folder, sha256, bounded decoding); a missing or damaged picture
 * stops the PDF with a clear message rather than printing a paper with a hole in it.
 */
internal object PaperPdfWriter {
    private const val INDENT_PT = 14f
    private const val IMAGE_GAP = 4f
    private const val FORMULA_RISE = 0.3f // the formula's centre sits this many font sizes above the baseline
    private const val MIN_TEXT_WIDTH = 24f
    private const val IMAGE_MAX_HEIGHT_FACTOR = 0.4f // of the content height
    private const val OVERHANG_PT = 8f // a separator line may reach a little under the last line of a column
    private const val PAGE_NUMBER_FONT_PT = 8.5f
    private const val PAGE_NUMBER_BASELINE_FROM_BOTTOM = 24f
    private const val DIVIDER_COLOR = 0xFF8A8F95.toInt()
    private const val SEPARATOR_COLOR = 0xFFC9CDD2.toInt()

    private class Metrics(
        val fontPt: Float,
        val bold: Boolean,
        val italic: Boolean,
        val centered: Boolean,
        val indent: Float,
        /** Draw a text-only line as one string (shaped as a whole) and centre it by its real width. */
        val wholeLine: Boolean = false,
    )

    /** The bold label and right-edge text of a block, drawn on its first line. */
    private class Decoration(val label: String, val right: String, val paint: Paint, val indent: Float, val width: Float) {
        fun draw(canvas: Canvas, baselineY: Float) {
            if (label.isNotEmpty()) canvas.drawText(label, indent, baselineY, paint)
            if (right.isNotEmpty()) canvas.drawText(right, width - paint.measureText(right), baselineY, paint)
        }
    }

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
            val columnCtx = LayoutContext(context, images, zoomPercent, formulas, resolved, PdfLayoutRules.COLUMN_WIDTH_PT)
            val gap = PdfLayoutRules.questionGapPt(zoomPercent)
            val top = layoutBlocks(columnCtx.withWidth(PdfLayoutRules.CONTENT_WIDTH_PT), content.top, gap, false)
            val groups = ArrayList<List<PdfDrawSlice>>()
            content.questions.forEach { groups += layoutBlocks(columnCtx, it, gap, true) }
            groups += layoutBlocks(columnCtx, content.footer, 0f, false)
            formulas.values.forEach { f -> f?.bitmap?.let { bitmaps += it } }

            val contentHeight = PdfLayoutRules.CONTENT_HEIGHT_PT.toFloat()
            val headerHeight = top.fold(0f) { sum, slice -> sum + slice.height + slice.gapAfter }
            val pdfGroups = groups.map { slices -> PdfGroup(slices.map { PdfSlice(it.height, it.gapAfter, it.keepWithNext) }) }
            val placements = PdfColumnPagination.paginate(
                pdfGroups,
                firstPageHeight = contentHeight - headerHeight,
                columnHeight = contentHeight,
                columns = PdfLayoutRules.COLUMN_COUNT,
            )
            val pageCount = PdfColumnPagination.pageCount(placements)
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
                    canvas.clipRect(0f, 0f, PdfLayoutRules.CONTENT_WIDTH_PT, contentHeight + OVERHANG_PT)
                    var columnsTop = 0f
                    if (page == 0) {
                        top.forEach { slice ->
                            slice.draw(canvas, columnsTop)
                            columnsTop += slice.height + slice.gapAfter
                        }
                    }
                    val onPage = byPage[page].orEmpty()
                    drawDivider(canvas, columnsTop, contentHeight) // on every page, also when the right column is empty
                    onPage.forEach { p ->
                        canvas.save()
                        canvas.translate(p.column * (PdfLayoutRules.COLUMN_WIDTH_PT + PdfLayoutRules.COLUMN_GAP_PT), columnsTop)
                        canvas.clipRect(0f, 0f, PdfLayoutRules.COLUMN_WIDTH_PT, contentHeight - columnsTop + OVERHANG_PT)
                        groups[p.groupIndex][p.sliceIndex].draw(canvas, p.y)
                        canvas.restore()
                    }
                    canvas.restore()
                    drawPageNumber(canvas, page + 1, pageCount)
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

    private fun drawDivider(canvas: Canvas, top: Float, bottom: Float) {
        val paint = Paint().apply { color = DIVIDER_COLOR; style = Paint.Style.STROKE; strokeWidth = 0.6f }
        val x = PdfLayoutRules.COLUMN_WIDTH_PT + PdfLayoutRules.COLUMN_GAP_PT / 2f
        canvas.drawLine(x, top, x, bottom, paint)
    }

    private fun drawPageNumber(canvas: Canvas, page: Int, total: Int) {
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            color = 0xFF555555.toInt()
            textSize = PAGE_NUMBER_FONT_PT
        }
        val text = PdfLayoutRules.pageFooterText(page, total)
        canvas.drawText(
            text,
            (PdfLayoutRules.PAGE_WIDTH_PT - paint.measureText(text)) / 2f,
            PdfLayoutRules.PAGE_HEIGHT_PT - PAGE_NUMBER_BASELINE_FROM_BOTTOM,
            paint,
        )
    }

    private class LayoutContext(
        val context: Context,
        val images: Map<String, PaperImagesEntity>,
        val zoom: Int,
        val formulas: MutableMap<String, PdfFormula?>,
        val resolved: MutableMap<String, ResolvedImage>,
        /** The width the blocks are laid out in: a column, or the whole content width for the header. */
        val width: Float,
    ) {
        fun withWidth(newWidth: Float) = LayoutContext(context, images, zoom, formulas, resolved, newWidth)
    }

    private suspend fun layoutBlocks(ctx: LayoutContext, blocks: List<PdfBlock>, groupGap: Float, separator: Boolean): List<PdfDrawSlice> {
        val out = ArrayList<PdfDrawSlice>()
        var inStimulus = false
        blocks.forEachIndexed { index, block ->
            ensureActiveSafe()
            val next = blocks.getOrNull(index + 1)
            val slices = when (block) {
                is PdfBlock.Text -> {
                    val keepLast = block.style == PdfTextStyle.STIMULUS ||
                        block.style == PdfTextStyle.SOLUTION_HEADING ||
                        (next is PdfBlock.Text && (next.style == PdfTextStyle.ANSWER || next.style == PdfTextStyle.END_MARK))
                    inStimulus = block.style == PdfTextStyle.STIMULUS
                    layoutText(ctx, block, keepLast)
                }
                is PdfBlock.Image -> {
                    // a picture above the stimulus stays with the next block, like a picture below it stays with the stimulus
                    var j = index + 1
                    while (blocks.getOrNull(j) is PdfBlock.Image) j++
                    val after = blocks.getOrNull(j)
                    val opensStimulus = after is PdfBlock.Text && after.style == PdfTextStyle.STIMULUS
                    layoutImage(ctx, block.imageId, block.label).map { it.withKeep(inStimulus || opensStimulus) }
                }
                is PdfBlock.Rule -> {
                    inStimulus = false
                    layoutRule(ctx, block.heavy)
                }
            }
            if (slices.isEmpty()) return@forEachIndexed
            // a gap under the whole block (the lines inside a block have none)
            val gap = PdfLayoutRules.paragraphGapPt(ctx.zoom)
            out += slices.dropLast(1)
            out += slices.last().withGap(gap)
        }
        if (out.isNotEmpty() && groupGap > 0f) out[out.lastIndex] = out.last().withGap(groupGap)
        if (separator && out.isNotEmpty()) {
            val last = out.last()
            val width = ctx.width
            out[out.lastIndex] = PdfDrawSlice(last.height, last.gapAfter, last.keepWithNext) { canvas, y ->
                last.draw(canvas, y)
                drawSeparator(canvas, width, y + last.height + last.gapAfter / 2f)
            }
        }
        return out
    }

    private fun drawSeparator(canvas: Canvas, width: Float, y: Float) {
        val paint = Paint().apply { color = SEPARATOR_COLOR; style = Paint.Style.STROKE; strokeWidth = 0.5f }
        canvas.drawLine(0f, y, width, y, paint)
    }

    private suspend fun ensureActiveSafe() {
        kotlin.coroutines.coroutineContext.ensureActive()
    }

    private fun layoutRule(ctx: LayoutContext, heavy: Boolean): List<PdfDrawSlice> {
        val thickness = if (heavy) 1.8f else 0.6f
        val width = ctx.width
        return listOf(
            PdfDrawSlice(thickness + 2f, 0f) { canvas, y ->
                val paint = Paint().apply { color = if (heavy) Color.BLACK else SEPARATOR_COLOR; style = Paint.Style.FILL }
                canvas.drawRect(0f, y + 1f, width, y + 1f + thickness, paint)
            }
        )
    }

    // ---- text ----

    private fun metricsFor(style: PdfTextStyle, zoom: Int): Metrics {
        val body = PdfLayoutRules.columnFontPt(zoom)
        return when (style) {
            PdfTextStyle.TITLE -> Metrics(PdfLayoutRules.titleFontPt(zoom), true, false, true, 0f)
            PdfTextStyle.TEACHER_TAG -> Metrics(body * 1.1f, true, false, true, 0f)
            PdfTextStyle.BODY -> Metrics(body, false, false, false, 0f)
            PdfTextStyle.BOLD -> Metrics(body, true, false, false, 0f)
            PdfTextStyle.SUBTITLE -> Metrics(body * 1.1f, true, false, true, 0f)
            PdfTextStyle.HEADER_ROW -> Metrics(body * 1.05f, true, false, false, 0f)
            PdfTextStyle.STIMULUS -> Metrics(body, false, false, false, 0f)
            PdfTextStyle.ANSWER -> Metrics(body, false, false, false, INDENT_PT)
            PdfTextStyle.SOLUTION_HEADING -> Metrics(body, true, false, false, 0f)
            PdfTextStyle.SOLUTION -> Metrics(body, false, false, false, INDENT_PT)
            PdfTextStyle.NOTE -> Metrics(body * 0.92f, false, false, true, 0f, wholeLine = true) // upright: Bengali has no real italic
            PdfTextStyle.END_MARK -> Metrics(body, true, false, true, 0f)
        }
    }

    private fun paintFor(m: Metrics, bold: Boolean = m.bold): Paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
        color = Color.BLACK
        textSize = m.fontPt
        typeface = Typeface.create(
            Typeface.DEFAULT,
            when {
                bold && m.italic -> Typeface.BOLD_ITALIC
                bold -> Typeface.BOLD
                m.italic -> Typeface.ITALIC
                else -> Typeface.NORMAL
            },
        )
    }

    private suspend fun layoutText(ctx: LayoutContext, block: PdfBlock.Text, keepLast: Boolean): List<PdfDrawSlice> {
        val m = metricsFor(block.style, ctx.zoom)
        val paint = paintFor(m)
        val boldPaint = paintFor(m, bold = true)
        val hang = if (block.label.isNotEmpty()) boldPaint.measureText(block.label + " ") else 0f
        // the marks of a part get their own strip at the right edge; the header row's right text shares one line with its left text
        val gutter = if (block.right.isNotEmpty() && block.style != PdfTextStyle.HEADER_ROW) PdfLayoutRules.marksGutterPt(m.fontPt) else 0f
        val textLeft = m.indent + hang
        val availWidth = (ctx.width - textLeft - gutter).coerceAtLeast(MIN_TEXT_WIDTH)
        var pending: Decoration? =
            if (block.label.isNotEmpty() || block.right.isNotEmpty()) Decoration(block.label, block.right, boldPaint, m.indent, ctx.width) else null
        val slices = ArrayList<PdfDrawSlice>()

        /** The label / right text must stand on the first line: when that line is not a text line, it gets a line of its own. */
        fun flushDecoration() {
            val deco = pending ?: return
            pending = null
            slices += decorationOnlySlice(m, boldPaint, deco)
        }

        val runs = buildRenderRuns(tokenizeLatexText(block.text))
        runs.forEach { run ->
            when (run) {
                is LatexRenderRun.Block -> {
                    val formula = renderFormula(ctx, run.formula, m.fontPt, true, availWidth)
                    if (formula != null) {
                        flushDecoration()
                        slices += formulaSlice(formula, m, textLeft, availWidth)
                    } else {
                        val made = wrapLine(ctx, listOf(LatexSegment("$$" + run.formula + "$$", false)), m, paint, availWidth, textLeft, pending)
                        if (made.isNotEmpty()) pending = null
                        slices += made
                    }
                }
                is LatexRenderRun.Inline -> run.lines.forEach { line ->
                    if (line.isEmpty()) {
                        flushDecoration()
                        slices += blankSlice(m)
                    } else {
                        val made = wrapLine(ctx, line, m, paint, availWidth, textLeft, pending)
                        if (made.isNotEmpty()) pending = null
                        slices += made
                    }
                }
            }
        }
        flushDecoration()
        val keeps = PdfKeepRules.keepWithNext(slices.size, keepLast)
        return slices.mapIndexed { i, slice -> slice.withKeep(keeps[i]) }
    }

    private fun decorationOnlySlice(m: Metrics, paint: Paint, deco: Decoration): PdfDrawSlice {
        val fm = paint.fontMetrics
        val content = fm.descent - fm.ascent
        val height = maxOf(PdfLayoutRules.lineHeightPt(m.fontPt), content + 2f)
        val baseline = (height - content) / 2f - fm.ascent
        return PdfDrawSlice(height, 0f) { canvas, y -> deco.draw(canvas, y + baseline) }
    }

    private fun blankSlice(m: Metrics): PdfDrawSlice =
        PdfDrawSlice(PdfLayoutRules.lineHeightPt(m.fontPt), 0f) { _, _ -> }

    private fun formulaSlice(formula: PdfFormula, m: Metrics, textLeft: Float, avail: Float): PdfDrawSlice {
        val h = maxOf(PdfLayoutRules.lineHeightPt(m.fontPt), formula.heightPt + 4f)
        return PdfDrawSlice(h, 0f) { canvas, y ->
            val x = textLeft + (avail - formula.widthPt) / 2f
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
        textLeft: Float,
        deco: Decoration?,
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
        return lines.mapIndexed { lineIndex, line ->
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
            val startX = textLeft + if (m.centered) (availWidth - line.width) / 2f else 0f
            val decoration = if (lineIndex == 0) deco else null
            val plainLine = m.wholeLine && items.none { it is Piece.Formula }
            val lineText = if (plainLine) {
                items.joinToString("") { if (it is Piece.Word) it.text else if (it is Piece.Space) " " else "" }.trim()
            } else ""
            PdfDrawSlice(height, 0f) { canvas, y ->
                decoration?.draw(canvas, y + baseline)
                if (plainLine) {
                    // the whole line in one drawText: no per-word gaps or overlaps, each line centred by its own width
                    val w = paint.measureText(lineText)
                    val x0 = (textLeft + (availWidth - w) / 2f).coerceAtLeast(textLeft)
                    canvas.drawText(lineText, x0, y + baseline, paint)
                } else {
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

    private fun layoutImage(ctx: LayoutContext, imageId: String, label: String = ""): List<PdfDrawSlice> {
        val image = ctx.resolved.getOrPut(imageId) { resolveImage(ctx, imageId) }
        // a picture that opens the question carries the bold question number at the left edge; the picture hangs to its right
        val labelMetrics = metricsFor(PdfTextStyle.STIMULUS, ctx.zoom)
        val labelPaint = paintFor(labelMetrics, bold = true)
        val hang = if (label.isNotEmpty()) labelPaint.measureText(label + " ") else 0f
        val availWidth = (ctx.width - hang).coerceAtLeast(MIN_TEXT_WIDTH)
        val maxHeight = PdfLayoutRules.CONTENT_HEIGHT_PT * IMAGE_MAX_HEIGHT_FACTOR
        val scale = minOf(availWidth / image.widthPx, maxHeight / image.heightPx, 1f)
        val w = image.widthPx * scale
        val h = image.heightPx * scale
        val left = hang + (availWidth - w) / 2f
        val sliceHeight = maxOf(h, if (label.isNotEmpty()) labelMetrics.fontPt * 1.3f else 0f) + IMAGE_GAP
        val slice = PdfDrawSlice(sliceHeight, 0f) { canvas, y ->
            if (label.isNotEmpty()) canvas.drawText(label, 0f, y + labelMetrics.fontPt, labelPaint)
            val bitmap = decodeBounded(image.file, (w * PdfFormulaRenderer.PX_PER_PT).toInt(), (h * PdfFormulaRenderer.PX_PER_PT).toInt())
            if (bitmap != null) {
                try {
                    canvas.drawBitmap(bitmap, null, RectF(left, y, left + w, y + h), Paint(Paint.ANTI_ALIAS_FLAG or Paint.FILTER_BITMAP_FLAG))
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
