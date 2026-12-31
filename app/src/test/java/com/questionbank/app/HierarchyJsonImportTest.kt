package com.questionbank.app

import com.questionbank.app.domain.hierarchy.HierarchyJsonImport
import com.questionbank.app.domain.hierarchy.HierarchyJsonPreview
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan v3, step 3: what the paste dialog shows (pure Kotlin; the save itself is tested on the emulator). */
class HierarchyJsonImportTest {
    private val sample = """{ "subject": "Physics 1st", "chapters": [ { "name": "ভেক্টর", "topics": ["সূচনা", "সূচনা"] } ] }"""

    @Test
    fun blankTextIsEmpty() {
        assertEquals(HierarchyJsonPreview.Empty, HierarchyJsonImport.preview("", emptySet()))
        assertEquals(HierarchyJsonPreview.Empty, HierarchyJsonImport.preview("  \n ", emptySet()))
    }

    @Test
    fun badJsonIsInvalidWithTheParserMessage() {
        val p = HierarchyJsonImport.preview("{ \"subject\": ", emptySet())
        assertTrue(p is HierarchyJsonPreview.Invalid)
        assertTrue((p as HierarchyJsonPreview.Invalid).message.startsWith("JSON পড়া যায়নি"))
    }

    @Test
    fun aTooLongTextIsInvalid() {
        val p = HierarchyJsonImport.preview(" ".repeat(HierarchyJsonImport.MAX_CHARS) + "x", emptySet())
        assertTrue(p is HierarchyJsonPreview.Invalid)
        assertTrue((p as HierarchyJsonPreview.Invalid).message.contains("বড়"))
    }

    @Test
    fun readyHasThePlanWithNumbersAgainstTheExistingSubjects() {
        val p = HierarchyJsonImport.preview(sample, setOf("Physics 1st")) as HierarchyJsonPreview.Ready
        assertEquals("Physics 1st (২)", p.plan.subjects[0].name)
        assertEquals(listOf("সূচনা", "সূচনা (২)"), p.plan.subjects[0].chapters[0].topics.map { it.name })
        assertEquals("১ টি নতুন বিষয়, ১ টি অধ্যায়, ২ টি টপিক। এর মধ্যে ২ টির নামে সংখ্যা যোগ হবে।", p.plan.summary())
        assertEquals(1, p.subjects.size)
    }

    @Test
    fun readyWithoutExistingNamesKeepsTheNames() {
        val p = HierarchyJsonImport.preview("""{ "subject": "Chem" }""", setOf("Physics 1st")) as HierarchyJsonPreview.Ready
        assertEquals("Chem", p.plan.subjects[0].name)
        assertTrue(p.plan.renames.isEmpty())
    }

    @Test
    fun chapterTopicLossCanBeWarnedBeforeImportConfirmation() {
        val p = HierarchyJsonImport.preview(sample, emptySet()) as HierarchyJsonPreview.Ready
        assertEquals("Chapter Wise-তে টপিক স্তর নেই; ২ টি টপিক আমদানি হবে না।",
            HierarchyJsonImport.topicsDiscardedWarning(p.subjects, "Chapter Wise"))
        val noTopics = HierarchyJsonImport.preview("""{ "subject": "A", "chapters": [{ "name": "B" }] }""", emptySet()) as HierarchyJsonPreview.Ready
        assertEquals(null, HierarchyJsonImport.topicsDiscardedWarning(noTopics.subjects, "Chapter Wise"))
    }

    @Test
    fun destinationTopicLossWarningIsNotHiddenByManyParserWarnings() {
        val important = "Chapter Wise-তে টপিক স্তর নেই; ২ টি টপিক আমদানি হবে না।"
        val parserWarnings = (1..HierarchyJsonImport.MAX_LISTED).map { "parser-$it" }
        val shown = HierarchyJsonImport.prioritizedPreviewWarnings(listOf(important), parserWarnings)
        assertEquals(important, shown.first())
        assertTrue(shown.last().startsWith("… আরও "))
    }

    @Test
    fun warningsAreCarried() {
        val p = HierarchyJsonImport.preview("""{ "subject": "A", "x": 1 }""", emptySet()) as HierarchyJsonPreview.Ready
        assertEquals(1, p.warnings.size)
    }

    @Test
    fun doneTextSaysWhatWasAddedAndHowManyGotANumber() {
        val p = HierarchyJsonImport.preview(sample, setOf("Physics 1st")) as HierarchyJsonPreview.Ready
        assertEquals("যোগ হয়েছে: ১ টি বিষয়, ১ টি অধ্যায়, ২ টি টপিক। ২ টির নামে সংখ্যা যোগ হয়েছে।", p.plan.doneText())
        val q = HierarchyJsonImport.preview(sample, emptySet()) as HierarchyJsonPreview.Ready
        assertEquals("যোগ হয়েছে: ১ টি বিষয়, ১ টি অধ্যায়, ২ টি টপিক। ১ টির নামে সংখ্যা যোগ হয়েছে।", q.plan.doneText())
    }

    @Test
    fun limitedListsAreCutWithACountOfTheRest() {
        val lines = (1..9).map { "l$it" }
        val out = HierarchyJsonImport.limited(lines)
        assertEquals(HierarchyJsonImport.MAX_LISTED + 1, out.size)
        assertEquals("… আরও ৩ টি", out.last())
        assertEquals(lines.take(3), HierarchyJsonImport.limited(lines.take(3)))
    }
}
