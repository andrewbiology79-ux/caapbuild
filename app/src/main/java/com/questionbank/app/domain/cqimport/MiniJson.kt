package com.questionbank.app.domain.cqimport

/** A JSON text that cannot be read. [line] and [column] start at 1. */
class MiniJsonException(message: String, val line: Int, val column: Int) : Exception(message)

/**
 * A small strict JSON reader for the "ফোল্ডার থেকে প্রশ্ন তৈরি কর" file (plan 2026-11-29, step 2). Pure Kotlin: no Android class, so a JVM unit
 * test can run it (android.jar's org.json is only a stub there).
 *
 * Result types: object -> LinkedHashMap<String, Any?> (key order kept), array -> List<Any?>, string -> String,
 * whole number -> Long, other number -> Double, true/false -> Boolean, null -> null.
 *
 * Strict on purpose: a single backslash in front of a letter that is not a JSON escape (\sqrt, \alpha) and a real line break inside a
 * string are errors with a Bengali message that says what to write instead. A single backslash in front of f, b, n, r or t IS a valid
 * JSON escape (\frac becomes form-feed + "rac"), so the reader accepts it and [CqImportParser] warns about the control character.
 */
object MiniJson {
    private const val MAX_DEPTH = 64

    fun parse(text: String): Any? {
        val p = Reader(text.removePrefix("\uFEFF"))
        p.skipWhitespace()
        if (p.atEnd) p.fail("ফাইলটি ফাঁকা")
        val value = p.readValue(0)
        p.skipWhitespace()
        if (!p.atEnd) p.fail("JSON শেষ হওয়ার পরেও বাড়তি লেখা আছে")
        return value
    }

    private class Reader(private val s: String) {
        private var i = 0
        val atEnd: Boolean get() = i >= s.length

        fun fail(message: String, at: Int = i): Nothing {
            val pos = at.coerceIn(0, s.length)
            var line = 1
            var col = 1
            for (k in 0 until pos) {
                if (s[k] == '\n') { line++; col = 1 } else col++
            }
            throw MiniJsonException("$message (লাইন $line, কলাম $col)", line, col)
        }

        fun skipWhitespace() {
            while (i < s.length && (s[i] == ' ' || s[i] == '\t' || s[i] == '\n' || s[i] == '\r')) i++
        }

        fun readValue(depth: Int): Any? {
            if (depth > MAX_DEPTH) fail("JSON-এর ভেতরে ভেতরে বেশি গভীর ঘর")
            if (atEnd) fail("লেখা হঠাৎ শেষ হয়ে গেছে")
            return when (val c = s[i]) {
                '{' -> readObject(depth)
                '[' -> readArray(depth)
                '"' -> readString()
                't' -> literal("true", true)
                'f' -> literal("false", false)
                'n' -> literal("null", null)
                else -> if (c == '-' || c in '0'..'9') readNumber() else fail("এই অক্ষরটি এখানে চলে না: '$c'")
            }
        }

        private fun literal(word: String, value: Any?): Any? {
            if (!s.startsWith(word, i)) fail("এখানে '$word' হওয়ার কথা")
            i += word.length
            return value
        }

        private fun readObject(depth: Int): Map<String, Any?> {
            i++ // {
            val map = LinkedHashMap<String, Any?>()
            skipWhitespace()
            if (!atEnd && s[i] == '}') { i++; return map }
            while (true) {
                skipWhitespace()
                if (atEnd) fail("'}' দিয়ে বন্ধ করা হয়নি")
                if (s[i] != '"') fail("এখানে \"নাম\" (ডাবল কোটে লেখা কী) হওয়ার কথা")
                val key = readString()
                skipWhitespace()
                if (atEnd || s[i] != ':') fail("কী-র পরে ':' হওয়ার কথা")
                i++
                skipWhitespace()
                map[key] = readValue(depth + 1)
                skipWhitespace()
                if (atEnd) fail("'}' দিয়ে বন্ধ করা হয়নি")
                when (s[i]) {
                    ',' -> i++
                    '}' -> { i++; return map }
                    else -> fail("এখানে ',' বা '}' হওয়ার কথা (আগের ঘরের পরে কমা বাদ পড়েছে?)")
                }
            }
        }

        private fun readArray(depth: Int): List<Any?> {
            i++ // [
            val list = ArrayList<Any?>()
            skipWhitespace()
            if (!atEnd && s[i] == ']') { i++; return list }
            while (true) {
                skipWhitespace()
                list.add(readValue(depth + 1))
                skipWhitespace()
                if (atEnd) fail("']' দিয়ে বন্ধ করা হয়নি")
                when (s[i]) {
                    ',' -> i++
                    ']' -> { i++; return list }
                    else -> fail("এখানে ',' বা ']' হওয়ার কথা (আগের ঘরের পরে কমা বাদ পড়েছে?)")
                }
            }
        }

        private fun readString(): String {
            val start = i
            i++ // opening quote
            val sb = StringBuilder()
            while (true) {
                if (atEnd) fail("লেখার শেষে \" বন্ধ করা হয়নি", start)
                val c = s[i++]
                when {
                    c == '"' -> return sb.toString()
                    c == '\\' -> {
                        if (atEnd) fail("লেখা ব্যাকস্ল্যাশে এসে শেষ হয়েছে")
                        val e = s[i++]
                        when (e) {
                            '"' -> sb.append('"')
                            '\\' -> sb.append('\\')
                            '/' -> sb.append('/')
                            'b' -> sb.append('\b')
                            'f' -> sb.append('\u000C')
                            'n' -> sb.append('\n')
                            'r' -> sb.append('\r')
                            't' -> sb.append('\t')
                            'u' -> {
                                if (i + 4 > s.length) fail("\\u-এর পরে ৪টি হেক্স অঙ্ক হওয়ার কথা", i - 2)
                                val hex = s.substring(i, i + 4)
                                val code = hex.toIntOrNull(16)
                                if (code == null || hex.any { it == '+' || it == '-' }) fail("\\u-এর পরে ৪টি হেক্স অঙ্ক হওয়ার কথা", i - 2)
                                sb.append(code.toChar())
                                i += 4
                            }
                            else -> fail(
                                "ভুল ব্যাকস্ল্যাশ '\\$e': JSON-এ ব্যাকস্ল্যাশ দ্বিগুণ লিখতে হয় (\\\\$e)",
                                i - 2,
                            )
                        }
                    }
                    c < ' ' -> fail(
                        "লেখার ভেতরে আসল লাইন-বিরতি বা নিয়ন্ত্রণ অক্ষর আছে; নতুন লাইনের জন্য <br> লিখুন",
                        i - 1,
                    )
                    else -> sb.append(c)
                }
            }
        }

        private fun readNumber(): Any {
            val start = i
            if (s[i] == '-') i++
            if (atEnd || s[i] !in '0'..'9') fail("সংখ্যা ঠিক নেই", start)
            if (s[i] == '0') {
                i++
                if (!atEnd && s[i] in '0'..'9') fail("সংখ্যা শূন্য দিয়ে শুরু হতে পারে না", start)
            } else {
                while (!atEnd && s[i] in '0'..'9') i++
            }
            var isInteger = true
            if (!atEnd && s[i] == '.') {
                isInteger = false
                i++
                if (atEnd || s[i] !in '0'..'9') fail("দশমিকের পরে অঙ্ক হওয়ার কথা", start)
                while (!atEnd && s[i] in '0'..'9') i++
            }
            if (!atEnd && (s[i] == 'e' || s[i] == 'E')) {
                isInteger = false
                i++
                if (!atEnd && (s[i] == '+' || s[i] == '-')) i++
                if (atEnd || s[i] !in '0'..'9') fail("e-এর পরে অঙ্ক হওয়ার কথা", start)
                while (!atEnd && s[i] in '0'..'9') i++
            }
            val raw = s.substring(start, i)
            return if (isInteger) raw.toLongOrNull() ?: raw.toDouble() else raw.toDouble()
        }
    }
}
