package com.questionbank.app

import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBatchEntry
import com.questionbank.app.domain.paper.PdfBatchOutcome
import com.questionbank.app.domain.paper.PdfBatchProgress
import com.questionbank.app.domain.paper.PdfBatchRules
import com.questionbank.app.domain.paper.PdfBatchTarget
import com.questionbank.app.domain.paper.PdfBatchTexts
import java.io.IOException
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step H-2: saving several papers as PDFs one after the other, and the Bengali texts of the PDF dialogs. Pure JVM. */
class PdfBatchRulesTest {
    private fun target(n: Int) = PdfBatchTarget("p$n", "মডেল টেস্ট-$n")
    private fun saved(folder: String, name: String) = PdfBatchOutcome.Saved(folder, name)
    private fun failed(reason: String, needsAccess: Boolean = false) = PdfBatchOutcome.Failed(reason, needsAccess)

    // ---- the run

    @Test
    fun everyPaperIsSavedInTheOrderOfTheTargets() {
        val seen = ArrayList<String>()
        val entries = runBlocking {
            PdfBatchRules.run(listOf(target(1), target(2), target(3)), save = { t ->
                seen += t.paperId
                saved("/d/${t.paperId}", "${t.paperId}.pdf")
            })
        }
        assertEquals(listOf("p1", "p2", "p3"), seen)
        assertEquals(listOf("p1", "p2", "p3"), entries.map { it.target.paperId })
        assertTrue(entries.all { it.outcome is PdfBatchOutcome.Saved })
    }

    @Test
    fun aFailedPaperDoesNotStopTheOthers() {
        val entries = runBlocking {
            PdfBatchRules.run(listOf(target(1), target(2), target(3)), save = { t ->
                if (t.paperId == "p2") failed("প্রশ্নপত্রটি পাওয়া যায়নি") else saved("/d", "${t.paperId}.pdf")
            })
        }
        assertEquals(3, entries.size)
        assertTrue(entries[0].outcome is PdfBatchOutcome.Saved)
        assertEquals(failed("প্রশ্নপত্রটি পাওয়া যায়নি"), entries[1].outcome)
        assertTrue(entries[2].outcome is PdfBatchOutcome.Saved)
    }

    @Test
    fun anExceptionOfOnePaperBecomesAFailureWithItsMessageAndTheRunGoesOn() {
        val entries = runBlocking {
            PdfBatchRules.run(listOf(target(1), target(2)), save = { t ->
                if (t.paperId == "p1") throw IOException("জায়গা নেই") else saved("/d", "p2.pdf")
            })
        }
        val first = entries[0].outcome as PdfBatchOutcome.Failed
        assertEquals("${PdfBatchRules.UNKNOWN_FAILURE}: জায়গা নেই", first.reason)
        assertFalse(first.needsAccess)
        assertTrue(entries[1].outcome is PdfBatchOutcome.Saved)
    }

    @Test
    fun anExceptionWithoutAMessageStillGivesAReason() {
        val entries = runBlocking {
            PdfBatchRules.run(listOf(target(1)), save = { throw IllegalStateException() })
        }
        assertEquals(PdfBatchRules.UNKNOWN_FAILURE, (entries.single().outcome as PdfBatchOutcome.Failed).reason)
    }

    @Test
    fun aCancellationStopsTheRunAndIsNotTurnedIntoAFailure() {
        val seen = ArrayList<String>()
        var finished = false
        try {
            runBlocking {
                PdfBatchRules.run(listOf(target(1), target(2), target(3)), save = { t ->
                    seen += t.paperId
                    if (t.paperId == "p2") throw CancellationException("stop")
                    saved("/d", "${t.paperId}.pdf")
                })
                finished = true
            }
        } catch (_: CancellationException) {
            // expected: the cancellation goes through the run
        }
        assertFalse("the run went on after the cancellation", finished)
        assertEquals(listOf("p1", "p2"), seen)
    }

    @Test
    fun anEmptyRunReportsOnceAndReturnsNothing() {
        val progress = ArrayList<PdfBatchProgress>()
        val entries = runBlocking { PdfBatchRules.run(emptyList(), save = { saved("/d", "x.pdf") }, onProgress = { progress += it }) }
        assertTrue(entries.isEmpty())
        assertEquals(1, progress.size)
        assertEquals(0, progress[0].total)
        assertNull(progress[0].current)
    }

    @Test
    fun progressCountsFinishedPapersAndNamesTheNextOne() {
        val progress = ArrayList<PdfBatchProgress>()
        runBlocking {
            PdfBatchRules.run(listOf(target(1), target(2), target(3)), save = { saved("/d", "x.pdf") }, onProgress = { progress += it })
        }
        // before the first paper, then after each of the three
        assertEquals(listOf(0, 1, 2, 3), progress.map { it.done })
        assertTrue(progress.all { it.total == 3 })
        assertEquals(listOf("p1", "p2", "p3", null), progress.map { it.current?.paperId })
        assertEquals(listOf(0, 1, 2, 3), progress.map { it.entries.size })
    }

    @Test
    fun theEntriesOfAProgressReportDoNotChangeLater() {
        val progress = ArrayList<PdfBatchProgress>()
        runBlocking { PdfBatchRules.run(listOf(target(1), target(2)), save = { saved("/d", "x.pdf") }, onProgress = { progress += it }) }
        assertEquals(1, progress[1].entries.size)
        assertEquals(2, progress[2].entries.size)
    }

    // ---- labels, summary, folders

    @Test
    fun aPaperLabelIsShortNameAndTitleWhicheverExist() {
        assertEquals("মডেল টেস্ট-১ - রসায়ন", PdfBatchRules.labelOf(" মডেল টেস্ট-১ ", " রসায়ন "))
        assertEquals("রসায়ন", PdfBatchRules.labelOf("", "রসায়ন"))
        assertEquals("মডেল টেস্ট-১", PdfBatchRules.labelOf("মডেল টেস্ট-১", ""))
        assertEquals("প্রশ্নপত্র", PdfBatchRules.labelOf("", " "))
    }

    private fun entry(n: Int, outcome: PdfBatchOutcome) = PdfBatchEntry(target(n), outcome)

    @Test
    fun theSummarySplitsSavedFromFailedAndCountsTheOnesNeverStarted() {
        val entries = listOf(entry(1, saved("/d/a", "1.pdf")), entry(2, failed("x")), entry(3, saved("/d/b", "3.pdf")))
        val summary = PdfBatchRules.summarize(entries, total = 5)
        assertEquals(listOf("p1", "p3"), summary.saved.map { it.target.paperId })
        assertEquals(listOf("p2"), summary.failed.map { it.target.paperId })
        assertEquals(2, summary.notStarted)
        assertEquals(0, PdfBatchRules.summarize(entries).notStarted)
        assertEquals(0, PdfBatchRules.summarize(entries, total = 1).notStarted)
    }

    @Test
    fun theFoldersOfSavedFilesAreListedOnceInTheOrderTheyWereUsed() {
        val entries = listOf(
            entry(1, saved("/d/ক", "1.pdf")),
            entry(2, failed("x")),
            entry(3, saved("/d/খ", "3.pdf")),
            entry(4, saved("/d/ক", "4.pdf")),
        )
        assertEquals(listOf("/d/ক", "/d/খ"), PdfBatchRules.savedFolders(entries))
        assertTrue(PdfBatchRules.savedFolders(listOf(entry(1, failed("x")))).isEmpty())
    }

    @Test
    fun aMissingPermissionIsRecognisedOnlyWhenEveryPaperFailedForIt() {
        val noAccess = failed("অনুমতি নেই", needsAccess = true)
        assertTrue(PdfBatchRules.isNoAccess(listOf(entry(1, noAccess), entry(2, noAccess))))
        assertFalse(PdfBatchRules.isNoAccess(listOf(entry(1, noAccess), entry(2, failed("অন্য কারণ")))))
        assertFalse(PdfBatchRules.isNoAccess(listOf(entry(1, noAccess), entry(2, saved("/d", "2.pdf")))))
        assertFalse(PdfBatchRules.isNoAccess(emptyList()))
    }

    // ---- texts

    @Test
    fun theProgressLineIsTwoBengaliNumbers() {
        assertEquals("০ / ৫", PdfBatchTexts.progressLine(0, 5))
        assertEquals("২ / ৫", PdfBatchTexts.progressLine(2, 5))
        assertEquals("১২ / ২০", PdfBatchTexts.progressLine(12, 20))
    }

    private fun summaryOf(savedCount: Int, failedCount: Int, total: Int = savedCount + failedCount): String {
        val entries = (1..savedCount).map { entry(it, saved("/d", "$it.pdf")) } + (1..failedCount).map { entry(100 + it, failed("x")) }
        return PdfBatchTexts.summaryLine(PdfBatchRules.summarize(entries, total))
    }

    @Test
    fun theSummaryLineSaysHowManySavedAndHowManyDidNot() {
        assertEquals("৩টি সেভ হয়েছে", summaryOf(3, 0))
        assertEquals("২টি সেভ হয়েছে, ১টি হয়নি", summaryOf(2, 1))
        assertEquals("একটিও সেভ হয়নি", summaryOf(0, 2))
        assertEquals("কিছুই সেভ হয়নি", summaryOf(0, 0, total = 0))
    }

    @Test
    fun aStoppedRunSaysHowManyWereNotStarted() {
        assertEquals("২টি সেভ হয়েছে; থামানোর কারণে ৩টি শুরু হয়নি", summaryOf(2, 0, total = 5))
        assertEquals("২টি সেভ হয়েছে, ১টি হয়নি; থামানোর কারণে ১টি শুরু হয়নি", summaryOf(2, 1, total = 4))
    }

    @Test
    fun theOptionsSubjectNamesASinglePaperOrCountsSeveral() {
        assertEquals("মডেল টেস্ট-১ - রসায়ন", PdfBatchTexts.optionsSubject(1, "মডেল টেস্ট-১ - রসায়ন"))
        assertTrue(PdfBatchTexts.optionsSubject(3).startsWith("৩টি প্রশ্নপত্র"))
        // a single paper without a label is still counted
        assertTrue(PdfBatchTexts.optionsSubject(1, null).startsWith("১টি প্রশ্নপত্র"))
    }

    @Test
    fun everyCopyHasItsOwnBengaliLabel() {
        val labels = PdfAnswerMode.entries.map { PdfBatchTexts.modeLabel(it) }
        assertEquals(listOf("শুধু প্রশ্ন", "প্রশ্ন + সংক্ষিপ্ত উত্তর", "প্রশ্ন + পূর্ণ সমাধান"), labels)
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun aSavedPathAndAFailureLineAreReadable() {
        assertEquals("/d/ক/১.pdf", PdfBatchTexts.savedPathLine("/d/ক", "১.pdf"))
        assertEquals("মডেল টেস্ট-১ — প্রশ্নপত্রটি পাওয়া যায়নি", PdfBatchTexts.failureLine("মডেল টেস্ট-১", "প্রশ্নপত্রটি পাওয়া যায়নি"))
    }

    @Test
    fun savedFilesGiveTheNameAndTheFullPathForTheOpenButtonAndSkipFailures() {
        val entries = listOf(
            entry(1, saved("/storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs/মডেল টেস্ট", "মডেল টেস্ট-১ - ক.pdf")),
            entry(2, failed("কারণ")),
            entry(3, saved("/x/y", "ঘ.pdf")),
        )
        val files = PdfBatchRules.savedFiles(entries)
        assertEquals(2, files.size)
        assertEquals("মডেল টেস্ট-১ - ক.pdf", files[0].fileName)
        assertEquals("/storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs/মডেল টেস্ট/মডেল টেস্ট-১ - ক.pdf", files[0].path)
        assertEquals("/x/y/ঘ.pdf", files[1].path)
        assertTrue(PdfBatchRules.savedFiles(listOf(entry(1, failed("কারণ")))).isEmpty())
    }

    @Test
    fun theOpenButtonAsksForAPdfViewerAndHasBengaliMessages() {
        assertEquals("application/pdf", PdfBatchRules.PDF_MIME)
        assertEquals("খুলুন", PdfBatchTexts.BTN_OPEN)
        assertTrue(PdfBatchTexts.OPEN_NO_APP.isNotBlank() && PdfBatchTexts.OPEN_MISSING.isNotBlank() && PdfBatchTexts.OPEN_FAILED.isNotBlank())
    }
}
