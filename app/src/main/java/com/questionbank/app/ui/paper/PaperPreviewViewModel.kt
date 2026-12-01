package com.questionbank.app.ui.paper

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.paper.PaperPreviewTexts
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.repository.PaperRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

data class PaperPreviewUiState(
    val loading: Boolean = true,
    val notFound: Boolean = false,
    val preview: LoadedPaperPreview? = null,
    val deleting: Boolean = false,
)

/** Step H-2: the PDF button of the preview. [Saving] = the file is being drawn; [Done] holds the result for the result dialog. */
sealed interface PreviewPdfState {
    data object Idle : PreviewPdfState
    data object Saving : PreviewPdfState
    data class Done(val result: PdfSaveResult) : PreviewPdfState
}

/**
 * Plan 2026-12-01, step G: the A4 preview of one saved paper. It only reads, except for the delete. The screen calls [reload]
 * every time it comes back to the front (after the editor saved, the preview shows the new state); the old page stays on screen
 * while a reload runs, so nothing flickers.
 * Step H-2: [savePdf] saves this paper as a PDF through [pdfSaver] (mode + text size -> result); the preview itself stays unchanged.
 */
class PaperPreviewViewModel(
    private val repository: PaperRepository,
    private val paperId: String,
    private val pdfSaver: (suspend (PdfAnswerMode, Int) -> PdfSaveResult)? = null,
) : ViewModel() {
    private val uiState = MutableStateFlow(PaperPreviewUiState())
    val state: StateFlow<PaperPreviewUiState> = uiState

    private val messageFlow = MutableStateFlow<String?>(null)
    val message: StateFlow<String?> = messageFlow

    private var loadJob: Job? = null

    private val pdfFlow = MutableStateFlow<PreviewPdfState>(PreviewPdfState.Idle)
    val pdf: StateFlow<PreviewPdfState> = pdfFlow

    /** Saves this paper as a PDF (the copy and text size chosen in the dialog). Ignored while a save runs. */
    fun savePdf(mode: PdfAnswerMode, zoomPercent: Int) {
        val saver = pdfSaver ?: return
        if (pdfFlow.value is PreviewPdfState.Saving) return
        pdfFlow.value = PreviewPdfState.Saving
        viewModelScope.launch {
            val result: PdfSaveResult = try {
                saver(mode, zoomPercent)
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                PdfSaveResult.Failed(PdfSaveTexts.failedWith(error.message))
            }
            pdfFlow.value = PreviewPdfState.Done(result)
        }
    }

    /** The result dialog was closed. */
    fun dismissPdfResult() {
        if (pdfFlow.value is PreviewPdfState.Done) pdfFlow.value = PreviewPdfState.Idle
    }

    fun consumeMessage() {
        messageFlow.value = null
    }

    /** Reads the paper again. A newer call replaces a running one. */
    fun reload() {
        loadJob?.cancel()
        loadJob = viewModelScope.launch {
            try {
                val preview = PaperPreviewLoader.load(repository, paperId)
                uiState.update { current ->
                    if (preview == null) current.copy(loading = false, notFound = true, preview = null)
                    else current.copy(loading = false, notFound = false, preview = preview)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                // A failed re-read keeps the page that is already shown; only a first load that fails shows "not found".
                uiState.update { current ->
                    if (current.preview == null) current.copy(loading = false, notFound = true) else current.copy(loading = false)
                }
                messageFlow.value = PaperPreviewTexts.loadFailed(error.message)
            }
        }
    }

    /** Deletes this paper (the bank's questions stay). [onDeleted] runs after a successful delete. */
    fun delete(onDeleted: () -> Unit) {
        if (uiState.value.deleting) return
        uiState.update { it.copy(deleting = true) }
        viewModelScope.launch {
            try {
                val deleted = repository.deletePapersByIds(listOf(paperId))
                uiState.update { it.copy(deleting = false) }
                if (deleted > 0) {
                    messageFlow.value = PaperPreviewTexts.DELETED
                    onDeleted()
                } else {
                    messageFlow.value = PaperPreviewTexts.deleteFailed(null)
                }
            } catch (error: Exception) {
                if (error is CancellationException) throw error
                uiState.update { it.copy(deleting = false) }
                messageFlow.value = PaperPreviewTexts.deleteFailed(error.message)
            }
        }
    }

    companion object {
        fun factory(repository: PaperRepository, paperId: String, pdfSaver: (suspend (PdfAnswerMode, Int) -> PdfSaveResult)? = null) =
            viewModelFactory { initializer { PaperPreviewViewModel(repository, paperId, pdfSaver) } }
    }
}
