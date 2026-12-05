package com.questionbank.app

import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfExportFolder
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-30, decision 3 and step H: where a PDF goes and what it is called. */
class PdfExportFolderTest {
    @Test fun pathIsTheAgreedDownloadFolder() {
        assertEquals("/storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs", PdfExportFolder.DEFAULT_PATH)
        assertEquals(
            File("/storage/emulated/0/Download/00. QB Collection SQL/01. Pdfs/মডেল টেস্ট"),
            PdfExportFolder.categoryFolder("মডেল টেস্ট"),
        )
    }

    @Test fun categoryFolderUsesGivenRoot() {
        assertEquals(File("/tmp/x/Weekly"), PdfExportFolder.categoryFolder("Weekly", File("/tmp/x")))
    }

    @Test fun forbiddenCharactersBecomeADash() {
        assertEquals("পদার্থ-রসায়ন", PdfExportFolder.safeName("পদার্থ/রসায়ন"))
        assertEquals("a-b-c-d-e-f-g-h-i", PdfExportFolder.safeName("a/b\\c:d*e?f\"g<h>i"))
        assertEquals("a-b", PdfExportFolder.safeName("a|b"))
    }

    @Test fun nameStaysAsCloseAsPossible() {
        assertEquals("মডেল টেস্ট ২০২৬", PdfExportFolder.safeName("মডেল টেস্ট ২০২৬"))
        assertEquals("মডেল টেস্ট (সংশোধিত)", PdfExportFolder.safeName("মডেল টেস্ট (সংশোধিত)"))
    }

    @Test fun spacesAreSqueezedAndEdgesTrimmed() {
        assertEquals("a b", PdfExportFolder.safeName("  a   b  "))
        assertEquals("a", PdfExportFolder.safeName("a..."))
        assertEquals("a", PdfExportFolder.safeName(". a ."))
    }

    @Test fun emptyOrDotNamesFallBack() {
        assertEquals(PdfExportFolder.FALLBACK_NAME, PdfExportFolder.safeName(""))
        assertEquals(PdfExportFolder.FALLBACK_NAME, PdfExportFolder.safeName("   "))
        assertEquals(PdfExportFolder.FALLBACK_NAME, PdfExportFolder.safeName(".."))
        assertEquals("X", PdfExportFolder.safeName("", fallback = "X"))
    }

    @Test fun controlCharacterBecomesADash() {
        assertEquals("a-b", PdfExportFolder.safeName("a\nb"))
    }

    @Test fun longNameIsCutOnACharacterBoundary() {
        val long = "ক".repeat(200) // 3 bytes each
        val safe = PdfExportFolder.safeName(long)
        assertTrue(safe.toByteArray(Charsets.UTF_8).size <= 180)
        assertTrue(safe.all { it == 'ক' })
        assertEquals(60, safe.length)
    }

    @Test fun cutDoesNotSplitASurrogatePair() {
        val long = "😀".repeat(100) // 4 bytes each
        val safe = PdfExportFolder.safeName(long)
        assertTrue(safe.toByteArray(Charsets.UTF_8).size <= 180)
        assertEquals(45, safe.codePointCount(0, safe.length))
    }

    @Test fun baseNameIsShortNameDashTitle() {
        assertEquals("মডেল টেস্ট-১ - পদার্থবিজ্ঞান ১ম পত্র", PdfExportFolder.baseName("মডেল টেস্ট-১", "পদার্থবিজ্ঞান ১ম পত্র"))
    }

    @Test fun teacherCopiesEndWithTheOldAppsWord() {
        assertEquals("মডেল টেস্ট-১ - প্রশ্ন - উত্তরমালা", PdfExportFolder.baseName("মডেল টেস্ট-১", "প্রশ্ন", PdfAnswerMode.SHORT_ANSWERS))
        assertEquals("মডেল টেস্ট-১ - প্রশ্ন - সমাধান", PdfExportFolder.baseName("মডেল টেস্ট-১", "প্রশ্ন", PdfAnswerMode.FULL_SOLUTIONS))
        assertEquals("মডেল টেস্ট-১ - প্রশ্ন", PdfExportFolder.baseName("মডেল টেস্ট-১", "প্রশ্ন", PdfAnswerMode.QUESTIONS_ONLY))
    }

    @Test fun missingPartsAreLeftOut() {
        assertEquals("শুধু শিরোনাম", PdfExportFolder.baseName("", "শুধু শিরোনাম"))
        assertEquals("মডেল টেস্ট-২", PdfExportFolder.baseName("মডেল টেস্ট-২", "  "))
        assertEquals(PdfExportFolder.FALLBACK_NAME, PdfExportFolder.baseName("", ""))
        assertEquals("${PdfExportFolder.FALLBACK_NAME} - সমাধান", PdfExportFolder.baseName("", "", PdfAnswerMode.FULL_SOLUTIONS))
    }

    @Test fun slashInTitleDoesNotMakeASubfolder() {
        val name = PdfExportFolder.baseName("মডেল-১", "পদার্থ/রসায়ন")
        assertFalse(name.contains('/'))
        assertEquals("মডেল-১ - পদার্থ-রসায়ন", name)
    }

    @Test fun freeNameGetsPdfExtension() {
        assertEquals("a.pdf", PdfExportFolder.uniqueFileName("a", emptyList()))
        assertEquals("a.pdf", PdfExportFolder.uniqueFileName("a", listOf("b.pdf")))
    }

    @Test fun existingFileIsNeverReplaced() {
        assertEquals("a (২).pdf", PdfExportFolder.uniqueFileName("a", listOf("a.pdf")))
        assertEquals("a (৩).pdf", PdfExportFolder.uniqueFileName("a", listOf("a.pdf", "a (২).pdf")))
        assertEquals("a (২).pdf", PdfExportFolder.uniqueFileName("a", listOf("a.pdf", "a (৩).pdf"))) // first free number
    }

    @Test fun sameNameIgnoringCaseCounts() {
        assertEquals("Model (২).pdf", PdfExportFolder.uniqueFileName("Model", listOf("MODEL.PDF")))
    }

    @Test fun numberTenIsWrittenWithBengaliDigits() {
        val existing = listOf("a.pdf") + (2..9).map { "a (${"" + (0x09E6 + it).toChar()}).pdf" }
        assertEquals("a (১০).pdf", PdfExportFolder.uniqueFileName("a", existing))
    }
}
