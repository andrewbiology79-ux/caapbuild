package com.questionbank.app

import com.questionbank.app.domain.hierarchy.HierarchyLevel
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.domain.hierarchy.HierarchyNumbering
import com.questionbank.app.domain.hierarchy.JsonChapter
import com.questionbank.app.domain.hierarchy.JsonSubject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan v3, step 2: the "same name gets a number" rule (ধ৩). */
class HierarchyNumberingTest {
    @Test
    fun aFreeNameIsKept() {
        assertEquals("Physics 1st", HierarchyNumbering.uniqueName("Physics 1st", setOf("Physics 2nd")))
    }

    @Test
    fun aTakenNameGetsNumberTwoThenThree() {
        assertEquals("Physics 1st (২)", HierarchyNumbering.uniqueName("Physics 1st", setOf("Physics 1st")))
        assertEquals("Physics 1st (৩)", HierarchyNumbering.uniqueName("Physics 1st", setOf("Physics 1st", "Physics 1st (২)")))
    }

    @Test
    fun theSmallestFreeNumberFillsAGap() {
        assertEquals("A (২)", HierarchyNumbering.uniqueName("A", setOf("A", "A (৩)")))
    }

    @Test
    fun numbersAreBengaliDigitsInBrackets() {
        assertEquals(" (২)", HierarchyNumbering.suffix(2))
        assertEquals(" (১২)", HierarchyNumbering.suffix(12))
    }

    @Test
    fun equalNamesInsideTheListAreNumberedOneAfterTheOther() {
        assertEquals(listOf("t", "t (২)", "t (৩)", "u"), HierarchyNumbering.assign(listOf("t", "t", "t", "u"), emptySet()))
    }

    @Test
    fun listAndExistingNamesCollideTogether() {
        assertEquals(listOf("A (২)", "A (৩)"), HierarchyNumbering.assign(listOf("A", "A"), setOf("A")))
    }

    @Test
    fun aNumberedNameThatIsAlreadyTakenGetsAnotherNumber() {
        assertEquals(listOf("A (২)", "A (২) (২)"), HierarchyNumbering.assign(listOf("A", "A (২)"), setOf("A")))
    }

    @Test
    fun theResultNeverExceedsTheLengthLimit() {
        val full = "ক".repeat(HierarchyName.MAX_LENGTH)
        val r = HierarchyNumbering.uniqueName(full, setOf(full))
        assertEquals(HierarchyName.MAX_LENGTH, r.length)
        assertTrue(r.endsWith(" (২)"))
        val r3 = HierarchyNumbering.uniqueName(full, setOf(full, r))
        assertTrue(r3.length <= HierarchyName.MAX_LENGTH && r3.endsWith(" (৩)") && r3 != r)
    }

    @Test
    fun cuttingNeverLeavesHalfASurrogatePair() {
        val emoji = "\uD83D\uDE00"
        val name = "a" + emoji.repeat(HierarchyName.MAX_LENGTH / 2)
        val r = HierarchyNumbering.uniqueName(name, setOf(name))
        assertTrue(r.length <= HierarchyName.MAX_LENGTH)
        assertTrue(!r.substringBefore(" (").last().isHighSurrogate())
    }

    private fun subject(name: String, vararg chapters: JsonChapter) = JsonSubject(name, chapters.toList())

    @Test
    fun planNumbersSubjectsAgainstTheDatabaseAndInnerItemsAgainstEachOther() {
        val plan = HierarchyNumbering.plan(
            listOf(
                subject("Physics 1st", JsonChapter("ভেক্টর", listOf("সূচনা", "সূচনা")), JsonChapter("ভেক্টর", listOf("সূচনা"))),
                subject("Physics 1st"),
            ),
            existingSubjectNames = setOf("Physics 1st"),
        )
        assertEquals(listOf("Physics 1st (২)", "Physics 1st (৩)"), plan.subjects.map { it.name })
        assertEquals(listOf("ভেক্টর", "ভেক্টর (২)"), plan.subjects[0].chapters.map { it.name })
        assertEquals(listOf("সূচনা", "সূচনা (২)"), plan.subjects[0].chapters[0].topics.map { it.name })
        // Topics are numbered per chapter: the same name in another chapter is free again.
        assertEquals(listOf("সূচনা"), plan.subjects[0].chapters[1].topics.map { it.name })
        assertEquals("Physics 1st", plan.subjects[0].original)
    }

    @Test
    fun planCountsAndRenameLines() {
        val plan = HierarchyNumbering.plan(
            listOf(subject("A", JsonChapter("c", listOf("t", "t")))),
            existingSubjectNames = setOf("A"),
        )
        assertEquals(1, plan.subjectCount)
        assertEquals(1, plan.chapterCount)
        assertEquals(2, plan.topicCount)
        assertEquals(listOf(HierarchyLevel.SUBJECT, HierarchyLevel.TOPIC), plan.renames.map { it.level })
        assertEquals(listOf("বিষয়: A → A (২)", "টপিক: t → t (২)"), plan.renameLines())
        assertEquals("১ টি নতুন বিষয়, ১ টি অধ্যায়, ২ টি টপিক। এর মধ্যে ২ টির নামে সংখ্যা যোগ হবে।", plan.summary())
    }

    @Test
    fun summaryWithoutRenamesHasNoSecondSentence() {
        val plan = HierarchyNumbering.plan(listOf(subject("A", JsonChapter("c", listOf("t")))), emptySet())
        assertEquals("১ টি নতুন বিষয়, ১ টি অধ্যায়, ১ টি টপিক।", plan.summary())
        assertTrue(plan.renames.isEmpty())
        assertTrue(plan.renameLines().isEmpty())
    }
}
