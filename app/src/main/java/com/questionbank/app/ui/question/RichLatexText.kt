package com.questionbank.app.ui.question

import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.requiredSize
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.material3.Text
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.viewinterop.AndroidView
import com.questionbank.app.ui.theme.LocalBlockGapDp
import com.questionbank.app.ui.theme.LocalBreakGapDp
import com.questionbank.app.ui.theme.LocalLineSpacingMultiplier
import com.questionbank.app.ui.theme.LocalQuestionBodyTextSize
import com.questionbank.app.perf.QbPerf
import io.ratex.RaTeXView
import kotlinx.coroutines.CancellationException

/**
 * Offline native KaTeX-compatible rich-text renderer.
 * Every formula is independently horizontally scrollable; the scroll indicators are hidden. Formula
 * size is converted from Compose sp to RaTeX dp using the active system font scale. Ordinary text remains line-wrapped.
 * Writing "<br>" anywhere starts the following content on a new line (see LatexLineBreaks.kt).
 */
@Composable
fun RichLatexText(
    text: String,
    modifier: Modifier = Modifier,
    color: Color = Color(0xFF1B1F2A),
    fontSize: TextUnit = LocalQuestionBodyTextSize.current.sp,
    lineSpacingMultiplier: Float = LocalLineSpacingMultiplier.current,
    fontFamily: FontFamily? = null,
    fontWeight: FontWeight = FontWeight.Normal,
) {
    val segments = remember(text) { tokenizeLatexText(text) }
    val runs = remember(segments) { buildRenderRuns(segments) }
    // Settings: gap above/below a display formula. Text lines inside one paragraph are not affected by it.
    val blockGap = LocalBlockGapDp.current.dp
    Column(modifier = modifier, verticalArrangement = Arrangement.spacedBy(blockGap)) {
        runs.forEach { run ->
            when (run) {
                is LatexRenderRun.Inline -> InlineLatexRun(
                    lines = run.lines,
                    color = color,
                    fontSize = fontSize,
                    lineSpacingMultiplier = lineSpacingMultiplier,
                    fontFamily = fontFamily,
                    fontWeight = fontWeight,
                )
                is LatexRenderRun.Block -> ScrollableLatexFormula(
                    formula = run.formula,
                    color = color,
                    fontSize = fontSize,
                    displayMode = true,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun InlineLatexRun(
    lines: List<List<LatexSegment>>,
    color: Color,
    fontSize: TextUnit,
    lineSpacingMultiplier: Float,
    fontFamily: FontFamily?,
    fontWeight: FontWeight,
) {
    val density = LocalDensity.current
    // One FlowRow per visual line: a "<br>" always starts a fresh row below the previous one.
    // Settings: gap between lines that were split with the manual "<br>" marker (a normal single line is unaffected).
    Column(modifier = Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(LocalBreakGapDp.current.dp)) {
        lines.forEach { line ->
            if (line.isEmpty()) {
                // Deliberate blank line (two "<br>" in a row).
                Spacer(Modifier.fillMaxWidth().height(with(density) { (fontSize * lineSpacingMultiplier).toDp() }))
            } else {
                // FlowRow lets normal prose wrap while keeping each math expression as its own scroll target.
                val lineHasMath = line.any { it.math }
                FlowRow(
                    modifier = Modifier.fillMaxWidth(),
                    horizontalArrangement = Arrangement.spacedBy(0.dp),
                    verticalArrangement = Arrangement.spacedBy(0.dp),
                ) {
                    line.forEach { segment ->
                        if (segment.math) {
                            ScrollableLatexFormula(
                                formula = segment.content,
                                color = color,
                                fontSize = fontSize,
                                displayMode = false,
                                modifier = Modifier.align(Alignment.CenterVertically),
                            )
                        } else if (segment.content.isNotEmpty()) {
                            if (!lineHasMath) {
                                Text(
                                    text = segment.content,
                                    color = color,
                                    fontSize = fontSize,
                                    lineHeight = fontSize * lineSpacingMultiplier,
                                    fontFamily = fontFamily,
                                    fontWeight = fontWeight,
                                )
                            } else {
                                // A line with a formula: FlowRow cannot break one item, so the text goes in word by word and breaks
                                // between words (otherwise a whole sentence after a formula jumped to the next line).
                                splitProseForFlow(segment.content).forEach { piece ->
                                    when (piece) {
                                        is ProsePiece.Words -> Text(
                                            text = piece.text,
                                            color = color,
                                            fontSize = fontSize,
                                            lineHeight = fontSize * lineSpacingMultiplier,
                                            fontFamily = fontFamily,
                                            fontWeight = fontWeight,
                                        )
                                        // a full-width item without height: it only forces what follows onto a new line
                                        ProsePiece.LineBreak -> Spacer(Modifier.fillMaxWidth())
                                        ProsePiece.BlankLine -> Spacer(
                                            Modifier.fillMaxWidth().height(with(density) { (fontSize * lineSpacingMultiplier).toDp() }),
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One formula, scrollable sideways when it is wider than the line. The formula is drawn once into a bitmap ([FormulaBitmapRenderer]) that
 * is kept in [FormulaBitmapCache]: when a list item comes back on the screen the formula is there in the first frame, at its final size,
 * so the text around it does not move. Only when a formula cannot be drawn into a bitmap, the live RaTeX view ([LiveLatexFormula]) is used.
 */
@Composable
private fun ScrollableLatexFormula(
    formula: String,
    color: Color,
    fontSize: TextUnit,
    displayMode: Boolean,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val colorArgb = color.toArgb()
    val density = LocalDensity.current
    val fontScale = density.fontScale
    val fontSizeDp = formulaFontSizeDp(fontSize.value, fontScale)
    val cacheKey = remember(formula, fontSizeDp, displayMode, colorArgb, density.density, fontScale) {
        formulaCacheKey(formula, fontSizeDp, displayMode, colorArgb, density.density, fontScale)
    }
    val sizeKey = remember(formula, fontSizeDp, displayMode, density.density, fontScale) {
        formulaSizeKey(formula, fontSizeDp, displayMode, density.density, fontScale)
    }
    var drawn by remember(cacheKey) { mutableStateOf(FormulaBitmapCache.get(cacheKey)) }
    var bitmapFailed by remember(cacheKey) { mutableStateOf(false) }
    // What the layout holds while the picture is not there: the exact size when this formula was drawn before, else an estimate.
    val placeholder = remember(sizeKey) {
        val known = FormulaSizeIndex.get(sizeKey)
        formulaPlaceholder(known?.width, known?.height, density.density, formula, fontSizeDp, displayMode)
    }
    LaunchedEffect(cacheKey) {
        if (drawn == null) {
            val result = FormulaBitmapRenderer.render(context, formula, fontSizeDp, displayMode, colorArgb, cacheKey, sizeKey)
            if (result != null) {
                // How far the real size is from what was reserved: the layout shift this formula caused (0 when exact).
                QbPerf.eventLazy("formula_shift", null) {
                    val finalWidthDp = result.bitmap.width / density.density
                    val finalHeightDp = result.bitmap.height / density.density
                    "exact=${placeholder.exact} display=$displayMode " +
                        "dw=${placeholder.widthDp?.let { finalWidthDp - it }} dh=${finalHeightDp - placeholder.heightDp}"
                }
                drawn = result
            } else {
                bitmapFailed = true
            }
        }
    }
    val ready = drawn
    when {
        ready != null -> {
            val density = LocalDensity.current
            val widthDp = with(density) { ready.bitmap.width.toDp() }
            val heightDp = with(density) { ready.bitmap.height.toDp() }
            Box(modifier.horizontalScroll(rememberScrollState())) {
                Image(
                    bitmap = ready.bitmap.asImageBitmap(),
                    contentDescription = "গাণিতিক সূত্র",
                    modifier = Modifier.requiredSize(widthDp, heightDp),
                    contentScale = ContentScale.None,
                )
            }
        }
        bitmapFailed -> LiveLatexFormula(formula, color, fontSize, displayMode, modifier, fontSizeDp)
        // Reserve the final size on the first frame (exact when known, else an estimate of width and height) so the text around it
        // does not jump after the bitmap arrives. A display formula fills the line, so only its height is reserved.
        else -> Spacer(
            if (placeholder.widthDp != null) modifier.size(placeholder.widthDp.dp, placeholder.heightDp.dp)
            else modifier.height(placeholder.heightDp.dp),
        )
    }
}

/**
 * The live-view way (the fallback of [ScrollableLatexFormula] when a formula cannot be drawn into a bitmap):
 * RaTeX is hosted inside a native HorizontalScrollView so Android handles swipe gestures reliably.
 * Both native scrollbars are disabled; the formula keeps its system-scaled dp size and is never shrunk to fit the viewport.
 */
@Composable
private fun LiveLatexFormula(
    formula: String,
    color: Color,
    fontSize: TextUnit,
    displayMode: Boolean,
    modifier: Modifier = Modifier,
    fontSizeDp: Float,
) {
    val context = LocalContext.current
    val renderKey = remember(formula, fontSizeDp, displayMode, color) {
        listOf(formula, fontSizeDp, displayMode, color.toArgb())
    }
    var renderError by remember(formula, displayMode) { mutableStateOf(false) }

    if (renderError) {
        val fallback = if (displayMode) "\$\$${formula}\$\$" else "\$${formula}\$"
        Text(
            text = fallback,
            color = Color.Red,
            fontSize = fontSize,
            modifier = modifier.horizontalScroll(rememberScrollState()),
        )
    } else {
        AndroidView(
            factory = {
                HorizontalScrollView(context).apply {
                    isHorizontalScrollBarEnabled = false
                    isVerticalScrollBarEnabled = false
                    overScrollMode = View.OVER_SCROLL_NEVER
                    isFillViewport = false
                    clipToPadding = true
                    setPadding(0, 0, 0, 0)
                    addView(
                        RaTeXView(context),
                        FrameLayout.LayoutParams(
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                            ViewGroup.LayoutParams.WRAP_CONTENT,
                        ),
                    )
                }
            },
            modifier = modifier.heightIn(min = 1.dp),
            update = { scrollView ->
                // A changed formula/configuration starts at its left edge, not the previous offset.
                if (scrollView.tag != renderKey) {
                    scrollView.tag = renderKey
                    scrollView.scrollTo(0, 0)
                }
                val formulaView = scrollView.getChildAt(0) as? RaTeXView
                if (formulaView != null) {
                    try {
                        formulaView.latex = formula
                        formulaView.fontSize = fontSizeDp
                        formulaView.displayMode = displayMode
                        formulaView.color = color.toArgb()
                        formulaView.requestLayout()
                        scrollView.requestLayout()
                        // Explicitly keep indicators hidden after updates as well.
                        scrollView.isHorizontalScrollBarEnabled = false
                        scrollView.isVerticalScrollBarEnabled = false
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        renderError = true
                    } catch (_: LinkageError) {
                        renderError = true
                    }
                }
            },
        )
    }
}
