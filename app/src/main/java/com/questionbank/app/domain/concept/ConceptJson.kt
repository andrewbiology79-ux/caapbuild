package com.questionbank.app.domain.concept

import com.questionbank.app.domain.cqimport.MiniJson
import com.questionbank.app.domain.cqimport.MiniJsonException
import com.questionbank.app.domain.hierarchy.HierarchyName
import com.questionbank.app.ui.format.toBengali

/**
 * What a pasted concept JSON says (step C6-ক): the optional category NAME, the cleaned parts (headings and texts only) and
 * [warnings] that never stop the paste. The parts are exactly what [ConceptRules.normalizeParts] keeps, so what is shown in the
 * preview is what will be stored.
 */
data class ConceptJsonDraft(
    val categoryName: String?,
    val parts: List<ConceptPart>,
    val warnings: List<String> = emptyList(),
) {
    val headingCount: Int get() = parts.count { it.kind == ConceptPartKind.HEADING }
    val textCount: Int get() = parts.count { it.kind == ConceptPartKind.TEXT }
}

sealed interface ConceptJsonResult {
    data class Success(val draft: ConceptJsonDraft) : ConceptJsonResult

    /** Anything wrong = nothing is written; [message] says where (Bengali). */
    data class Failure(val message: String) : ConceptJsonResult
}

/**
 * Reads the JSON pasted into "JSON পেস্ট করে কনসেপ্ট যোগ" (concept window, plan C6). Pure Kotlin, built on [MiniJson].
 *
 * Shape: `{ "category": "কঠিন", "parts": [ { "heading": "..." }, { "text": "..." }, ... ] }`. "category" is optional (missing, null or
 * blank = no category). A bare list `[ {...}, {...} ]` of parts is accepted too (no category). Each part has exactly one of "heading" or
 * "text"; keys starting with "_" are notes. A picture cannot come through JSON ("image" is a failure with a clear sentence: add the
 * picture in the editor afterwards). Any fault fails the WHOLE paste, because a faulty paste must write nothing. Blank boxes are dropped;
 * if nothing is left the paste fails.
 */
object ConceptJsonParser {
    private val ROOT_KEYS = setOf("category", "parts")
    private val PART_KEYS = setOf("heading", "text")

    private class JsonProblem(message: String) : Exception(message)

    /** The example the window shows; tapping it copies it. */
    val EXAMPLE: String = listOf(
        "{",
        "  \"category\": \"কঠিন\",",
        "  \"parts\": [",
        "    { \"heading\": \"মূল সূত্র\" },",
        "    { \"text\": \"ভরবেগ \$p = mv\$ এবং বল \$F = \\\\frac{dp}{dt}\$<br>দ্বিতীয় লাইন\" },",
        "    { \"heading\": \"উদাহরণ\" },",
        "    { \"text\": \"একটি সংখ্যাগত উদাহরণ\" }",
        "  ]",
        "}",
    ).joinToString("\n")

    fun parse(text: String): ConceptJsonResult {
        if (text.isBlank()) return ConceptJsonResult.Failure("JSON পেস্ট করুন।")
        val root = try {
            MiniJson.parse(text)
        } catch (e: MiniJsonException) {
            return ConceptJsonResult.Failure("JSON পড়া যায়নি: ${e.message}")
        }
        val warnings = ArrayList<String>()
        return try {
            when (root) {
                is Map<*, *> -> fromObject(root, warnings)
                is List<*> -> build(null, root, warnings)
                else -> throw JsonProblem("JSON-এর শুরুতে { } (category ও parts সহ) অথবা [ ] (শুধু parts) হওয়ার কথা।")
            }
        } catch (e: JsonProblem) {
            ConceptJsonResult.Failure(e.message ?: "JSON ঠিক নেই।")
        }
    }

    private fun fromObject(map: Map<*, *>, warnings: MutableList<String>): ConceptJsonResult {
        val unknown = map.keys.map { it.toString() }.filter { it !in ROOT_KEYS && !it.startsWith("_") }
        if (unknown.isNotEmpty()) warnings += "অচেনা key উপেক্ষা করা হয়েছে: ${unknown.joinToString(", ")}"
        val category = when (val raw = map["category"]) {
            null -> null
            is String -> ConceptRules.cleanName(raw).takeIf { it.isNotEmpty() }
            else -> throw JsonProblem("\"category\" লেখা (\"...\") হতে হবে।")
        }
        if (category != null && category.length > HierarchyName.MAX_LENGTH) {
            throw JsonProblem("\"category\" ${HierarchyName.MAX_LENGTH.toBengali()} অক্ষরের বেশি।")
        }
        val rawParts = map["parts"] ?: throw JsonProblem("\"parts\" নেই — হেডিং ও লেখার তালিকা দরকার।")
        if (rawParts !is List<*>) throw JsonProblem("\"parts\" তালিকা ([ ]) হতে হবে।")
        return build(category, rawParts, warnings)
    }

    private fun build(category: String?, rawParts: List<*>, warnings: MutableList<String>): ConceptJsonResult {
        val parts = ArrayList<ConceptPart>()
        rawParts.forEachIndexed { i, item ->
            val at = "অংশ ${(i + 1).toBengali()}"
            val map = item as? Map<*, *> ?: throw JsonProblem("$at: { } বস্তু হওয়ার কথা (যেমন { \"text\": \"...\" })।")
            val keys = map.keys.map { it.toString() }.filter { !it.startsWith("_") }
            if (keys.singleOrNull() == "image") {
                throw JsonProblem("$at: ছবি JSON দিয়ে আসে না। কনসেপ্ট তৈরির পরে এডিটরে ছবি যোগ করুন।")
            }
            val key = keys.singleOrNull()
            if (key == null || key !in PART_KEYS) {
                throw JsonProblem("$at: ঠিক একটি ঘর থাকবে — heading অথবা text।")
            }
            val value = map[key] as? String ?: throw JsonProblem("$at: $key লেখা (\"...\") হতে হবে।")
            if (value.any { it < ' ' }) {
                warnings += "$at: লেখায় ট্যাব/নিয়ন্ত্রণ অক্ষর আছে — JSON-এ ব্যাকস্ল্যাশ দ্বিগুণ লিখতে হয়; নতুন লাইন <br>।"
            }
            parts += if (key == "heading") ConceptPart(ConceptPartKind.HEADING, text = value) else ConceptPart(ConceptPartKind.TEXT, text = value)
        }
        val clean = ConceptRules.normalizeParts(parts)
        if (clean.isEmpty()) throw JsonProblem("কোনো হেডিং বা লেখা নেই — খালি কনসেপ্ট যোগ করা যায় না।")
        return ConceptJsonResult.Success(ConceptJsonDraft(category, clean, warnings))
    }
}
