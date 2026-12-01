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
    ) = PdfCardInput(
        card = PreviewCard("i1", stimulus, parts, questionOverride, marks),
        stimulusImageIds = stimulusImages,
        partAnswers = answers,
        answerOverride = answerOverride,
        solutions = solutions,
        solutionImageIds = solutionImages,
    )

    private fun input(vararg cards: PdfCardInput, h: PreviewHeader = header) = PdfPaperInput(h, "মডেল টেস্ট-১", "রসায়ন", cards.toList())

    private fun List<PdfBlock>.texts() = filterIsInstance<PdfBlock.Text>()
    private fun List<PdfBlock>.joined() = texts().joinToString("\n") { it.text }

    @Test fun topBlockHoldsTitleSubjectTimeAndNote() {
        val top = PdfPaperContent.build(input(card()), PdfAnswerMode.QUESTIONS_ONLY).top
        assertEquals(PdfTextStyle.TITLE, top.texts()[0].style)
        assertEquals("মডেল টেস্ট", top.texts()[0].text)
        val all = top.joined()
        assertTrue(all.contains("রসায়ন"))
        assertTrue(all.contains("সময়: ২ ঘণ্টা"))
        assertTrue(all.contains("পূর্ণমান: ১০"))
        assertTrue(all.contains("দ্রষ্টব্য: সব প্রশ্নের উত্তর দাও"))
    }

    @Test fun emptyDetailsPrintNothingForThemAndABlankTitleFallsBack() {
        val h = PreviewHeader("  ", "", "", "", null)
        val top = PdfPaperContent.build(input(card(), h = h), PdfAnswerMode.QUESTIONS_ONLY).top
        assertEquals(1, top.size)
        assertFalse(top.texts()[0].text.isBlank())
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
        assertEquals("১। উদ্দীপক", texts[0].text)
        assertEquals("ক) ক প্রশ্ন  [৪]", texts[1].text)
        assertEquals("খ) খ প্রশ্ন  [৬]", texts[2].text)
        assertEquals(3, texts.size)
        assertFalse(q.joined().contains("উত্তর:"))
        assertFalse(q.joined().contains("সমাধান"))
    }

    @Test fun questionsAreNumberedInOrderInBengaliDigits() {
        val c = PdfPaperContent.build(input(card(), card(stimulus = "")), PdfAnswerMode.QUESTIONS_ONLY).questions
        assertTrue(c[0].joined().startsWith("১।"))
        // without a stimulus the number goes in front of the first part
        assertEquals("২। ক) ক প্রশ্ন  [৪]", c[1].texts()[0].text)
    }

    @Test fun shortAnswersAreUnderTheirPartAndOnlyWhereThereIsOne() {
        val q = PdfPaperContent.build(input(card()), PdfAnswerMode.SHORT_ANSWERS).questions.single().texts()
        assertEquals("উত্তর: ক উত্তর", q[2].text)
        assertEquals(PdfTextStyle.ANSWER, q[2].style)
        assertEquals("খ) খ প্রশ্ন  [৬]", q[3].text)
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
        assertEquals("ক) ক সমাধান", texts[at + 1].text)
        assertEquals("খ) খ সমাধান", texts[at + 2].text)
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
    }

    @Test fun stimulusPicturesComeRightAfterTheStimulus() {
        val q = PdfPaperContent.build(input(card(stimulusImages = listOf("a", "b"))), PdfAnswerMode.QUESTIONS_ONLY).questions.single()
        assertEquals(PdfBlock.Image("a"), q[1])
        assertEquals(PdfBlock.Image("b"), q[2])
    }

    @Test fun whenCardMarksNoLongerMatchThePartsTheTotalIsPrintedInsteadOfPartMarks() {
        val q = PdfPaperContent.build(input(card(marks = 8.0)), PdfAnswerMode.QUESTIONS_ONLY).questions.single().texts()
        assertEquals("ক) ক প্রশ্ন", q[1].text)
        assertEquals("খ) খ প্রশ্ন", q[2].text)
        assertEquals("মোট নম্বর: ৮", q[3].text)
    }

    @Test fun aPaperOnlyQuestionTextIsOneBlockWithTheTotal() {
        val q = PdfPaperContent.build(input(card(questionOverride = "নতুন প্রশ্ন", stimulus = "")), PdfAnswerMode.QUESTIONS_ONLY)
            .questions.single().texts()
        assertEquals("১। নতুন প্রশ্ন", q[0].text)
        assertEquals("মোট নম্বর: ১০", q[1].text)
    }

    @Test fun footerHoldsTheTotalOfTheQuestionMarksAndIsEmptyWithoutQuestions() {
        val withCards = PdfPaperContent.build(input(card(), card(marks = 5.0)), PdfAnswerMode.QUESTIONS_ONLY)
        assertEquals("প্রশ্নগুলোর মোট নম্বর: ১৫", withCards.footer.texts().single().text)
        val none = PdfPaperContent.build(input(), PdfAnswerMode.QUESTIONS_ONLY)
        assertTrue(none.footer.isEmpty())
        assertTrue(none.questions.isEmpty())
    }

    @Test fun formulasStayInsideTheTextForTheWriterToDraw() {
        val q = PdfPaperContent.build(input(card(parts = listOf(PreviewPart("ক", "মান \$x^2\$ কত?", 10.0)))), PdfAnswerMode.QUESTIONS_ONLY)
            .questions.single().texts()
        assertTrue(q.any { it.text.contains("\$x^2\$") })
    }
}
