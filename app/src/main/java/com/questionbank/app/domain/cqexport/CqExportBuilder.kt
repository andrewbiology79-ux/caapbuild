package com.questionbank.app.domain.cqexport

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import com.questionbank.app.domain.question.groupBoardYears

/** One selected card and its concept (null: the card has none). */
data class CqExportCard(val group: SavedGroup, val concept: Concept? = null)

/** A picture of the export: [fileName] is the name written in the JSON and in the ZIP, [imageId] the stored picture. */
data class CqExportImage(val fileName: String, val imageId: String)

/** @property notes what could not be exported exactly (Bengali); also written into the JSON as "_issues". */
data class CqExportResult(val json: String, val images: List<CqExportImage>, val questionCount: Int, val notes: List<String>)

/**
 * The selected cards as the JSON that "ফোল্ডার থেকে প্রশ্ন তৈরি" reads (version 1), so an export can be imported again.
 * Categories and ratings are left out (owner decision). Pure Kotlin.
 */
object CqExportBuilder {
    private val LABEL_KEYS = mapOf(CqLabel.KA to "ka", CqLabel.KHA to "kha", CqLabel.GA to "ga", CqLabel.GHA to "gha")

    /** [imageExtension]: "jpg", "png" or "webp" of a stored picture, or null when its file is missing. */
    fun build(cards: List<CqExportCard>, imageExtension: (String) -> String?): CqExportResult {
        val images = ArrayList<CqExportImage>()
        val notes = ArrayList<String>()
        val questions = ArrayList<Map<String, Any>>()

        for (card in cards) {
            val id = "q" + (questions.size + 1).toString().padStart(2, '0')
            val counters = HashMap<String, Int>()
            val cardImages = ArrayList<CqExportImage>()

            fun picture(imageId: String, part: String): String? {
                val extension = imageExtension(imageId)
                if (extension == null) {
                    notes += "$id: একটি ছবির ফাইল পাওয়া যায়নি, তাই বাদ গেছে ($part)।"
                    return null
                }
                val number = (counters[part] ?: 0) + 1
                counters[part] = number
                val name = "${id}_${part}_$number.$extension"
                cardImages += CqExportImage(name, imageId)
                return name
            }

            val group = card.group
            val question = LinkedHashMap<String, Any>()
            question["id"] = id

            val stimulusImages = group.stimulusImages.sortedBy { it.position }.mapNotNull { image ->
                val placement = if (image.placement == "BOTTOM") "BOTTOM" else "TOP"
                picture(image.imageId, "stim_" + placement.lowercase())?.let { mapOf("file" to it, "placement" to placement) }
            }
            if (group.stimulusText.isNotBlank() || stimulusImages.isNotEmpty()) {
                val stimulus = LinkedHashMap<String, Any>()
                stimulus["text"] = group.stimulusText
                if (group.referenceText.isNotBlank()) stimulus["reference"] = group.referenceText
                if (group.stimulusBoards.isNotEmpty()) stimulus["boards"] = boards(group.stimulusBoards)
                if (stimulusImages.isNotEmpty()) stimulus["images"] = stimulusImages
                question["stimulus"] = stimulus
            }

            for ((label, sub) in byLabel(group.subQuestions, id, notes)) {
                val key = LABEL_KEYS.getValue(label)
                val block = LinkedHashMap<String, Any>()
                block["text"] = sub.text
                if (sub.shortAnswer.isNotBlank()) block["answer"] = sub.shortAnswer
                block["marks"] = sub.marks
                if (sub.boards.isNotEmpty()) block["boards"] = boards(sub.boards)
                val ordered = sub.orderedSolutionParts.sortedBy { it.position }
                val solution = if (ordered.isNotEmpty()) {
                    ordered.mapNotNull { part ->
                        if (part.partType == "IMAGE") {
                            part.imageId?.let { picture(it, key) }?.let { mapOf("type" to "image", "file" to it) }
                        } else {
                            part.textContent?.takeIf { it.isNotBlank() }?.let { mapOf("type" to "text", "value" to it) }
                        }
                    }
                } else {
                    sub.solutionParts.filter { it.isNotBlank() }.map { mapOf("type" to "text", "value" to it) }
                }
                if (solution.isNotEmpty()) block["solution"] = solution
                question[key] = block
            }

            val concept = card.concept?.parts.orEmpty().mapNotNull { part ->
                when (part.kind) {
                    ConceptPartKind.HEADING -> part.text?.let { mapOf("heading" to it) }
                    ConceptPartKind.TEXT -> part.text?.let { mapOf("text" to it) }
                    ConceptPartKind.IMAGE -> part.imageId?.let { picture(it, "concept") }?.let { mapOf("image" to it) }
                }
            }
            if (concept.isNotEmpty()) question["concept"] = concept

            if (LABEL_KEYS.values.none { it in question } && "stimulus" !in question) {
                notes += "একটি কার্ডে লেখার মতো কিছু ছিল না, তাই বাদ গেছে।"
                continue
            }
            images += cardImages
            questions += question
        }

        val root = LinkedHashMap<String, Any>()
        root["version"] = 1
        if (notes.isNotEmpty()) root["_issues"] = notes
        root["questions"] = questions
        return CqExportResult(JsonText.write(root), images, questions.size, notes)
    }

    /** ক-ঘ by their own label; a sub-question without a label takes the first free one, and the notes say so. */
    private fun byLabel(subs: List<SavedSubQuestion>, id: String, notes: MutableList<String>): List<Pair<CqLabel, SavedSubQuestion>> {
        val out = LinkedHashMap<CqLabel, SavedSubQuestion>()
        val rest = ArrayList<SavedSubQuestion>()
        for (sub in subs) {
            val label = sub.label
            if (label != null && label !in out) out[label] = sub else rest += sub
        }
        for (sub in rest) {
            val free = CqLabel.entries.firstOrNull { it !in out }
            if (free == null) {
                notes += "$id: চারটির বেশি প্রশ্ন, একটি বাদ গেছে।"
            } else {
                out[free] = sub
                notes += "$id: দাগহীন একটি প্রশ্ন \"${free.letter}\" হিসেবে লেখা হয়েছে।"
            }
        }
        return CqLabel.entries.mapNotNull { label -> out[label]?.let { label to it } }
    }

    private fun boards(tags: List<BoardTag>): List<Map<String, Any>> =
        groupBoardYears(tags).map { mapOf("board" to it.boardCode, "years" to it.years) }
}

/** Writes maps, lists, strings and numbers as indented JSON. Bengali stays readable. */
internal object JsonText {
    fun write(value: Any): String = buildString { emit(value, this, 0) }

    private fun emit(value: Any?, out: StringBuilder, depth: Int) {
        when (value) {
            is Map<*, *> -> block(out, depth, '{', '}', value.entries.toList()) { entry ->
                quote(entry.key.toString(), out)
                out.append(": ")
                emit(entry.value, out, depth + 1)
            }
            is List<*> -> block(out, depth, '[', ']', value) { emit(it, out, depth + 1) }
            is String -> quote(value, out)
            is Double -> out.append(if (value % 1.0 == 0.0) value.toLong().toString() else value.toString())
            else -> out.append(value.toString())
        }
    }

    private fun <T> block(out: StringBuilder, depth: Int, open: Char, close: Char, items: List<T>, item: (T) -> Unit) {
        out.append(open)
        items.forEachIndexed { index, it ->
            if (index > 0) out.append(',')
            out.append('\n').append(" ".repeat(depth + 1))
            item(it)
        }
        if (items.isNotEmpty()) out.append('\n').append(" ".repeat(depth))
        out.append(close)
    }

    private fun quote(text: String, out: StringBuilder) {
        out.append('"')
        for (c in text) {
            when (c) {
                '"' -> out.append("\\\"")
                '\\' -> out.append("\\\\")
                '\n' -> out.append("\\n")
                '\r' -> out.append("\\r")
                '\t' -> out.append("\\t")
                else -> if (c < ' ') out.append("\\u").append(c.code.toString(16).padStart(4, '0')) else out.append(c)
            }
        }
        out.append('"')
    }
}
