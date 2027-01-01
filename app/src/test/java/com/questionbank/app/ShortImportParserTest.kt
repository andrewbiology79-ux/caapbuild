package com.questionbank.app

import com.questionbank.app.domain.cqimport.ShortImportParser
import com.questionbank.app.domain.cqimport.ShortImportResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class ShortImportParserTest {
    private fun success(json: String) = ShortImportParser.parse(json) as ShortImportResult.Success

    @Test fun readsMainAndAlternativeWithBoards() {
        val q = success(
            """{"version":1,"type":"short","questions":[{"id":"k01","kind":"ka","text":"ক",
            "boards":[{"board":"সম্ভাব্য","years":[2026]}],"answer":[{"type":"text","value":"উ"}],
            "alternatives":[{"text":"খ"}]}]}""",
        ).questions.single()
        assertTrue(!q.hasErrors)
        assertEquals(2, q.variants.size)
        assertEquals("সম্ভাব্য", q.variants[0].boards.single().board)
    }

    @Test fun wrongKindAndEmptyTextAreErrors() {
        val q = success("""{"version":1,"type":"short","questions":[{"id":"k01","kind":"ga","text":""}]}""").questions.single()
        assertEquals(2, q.issues.size)
    }

    @Test fun aCqFileIsRefused() {
        assertTrue(ShortImportParser.parse("""{"version":1,"questions":[]}""") is ShortImportResult.Failure)
    }
}
