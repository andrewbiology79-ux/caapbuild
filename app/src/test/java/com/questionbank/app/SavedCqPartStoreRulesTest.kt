package com.questionbank.app

import com.questionbank.app.data.local.dao.SavedCqLocationRow
import com.questionbank.app.data.repository.SavedCqMove
import com.questionbank.app.data.repository.relocateSavedCqParts
import com.questionbank.app.data.repository.pruneCheckedSavedCqParts
import com.questionbank.app.domain.question.SavedCqPart
import org.junit.Assert.assertEquals
import org.junit.Test

class SavedCqPartStoreRulesTest {
    private fun item(id: String, scope: String = SavedCqPart.TYPE_CQ) = SavedCqPart(
        scope = scope,
        subjectId = "subject",
        containerId = "container",
        groupKey = "q-$id",
        questionId = id,
        label = "ক",
        questionText = "প্রশ্ন $id",
        stimulusText = "",
        subjectName = "বিষয়",
        containerName = "অধ্যায়",
        typeName = "জ্ঞানমূলক",
        savedAt = 1L,
    )

    @Test
    fun bookmarkAddedAfterPruneSnapshotIsKept() {
        val old = item("old")
        val addedWhileDaoWasReading = item("new")
        val result = pruneCheckedSavedCqParts(
            current = listOf(old, addedWhileDaoWasReading),
            checkedKeys = setOf(old.key),
            aliveQuestionIds = mapOf(SavedCqPart.TYPE_CQ to setOf(old.questionId)),
        )
        assertEquals(listOf(old, addedWhileDaoWasReading), result)
    }

    @Test
    fun checkedDeletedBookmarkIsPrunedButFailedScopeLookupIsSafe() {
        val deleted = item("deleted")
        val uncheckedChapterItem = item("chapter-new", SavedCqPart.CHAPTER_CQ)
        val result = pruneCheckedSavedCqParts(
            current = listOf(deleted, uncheckedChapterItem),
            checkedKeys = setOf(deleted.key, uncheckedChapterItem.key),
            aliveQuestionIds = mapOf(SavedCqPart.TYPE_CQ to emptySet()),
        )
        assertEquals(listOf(uncheckedChapterItem), result)
    }

    @Test
    fun cutBookmarkFollowsThePastedCopyEvenAfterPrune() {
        val old = item("old", SavedCqPart.CHAPTER_CQ)
        val other = item("other")
        // "old" is already gone from the list, as after a prune that ran before the relocation.
        val result = relocateSavedCqParts(
            current = listOf(other),
            moves = listOf(SavedCqMove(old, "copy", "q-copy")),
            containerId = "target",
            place = SavedCqLocationRow("s2", "নতুন বিষয়", "নতুন অধ্যায়", "নতুন অধ্যায়"),
        )
        val moved = result.single { it.questionId == "copy" }
        assertEquals(2, result.size)
        assertEquals("target", moved.containerId)
        assertEquals("q-copy", moved.groupKey)
        assertEquals("s2", moved.subjectId)
        assertEquals("নতুন অধ্যায়", moved.chapterName)
    }
}
