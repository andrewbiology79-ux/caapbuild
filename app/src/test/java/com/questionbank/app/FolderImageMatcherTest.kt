package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportDocument
import com.questionbank.app.domain.cqimport.ImportParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 3 of the plan 2026-11-29: matching JSON picture names with folder file names (plan part 4 and 5). Pure JVM. */
class FolderImageMatcherTest {
    private fun doc(vararg questions: String): ImportDocument {
        val r = CqImportParser.parse("""{"version":1,"questions":[${questions.joinToString(",")}]}""")
        return (r as ImportParseResult.Success).document
    }

    private fun q(id: String, stimFile: String? = null, solFile: String? = null): String {
        val stim = if (stimFile == null) "" else """"stimulus":{"text":"u","images":[{"file":"$stimFile","placement":"TOP"}]},"""
        val sol = if (solFile == null) "" else ""","solution":[{"type":"image","file":"$solFile"}]"""
        return """{"id":"$id",$stim"ga":{"text":"a"$sol}}"""
    }

    @Test fun everyPictureFoundGivesNoIssueAndIsResolved() {
        val r = FolderImageMatcher.check(doc(q("q1", "q1_stim_top_1.png", "q1_ga_sol_1.jpg")), listOf("q1_stim_top_1.png", "q1_ga_sol_1.jpg", "questions.json"))
        assertEquals(0, r.document.errorCount)
        assertEquals(0, r.document.warningCount)
        assertTrue(r.document.fileIssues.isEmpty())
        assertEquals(mapOf("q1_stim_top_1.png" to "q1_stim_top_1.png", "q1_ga_sol_1.jpg" to "q1_ga_sol_1.jpg"), r.resolved)
    }

    @Test fun caseDifferencesStillMatchAndTheRealNameIsKept() {
        val r = FolderImageMatcher.check(doc(q("q1", "q1_stim_top_1.png")), listOf("Q1_STIM_TOP_1.PNG"))
        assertEquals(0, r.document.errorCount)
        assertEquals("Q1_STIM_TOP_1.PNG", r.resolved["q1_stim_top_1.png"])
    }

    @Test fun bengaliNamesMatchWhateverTheUnicodeForm() {
        // The letter "ড়" as one character (U+09DC) vs "ড" + nukta (U+09A1 U+09BC): both become the same text in NFC.
        val composed = "\u09DC\u09BF.png"
        val decomposed = "\u09A1\u09BC\u09BF.png"
        val r = FolderImageMatcher.check(doc(q("q1", composed)), listOf(decomposed))
        assertEquals(0, r.document.errorCount)
        assertEquals(decomposed, r.resolved[FolderImageMatcher.key(composed)])
    }

    @Test fun aMissingPictureIsAnErrorOnThatQuestionOnly() {
        val d = doc(q("q1", "a.png"), q("q2", "b.png"))
        val r = FolderImageMatcher.check(d, listOf("b.png"))
        assertTrue(r.document.questions[0].hasErrors)
        assertFalse(r.document.questions[1].hasErrors)
        assertTrue(r.document.questions[0].issues.single().message.contains("a.png"))
        assertEquals(1, r.document.errorCount)
        assertFalse(r.resolved.containsKey("a.png"))
    }

    @Test fun twoFolderFilesForOneNameIsAnError() {
        val r = FolderImageMatcher.check(doc(q("q1", "a.png")), listOf("a.png", "A.PNG"))
        assertTrue(r.document.questions.single().hasErrors)
        assertTrue(r.document.questions.single().issues.single().message.contains("একাধিক"))
        assertTrue(r.resolved.isEmpty())
    }

    @Test fun aNonImageTypeInTheJsonIsAnErrorAndNonImageFilesInTheFolderAreIgnored() {
        val r = FolderImageMatcher.check(doc(q("q1", "a.gif")), listOf("a.gif", "notes.txt", "questions.json"))
        assertTrue(r.document.questions.single().issues.single().message.contains("সমর্থিত নয়"))
        // a.gif is not an image type, so it is not reported as an unused picture either.
        assertTrue(r.document.fileIssues.isEmpty())
    }

    @Test fun aPictureNoQuestionUsesIsAFileWarningNotAnError() {
        val r = FolderImageMatcher.check(doc(q("q1", "a.png")), listOf("a.png", "extra.webp", "Another.JPEG"))
        assertEquals(0, r.document.errorCount)
        assertEquals(2, r.document.fileIssues.size)
        assertTrue(r.document.fileIssues.any { it.message.contains("extra.webp") })
        assertTrue(r.document.fileIssues.any { it.message.contains("Another.JPEG") })
    }

    @Test fun theSamePictureUsedTwiceInOneQuestionIsReportedMissingOnlyOnce() {
        val d = doc("""{"id":"q1","stimulus":{"text":"u","images":[{"file":"a.png","placement":"TOP"},{"file":"A.png","placement":"BOTTOM"}]},"ga":{"text":"a"}}""")
        val r = FolderImageMatcher.check(d, emptyList())
        assertEquals(1, r.document.questions.single().issues.count { it.message.contains("ফোল্ডারে নেই") })
    }

    @Test fun aBrokenPictureIsAnError() {
        val r = FolderImageMatcher.check(doc(q("q1", "a.png")), listOf("a.png")) { false }
        assertTrue(r.document.questions.single().issues.single().message.contains("নষ্ট"))
        assertTrue(r.resolved.isEmpty())
    }

    @Test fun existingIssuesOfTheQuestionAreKept() {
        val d = doc("""{"id":"q1","bad":1,"stimulus":{"text":"u","images":[{"file":"a.png","placement":"TOP"}]},"ga":{"text":"a"}}""")
        val r = FolderImageMatcher.check(d, emptyList())
        assertEquals(2, r.document.questions.single().issues.size) // unknown key warning + missing picture
        assertTrue(r.document.questions.single().hasErrors)
    }
}
