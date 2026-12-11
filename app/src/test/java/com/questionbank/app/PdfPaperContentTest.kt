package com.questionbank.app

import com.questionbank.app.domain.paper.PdfAnswerMode
import com.questionbank.app.domain.paper.PdfBlock
import com.questionbank.app.domain.paper.PdfCardInput
import com.questionbank.app.domain.paper.PdfPaperContent
import com.questionbank.app.domain.paper.PdfPaperInput
import com.questionbank.app.domain.paper.PdfSolutionText
import com.questionbank.app.domain.paper.PdfTextStyle
import com.questionbank.app.domain.paper.PreviewCard
import com.questionbank.app.domain.paper.PreviewHeader
import com.questionbank.app.domain.paper.PreviewPart
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-12-01, step H-1b: what each of the three copies of the PDF prints. */
class PdfPaperContentTest {
    private val header = PreviewHeader("মডেল টেস্ট", "রসায়ন", "২ ঘণ্টা", "সব প্রশ্নের উত্তর দাও", 10.0)

    private fun card(
        stimulus: String = "উদ্দীপক",
        parts: List<PreviewPart> = listOf(PreviewPart("ক", "ক প্রশ্ন", 4.0), PreviewPart("খ", "খ প্রশ্ন", 6.0)),
        questionOverride: String? = null,
        marks: Double = 10.0,
        answers: List<String> = listOf("ক উত্তর", ""),
        answerOverride: String? = null,
        solutions: List<PdfSolutionText> = listOf(PdfSolutionText("ক", "ক সমাধান"), PdfSolutionText("খ", "খ সমাধান")),
        stimulusImages: List<String> = emptyList(),
        solutionImages: List<String> = emptyList(),
        topImages: List<String> = emptyList(),
    ) = PdfCardInput(
        card = PreviewCard("i1", stimulus, parts, questionOverride, marks),
        stimulusImageIds = stimulusImages,
        partAnswers = answers,
        answerOverride = answerOverride,
        solutions = solutions,
        solutionImageIds = solutionImages,
        stimulusTopImageIds = topImages,
    )

    private fun input(vararg cards: PdfCardInput, h: PreviewHeader = header) = PdfPaperInput(h, "মডেল টেস্ট-১", "রসায়ন", cards.toList())

    private fun List<PdfBlock>.texts() = filterIsInstance<PdfBlock.Text>()
    private fun List<PdfBlock>.joined() = texts().joinToString("\n") { listOf(it.label, it.text, it.right).filter { s -> s.isNotEmpty() }.joinToString(" ") }

    @Test fun topBlockHoldsTitleSubjectTimeAndNote() {
        val top = PdfPaperContent.build(input(card()), PdfAnswerMode.QUESTIONS_ONLY).top
        assertEquals(PdfTextStyle.TITLE, top.texts()[0].style)
        assertEquals("মডেল টেস্ট", top.texts()[0].text)
        val all = top.joined()
        assertTrue(all.contains("বিষয়: রসায়ন"))
        assertTrue(all.contains("সব প্রশ্নের উত্তর দাও"))
        // the note is shown exactly as written: no label and no brackets are added
        assertEquals("সব প্রশ্নের উত্তর দাও", top.texts().single { it.style == PdfTextStyle.NOTE }.text)
        // the time stands at the left of one row and the full marks at its right edge, like the sample paper
        val row = top.texts().single { it.style == PdfTextStyle.HEADER_ROW }
        assertEquals("সময়: ২ ঘণ্টা", row.text)
        assertEquals("পূর্ণমান: ১০", row.right)
        assertEquals(PdfTextStyle.SUBTITLE, top.texts().single { it.text.contains("রসায়ন") }.style)
        assertEquals(PdfBlock.Rule(heavy = true), top.last())
    }

    @Test fun aSubjectThatAlreadyStartsWithTheWordIsNotPrefixedTwice() {
        val h = PreviewHeader("শিরোনাম", "বিষয়: পদার্থবিজ্ঞান", "", "", null)
        val top = PdfPaperContent.build(input(card(), h = h), PdfAnswerMode.QUESTIONS_ONLY).top
        assertEquals("বিষয়: পদার্থবিজ্ঞান", top.texts().single { it.style == PdfTextStyle.SUBTITLE }.text)
    }

    @Test fun theHeaderRowIsOmittedWithoutTimeAndFullMarksAndKeepsWhatExists() {
        val onlyMarks = PdfPaperContent.build(input(card(), h = PreviewHeader("ক", "", "", "", 42.0)), PdfAnswerMode.QUESTIONS_ONLY).top
        val row = onlyMarks.texts().single { it.style == PdfTextStyle.HEADER_ROW }
        assertEquals("", row.text)
        assertEquals("পূর্ণমান: ৪২", row.right)
        val none = PdfPaperContent.build(input(card(), h = PreviewHeader("ক", "", "", "", null)), PdfAnswerMode.QUESTIONS_ONLY).top
        assertTrue(none.texts().none { it.style == PdfTextStyle.HEADER_ROW })
    }

    @Test fun emptyDetailsPrintNothingForThemAndABlankTitleFallsBack() {
        val h = PreviewHeader("  ", "", "", "", null)
        val top = PdfPaperContent.build(input(card(), h = h), PdfAnswerMode.QUESTIONS_ONLY).top
        assertEquals(1, top.texts().size)
        assertFalse(top.texts()[0].text.isBlank())
        assertEquals(PdfBlock.Rule(heavy = true), top.last())
    }

    @Test fun teacherCopiesPrintTheirWordUnderTheTitleAndStudentCopyDoesNot() {
        val student = PdfPaperContent.build(input(card()), PdfAnswerMode.QUESTIONS_ONLY).top
        assertTrue(student.texts().none { it.style == PdfTextStyle.TEACHER_TAG })
        val answers = PdfPaperContent.build(input(card()), PdfAnswerMode.SHORT_ANSWERS).top
        assertEquals("উত্তরমালা", answers.texts()[1].text)
        val solutions = PdfPaperContent.build(input(card()), PdfAnswerMode.FULL_SOLUTIONS).top
        assertEquals("সমাধান", solutions.texts()[1].text)
    }

    @Test fun questionsOnlyPrintsNumberStimulusPartsAndTheirMarksButNoAnswers() {
        val q = PdfPaperContent.build(input(card()), PdfAnswerMode.QUESTIONS_ONLY).questions.single()
        val texts = q.texts()
        assertEquals(PdfTextStyle.STIMULUS, texts[0].style)
        assertEquals("উদ্দীপক", texts[0].text)
        assertEquals("১।", texts[0].label)
        assertEquals("ক প্রশ্ন", texts[1].text)
        assertEquals("ক.", texts[1].label)
        assertEquals("৪", texts[1].right)
        assertEquals("খ প্রশ্ন", texts[2].text)
        assertEquals("খ.", texts[2].label)
        assertEquals("৬", texts[2].right)
        assertEquals(3, texts.size)
        assertFalse(q.joined().contains("উত্তর:"))
        assertFalse(q.joined().contains("সমাধান"))
    }

    @Test fun questionsAreNumberedInOrderInBengaliDigits() {
        val c = PdfPaperContent.build(input(card(), card(stimulus = "")), PdfAnswerMode.QUESTIONS_ONLY).questions
        assertTrue(c[0].joined().startsWith("১।"))
        // without a stimulus the number goes in front of the first part's label
        assertEquals("২। ক.", c[1].texts()[0].label)
        assertEquals("ক প্রশ্ন", c[1].texts()[0].text)
        assertEquals("খ.", c[1].texts()[1].label)
    }

    @Test fun shortAnswersAreUnderTheirPartAndOnlyWhereThereIsOne() {
        val q = PdfPaperContent.build(input(card()), PdfAnswerMode.SHORT_ANSWERS).questions.single().texts()
        assertEquals("উত্তর: ক উত্তর", q[2].text)
        assertEquals(PdfTextStyle.ANSWER, q[2].style)
        assertEquals("খ প্রশ্ন", q[3].text)
        assertEquals("খ.", q[3].label)
        assertEquals(4, q.size) // no answer line for খ
    }

    @Test fun aPaperOnlyShortAnswerReplacesThePartAnswersAndIsPrintedOnce() {
        val q = PdfPaperContent.build(
            input(card(answerOverride = "নতুন উত্তর", answers = listOf("ক উত্তর", "খ উত্তর"))),
            PdfAnswerMode.SHORT_ANSWERS,
        ).questions.single().texts()
        assertEquals(1, q.count { it.text.startsWith("উত্তর:") })
        assertEquals("উত্তর: নতুন উত্তর", q.last().text)
        assertFalse(q.any { it.text.contains("ক উত্তর") })
    }

    @Test fun fullSolutionsPrintTheWordThenEachSolutionTextAndPictures() {
        val q = PdfPaperContent.build(input(card(solutionImages = listOf("img9"))), PdfAnswerMode.FULL_SOLUTIONS).questions.single()
        val texts = q.texts()
        val at = texts.indexOfFirst { it.style == PdfTextStyle.SOLUTION_HEADING }
        assertTrue(at > 0)
        assertEquals("ক সমাধান", texts[at + 1].text)
        assertEquals("ক.", texts[at + 1].label)
        assertEquals("খ সমাধান", texts[at + 2].text)
        assertEquals("খ.", texts[at + 2].label)
        assertEquals(PdfBlock.Image("img9"), q.last())
        assertFalse(q.joined().contains("উত্তর:")) // no short answers in the solution copy
    }

    @Test fun aQuestionWithoutSolutionsPrintsNoSolutionWord() {
        val q = PdfPaperContent.build(input(card(solutions = emptyList())), PdfAnswerMode.FULL_SOLUTIONS).questions.single()
        assertTrue(q.texts().none { it.style == PdfTextStyle.SOLUTION_HEADING })
    }

    @Test fun aSolutionOfTheWholeQuestionHasNoPartLabel() {
        val q = PdfPaperContent.build(input(card(solutions = listOf(PdfSolutionText("", "পুরো সমাধান")))), PdfAnswerMode.FULL_SOLUTIONS)
            .questions.single().texts()
        assertEquals("পুরো সমাধান", q.last().text)
        assertEquals("", q.last().label)
    }

    @Test fun stimulusPicturesComeRightAfterTheStimulus() {
        val q = PdfPaperContent.build(input(card(stimulusImages = listOf("a", "b"))), PdfAnswerMode.QUESTIONS_ONLY).questions.single()
        assertEquals(PdfBlock.Image("a"), q[1])
        assertEquals(PdfBlock.Image("b"), q[2])
    }

    @Test fun whenCardMarksNoLongerMatchThePartsTheTotalIsPrintedInsteadOfPartMarks() {
        val q = PdfPaperContent.build(input(card(marks = 8.0)), PdfAnswerMode.QUESTIONS_ONLY).questions.single().texts()
        assertEquals("ক প্রশ্ন", q[1].text)
        assertEquals("", q[1].right) // the part marks do not add up, so none is printed beside a part
        assertEquals("খ প্রশ্ন", q[2].text)
        assertEquals("", q[2].right)
        assertEquals("মোট নম্বর: ৮", q[3].text)
    }

    @Test fun aPaperOnlyQuestionTextIsOneBlockWithTheTotal() {
        val q = PdfPaperContent.build(input(card(questionOverride = "নতুন প্রশ্ন", stimulus = "")), PdfAnswerMode.QUESTIONS_ONLY)
            .questions.single().texts()
        assertEquals("নতুন প্রশ্ন", q[0].text)
        assertEquals("১।", q[0].label)
        assertEquals("মোট নম্বর: ১০", q[1].text)
    }

    @Test fun footerIsOnlyTheEndMarkAndIsEmptyWithoutQuestions() {
        val withCards = PdfPaperContent.build(input(card(), card(marks = 5.0)), PdfAnswerMode.QUESTIONS_ONLY)
        // the total of the question marks is not printed; the paper closes with "— সমাপ্ত —" like the sample paper
        assertEquals(1, withCards.footer.size)
        assertEquals(PdfTextStyle.END_MARK, withCards.footer.texts().single().style)
        assertEquals("— সমাপ্ত —", withCards.footer.texts().single().text)
        val none = PdfPaperContent.build(input(), PdfAnswerMode.QUESTIONS_ONLY)
        assertTrue(none.footer.isEmpty())
        assertTrue(none.questions.isEmpty())
    }

    @Test fun formulasStayInsideTheTextForTheWriterToDraw() {
        val q = PdfPaperContent.build(input(card(parts = listOf(PreviewPart("ক", "মান \$x^2\$ কত?", 10.0)))), PdfAnswerMode.QUESTIONS_ONLY)
            .questions.single().texts()
        assertTrue(q.any { it.text.contains("\$x^2\$") })
    }

    @Test fun topPicturesComeBeforeTheStimulusAndCarryTheQuestionNumber() {
        val q = PdfPaperContent.build(input(card(topImages = listOf("t1", "t2"), stimulusImages = listOf("b1"))), PdfAnswerMode.QUESTIONS_ONLY).questions.single()
        assertEquals(PdfBlock.Image("t1", label = "১।"), q[0])
        assertEquals(PdfBlock.Image("t2"), q[1])
        val stimulus = q[2] as PdfBlock.Text
        assertEquals(PdfTextStyle.STIMULUS, stimulus.style)
        assertEquals("", stimulus.label) // the number is already printed with the picture
        assertEquals(PdfBlock.Image("b1"), q[3])
        // the first part keeps its own label, without the number
        assertEquals("ক.", (q[4] as PdfBlock.Text).label)
    }

    @Test fun withoutTopPicturesTheNumberStaysWithTheStimulusText() {
        val q = PdfPaperContent.build(input(card(stimulusImages = listOf("b1"))), PdfAnswerMode.QUESTIONS_ONLY).questions.single()
        assertEquals("১।", (q[0] as PdfBlock.Text).label)
        assertEquals(PdfBlock.Image("b1"), q[1])
    }
}
