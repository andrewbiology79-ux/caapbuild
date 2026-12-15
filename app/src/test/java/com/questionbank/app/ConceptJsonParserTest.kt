package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptJsonDraft
import com.questionbank.app.domain.concept.ConceptJsonParser
import com.questionbank.app.domain.concept.ConceptJsonResult
import com.questionbank.app.domain.concept.ConceptPartKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C6-ক: the JSON pasted into the concept window. A faulty paste fails whole and says where. */
class ConceptJsonParserTest {
    private fun ok(text: String): ConceptJsonDraft {
        val result = ConceptJsonParser.parse(text)
        assertTrue("expected Success but got $result", result is ConceptJsonResult.Success)
        return (result as ConceptJsonResult.Success).draft
    }

    private fun fail(text: String): String {
        val result = ConceptJsonParser.parse(text)
        assertTrue("expected Failure but got $result", result is ConceptJsonResult.Failure)
        return (result as ConceptJsonResult.Failure).message
    }

    @Test
    fun theShownExampleIsReadWholeWithoutWarnings() {
        val draft = ok(ConceptJsonParser.EXAMPLE)
        assertEquals("কঠিন", draft.categoryName)
        assertEquals(4, draft.parts.size)
        assertEquals(2, draft.headingCount)
        assertEquals(2, draft.textCount)
        assertTrue(draft.warnings.isEmpty())
        assertEquals(
            listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT, ConceptPartKind.HEADING, ConceptPartKind.TEXT),
            draft.parts.map { it.kind },
        )
        // The formula keeps its single backslash and its <br>.
        assertTrue(draft.parts[1].text!!.contains("\\frac{dp}{dt}"))
        assertTrue(draft.parts[1].text!!.contains("<br>"))
    }

    @Test
    fun aBareListOfPartsHasNoCategory() {
        val draft = ok("""[ { "heading": "সূত্র" }, { "text": "লেখা" } ]""")
        assertNull(draft.categoryName)
        assertEquals(2, draft.parts.size)
    }

    @Test
    fun missingNullOrBlankCategoryMeansNoCategory() {
        assertNull(ok("""{ "parts": [ { "text": "ক" } ] }""").categoryName)
        assertNull(ok("""{ "category": null, "parts": [ { "text": "ক" } ] }""").categoryName)
        assertNull(ok("""{ "category": "   ", "parts": [ { "text": "ক" } ] }""").categoryName)
    }

    @Test
    fun theCategoryNameIsCleanedLikeEveryOtherName() {
        assertEquals("কঠিন বিষয়", ok("""{ "category": "  কঠিন   বিষয়  ", "parts": [ { "text": "ক" } ] }""").categoryName)
    }

    @Test
    fun aHeadingBecomesOneCleanLineAndBodyTextIsKeptAsTyped() {
        val draft = ok("""{ "parts": [ { "heading": "  মূল   সূত্র " }, { "text": "  দুই  স্পেস  " } ] }""")
        assertEquals("মূল সূত্র", draft.parts[0].text)
        assertEquals("  দুই  স্পেস  ", draft.parts[1].text)
    }

    @Test
    fun blankBoxesAreDroppedAndTheRestKeepsItsOrder() {
        val draft = ok("""{ "parts": [ { "text": "প্রথম" }, { "text": "   " }, { "heading": "" }, { "heading": "শেষ" } ] }""")
        assertEquals(listOf("প্রথম", "শেষ"), draft.parts.map { it.text })
    }

    @Test
    fun onlyBlankPartsFailBecauseAnEmptyConceptIsNotAdded() {
        assertTrue(fail("""{ "parts": [ { "text": " " } ] }""").contains("কোনো হেডিং বা লেখা নেই"))
        assertTrue(fail("""{ "parts": [] }""").contains("কোনো হেডিং বা লেখা নেই"))
    }

    @Test
    fun aPictureIsRefusedWithTheSentenceThatSaysWhatToDo() {
        val message = fail("""{ "parts": [ { "text": "ক" }, { "image": "a.png" } ] }""")
        assertTrue(message.contains("অংশ ২"))
        assertTrue(message.contains("ছবি JSON দিয়ে আসে না"))
    }

    @Test
    fun aPartWithTwoKeysOrNoKnownKeyFailsAndNamesThePart() {
        assertTrue(fail("""{ "parts": [ { "heading": "ক", "text": "খ" } ] }""").contains("অংশ ১"))
        assertTrue(fail("""{ "parts": [ { "title": "ক" } ] }""").contains("heading অথবা text"))
        assertTrue(fail("""{ "parts": [ {} ] }""").contains("heading অথবা text"))
    }

    @Test
    fun notesStartingWithAnUnderscoreAreIgnoredEverywhere() {
        val draft = ok("""{ "_note": "x", "parts": [ { "text": "ক", "_why": "y" } ] }""")
        assertEquals(1, draft.parts.size)
        assertTrue(draft.warnings.isEmpty())
    }

    @Test
    fun anUnknownTopLevelKeyOnlyWarns() {
        val draft = ok("""{ "colour": "red", "parts": [ { "text": "ক" } ] }""")
        assertEquals(1, draft.warnings.size)
        assertTrue(draft.warnings[0].contains("colour"))
    }

    @Test
    fun wrongTypesFailWithAClearSentence() {
        assertTrue(fail("""{ "category": 5, "parts": [ { "text": "ক" } ] }""").contains("category"))
        assertTrue(fail("""{ "parts": "ক" }""").contains("তালিকা"))
        assertTrue(fail("""{ "category": "ক" }""").contains("parts"))
        assertTrue(fail("""{ "parts": [ "ক" ] }""").contains("অংশ ১"))
        assertTrue(fail("""{ "parts": [ { "text": 5 } ] }""").contains("লেখা"))
        assertTrue(fail("42").contains("শুরুতে"))
    }

    @Test
    fun aTooLongCategoryNameFails() {
        val name = "ক".repeat(201)
        assertTrue(fail("""{ "category": "$name", "parts": [ { "text": "ক" } ] }""").contains("category"))
    }

    @Test
    fun brokenJsonAndEmptyTextFailAndWriteNothing() {
        assertTrue(fail("{ \"parts\": [").startsWith("JSON পড়া যায়নি"))
        assertTrue(fail("").contains("JSON পেস্ট করুন"))
        assertTrue(fail("   \n ").contains("JSON পেস্ট করুন"))
    }

    @Test
    fun aControlCharacterInTextOnlyWarns() {
        // \f is a valid JSON escape: \frac written with ONE backslash becomes form-feed + "rac".
        val draft = ok("{ \"parts\": [ { \"text\": \"\\frac\" } ] }")
        assertEquals(1, draft.warnings.size)
        assertEquals(1, draft.parts.size)
    }
}
