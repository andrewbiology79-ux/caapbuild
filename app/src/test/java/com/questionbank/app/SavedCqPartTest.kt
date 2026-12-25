package com.questionbank.app

import com.questionbank.app.domain.question.SavedCqPart
import java.util.Base64
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SavedCqPartTest {
    private fun encoded(value: String): String =
        Base64.getUrlEncoder().withoutPadding().encodeToString(value.toByteArray(Charsets.UTF_8))

    @Test fun legacyTwelveFieldBookmarkStillLoads() {
        val legacy = listOf(
            "TYPE_CQ", "subject-1", "topic-1", "q-group-1", "question-1", "ক",
            "পুরোনো ক প্রশ্ন", "উদ্দীপক", "পদার্থবিজ্ঞান", "বেগ", "জ্ঞানমূলক", "1234",
        ).map(::encoded).joinToString("|")

        val decoded = SavedCqPart.decode(legacy).single()
        assertEquals("পুরোনো ক প্রশ্ন", decoded.questionText)
        assertEquals("জ্ঞানমূলক", decoded.typeName)
        assertEquals(1234L, decoded.savedAt)
        assertEquals("", decoded.chapterName)
        assertTrue(SavedCqPart.isValid(decoded))
    }

    @Test fun newBookmarkRoundTripsChapterAndMultilineContent() {
        val item = SavedCqPart(
            scope = SavedCqPart.TYPE_CQ,
            subjectId = "subject-1",
            containerId = "topic-1",
            groupKey = "q-group-1",
            questionId = "question-2",
            label = "খ",
            questionText = "সূত্র: $\\frac{v}{t}$\\nদ্বিতীয় লাইন | delimiter",
            stimulusText = "উদ্দীপক\\nঅংশ",
            subjectName = "পদার্থবিজ্ঞান",
            containerName = "বেগ",
            typeName = "অনুধাবনমূলক",
            savedAt = 5678L,
            chapterName = "গতি",
        )

        val decoded = SavedCqPart.decode(SavedCqPart.encode(listOf(item))).single()
        assertEquals(item, decoded)
    }
}
