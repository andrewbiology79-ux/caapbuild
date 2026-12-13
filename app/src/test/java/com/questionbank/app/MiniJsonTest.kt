package com.questionbank.app

import com.questionbank.app.domain.cqimport.MiniJson
import com.questionbank.app.domain.cqimport.MiniJsonException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Step 2 of the plan 2026-11-29: the small strict JSON reader. Pure JVM. */
class MiniJsonTest {
    private fun failure(text: String): MiniJsonException {
        try {
            MiniJson.parse(text)
        } catch (e: MiniJsonException) {
            return e
        }
        fail("expected a MiniJsonException for: $text")
        throw IllegalStateException()
    }

    @Test fun readsObjectsArraysNumbersAndLiterals() {
        val v = MiniJson.parse("""{"a":[1,2.5,-3,1e2],"b":true,"c":false,"d":null,"e":"x"}""") as Map<*, *>
        assertEquals(listOf(1L, 2.5, -3L, 100.0), v["a"])
        assertEquals(true, v["b"])
        assertEquals(false, v["c"])
        assertTrue(v.containsKey("d"))
        assertNull(v["d"])
        assertEquals("x", v["e"])
        assertEquals(listOf("a", "b", "c", "d", "e"), v.keys.toList())
    }

    @Test fun decodesEscapesAndBengaliText() {
        val v = MiniJson.parse("\"\\\"q\\\" \\\\ \\/ \\u09E6 ত্বরণ\"")
        assertEquals("\"q\" \\ / \u09E6 ত্বরণ", v)
    }

    @Test fun doubledBackslashKeepsLatexIntact() {
        // JSON text: "$\\frac{a}{b}$"  ->  string: $\frac{a}{b}$
        val v = MiniJson.parse("\"\\\\frac{a}{b}\"")
        assertEquals("\\frac{a}{b}", v)
    }

    @Test fun singleBackslashBeforeNonEscapeLetterIsAnErrorWithAdvice() {
        val e = failure("\"x \\sqrt{2}\"")
        assertTrue(e.message!!.contains("ব্যাকস্ল্যাশ"))
        assertEquals(1, e.line)
    }

    @Test fun singleBackslashFracIsAValidEscapeThatTheParserLaterWarnsAbout() {
        val v = MiniJson.parse("\"\\frac\"") as String
        assertEquals('\u000C', v[0])
        assertEquals("rac", v.substring(1))
    }

    @Test fun realLineBreakInsideAStringIsAnError() {
        val e = failure("{\"a\":\"line1\nline2\"}")
        assertTrue(e.message!!.contains("<br>"))
        assertEquals(1, e.line)
    }

    @Test fun errorsTellLineAndColumn() {
        val e = failure("{\n  \"a\": 1\n  \"b\": 2\n}")
        assertEquals(3, e.line)
        assertTrue(e.message!!.contains("লাইন 3"))
    }

    @Test fun rejectsBrokenDocuments() {
        failure("")
        failure("   ")
        failure("{\"a\":1,}")
        failure("[1,2")
        failure("{\"a\":1} extra")
        failure("{\"a\" 1}")
        failure("{a:1}")
        failure("\"unclosed")
        failure("[01]")
        failure("\"\\u12\"")
    }

    @Test fun ignoresAByteOrderMarkAndOuterWhitespace() {
        assertEquals(listOf(1L), MiniJson.parse("\uFEFF  [1]  \n"))
    }

    @Test fun refusesAbsurdNesting() {
        failure("[".repeat(200) + "]".repeat(200))
    }
}
