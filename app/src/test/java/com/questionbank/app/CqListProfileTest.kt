package com.questionbank.app

import com.questionbank.app.ui.question.CqListProfile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan P2b (T5-2): the Type profile is today's Type wording and has none of the Chapter-only extras; Chapter differs only where planned. */
class CqListProfileTest {
    @Test fun typeProfileKeepsTodaysWordingAndNoExtras() {
        val p = CqListProfile.TYPE
        assertEquals("টপিক", p.containerLabel)
        assertEquals("টপিকে", p.containerLocative)
        assertEquals("টপিকের", p.genitive)
        assertEquals("কার্ডটি মুছতে পারেনি। প্রশ্নটি কোনো সংরক্ষিত প্রশ্নপত্রে ব্যবহৃত হলে তা মুছতে বাধা দেবে।", p.deleteOneFailed)
        assertFalse(p.keepClipboardInSync)
        assertFalse(p.backgroundListWork)
    }

    @Test fun chapterProfileUsesChapterWordsAndKeepsItsSafetyExtras() {
        val p = CqListProfile.CHAPTER
        assertEquals("অধ্যায়", p.containerLabel)
        assertEquals("অধ্যায়ে", p.containerLocative)
        assertEquals("অধ্যায়ের", p.genitive)
        assertTrue(p.keepClipboardInSync)
        assertTrue(p.backgroundListWork)
    }

    @Test fun chapterDeleteFailureDoesNotBlameSavedPapers() {
        // K4: a saved paper keeps its own snapshot, so the Type reason ("used in a saved paper") would be wrong for Chapter.
        val paper = "প্রশ্নপত্র"
        assertTrue(CqListProfile.TYPE.deleteOneFailed.contains(paper))
        assertFalse(CqListProfile.CHAPTER.deleteOneFailed.contains(paper))
        assertFalse(CqListProfile.CHAPTER.deleteManyFailed.contains(paper))
        assertNotEquals(CqListProfile.TYPE.deleteManyFailed, CqListProfile.CHAPTER.deleteManyFailed)
    }

    @Test fun cutMessageTailIsCorrectPerScope() {
        // P3: Type keeps its old tail; Chapter asks to check the list first (a second paste would make a second copy).
        assertEquals("(প্রশ্নপত্রে ব্যবহৃত হতে পারে)।", CqListProfile.TYPE.cutSourceKept)
        assertTrue(CqListProfile.CHAPTER.cutSourceKept.contains("তালিকা"))
        assertFalse(CqListProfile.CHAPTER.cutSourceKept.contains("প্রশ্নপত্র"))
    }
}
