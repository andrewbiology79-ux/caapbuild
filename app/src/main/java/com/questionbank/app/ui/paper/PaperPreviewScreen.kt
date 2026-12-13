package com.questionbank.app.ui.paper

import android.widget.Toast
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.foundation.layout.size
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.LifecycleOwner
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.paper.PaperPreviewTexts
import com.questionbank.app.domain.paper.PdfBatchTexts
import com.questionbank.app.domain.paper.PreviewHeader
import com.questionbank.app.ui.components.AppHeader
import com.questionbank.app.ui.question.RichLatexText

// The sheet is always white paper with dark ink, also in the dark theme (it shows what will be printed).
private val DeskColor = Color(0xFFDADCE2)
private val PaperColor = Color.White
private val InkColor = Color(0xFF111111)
private val InkSoftColor = Color(0xFF555555)
private val RuleColor = Color(0xFFB8BBC4)

/**
 * Plan 2026-12-01, step G: the A4-style view of one question paper, opened from a card in the Create list. A white sheet (title,
 * subject line, time, full marks, note, then every question: number, stimulus once, pictures, ক/খ/গ/ঘ with their marks) drawn with
 * [RichLatexText], so formulas look as they will in the PDF. Header: text smaller / larger (not remembered, starts at 100 %),
 * and a ⋮ menu with "সম্পাদনা" (opens the editor) and "মুছুন" (asks first). Step H-2: the PDF button under the header asks which copy
 * (questions only / with short answers / with full solutions) and the text size (it starts at the zoom shown), saves the PDF, and
 * shows the file's path or the reason it failed.
 * [lifecycleOwner] is the screen's navigation entry: the page is read again every time it comes back to the front, so a paper
 * saved in the editor shows its new state here.
 */
@Composable
fun PaperPreviewScreen(
    viewModel: PaperPreviewViewModel,
    lifecycleOwner: LifecycleOwner,
    onBack: () -> Unit,
    onEdit: () -> Unit,
) {
    val state by viewModel.state.collectAsState()
    val message by viewModel.message.collectAsState()
    val pdfState by viewModel.pdf.collectAsState()
    val context = LocalContext.current

    var zoom by rememberSaveable { mutableStateOf(PaperPreviewRules.DEFAULT_ZOOM) }
    var menuOpen by remember { mutableStateOf(false) }
    var deleteAsk by rememberSaveable { mutableStateOf(false) }
    var pdfOptionsOpen by rememberSaveable { mutableStateOf(false) }

    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event -> if (event == Lifecycle.Event.ON_RESUME) viewModel.reload() }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }

    LaunchedEffect(message) {
        message?.let {
            Toast.makeText(context, it, Toast.LENGTH_SHORT).show()
            viewModel.consumeMessage()
        }
    }

    val preview = state.preview
    Column(modifier = Modifier.fillMaxSize()) {
        AppHeader(
            title = preview?.header?.let { PaperPreviewRules.titleText(it) } ?: com.questionbank.app.domain.paper.PaperEditorTexts.SCREEN_TITLE_FALLBACK,
            onBack = onBack,
            actions = {
                if (preview != null) {
                    TextButton(
                        enabled = PaperPreviewRules.canZoomOut(zoom),
                        onClick = { zoom = PaperPreviewRules.zoomOut(zoom) },
                        modifier = Modifier.semantics { contentDescription = PaperPreviewTexts.ZOOM_SMALLER },
                    ) { Text("A−", color = headerInk(PaperPreviewRules.canZoomOut(zoom)), fontSize = 14.sp, fontWeight = FontWeight.Bold) }
                    TextButton(
                        enabled = PaperPreviewRules.canZoomIn(zoom),
                        onClick = { zoom = PaperPreviewRules.zoomIn(zoom) },
                        modifier = Modifier.semantics { contentDescription = PaperPreviewTexts.ZOOM_LARGER },
                    ) { Text("A+", color = headerInk(PaperPreviewRules.canZoomIn(zoom)), fontSize = 16.sp, fontWeight = FontWeight.Bold) }
                    Box {
                        IconButton(onClick = { menuOpen = true }, modifier = Modifier.semantics { contentDescription = "আরও বিকল্প" }) {
                            Text("⋮", color = Color.White, fontWeight = FontWeight.Bold, fontSize = 20.sp)
                        }
                        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(PaperPreviewTexts.BTN_EDIT) },
                                onClick = {
                                    menuOpen = false
                                    onEdit()
                                },
                            )
                            DropdownMenuItem(
                                text = { Text(PaperPreviewTexts.BTN_DELETE, color = MaterialTheme.colorScheme.error) },
                                onClick = {
                                    menuOpen = false
                                    deleteAsk = true
                                },
                            )
                        }
                    }
                }
            },
        )

        when {
            state.loading -> Box(Modifier.weight(1f).fillMaxWidth(), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
            preview == null -> Box(Modifier.weight(1f).fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) {
                Text(PaperPreviewTexts.NOT_FOUND, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
            else -> Column(Modifier.weight(1f).fillMaxWidth()) {
                PdfStrip(saving = pdfState is PreviewPdfState.Saving, onClick = { pdfOptionsOpen = true })
                Sheet(preview = preview, zoom = zoom, modifier = Modifier.weight(1f).fillMaxWidth())
            }
        }
    }

    if (pdfOptionsOpen && preview != null) {
        PdfOptionsDialog(
            subject = PdfBatchTexts.optionsSubject(1, PaperPreviewRules.titleText(preview.header)),
            initialZoom = zoom,
            onConfirm = { mode, size ->
                pdfOptionsOpen = false
                viewModel.savePdf(mode, size)
            },
            onDismiss = { pdfOptionsOpen = false },
        )
    }
    (pdfState as? PreviewPdfState.Done)?.let { done ->
        PdfSingleResultDialog(result = done.result, onClose = { viewModel.dismissPdfResult() })
    }

    if (deleteAsk) {
        AlertDialog(
            onDismissRequest = { deleteAsk = false },
            title = { Text(PaperPreviewTexts.DELETE_TITLE) },
            text = { Text(PaperPreviewTexts.DELETE_BODY) },
            confirmButton = {
                TextButton(
                    enabled = !state.deleting,
                    onClick = {
                        deleteAsk = false
                        viewModel.delete(onDeleted = onBack)
                    },
                ) { Text(PaperPreviewTexts.DELETE_CONFIRM, color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteAsk = false }) { Text(PaperPreviewTexts.CANCEL) } },
        )
    }
}

private fun headerInk(enabled: Boolean): Color = if (enabled) Color.White else Color.White.copy(alpha = 0.4f)

/** The PDF button of this screen (step H-2): opens the options dialog; while a file is being saved it shows a small spinner and waits. */
@Composable
private fun PdfStrip(saving: Boolean, onClick: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceVariant.copy(alpha = 0.5f))
            .padding(horizontal = 12.dp, vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        OutlinedButton(enabled = !saving, onClick = onClick) { Text(PaperPreviewTexts.BTN_PDF, fontSize = 12.sp) }
        if (saving) {
            CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
            Text(PaperPreviewTexts.PDF_SAVING, color = MaterialTheme.colorScheme.onSurfaceVariant, fontSize = 11.sp)
        }
    }
}

/**
 * The grey desk with the white sheet on it. The list is lazy (a long paper has many formulas); the sheet's white and its side
 * margins are drawn by every row, so the rows read as one continuous page. Real page breaks come with the PDF.
 */
@Composable
private fun Sheet(preview: LoadedPaperPreview, zoom: Int, modifier: Modifier) {
    val fontSp = PaperPreviewRules.fontSizeSp(zoom).sp
    val cards = preview.cards
    LazyColumn(
        modifier = modifier.background(DeskColor),
        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 12.dp),
    ) {
        item(key = "head") { SheetHead(preview.header, fontSp) }
        if (cards.isEmpty()) {
            item(key = "empty") {
                SheetRow {
                    Text(
                        PaperPreviewTexts.EMPTY,
                        color = InkSoftColor,
                        fontSize = fontSp,
                        modifier = Modifier.fillMaxWidth().padding(vertical = 24.dp),
                        textAlign = TextAlign.Center,
                    )
                }
            }
        }
        itemsIndexed(cards, key = { _, loaded -> loaded.card.itemId }) { index, loaded ->
            SheetQuestion(index = index, loaded = loaded, fontSp = fontSp)
        }
        item(key = "foot") { SheetFoot(PaperPreviewRules.footerText(cards.map { it.card }), fontSp) }
    }
}

/** One row of the sheet: white, with the page's side margins. */
@Composable
private fun SheetRow(content: @Composable () -> Unit) {
    Box(modifier = Modifier.fillMaxWidth().background(PaperColor).padding(horizontal = 16.dp)) { content() }
}

@Composable
private fun SheetHead(header: PreviewHeader, fontSp: TextUnit) {
    val duration = PaperPreviewRules.durationLine(header)
    val fullMarks = PaperPreviewRules.fullMarksLine(header)
    val note = PaperPreviewRules.noteLine(header)
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(PaperColor, RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
            .padding(start = 16.dp, end = 16.dp, top = 20.dp, bottom = 8.dp),
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(
                PaperPreviewRules.titleText(header),
                color = InkColor,
                fontSize = fontSp * 1.3f,
                fontWeight = FontWeight.Bold,
                textAlign = TextAlign.Center,
                modifier = Modifier.fillMaxWidth(),
            )
            if (header.subjectLine.isNotBlank()) {
                Text(
                    header.subjectLine.trim(),
                    color = InkColor,
                    fontSize = fontSp * 1.1f,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
            if (duration.isNotEmpty() || fullMarks.isNotEmpty()) {
                Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text(duration, color = InkColor, fontSize = fontSp)
                    Text(fullMarks, color = InkColor, fontSize = fontSp)
                }
            }
            HorizontalDivider(color = RuleColor)
            if (note.isNotEmpty()) {
                Text(
                    note,
                    color = InkSoftColor,
                    fontSize = fontSp * 0.92f,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.fillMaxWidth(),
                )
            }
        }
    }
}

@Composable
private fun SheetQuestion(index: Int, loaded: LoadedPreviewCard, fontSp: TextUnit) {
    val card = loaded.card
    val showPartMarks = PaperPreviewRules.showPartMarks(card)
    SheetRow {
        Row(modifier = Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(PaperPreviewRules.numberLabel(index), color = InkColor, fontSize = fontSp, fontWeight = FontWeight.Bold)
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                loaded.topStimulusImages.forEach { image -> PaperImageThumbnail(image) }
                if (card.stimulus.isNotBlank()) {
                    RichLatexText(
                        text = card.stimulus,
                        color = InkColor,
                        fontSize = fontSp,
                        modifier = Modifier
                            .fillMaxWidth()
                            .border(0.8.dp, RuleColor, RoundedCornerShape(4.dp))
                            .padding(8.dp),
                    )
                }
                loaded.stimulusImages.forEach { image -> PaperImageThumbnail(image) }
                when {
                    card.questionOverride != null -> {
                        RichLatexText(text = card.questionOverride, color = InkColor, fontSize = fontSp)
                        Text(PaperPreviewRules.cardTotalText(card), color = InkSoftColor, fontSize = fontSp * 0.9f, modifier = Modifier.align(Alignment.End))
                    }
                    card.parts.isEmpty() -> Text(PaperPreviewTexts.UNREADABLE, color = InkSoftColor, fontSize = fontSp)
                    else -> {
                        card.parts.forEach { part ->
                            Row(modifier = Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val label = PaperPreviewRules.partLabel(part.label)
                                if (label.isNotEmpty()) Text(label, color = InkColor, fontSize = fontSp, fontWeight = FontWeight.SemiBold)
                                RichLatexText(text = part.text, color = InkColor, fontSize = fontSp, modifier = Modifier.weight(1f))
                                if (showPartMarks) Text(PaperPreviewRules.partMarksText(part.marks), color = InkColor, fontSize = fontSp)
                            }
                        }
                        if (!showPartMarks) {
                            Text(PaperPreviewRules.cardTotalText(card), color = InkSoftColor, fontSize = fontSp * 0.9f, modifier = Modifier.align(Alignment.End))
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun SheetFoot(text: String, fontSp: TextUnit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .background(PaperColor, RoundedCornerShape(bottomStart = 4.dp, bottomEnd = 4.dp))
            .padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 20.dp),
    ) {
        if (text.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                HorizontalDivider(color = RuleColor)
                Text(text, color = InkSoftColor, fontSize = fontSp * 0.92f, modifier = Modifier.fillMaxWidth(), textAlign = TextAlign.End)
            }
        }
    }
}
