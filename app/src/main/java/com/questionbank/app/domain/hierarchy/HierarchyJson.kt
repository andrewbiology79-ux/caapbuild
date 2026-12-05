package com.questionbank.app.domain.hierarchy

import com.questionbank.app.domain.cqimport.MiniJson
import com.questionbank.app.domain.cqimport.MiniJsonException
import com.questionbank.app.ui.format.toBengali

/** A chapter read from the pasted JSON; [name] and every topic are already cleaned ([HierarchyName.clean]) and checked. */
data class JsonChapter(val name: String, val topics: List<String>)

/** A subject read from the pasted JSON (plan v3, step 2). */
data class JsonSubject(val name: String, val chapters: List<JsonChapter>)

sealed interface HierarchyJsonResult {
    /** [warnings] never stop the import (for example an unknown key that is ignored). */
    data class Success(val subjects: List<JsonSubject>, val warnings: List<String>) : HierarchyJsonResult

    /** Anything wrong = nothing is written; [message] says where (Bengali). */
    data class Failure(val message: String) : HierarchyJsonResult
}

/**
 * Reads the JSON that is pasted into "JSON পেস্ট করে অধ্যায়-টপিক যোগ" (Type CQ subject list). Pure Kotlin, built on [MiniJson].
 *
 * Accepted shapes: one subject `{ "subject": "...", "chapters": [ { "name": "...", "topics": ["...", ...] }, ... ] }` or a list `[ {...}, {...} ]`
 * of such objects. "chapters" and "topics" may be left out (= none). Keys that start with "_" are notes and ignored; other unknown keys give a
 * warning. Names are cleaned with [HierarchyName.clean]; a blank name, a name longer than [HierarchyName.MAX_LENGTH], a wrong type or a
 * missing "subject" / "name" is a failure for the whole text, because a faulty paste must write nothing.
 * Two equal names are NOT an error here: [HierarchyNumbering] gives the later one a number.
 */
object HierarchyJsonParser {
    private val SUBJECT_KEYS = setOf("subject", "chapters")
    private val CHAPTER_KEYS = setOf("name", "topics")

    private class JsonProblem(message: String) : Exception(message)

    fun parse(text: String): HierarchyJsonResult {
        val root = try {
            MiniJson.parse(text)
        } catch (e: MiniJsonException) {
            return HierarchyJsonResult.Failure("JSON পড়া যায়নি: ${e.message}")
        }
        val raw: List<Any?> = when (root) {
            is Map<*, *> -> listOf(root)
            is List<*> -> root
            else -> return HierarchyJsonResult.Failure("JSON-এর শুরুতে { } (একটি বিষয়) অথবা [ ] (অনেক বিষয়) হওয়ার কথা।")
        }
        if (raw.isEmpty()) return HierarchyJsonResult.Failure("তালিকা খালি — অন্তত একটি বিষয় দরকার।")
        val many = root is List<*>
        val warnings = ArrayList<String>()
        return try {
            val subjects = raw.mapIndexed { i, item ->
                parseSubject(item, if (many) "বিষয় ${(i + 1).toBengali()}" else "বিষয়", warnings)
            }
            HierarchyJsonResult.Success(subjects, warnings)
        } catch (e: JsonProblem) {
            HierarchyJsonResult.Failure(e.message ?: "JSON ঠিক নেই।")
        }
    }

    private fun parseSubject(item: Any?, where: String, warnings: MutableList<String>): JsonSubject {
        val map = item as? Map<*, *> ?: throw JsonProblem("$where: { } বস্তু হওয়ার কথা।")
        warnUnknown(map, SUBJECT_KEYS, where, warnings)
        val name = readName(map["subject"], where, "\"subject\" (বিষয়ের নাম)")
        val rawChapters = map["chapters"]
        val chapters = when (rawChapters) {
            null -> emptyList<JsonChapter>()
            is List<*> -> rawChapters.mapIndexed { j, c -> parseChapter(c, "$where, অধ্যায় ${(j + 1).toBengali()}", warnings) }
            else -> throw JsonProblem("$where: \"chapters\" তালিকা ([ ]) হতে হবে।")
        }
        return JsonSubject(name, chapters)
    }

    private fun parseChapter(item: Any?, where: String, warnings: MutableList<String>): JsonChapter {
        val map = item as? Map<*, *> ?: throw JsonProblem("$where: { } বস্তু হওয়ার কথা (যেমন { \"name\": \"...\", \"topics\": [...] })।")
        warnUnknown(map, CHAPTER_KEYS, where, warnings)
        val name = readName(map["name"], where, "\"name\" (অধ্যায়ের নাম)")
        val rawTopics = map["topics"]
        val topics = when (rawTopics) {
            null -> emptyList<String>()
            is List<*> -> rawTopics.mapIndexed { k, t -> readName(t, "$where, টপিক ${(k + 1).toBengali()}", "টপিকের নাম") }
            else -> throw JsonProblem("$where: \"topics\" তালিকা ([ ]) হতে হবে।")
        }
        return JsonChapter(name, topics)
    }

    private fun readName(raw: Any?, where: String, what: String): String {
        if (raw == null) throw JsonProblem("$where: $what নেই।")
        if (raw !is String) throw JsonProblem("$where: $what লেখা (\"...\") হতে হবে।")
        val name = HierarchyName.clean(raw)
        if (name.isEmpty()) throw JsonProblem("$where: $what খালি।")
        if (name.length > HierarchyName.MAX_LENGTH) {
            throw JsonProblem("$where: $what ${HierarchyName.MAX_LENGTH.toBengali()} অক্ষরের বেশি।")
        }
        return name
    }

    private fun warnUnknown(map: Map<*, *>, known: Set<String>, where: String, warnings: MutableList<String>) {
        val unknown = map.keys.filterIsInstance<String>().filter { it !in known && !it.startsWith("_") }
        if (unknown.isNotEmpty()) {
            warnings += "$where: অচেনা key উপেক্ষা করা হয়েছে: ${unknown.joinToString(", ")}"
        }
    }
}
