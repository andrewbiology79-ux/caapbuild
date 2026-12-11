package com.questionbank.app

import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.NewPaperHistory
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Test

/** The remembered texts of the new-paper form (pure rules). */
class NewPaperHistoryTest {
    @Test
    fun aNewTextGoesToTheTopAndASameTextIsKeptOnce() {
        var list = emptyList<String>()
        list = NewPaperHistory.remember(list, "ক")
        list = NewPaperHistory.remember(list, "খ")
        list = NewPaperHistory.remember(list, "ক")
        assertEquals(listOf("ক", "খ"), list)
    }

    @Test
    fun blankTextsAreNeverKept() {
        assertEquals(listOf("ক"), NewPaperHistory.remember(listOf("ক"), "   "))
        assertEquals(emptyList<String>(), NewPaperHistory.remember(emptyList(), ""))
    }

    @Test
    fun atMostTenAreKeptAndTheOldestDropsOut() {
        var list = emptyList<String>()
        for (i in 1..12) list = NewPaperHistory.remember(list, "t$i")
        assertEquals(10, list.size)
        assertEquals("t12", list.first())
        assertEquals("t3", list.last())
        assertFalse("t1" in list)
    }

    @Test
    fun deletingRemovesOnlyThatText() {
        assertEquals(listOf("ক", "গ"), NewPaperHistory.remove(listOf("ক", "খ", "গ"), "খ"))
    }

    @Test
    fun savingTheFormRemembersEveryFilledBoxInItsOwnList() {
        val input = NewPaperFormInput(title = " শিরোনাম ", categoryId = "c1", subjectLine = "", noteText = "নোট", durationText = "২ ঘণ্টা", marksText = "৫০")
        val history = NewPaperHistory.rememberForm(emptyMap(), input)
        assertEquals(listOf("শিরোনাম"), history[NewPaperField.TITLE])
        assertNull(history[NewPaperField.SUBJECT])
        assertEquals(listOf("নোট"), history[NewPaperField.NOTE])
        assertEquals(listOf("২ ঘণ্টা"), history[NewPaperField.DURATION])
        assertEquals(listOf("৫০"), history[NewPaperField.MARKS])
    }

    @Test
    fun deletingTheLastTextOfABoxRemovesTheBox() {
        val history = mapOf(NewPaperField.TITLE to listOf("ক"), NewPaperField.NOTE to listOf("খ"))
        val after = NewPaperHistory.removeFrom(history, NewPaperField.TITLE, "ক")
        assertNull(after[NewPaperField.TITLE])
        assertEquals(listOf("খ"), after[NewPaperField.NOTE])
    }

    @Test
    fun encodeAndDecodeRoundTripEvenWithNewlinesAndDropBadParts() {
        val list = listOf("এক\nদুই", "তিন")
        assertEquals(list, NewPaperHistory.decode(NewPaperHistory.encode(list)))
        assertEquals(emptyList<String>(), NewPaperHistory.decode(null))
        assertEquals(listOf("ক"), NewPaperHistory.decode("ক\u001F\u001F ক"))
    }
}
