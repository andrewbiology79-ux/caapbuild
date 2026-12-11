package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.ImagePlacement
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportDocument
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.ImportSolutionPart
import com.questionbank.app.domain.question.CqLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Step 2 of the plan 2026-11-29: reading and checking the "ফোল্ডার থেকে প্রশ্ন তৈরি কর" JSON (plan part 5, 12, 13.1). Pure JVM. */
class CqImportParserTest {
    private fun doc(json: String): ImportDocument {
        val r = CqImportParser.parse(json)
        if (r is ImportParseResult.Failure) fail("unexpected failure: ${r.message}")
        return (r as ImportParseResult.Success).document
    }

    private fun failure(json: String): String {
        val r = CqImportParser.parse(json)
        if (r is ImportParseResult.Success) fail("expected a failure")
        return (r as ImportParseResult.Failure).message
    }

    private fun one(questionJson: String): ImportQuestion = doc("""{"version":1,"questions":[$questionJson]}""").questions.single()

    private fun ImportQuestion.errors() = issues.filter { it.severity == ImportSeverity.ERROR }.map { it.message }
    private fun ImportQuestion.warnings() = issues.filter { it.severity == ImportSeverity.WARNING }.map { it.message }

    // ------------------------------------------------------------ the shipped AI instruction file

    @Test fun theAiInstructionSampleFileIsValidInputWithoutAnyErrorOrWarning() {
        val text = javaClass.classLoader!!.getResourceAsStream("AI_Instruction_Sample.json")!!.readBytes().toString(Charsets.UTF_8)
        val d = doc(text)
        assertEquals(2, d.questions.size)
        assertEquals(0, d.errorCount)
        assertEquals(0, d.warningCount)
        assertTrue(d.fileIssues.isEmpty())
        assertTrue(d.aiNotes.isEmpty())
        assertEquals(4, d.imagesNeeded.size)
    }

    @Test fun theSampleQuestionsAreReadInFull() {
        val text = javaClass.classLoader!!.getResourceAsStream("AI_Instruction_Sample.json")!!.readBytes().toString(Charsets.UTF_8)
        val q1 = doc(text).questions[0]
        assertEquals("q01", q1.id)
        val st = q1.stimulus!!
        assertEquals("পদার্থবিজ্ঞান, নবম-দশম শ্রেণি, পৃষ্ঠা ১২৩, প্রশ্ন নং ৫", st.reference)
        assertEquals(listOf(ImportBoardRef("DHA", listOf(2022, 2023)), ImportBoardRef("RAJ", listOf(2021))), st.boards)
        assertEquals(listOf(ImagePlacement.TOP, ImagePlacement.BOTTOM), st.images.map { it.placement })
        assertEquals(listOf("q01_stim_top_1.png", "q01_stim_bottom_1.png"), st.images.map { it.file })
        assertTrue(st.text.contains("$\\text{s}$"))
        assertEquals(listOf(CqLabel.KA, CqLabel.KHA, CqLabel.GA, CqLabel.GHA), q1.subs.map { it.label })
        val ga = q1.subs[2]
        assertEquals(3.0, ga.marks!!, 0.0)
        assertEquals("$4\\,\\text{m/s}^2$", ga.answer)
        assertEquals(listOf("text", "image", "text"), ga.solution.map { if (it is ImportSolutionPart.Text) "text" else "image" })
        assertEquals("q01_ga_sol_1.png", (ga.solution[1] as ImportSolutionPart.Image).file)
        // The aligned block keeps its two-backslash row breaks and has no real line break.
        val aligned = (ga.solution[2] as ImportSolutionPart.Text).value
        assertTrue(aligned.contains("\\begin{aligned}"))
        assertTrue(aligned.contains(" \\\\ &= "))
        assertFalse(aligned.contains("\n"))
        assertEquals(listOf("q01_stim_top_1.png", "q01_stim_bottom_1.png", "q01_ga_sol_1.png", "q01_gha_sol_1.png"), q1.imageFiles)

        val q2 = doc(text).questions[1]
        assertEquals("ঘরে বসে অনুশীলন, পৃষ্ঠা ৪৫, প্রশ্ন ২", q2.stimulus!!.reference)
        assertEquals("নটর ডেম কলেজ", q2.stimulus!!.boards.single().board)
        assertEquals(listOf(CqLabel.GA), q2.subs.map { it.label })
        assertNull(q2.subs.single().marks)
    }

    // ------------------------------------------------------------ whole-file failures

    @Test fun unreadableJsonIsAFailureWithTheReason() {
        assertTrue(failure("{ \"version\": 1, ").contains("JSON পড়া যায়নি"))
        assertTrue(failure("").contains("JSON পড়া যায়নি"))
    }

    @Test fun missingOrWrongVersionIsAFailure() {
        assertTrue(failure("""{"questions":[{"id":"q1","ka":{"text":"a"}}]}""").contains("version"))
        assertTrue(failure("""{"version":2,"questions":[{"id":"q1","ka":{"text":"a"}}]}""").contains("সমর্থিত নয়"))
        assertTrue(failure("""{"version":"1","questions":[]}""").contains("সংখ্যা"))
    }

    @Test fun missingOrEmptyQuestionsIsAFailure() {
        assertTrue(failure("""{"version":1}""").contains("questions"))
        assertTrue(failure("""{"version":1,"questions":[]}""").contains("খালি"))
        assertTrue(failure("""{"version":1,"questions":{}}""").contains("questions"))
        assertTrue(failure("[1]").contains("{ }"))
    }

    // ------------------------------------------------------------ per-question errors

    @Test fun blankOrMissingIdIsAnErrorAndTheNameFallsBackToTheNumber() {
        val q = one("""{"ka":{"text":"আ"}}""")
        assertTrue(q.hasErrors)
        assertEquals("প্রশ্ন #1", q.displayName)
        assertTrue(one("""{"id":"  ","ka":{"text":"আ"}}""").hasErrors)
    }

    @Test fun duplicateIdsAreErrorsOnEveryQuestionWithThatId() {
        val d = doc("""{"version":1,"questions":[
            {"id":"q1","ka":{"text":"a"}},{"id":"q2","ka":{"text":"b"}},{"id":"Q1","ka":{"text":"c"}}]}""")
        assertTrue(d.questions[0].hasErrors)
        assertFalse(d.questions[1].hasErrors)
        assertTrue(d.questions[2].hasErrors)
        assertEquals(2, d.errorCount)
    }

    @Test fun aQuestionWithNothingInItIsAnError() {
        assertTrue(one("""{"id":"q1"}""").errors().any { it.contains("সবই ফাঁকা") })
        assertTrue(one("""{"id":"q1","ka":{"text":"  "}}""").hasErrors)
    }

    @Test fun oneBadQuestionDoesNotStopTheOthers() {
        val d = doc("""{"version":1,"questions":[
            {"id":"q1","ka":{"text":"a"}},{"id":"q2"},{"id":"q3","kha":{"text":"c"}}]}""")
        assertEquals(1, d.errorCount)
        assertFalse(d.questions[0].hasErrors)
        assertFalse(d.questions[2].hasErrors)
        assertEquals("৩টি প্রশ্ন, ১টিতে ভুল", CqImportParser.summary(d))
    }

    @Test fun placementMustBeTopOrBottomInCapitals() {
        val bad = one("""{"id":"q1","stimulus":{"text":"u","images":[{"file":"a.png","placement":"top"}]},"ka":{"text":"a"}}""")
        assertTrue(bad.errors().any { it.contains("TOP") })
        val missing = one("""{"id":"q1","stimulus":{"text":"u","images":[{"file":"a.png"}]},"ka":{"text":"a"}}""")
        assertTrue(missing.hasErrors)
        val noFile = one("""{"id":"q1","stimulus":{"text":"u","images":[{"placement":"TOP"}]},"ka":{"text":"a"}}""")
        assertTrue(noFile.errors().any { it.contains("file") })
    }

    @Test fun solutionPartsAreChecked() {
        fun q(part: String) = one("""{"id":"q1","ga":{"text":"a","solution":[$part]}}""")
        assertTrue(q("""{"type":"video","file":"a.mp4"}""").hasErrors)
        assertTrue(q("""{"type":"text"}""").hasErrors)
        assertTrue(q("""{"type":"image"}""").hasErrors)
        assertTrue(q("""{"file":"a.png"}""").hasErrors)
        assertFalse(q("""{"type":"text","value":"ok"}""").hasErrors)
        assertFalse(q("""{"type":"image","file":"a.png"}""").hasErrors)
        // A blank text part is only a warning.
        val blank = q("""{"type":"text","value":" "}""")
        assertFalse(blank.hasErrors)
        assertTrue(blank.hasWarnings)
    }

    @Test fun yearsMustBeInRangeAndBoardAndYearsAreRequired() {
        fun q(boards: String) = one("""{"id":"q1","ka":{"text":"a","boards":$boards}}""")
        assertTrue(q("""[{"board":"DHA","years":[1899]}]""").hasErrors)
        assertTrue(q("""[{"board":"DHA","years":[2201]}]""").hasErrors)
        assertTrue(q("""[{"board":"DHA","years":[20.5]}]""").hasErrors)
        assertTrue(q("""[{"board":"DHA","years":[]}]""").hasErrors)
        assertTrue(q("""[{"board":"DHA"}]""").hasErrors)
        assertTrue(q("""[{"years":[2022]}]""").hasErrors)
        assertTrue(q("""{"board":"DHA","years":[2022]}""").hasErrors)
        assertFalse(q("""[{"board":"DHA","years":[1900,2200]}]""").hasErrors)
    }

    @Test fun yearsInBengaliDigitsAsTextAreAcceptedAndRepeatedYearsAreStoredOnce() {
        val q = one("""{"id":"q1","ka":{"text":"a","boards":[{"board":"ঢাকা","years":["২০২২",2022,2023]}]}}""")
        assertFalse(q.hasErrors)
        assertEquals(listOf(2022, 2023), q.subs.single().boards.single().years)
    }

    @Test fun moreThanThirtyBoardYearPairsInOnePartIsAnError() {
        val years = (1990..2020).joinToString(",") // 31 years
        assertTrue(one("""{"id":"q1","ka":{"text":"a","boards":[{"board":"DHA","years":[$years]}]}}""").hasErrors)
        val thirty = (1991..2020).joinToString(",")
        assertFalse(one("""{"id":"q1","ka":{"text":"a","boards":[{"board":"DHA","years":[$thirty]}]}}""").hasErrors)
    }

    @Test fun marksMustBeAPositiveNumber() {
        fun q(marks: String) = one("""{"id":"q1","ga":{"text":"a","marks":$marks}}""")
        assertTrue(q("0").hasErrors)
        assertTrue(q("-2").hasErrors)
        assertTrue(q("\"৩\"").hasErrors)
        assertTrue(q("true").hasErrors)
        assertEquals(2.5, q("2.5").subs.single().marks!!, 0.0)
        assertEquals(5.0, q("5").subs.single().marks!!, 0.0)
        assertNull(one("""{"id":"q1","ga":{"text":"a"}}""").subs.single().marks)
    }

    @Test fun wrongTypesAreErrorsNotCrashes() {
        assertTrue(one("""{"id":"q1","ka":"text"}""").hasErrors)
        assertTrue(one("""{"id":"q1","stimulus":"text","ka":{"text":"a"}}""").hasErrors)
        assertTrue(one("""{"id":"q1","ka":{"text":5}}""").hasErrors)
        assertTrue(one("""{"id":"q1","ka":{"text":"a","solution":"x"}}""").hasErrors)
        assertTrue(one("""{"id":"q1","stimulus":{"text":"u","images":"x"},"ka":{"text":"a"}}""").hasErrors)
        assertTrue(one("""{"id":5,"ka":{"text":"a"}}""").hasErrors)
        val d = doc("""{"version":1,"questions":[7,"x",null]}""")
        assertEquals(3, d.errorCount)
    }

    // ------------------------------------------------------------ warnings

    @Test fun aMisspelledKeyIsAWarningButNoteKeysWithUnderscoreAreIgnored() {
        val q = one("""{"id":"q1","_note":"x","ka":{"text":"a","bords":[],"_why":1}}""")
        assertFalse(q.hasErrors)
        assertEquals(1, q.warnings().size)
        assertTrue(q.warnings().single().contains("bords"))
        // The question-level key that the AI file must not contain (rating, category ...) is also reported, never silently used.
        assertTrue(one("""{"id":"q1","rating":3,"ka":{"text":"a"}}""").warnings().single().contains("rating"))
        // A board with a "code" key is reported: the plan keeps the full name as the code.
        assertTrue(one("""{"id":"q1","ka":{"text":"a","boards":[{"board":"X","code":"Y","years":[2020]}]}}""").warnings().single().contains("code"))
    }

    @Test fun aSingleBackslashInLatexSurvivesJsonButIsWarnedAbout() {
        // JSON text has \theta, which JSON reads as a TAB followed by "heta".
        val q = one("""{"id":"q1","ga":{"text":"কোণ ${'$'}\theta${'$'}"}}""")
        assertFalse(q.hasErrors)
        assertTrue(q.warnings().single().contains("ট্যাব"))
    }

    @Test fun aSubQuestionWithoutTextButWithAnswerIsAWarning() {
        val q = one("""{"id":"q1","ka":{"text":"a"},"kha":{"answer":"উত্তর"}}""")
        assertFalse(q.hasErrors)
        assertTrue(q.warnings().single().contains("লেখা নেই"))
    }

    @Test fun theSameImageUsedTwiceIsAWarningAndCaseIsIgnored() {
        val q = one(
            """{"id":"q1","stimulus":{"text":"u","images":[{"file":"A.png","placement":"TOP"}]},
               "ga":{"text":"a","solution":[{"type":"image","file":"a.PNG"}]}}""",
        )
        assertFalse(q.hasErrors)
        assertTrue(q.warnings().single().contains("একাধিক জায়গায়"))
    }

    @Test fun imagesNeededListIsComparedWithTheImagesUsed() {
        val d = doc(
            """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u","images":[{"file":"q1_stim_top_1.png","placement":"TOP"}]},"ka":{"text":"a"}}],
               "_images_needed":[{"file":"q1_stim_top_1.png","where":"x"},{"file":"q9_extra.png","where":"y"}],
               "_issues":["q01 ga: solution unreadable"]}""",
        )
        assertEquals(listOf("q01 ga: solution unreadable"), d.aiNotes)
        assertEquals(1, d.fileIssues.size)
        assertTrue(d.fileIssues.single().message.contains("q9_extra.png"))
    }

    @Test fun unknownTopLevelKeyIsAFileWarning() {
        val d = doc("""{"version":1,"questions":[{"id":"q1","ka":{"text":"a"}}],"extra":1}""")
        assertEquals(1, d.fileIssues.size)
        assertTrue(d.fileIssues.single().message.contains("extra"))
    }

    // ------------------------------------------------------------ shape details

    @Test fun aQuestionWithoutStimulusIsFineAndKeepsOnlyThePresentLabelsInOrder() {
        val q = one("""{"id":"q1","gha":{"text":"d"},"ka":{"text":"a"}}""")
        assertFalse(q.hasErrors)
        assertNull(q.stimulus)
        assertEquals(listOf(CqLabel.KA, CqLabel.GHA), q.subs.map { it.label })
    }

    @Test fun anImageOnlyStimulusIsAcceptedWithAWarningAboutTheMissingText() {
        val q = one("""{"id":"q1","stimulus":{"images":[{"file":"a.png","placement":"TOP"}]},"ka":{"text":"a"}}""")
        assertFalse(q.hasErrors)
        assertTrue(q.warnings().any { it.contains("stimulus.text") })
    }

    @Test fun unknownBoardNamesAreKeptExactlyAsWritten() {
        val q = one("""{"id":"q1","stimulus":{"text":"u","boards":[{"board":"নটর ডেম কলেজ","years":[2022]}]},"ka":{"text":"a"}}""")
        assertEquals("নটর ডেম কলেজ", q.stimulus!!.boards.single().board)
    }

    @Test fun referenceCanBePlainTextOrAnObjectWithAnyKeysMissing() {
        fun ref(r: String) = one("""{"id":"q1","stimulus":{"text":"u","reference":$r},"ka":{"text":"a"}}""").stimulus!!.reference
        assertEquals("বই, পৃষ্ঠা ১২", ref("\"বই, পৃষ্ঠা ১২\""))
        assertEquals("বই, পৃষ্ঠা ১২৩-১২৪", ref("""{"source":"বই","page":"১২৩-১২৪"}"""))
        assertEquals("প্রশ্ন নং ৫", ref("""{"question_no":"৫"}"""))
        assertEquals("বই, পৃষ্ঠা 12, প্রশ্ন নং 3, নোট", ref("""{"source":"বই","page":12,"question_no":3,"note":"নোট"}"""))
        assertNull(ref("{}"))
        assertNull(ref("\"  \""))
        assertNull(ref("null"))
        assertTrue(one("""{"id":"q1","stimulus":{"text":"u","reference":5},"ka":{"text":"a"}}""").hasErrors)
        assertNotNull(CqImportParser.joinReference("a", null, "2", null))
        assertEquals("a, প্রশ্ন নং 2", CqImportParser.joinReference("a", null, "2", null))
    }

    @Test fun summaryTellsQuestionsErrorsAndWarnings() {
        val d = doc(
            """{"version":1,"questions":[
              {"id":"q1","ka":{"text":"a"}},
              {"id":"q2"},
              {"id":"q3","ka":{"text":"a","bords":1}},
              {"id":"q4","ka":{"text":"a","bords":1}}]}""",
        )
        assertEquals("৪টি প্রশ্ন, ১টিতে ভুল, ২টিতে সতর্কতা", CqImportParser.summary(d))
        assertEquals("১টি প্রশ্ন", CqImportParser.summary(doc("""{"version":1,"questions":[{"id":"q1","ka":{"text":"a"}}]}""")))
    }

    @Test fun twoBoardsWrittenAsOneTextAreAnErrorButACollegeWithItsPlaceIsFine() {
        fun q(board: String) = one("""{"id":"q1","ka":{"text":"a","boards":[{"board":"$board","years":[2024]}]}}""")
        assertTrue(q("DB, RB").hasErrors)
        assertTrue(q("DB; RB'24").hasErrors)
        assertTrue(q("ঢাকা, রাজশাহী").hasErrors)
        assertTrue(q("Ctg.B, BB").hasErrors)
        assertFalse(q("সরকারি হোসেন শহীদ সোহরাওয়ার্দী কলেজ, মাগুরা").hasErrors)
        assertFalse(q("সরকারি কলেজ, ঢাকা").hasErrors) // the place is one known word only
        assertFalse(q("DB").hasErrors)
    }
}
