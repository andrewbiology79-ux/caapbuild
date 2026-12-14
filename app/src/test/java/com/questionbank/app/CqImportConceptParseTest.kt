package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.ImportDocument
import com.questionbank.app.domain.cqimport.ImportParseResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan ফ২: "concept" in the import JSON. A concept problem never blocks a question. */
class CqImportConceptParseTest {
    private fun question(id: String, concept: String?, extra: String = "") =
        """{"id":"$id","ka":{"text":"প্রশ্ন"}$extra${if (concept == null) "" else ",\"concept\":$concept"}}"""

    private fun doc(vararg questions: String, root: String = ""): ImportDocument {
        val r = CqImportParser.parse("""{"version":1,"questions":[${questions.joinToString(",")}]$root}""")
        return (r as ImportParseResult.Success).document
    }

    private val pictured = """[{"heading":"মূল কনসেপ্ট"},{"image":"c1.png"}]"""

    @Test fun allThreeKindsKeepTheirOrderAndTheTextIsExact() {
        val q = doc(question("q1", """[{"heading":"  মূল   কনসেপ্ট "},{"text":"$\\frac{1}{2}$<br>ক্ষ জ্ঞ ঙ্ক  "},{"image":"c1.png"},{"text":"শেষ"}]""")).questions.single()
        assertEquals(
            listOf(
                ImportConceptPart.Heading("মূল কনসেপ্ট"),
                ImportConceptPart.Text("\$\\frac{1}{2}\$<br>ক্ষ জ্ঞ ঙ্ক  "),
                ImportConceptPart.Image("c1.png"),
                ImportConceptPart.Text("শেষ"),
            ),
            q.concept!!.parts,
        )
        assertTrue(q.issues.isEmpty())
        assertEquals(listOf("c1.png"), q.conceptImageFiles)
        assertTrue(q.imageFiles.isEmpty())
    }

    @Test fun missingNullEmptyOrBlankMeansNoConceptAndNoWarning() {
        for (c in listOf(null, "null", "[]", """[{"text":"  "},{"heading":""},{"image":""}]""")) {
            val q = doc(question("q1", c)).questions.single()
            assertNull("$c", q.concept)
            assertTrue("$c", q.issues.isEmpty())
        }
    }

    @Test fun aWrongShapeDropsTheWholeConceptButNeverBlocksTheQuestion() {
        val bad = listOf(
            "\"লেখা\"", "5", "{}",
            """[{"text":"ঠিক"},"ভুল"]""",
            """[{"text":"ঠিক"},{"titel":"x"}]""",
            """[{"text":"ঠিক","heading":"x"}]""",
            """[{"text":"ঠিক"},{"text":7}]""",
        )
        for (c in bad) {
            val q = doc(question("q1", c)).questions.single()
            assertTrue(c, q.concept!!.dropped)
            assertTrue(c, q.concept!!.parts.isEmpty())
            assertFalse(c, q.hasErrors)
            assertTrue(c, q.hasWarnings)
        }
    }

    @Test fun aMissingBrokenDoubleOrUnsupportedPictureDropsOnlyTheConcept() {
        val d = doc(question("q1", pictured))
        val results = listOf(
            FolderImageMatcher.check(d, emptyList()),
            FolderImageMatcher.check(d, listOf("c1.png", "C1.PNG")),
            FolderImageMatcher.check(d, listOf("c1.png")) { false },
            FolderImageMatcher.check(doc(question("q1", """[{"image":"c1.gif"}]""")), listOf("c1.gif")),
        )
        for (r in results) {
            val q = r.document.questions.single()
            assertTrue(q.concept!!.dropped)
            assertTrue(q.concept!!.parts.isEmpty())
            assertFalse(q.hasErrors)
            assertTrue(q.hasWarnings)
            assertTrue(r.resolved.isEmpty())
        }
    }

    @Test fun aGoodConceptPictureIsResolvedAndNotCalledUnused() {
        val r = FolderImageMatcher.check(doc(question("q1", pictured)), listOf("C1.PNG"))
        assertEquals("C1.PNG", r.resolved["c1.png"])
        assertTrue(r.document.fileIssues.isEmpty())
        assertFalse(r.document.questions.single().hasWarnings)
    }

    @Test fun aQuestionPictureProblemStillBlocksTheQuestion() {
        val extra = ""","stimulus":{"text":"উ","images":[{"file":"s.png","placement":"TOP"}]}"""
        val r = FolderImageMatcher.check(doc(question("q1", pictured, extra)), listOf("c1.png"))
        assertTrue(r.document.questions.single().hasErrors)
    }

    @Test fun imagesNeededCountsConceptPicturesInBothDirections() {
        val listed = ""","_images_needed":[{"file":"c1.png","where":"x"}]"""
        assertTrue(doc(question("q1", pictured), root = listed).fileIssues.isEmpty())
        val other = ""","_images_needed":[{"file":"z.png","where":"x"}]"""
        assertEquals(2, doc(question("q1", pictured), root = other).fileIssues.size)
        // A dropped concept: its picture is not reported a second time.
        assertTrue(doc(question("q1", """[{"image":"c1.png"},5]"""), root = listed).fileIssues.isEmpty())
    }

    @Test fun oneConceptPictureNameInTwoQuestionsIsAFileWarning() {
        val d = doc(question("q1", pictured), question("q2", pictured))
        assertEquals(1, d.fileWarningCount)
        assertEquals(0, d.errorCount)
    }
}
