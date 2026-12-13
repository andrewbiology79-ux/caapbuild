package com.questionbank.app

import com.questionbank.app.domain.hierarchy.HierarchyJsonParser
import com.questionbank.app.domain.hierarchy.HierarchyJsonResult
import com.questionbank.app.domain.hierarchy.HierarchyName
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan v3, step 2: the JSON of "JSON পেস্ট করে অধ্যায়-টপিক যোগ" (pure Kotlin, no database). */
class HierarchyJsonParserTest {
    private fun ok(text: String) = HierarchyJsonParser.parse(text) as HierarchyJsonResult.Success
    private fun fail(text: String) = (HierarchyJsonParser.parse(text) as HierarchyJsonResult.Failure).message

    @Test
    fun readsTheSampleOfThePlan() {
        val r = ok(
            """{ "subject": "Physics 1st",
                 "chapters": [ { "name": "ভৌত জগৎ ও পরিমাপ", "topics": ["পরিমাপ", "মাত্রা"] },
                               { "name": "ভেক্টর", "topics": [] } ] }"""
        )
        assertEquals(1, r.subjects.size)
        val s = r.subjects[0]
        assertEquals("Physics 1st", s.name)
        assertEquals(listOf("ভৌত জগৎ ও পরিমাপ", "ভেক্টর"), s.chapters.map { it.name })
        assertEquals(listOf("পরিমাপ", "মাত্রা"), s.chapters[0].topics)
        assertTrue(s.chapters[1].topics.isEmpty())
        assertTrue(r.warnings.isEmpty())
    }

    @Test
    fun aListHoldsManySubjects() {
        val r = ok("""[ { "subject": "A" }, { "subject": "B", "chapters": [ { "name": "c" } ] } ]""")
        assertEquals(listOf("A", "B"), r.subjects.map { it.name })
        assertTrue(r.subjects[0].chapters.isEmpty())
        assertTrue(r.subjects[1].chapters[0].topics.isEmpty())
    }

    @Test
    fun namesAreCleaned() {
        val r = ok("""{ "subject": "  Physics \t 1st ", "chapters": [ { "name": " ক   খ ", "topics": ["  গ  ঘ "] } ] }""")
        assertEquals("Physics 1st", r.subjects[0].name)
        assertEquals("ক খ", r.subjects[0].chapters[0].name)
        assertEquals("গ ঘ", r.subjects[0].chapters[0].topics[0])
    }

    @Test
    fun equalNamesInsideTheJsonAreNotAnError() {
        val r = ok("""{ "subject": "A", "chapters": [ { "name": "c", "topics": ["t", "t"] }, { "name": "c" } ] }""")
        assertEquals(2, r.subjects[0].chapters.size)
        assertEquals(listOf("t", "t"), r.subjects[0].chapters[0].topics)
    }

    @Test
    fun unknownKeysWarnAndUnderscoreKeysAreNotes() {
        val r = ok("""{ "subject": "A", "_note": "x", "colour": 1, "chapters": [ { "name": "c", "order": 2 } ] }""")
        assertEquals(2, r.warnings.size)
        assertTrue(r.warnings[0].contains("colour"))
        assertTrue(r.warnings[1].contains("order"))
        assertTrue(r.warnings.none { it.contains("_note") })
    }

    @Test
    fun unreadableJsonIsAFailureWithTheLine() {
        assertTrue(fail("{ \"subject\": ").startsWith("JSON পড়া যায়নি"))
        assertTrue(fail("").startsWith("JSON পড়া যায়নি"))
    }

    @Test
    fun wrongRootIsAFailure() {
        assertTrue(fail("\"Physics\"").contains("{ }"))
        assertTrue(fail("42").contains("{ }"))
        assertTrue(fail("[]").contains("খালি"))
    }

    @Test
    fun missingOrWrongSubjectIsAFailure() {
        assertTrue(fail("""{ "chapters": [] }""").contains("subject"))
        assertTrue(fail("""{ "subject": 5 }""").contains("লেখা"))
        assertTrue(fail("""{ "subject": "   " }""").contains("খালি"))
        assertTrue(fail("""[ { "subject": "A" }, "B" ]""").startsWith("বিষয় ২"))
    }

    @Test
    fun wrongChapterOrTopicIsAFailureThatSaysWhere() {
        assertTrue(fail("""{ "subject": "A", "chapters": "x" }""").contains("chapters"))
        assertTrue(fail("""{ "subject": "A", "chapters": [ "c" ] }""").contains("অধ্যায় ১"))
        assertTrue(fail("""{ "subject": "A", "chapters": [ { "topics": [] } ] }""").contains("name"))
        assertTrue(fail("""{ "subject": "A", "chapters": [ { "name": "c", "topics": "t" } ] }""").contains("topics"))
        val m = fail("""{ "subject": "A", "chapters": [ { "name": "c", "topics": ["ok", " "] } ] }""")
        assertTrue(m.contains("অধ্যায় ১") && m.contains("টপিক ২") && m.contains("খালি"))
        assertTrue(fail("""{ "subject": "A", "chapters": [ { "name": "c", "topics": [3] } ] }""").contains("লেখা"))
    }

    @Test
    fun aTooLongNameIsAFailure() {
        val long = "ক".repeat(HierarchyName.MAX_LENGTH + 1)
        assertTrue(fail("""{ "subject": "$long" }""").contains("অক্ষরের বেশি"))
        val exact = "ক".repeat(HierarchyName.MAX_LENGTH)
        assertEquals(exact, ok("""{ "subject": "$exact" }""").subjects[0].name)
    }

    @Test
    fun oneBadItemStopsEverything() {
        assertTrue(HierarchyJsonParser.parse("""[ { "subject": "A" }, { "subject": "" } ]""") is HierarchyJsonResult.Failure)
    }
}
