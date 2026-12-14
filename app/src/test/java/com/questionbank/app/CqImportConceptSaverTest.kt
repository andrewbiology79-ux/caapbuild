package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.ConceptSaveOutcome
import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.CqImportConceptSaver
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.CqImportSaver
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportConcept
import com.questionbank.app.domain.cqimport.ImportConceptDraft
import com.questionbank.app.domain.cqimport.ImportConceptPart
import com.questionbank.app.domain.cqimport.ImportIssue
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportSeverity
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.ImportSaveReport
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Plan ফ৪-ক (JVM, fakes): what the import saver hands to the concept door and what it reports. The rule under test: a concept
 * problem NEVER stops the question; the concept is stored whole or not at all.
 */
class CqImportConceptSaverTest {
    private val stimulus = ""","stimulus":{"text":"উদ্দীপক"}"""
    private val ka = ""","ka":{"text":"প্রশ্ন ক"}"""
    private val kha = ""","kha":{"text":"প্রশ্ন খ"}"""

    private fun items(vararg bodies: String): List<PreviewItem> {
        val questions = bodies.mapIndexed { i, b -> """{"id":"q${i + 1}"$b}""" }.joinToString(",")
        val r = CqImportParser.parse("""{"version":1,"questions":[$questions]}""") as ImportParseResult.Success
        return CqImportPreview.buildAll(r.document) { BoardResolution.Dropped }
    }

    private fun conceptJson(vararg parts: String) = ""","concept":[${parts.joinToString(",")}]"""

    private class FakeConceptSaver(
        private val script: (QuestionGroupInput, ImportConceptDraft?) -> ConceptSaveOutcome = { _, concept ->
            ConceptSaveOutcome(
                SaveResult.Saved("s", listOf("q")),
                if (concept == null) ConceptWrite.None else ConceptWrite.Written(concept.parts.size, concept.imageCount),
            )
        },
    ) : CqImportConceptSaver {
        val calls = ArrayList<ImportConceptDraft?>()
        override suspend fun saveWithConcept(input: QuestionGroupInput, concept: ImportConceptDraft?): ConceptSaveOutcome {
            calls += concept
            return script(input, concept)
        }
    }

    private class Harness(val door: CqImportConceptSaver, val failImages: Set<String> = emptySet()) {
        val imported = ArrayList<String>()
        fun saver() = CqImportSaver(
            topicId = "topic-1",
            catalogCodes = { setOf("DHA") },
            importImage = { key ->
                if (key in failImages) throw IllegalStateException("ছবি নষ্ট")
                imported += key
                "img_$key"
            },
            conceptSaver = door,
        )
    }

    private fun run(h: Harness, vararg list: PreviewItem): ImportSaveReport = runBlocking { h.saver().run(list.toList()) }

    @Test fun aConceptGoesToTheDoorWithRealPictureIdsInReadingOrderAndTextExactlyAsWritten() {
        val item = items(
            stimulus + ka + conceptJson(
                """{"heading":"  মূল   কনসেপ্ট "}""",
                """{"text":"$\\frac{1}{2}$<br>বাংলা যুক্তাক্ষর ক্ষ্ম"}""",
                """{"image":"q1_concept_1.png"}""",
                """{"text":"শেষ"}""",
            ),
        ).single()
        val door = FakeConceptSaver()
        val report = run(Harness(door), item)

        val draft = door.calls.single()!!
        assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT, ConceptPartKind.IMAGE, ConceptPartKind.TEXT), draft.parts.map { it.kind })
        assertEquals("মূল কনসেপ্ট", draft.parts[0].text)
        assertEquals("\$\\frac{1}{2}\$<br>বাংলা যুক্তাক্ষর ক্ষ্ম", draft.parts[1].text)
        assertEquals("img_${FolderImageMatcher.key("q1_concept_1.png")}", draft.parts[2].imageId)
        assertNull(draft.parts[2].text)
        assertEquals(ConceptWrite.Written(4, 1), (report.outcomes.single() as ImportItemOutcome.Added).concept)
        assertEquals(1, report.conceptsWritten)
        assertEquals(0, report.conceptsSkipped)
    }

    @Test fun aQuestionWithoutAConceptGoesToTheDoorWithNullAndReportsNone() {
        val door = FakeConceptSaver()
        val report = run(Harness(door), items(stimulus + ka).single())
        assertEquals(listOf<ImportConceptDraft?>(null), door.calls)
        assertEquals(ImportItemOutcome.Added(1, "q1", 1, ConceptWrite.None), report.outcomes.single())
    }

    @Test fun aConceptPictureThatCannotBeImportedDropsTheWholeConceptButTheQuestionIsAdded() {
        val item = items(stimulus + ka + conceptJson("""{"text":"আগে"}""", """{"image":"bad.png"}""")).single()
        val door = FakeConceptSaver()
        val report = run(Harness(door, failImages = setOf(FolderImageMatcher.key("bad.png"))), item)

        assertEquals(listOf<ImportConceptDraft?>(null), door.calls)
        val added = report.outcomes.single() as ImportItemOutcome.Added
        val skipped = added.concept as ConceptWrite.Skipped
        assertTrue(skipped.reason, "bad.png" in skipped.reason && "ছবি নষ্ট" in skipped.reason)
        assertEquals(1, report.added)
        assertEquals(1, report.conceptsSkipped)
    }

    @Test fun aConceptThePreviewDroppedIsNotSentAndTheReasonIsReported() {
        val item = items(stimulus + ka + ""","concept":5""").single()
        val door = FakeConceptSaver()
        val report = run(Harness(door), item)
        assertEquals(listOf<ImportConceptDraft?>(null), door.calls)
        val skipped = (report.outcomes.single() as ImportItemOutcome.Added).concept as ConceptWrite.Skipped
        assertTrue(skipped.reason, "তালিকা" in skipped.reason)
    }

    @Test fun severalBlocksWithoutAStimulusAddTheQuestionWithoutTheConcept() {
        val item = items(ka + kha + conceptJson("""{"text":"লেখা"}""")).single()
        val door = FakeConceptSaver()
        val report = run(Harness(door), item)
        assertEquals(listOf<ImportConceptDraft?>(null), door.calls)
        val skipped = (report.outcomes.single() as ImportItemOutcome.Added).concept as ConceptWrite.Skipped
        assertEquals(CqImportPreview.CONCEPT_NO_SINGLE_CARD, skipped.reason)
    }

    @Test fun whenTheWholeSaveFailsWithAConceptTheQuestionIsTriedOnceMoreWithoutIt() {
        val item = items(stimulus + ka + conceptJson("""{"text":"লেখা"}""")).single()
        val door = FakeConceptSaver { _, concept ->
            if (concept != null) ConceptSaveOutcome(SaveResult.Failed("কনসেপ্ট যাচাই ব্যর্থ"), ConceptWrite.None)
            else ConceptSaveOutcome(SaveResult.Saved("s", listOf("q")), ConceptWrite.None)
        }
        val report = run(Harness(door), item)

        assertEquals(2, door.calls.size)
        assertTrue(door.calls[0] != null)
        assertNull(door.calls[1])
        val added = report.outcomes.single() as ImportItemOutcome.Added
        val skipped = added.concept as ConceptWrite.Skipped
        assertTrue(skipped.reason, "কনসেপ্ট যাচাই ব্যর্থ" in skipped.reason)
    }

    @Test fun ifTheSecondTryAlsoFailsTheQuestionFailsAndIsTriedNoMore() {
        val item = items(stimulus + ka + conceptJson("""{"text":"লেখা"}""")).single()
        val door = FakeConceptSaver { _, _ -> ConceptSaveOutcome(SaveResult.Failed("ডেটাবেস ব্যর্থ"), ConceptWrite.None) }
        val report = run(Harness(door), item)
        assertEquals(2, door.calls.size)
        assertTrue(report.outcomes.single() is ImportItemOutcome.Failed)
        assertEquals(1, report.failed)
    }

    @Test fun aFailureWithoutAConceptIsNotRetried() {
        val door = FakeConceptSaver { _, _ -> ConceptSaveOutcome(SaveResult.Failed("ডেটাবেস ব্যর্থ"), ConceptWrite.None) }
        val report = run(Harness(door), items(stimulus + ka).single())
        assertEquals(1, door.calls.size)
        assertTrue(report.outcomes.single() is ImportItemOutcome.Failed)
    }

    @Test fun aConceptTheDatabaseDoorLeftOutIsReportedAndTheQuestionStaysAdded() {
        val item = items(stimulus + ka + conceptJson("""{"text":"লেখা"}""")).single()
        val door = FakeConceptSaver { _, _ -> ConceptSaveOutcome(SaveResult.Saved("s", listOf("q")), ConceptWrite.Skipped("ছবি ডাটাবেসে পাওয়া যায়নি")) }
        val report = run(Harness(door), item)
        assertEquals(1, door.calls.size)
        assertEquals(ConceptWrite.Skipped("ছবি ডাটাবেসে পাওয়া যায়নি"), (report.outcomes.single() as ImportItemOutcome.Added).concept)
    }

    @Test fun aDoorThatStoresNoConceptsGetsNoConceptPicturesAndTheReasonIsReported() {
        val item = items(stimulus + ka + conceptJson("""{"image":"c.png"}""")).single()
        val saved = ArrayList<QuestionGroupInput>()
        val h = Harness(PlainCqImportConceptSaver(save = { saved += it; SaveResult.Saved("s", listOf("q")) }, reason = "এখনো নয়"))
        val report = run(h, item)
        assertTrue(h.imported.isEmpty())
        assertEquals(1, saved.size)
        assertEquals(ConceptWrite.Skipped("এখনো নয়"), (report.outcomes.single() as ImportItemOutcome.Added).concept)
    }

    @Test fun theSameConceptPictureNameInTwoQuestionsIsImportedOnce() {
        val c = conceptJson("""{"image":"same.png"}""")
        val list = items(stimulus + ka + c, stimulus + ka + c)
        val door = FakeConceptSaver()
        val h = Harness(door)
        val report = run(h, *list.toTypedArray())
        assertEquals(listOf(FolderImageMatcher.key("same.png")), h.imported)
        assertEquals(2, report.conceptsWritten)
    }

    @Test fun aQuestionThatIsNotAddableNeverTouchesTheDoorOrItsPictures() {
        val blocked = CqImportPreview.build(
            ImportQuestion(
                1, "q1", ImportStimulus("উদ্দীপক", null, emptyList(), emptyList()),
                listOf(ImportSub(CqLabel.KA, "প্রশ্ন", "", null, emptyList(), emptyList())),
                listOf(ImportIssue(ImportSeverity.ERROR, "ভুল")),
                concept = ImportConcept(listOf(ImportConceptPart.Image("c.png"))),
            ),
        ) { BoardResolution.Dropped }
        assertTrue(!blocked.canAdd)
        val door = FakeConceptSaver()
        val h = Harness(door)
        val report = run(h, blocked)
        assertTrue(report.outcomes.single() is ImportItemOutcome.NotTried)
        assertTrue(door.calls.isEmpty())
        assertTrue(h.imported.isEmpty())
    }
}
