package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.PaperSourceRowDb
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import org.json.JSONArray
import org.json.JSONObject

/** One part (ক/খ/গ/ঘ) of a CQ card with its solution parts, as read from the question bank when a card is copied into a paper. */
data class CardPartSnapshot(
    val source: PaperSourceRowDb,
    val solutions: List<Pair<String, String?>>,
)

/**
 * Immutable, versioned snapshot stored on each paper item. Never re-resolve it from a live question after insertion.
 *
 * Version 1: one question row (one ক/খ/গ/ঘ part). Version 2 (step E): one full CQ card = one item; the top-level fields keep the
 * version 1 meaning (question = all parts as text, marks = their sum, solutions = all solution parts) so every reader keeps
 * working, and "parts" lists the parts one by one.
 */
object PaperSnapshotCodec {
    const val CURRENT_SCHEMA_VERSION = 2

    fun encode(
        source: PaperSourceRowDb,
        solutions: List<Pair<String, String?>>,
    ): String = JSONObject().apply {
        put("schemaVersion", CURRENT_SCHEMA_VERSION)
        put("scope", source.scope)
        put("sourceQuestionId", source.questionId)
        put("subject", JSONObject().put("id", source.subjectId).put("name", source.subjectName))
        put("chapter", JSONObject().put("id", source.chapterId).put("name", source.chapterName))
        put("container", JSONObject().put("id", source.containerId).put("name", source.containerName))
        put("stimulus", source.stimulusText)
        put("reference", source.referenceText)
        put("label", source.label)
        put("marks", source.marks)
        put("question", source.questionText)
        put("shortAnswer", source.shortAnswer)
        put("questionTypeId", source.questionTypeId)
        put("rating", source.rating)
        put("solutions", JSONArray().apply {
            solutions.forEachIndexed { index, part ->
                put(JSONObject().put("position", index).put("type", part.first).put("text", part.second))
            }
        })
    }.toString()

    /** Snapshot of one full CQ card: the stimulus once, every part in the given order (ক, খ, গ, ঘ), marks = the sum of the parts. */
    fun encodeCard(parts: List<CardPartSnapshot>): String {
        require(parts.isNotEmpty()) { "A card needs at least one question" }
        val first = parts.first().source
        val questionText = parts.joinToString("\n") { part ->
            val label = part.source.label.trim()
            if (parts.size == 1 && label.isEmpty()) part.source.questionText else "$label) ${part.source.questionText}".trim()
        }
        val answerText = parts.filter { it.source.shortAnswer.isNotBlank() }.joinToString("\n") { part ->
            val label = part.source.label.trim()
            if (parts.size == 1 || label.isEmpty()) part.source.shortAnswer else "$label) ${part.source.shortAnswer}"
        }
        return JSONObject().apply {
            put("schemaVersion", CURRENT_SCHEMA_VERSION)
            put("kind", "CQ_CARD")
            put("scope", first.scope)
            put("sourceQuestionId", first.questionId)
            put("subject", JSONObject().put("id", first.subjectId).put("name", first.subjectName))
            put("chapter", JSONObject().put("id", first.chapterId).put("name", first.chapterName))
            put("container", JSONObject().put("id", first.containerId).put("name", first.containerName))
            put("stimulus", first.stimulusText)
            put("reference", first.referenceText)
            put("label", "")
            put("marks", parts.sumOf { it.source.marks })
            put("question", questionText)
            put("shortAnswer", answerText)
            put("questionTypeId", first.questionTypeId)
            put("rating", first.rating)
            put("parts", JSONArray().apply {
                parts.forEach { part ->
                    put(
                        JSONObject()
                            .put("questionId", part.source.questionId)
                            .put("label", part.source.label)
                            .put("marks", part.source.marks)
                            .put("question", part.source.questionText)
                            .put("shortAnswer", part.source.shortAnswer)
                            .put("questionTypeId", part.source.questionTypeId)
                            .put("rating", part.source.rating)
                    )
                }
            })
            put("solutions", JSONArray().apply {
                var position = 0
                parts.forEach { part ->
                    part.solutions.forEach { solution ->
                        put(
                            JSONObject().put("position", position++).put("type", solution.first).put("text", solution.second)
                                .put("part", part.source.label)
                        )
                    }
                }
            })
        }.toString()
    }

    /** How many parts (ক/খ/গ/ঘ) the item holds; 1 for a version 1 snapshot. */
    fun partCount(json: String): Int = runCatching {
        JSONObject(json).optJSONArray("parts")?.length() ?: 1
    }.getOrDefault(1)

    /**
     * Every question id the item holds: each part of a version 2 card, or the single question of a version 1 snapshot. The
     * "used before" check looks these up, so a card is found by ANY of its parts, not only the first (the anchor).
     */
    fun questionIds(json: String): List<String> = runCatching {
        val root = JSONObject(json)
        val parts = root.optJSONArray("parts")
        val ids = if (parts != null && parts.length() > 0) {
            (0 until parts.length()).mapNotNull { parts.optJSONObject(it)?.optString("questionId")?.takeIf { id -> id.isNotBlank() } }
        } else {
            listOfNotNull(root.optString("sourceQuestionId").takeIf { it.isNotBlank() })
        }
        ids.distinct()
    }.getOrDefault(emptyList())

    /** One part (ক/খ/গ/ঘ) of an item as the editor lists it. [label] is empty for a version 1 snapshot without a label. */
    data class PartView(val label: String, val text: String, val marks: Double, val shortAnswer: String)

    /** The stimulus text of an item (empty when there is none or the snapshot cannot be read). */
    fun stimulusText(json: String): String = runCatching { JSONObject(json).optString("stimulus") }.getOrDefault("")

    /**
     * The parts of an item in their order: every entry of a version 2 card's "parts", or one part made of the top-level fields
     * for a version 1 snapshot. An unreadable snapshot gives an empty list.
     */
    fun parts(json: String): List<PartView> = runCatching {
        val root = JSONObject(json)
        val array = root.optJSONArray("parts")
        if (array != null && array.length() > 0) {
            (0 until array.length()).mapNotNull { index ->
                val part = array.optJSONObject(index) ?: return@mapNotNull null
                PartView(
                    label = part.optString("label").trim(),
                    text = part.optString("question"),
                    marks = part.optDouble("marks", 0.0),
                    shortAnswer = part.optString("shortAnswer"),
                )
            }
        } else {
            listOf(
                PartView(
                    label = root.optString("label").trim(),
                    text = root.optString("question"),
                    marks = root.optDouble("marks", 0.0),
                    shortAnswer = root.optString("shortAnswer"),
                )
            )
        }
    }.getOrDefault(emptyList())

    fun title(json: String, override: PaperItemOverridesEntity? = null): String = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION) { "Unsupported paper snapshot version" }
        override?.questionTextOverride?.takeIf { it.isNotBlank() } ?: root.optString("question").ifBlank { "প্রশ্ন" }
    }.getOrDefault("সংরক্ষিত প্রশ্ন")

    fun stimulusPreview(json: String, override: PaperItemOverridesEntity? = null): String = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION) { "Unsupported paper snapshot version" }
        buildString {
            val stimulus = override?.stimulusTextOverride ?: root.optString("stimulus")
            val reference = root.optString("reference")
            if (stimulus.isNotBlank()) append("উদ্দীপক: ").append(stimulus).append("\n")
            if (reference.isNotBlank()) append("তথ্য: ").append(reference)
        }.trim()
    }.getOrDefault("Snapshot পড়া যায়নি")

    fun questionPreview(json: String, override: PaperItemOverridesEntity? = null): String = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION) { "Unsupported paper snapshot version" }
        buildString {
            val question = override?.questionTextOverride ?: root.optString("question")
            val answer = override?.shortAnswerOverride ?: root.optString("shortAnswer")
            append(question)
            if (answer.isNotBlank()) append("\nউত্তর: ").append(answer)
        }
    }.getOrDefault("Snapshot পড়া যায়নি")

    fun bodyPreview(json: String, override: PaperItemOverridesEntity? = null): String =
        listOf(stimulusPreview(json, override), questionPreview(json, override))
            .filter { it.isNotBlank() }.joinToString("\n")

    fun solutionPreview(json: String, override: PaperItemOverridesEntity? = null): String = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION) { "Unsupported paper snapshot version" }
        val rawOverride = override?.solutionJsonOverride?.takeIf { it.isNotBlank() }
        val solutions = if (rawOverride != null) {
            runCatching { JSONObject(rawOverride).optJSONArray("solutions") }.getOrNull()
                ?: runCatching { JSONArray(rawOverride) }.getOrNull()
        } else root.optJSONArray("solutions")
        buildString {
            if (solutions != null) for (index in 0 until solutions.length()) {
                val part = solutions.optJSONObject(index) ?: continue
                if (part.optString("type").equals("TEXT", true) && part.optString("text").isNotBlank()) {
                    val partLabel = part.optString("part").trim()
                    append(if (partLabel.isEmpty()) "সমাধান: " else "সমাধান $partLabel) ").append(part.optString("text")).append("\n")
                }
            }
        }.trim()
    }.getOrDefault("")

    /**
     * The TEXT solutions of an item as (part label, text) pairs in their order; the label is empty for a solution of the whole
     * question. Same source as [solutionPreview]: a saved paper-only solution replaces the snapshot's. Used by the PDF.
     */
    fun solutionTexts(json: String, override: PaperItemOverridesEntity? = null): List<Pair<String, String>> = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION) { "Unsupported paper snapshot version" }
        val rawOverride = override?.solutionJsonOverride?.takeIf { it.isNotBlank() }
        val solutions = if (rawOverride != null) {
            runCatching { JSONObject(rawOverride).optJSONArray("solutions") }.getOrNull()
                ?: runCatching { JSONArray(rawOverride) }.getOrNull()
        } else root.optJSONArray("solutions")
        val out = ArrayList<Pair<String, String>>()
        if (solutions != null) for (index in 0 until solutions.length()) {
            val part = solutions.optJSONObject(index) ?: continue
            if (part.optString("type").equals("TEXT", true) && part.optString("text").isNotBlank()) {
                out += part.optString("part").trim() to part.optString("text")
            }
        }
        out
    }.getOrDefault(emptyList())

    fun preview(json: String, override: PaperItemOverridesEntity? = null): String =
        listOf(bodyPreview(json, override), solutionPreview(json, override))
            .filter { it.isNotBlank() }.joinToString("\n")

    fun marks(json: String): Double = runCatching {
        val root = JSONObject(json)
        require(root.getInt("schemaVersion") in 1..CURRENT_SCHEMA_VERSION)
        root.optDouble("marks", 0.0)
    }.getOrDefault(0.0)
}
