package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptRules

/**
 * Reads the "concept" list of one question (plan ফ২, §4): each item is an object with exactly one of "heading", "text" or "image"
 * (keys starting with "_" are notes). Missing, null, [] or only blank parts = no concept, silently. Any other fault drops the WHOLE
 * concept with a reason; it never produces an ERROR. Cleaning follows [ConceptRules.normalizeParts], so what is read here is what
 * will be stored. Pure Kotlin.
 */
object ConceptImportParser {
    private val PART_KEYS = setOf("heading", "text", "image")

    /** [textWarnings]: doubts about the text (control characters); they do not drop the concept. */
    data class Result(val concept: ImportConcept?, val textWarnings: List<String> = emptyList())

    fun parse(raw: Any?, name: String): Result {
        if (raw == null) return Result(null)
        if (raw !is List<*>) return Result(dropped(name, listOf("\"concept\" তালিকা ([ ]) হতে হবে"), emptyList()))

        val mentioned = raw.mapNotNull { ((it as? Map<*, *>)?.get("image") as? String)?.trim()?.takeIf(String::isNotEmpty) }
        val faults = ArrayList<String>()
        val textWarnings = ArrayList<String>()
        val parts = ArrayList<ConceptPart>()
        raw.forEachIndexed { i, item ->
            val at = "concept[${i + 1}]"
            val map = item as? Map<*, *>
            if (map == null) {
                faults += "$at একটি বস্তু ({ }) নয়"
                return@forEachIndexed
            }
            val key = map.keys.map { it.toString() }.filter { !it.startsWith("_") }.singleOrNull()
            if (key == null || key !in PART_KEYS) {
                faults += "$at-এ ঠিক একটি ঘর থাকবে: heading, text অথবা image"
                return@forEachIndexed
            }
            val value = map[key] as? String
            if (value == null) {
                faults += "$at: $key লেখা হতে হবে"
                return@forEachIndexed
            }
            if (key != "image" && value.any { it < ' ' }) {
                textWarnings += "$name: $at: লেখায় ট্যাব/নিয়ন্ত্রণ অক্ষর আছে — JSON-এ ব্যাকস্ল্যাশ দ্বিগুণ লিখতে হয়; নতুন লাইন <br>।"
            }
            parts += when (key) {
                "heading" -> ConceptPart(ConceptPartKind.HEADING, text = value)
                "text" -> ConceptPart(ConceptPartKind.TEXT, text = value)
                else -> ConceptPart(ConceptPartKind.IMAGE, imageId = value.trim())
            }
        }
        if (faults.isNotEmpty()) return Result(dropped(name, faults, mentioned), textWarnings)

        val clean = ConceptRules.normalizeParts(parts).map { part ->
            when (part.kind) {
                ConceptPartKind.HEADING -> ImportConceptPart.Heading(part.text.orEmpty())
                ConceptPartKind.TEXT -> ImportConceptPart.Text(part.text.orEmpty())
                ConceptPartKind.IMAGE -> ImportConceptPart.Image(part.imageId.orEmpty())
            }
        }
        if (clean.isEmpty()) return Result(null)
        return Result(ImportConcept(clean, mentionedFiles = mentioned), textWarnings)
    }

    /** The one sentence shown for a dropped concept. */
    fun droppedMessage(name: String, faults: List<String>): String =
        "$name: কনসেপ্ট যোগ হবে না (প্রশ্ন আটকাবে না) — ${faults.joinToString("; ")}।"

    private fun dropped(name: String, faults: List<String>, mentioned: List<String>) =
        ImportConcept(emptyList(), listOf(droppedMessage(name, faults)), mentioned)
}
