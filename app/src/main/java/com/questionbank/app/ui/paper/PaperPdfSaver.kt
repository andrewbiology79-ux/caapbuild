package com.questionbank.app.ui.paper

import android.content.Context
import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBatchOutcome
import com.questionbank.app.domain.paper.PdfExportFolder
import com.questionbank.app.domain.paper.PdfPaperContent
import com.questionbank.app.domain.paper.PaperPreviewRules
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.ui.question.ImportStorageAccess
import java.io.File
import java.io.FileOutputStream
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The result of saving one paper as a PDF. [Failed.reason] is a Bengali sentence the screen can show as it is. */
sealed interface PdfSaveResult {
    data class Saved(val file: File) : PdfSaveResult

    /** [needsAccess] = the reason is the missing all-files permission (step H-2: the screen then offers the Settings page). */
    data class Failed(val reason: String, val needsAccess: Boolean = false) : PdfSaveResult
}

/** The same result as the batch rules know it (step H-2). */
fun PdfSaveResult.toBatchOutcome(): PdfBatchOutcome = when (this) {
    is PdfSaveResult.Saved -> PdfBatchOutcome.Saved(file.parent.orEmpty(), file.name)
    is PdfSaveResult.Failed -> PdfBatchOutcome.Failed(reason, needsAccess)
}

/** The Bengali messages of the PDF saver. */
object PdfSaveTexts {
    const val NO_ACCESS = "PDF সেভ করতে \"সব ফাইল\" অনুমতি লাগবে; অনুমতি দেওয়া নেই"
    const val NOT_FOUND = "প্রশ্নপত্রটি পাওয়া যায়নি"
    const val FOLDER_FAILED = "PDF-এর ফোল্ডার বানানো যায়নি"
    const val WRITE_FAILED = "PDF লেখা যায়নি"
    const val RENAME_FAILED = "PDF ফাইলের নাম বসানো যায়নি"

    fun failedWith(reason: String?): String = if (reason.isNullOrBlank()) WRITE_FAILED else "$WRITE_FAILED: $reason"
}

/**
 * Plan 2026-12-01, step H-1b: saves ONE paper as a PDF in
 * `<root>/<category name>/<short name> - <title>[ - উত্তরমালা|সমাধান].pdf` (root = [PdfExportFolder.rootFolder]).
 *
 *  - The all-files permission is checked first; without it nothing is written ([PdfSaveResult.Failed], with the reason).
 *  - The root and the category folder are made when they are missing.
 *  - A file of the same name is never replaced: the new one gets " (২)", " (৩)" ... ([PdfExportFolder.uniqueFileName]).
 *  - The PDF is written into a temporary file in the same folder first and renamed when complete, so a half-written PDF never
 *    stays under the final name; on any failure the temporary file is removed.
 * One paper at a time: step H-2 calls this once for the preview's button and once per paper for the list's [PDF] button (a run of
 * several papers goes through [com.questionbank.app.domain.paper.PdfBatchRules.run]).
 * [root] and [hasAccess] can be replaced by a test.
 */
object PaperPdfSaver {
    private const val TEMP_SUFFIX = ".part"

    suspend fun save(
        context: Context,
        repository: PaperRepository,
        paperId: String,
        mode: PdfAnswerMode,
        zoomPercent: Int = PaperPreviewRules.DEFAULT_ZOOM,
        root: File = PdfExportFolder.rootFolder(),
        hasAccess: () -> Boolean = { ImportStorageAccess.hasAllFilesAccess() },
    ): PdfSaveResult {
        if (!hasAccess()) return PdfSaveResult.Failed(PdfSaveTexts.NO_ACCESS, needsAccess = true)
        val loaded: LoadedPdfPaper? = try {
            PdfPaperLoader.load(repository, paperId)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            return PdfSaveResult.Failed(PdfSaveTexts.failedWith(e.message))
        }
        if (loaded == null) return PdfSaveResult.Failed(PdfSaveTexts.NOT_FOUND)

        val folder = PdfExportFolder.categoryFolder(loaded.input.categoryName, root)
        return withContext(Dispatchers.IO) {
            if (!(folder.isDirectory || folder.mkdirs() || folder.isDirectory)) {
                return@withContext PdfSaveResult.Failed(PdfSaveTexts.FOLDER_FAILED)
            }
            val existing = folder.list()?.toList().orEmpty()
            val name = PdfExportFolder.uniqueFileName(
                PdfExportFolder.baseName(loaded.input.shortName, loaded.input.header.title, mode),
                existing,
            )
            val target = File(folder, name)
            val temp = File(folder, "$name$TEMP_SUFFIX")
            try {
                val content = PdfPaperContent.build(loaded.input, mode)
                FileOutputStream(temp).use { out ->
                    PaperPdfWriter.write(context, content, loaded.images, zoomPercent, out)
                }
                if (!temp.renameTo(target)) {
                    temp.delete()
                    return@withContext PdfSaveResult.Failed(PdfSaveTexts.RENAME_FAILED)
                }
                PdfSaveResult.Saved(target)
            } catch (e: CancellationException) {
                temp.delete()
                throw e
            } catch (e: Exception) {
                temp.delete()
                PdfSaveResult.Failed(PdfSaveTexts.failedWith(e.message))
            } catch (e: LinkageError) {
                temp.delete()
                PdfSaveResult.Failed(PdfSaveTexts.failedWith(e.toString()))
            }
        }
    }
}
