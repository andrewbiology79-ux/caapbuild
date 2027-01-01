package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.ui.format.toBengali

/**
 * Reads and checks the JSON of "ফোল্ডার থেকে প্রশ্ন তৈরি কর" (plan 2026-11-29, parts 3, 5, 12 and 13.1). Pure Kotlin.
 *
 * ERROR = that question is not created (the others are); WARNING = it is created and the person looks. A fault of the whole file
 * (JSON unreadable, no or wrong "version", no questions) is an [ImportParseResult.Failure].
 * Checking that an image file exists in the folder, and matching a board name to the board catalog, need the folder and the
 * database: they are later steps (3 and 5). This class only exposes the names ([ImportQuestion.imageFiles], [ImportBoardRef.board]).
 */
object CqImportParser {
    const val SUPPORTED_VERSION = 1L

    private val ROOT_KEYS = setOf("version", "questions")
    private val QUESTION_KEYS = setOf("id", "stimulus", "ka", "kha", "ga", "gha", "concept")
    private val STIMULUS_KEYS = setOf("text", "reference", "boards", "images")
    private val SUB_KEYS = setOf("text", "answer", "marks", "boards", "solution")
    private val REFERENCE_KEYS = setOf("source", "page", "question_no", "note")
    private val BOARD_KEYS = setOf("board", "years")
    private val IMAGE_KEYS = setOf("file", "placement")
    private val PART_KEYS = setOf("type", "value", "file")
    private val LABEL_KEYS = mapOf("ka" to CqLabel.KA, "kha" to CqLabel.KHA, "ga" to CqLabel.GA, "gha" to CqLabel.GHA)

    fun parse(text: String): ImportParseResult {
        val root = try {
            MiniJson.parse(text)
        } catch (e: MiniJsonException) {
            return ImportParseResult.Failure("JSON পড়া যায়নি: ${e.message}")
        }
        if (root !is Map<*, *>) return ImportParseResult.Failure("JSON-এর শুরুতে { } হওয়ার কথা (একটি বস্তু), অন্য কিছু পাওয়া গেছে।")
        val rootMap = root.asStringMap()

        when (val version = rootMap["version"]) {
            null -> return ImportParseResult.Failure("\"version\" নেই। লিখুন: \"version\": 1")
            is Long -> if (version != SUPPORTED_VERSION) {
                return ImportParseResult.Failure("\"version\" ${version.toBengali()} সমর্থিত নয় (শুধু ১)।")
            }
            else -> return ImportParseResult.Failure("\"version\" একটি সংখ্যা হতে হবে (১)।")
        }
        val rawQuestions = rootMap["questions"]
        if (rawQuestions !is List<*>) return ImportParseResult.Failure("\"questions\" নেই, অথবা তালিকা ([ ]) নয়।")
        if (rawQuestions.isEmpty()) return ImportParseResult.Failure("\"questions\" তালিকা খালি — অন্তত একটি প্রশ্ন দরকার।")

        val fileIssues = ArrayList<ImportIssue>()
        unknownKeys(rootMap.keys, ROOT_KEYS, "ফাইলের শুরুতে")?.let { fileIssues += warning(it) }

        val questions = rawQuestions.mapIndexed { idx, raw -> parseQuestion(idx + 1, raw) }.toMutableList()
        markDuplicateIds(questions)

        val aiNotes = (rootMap["_issues"] as? List<*>)?.mapNotNull { (it as? String)?.takeIf(String::isNotBlank) }.orEmpty()
        val needed = LinkedHashMap<String, String>()
        (rootMap["_images_needed"] as? List<*>)?.forEach { item ->
            val m = (item as? Map<*, *>)?.asStringMap() ?: return@forEach
            val file = (m["file"] as? String)?.trim().orEmpty()
            if (file.isNotEmpty()) needed[file] = (m["where"] as? String).orEmpty()
        }
        val used = questions.flatMap { it.imageFiles + it.conceptImageFiles }.map { it.lowercase() }.toSet()
        // A dropped concept already has its own warning; its pictures are not reported again as unused.
        val mentioned = questions.flatMap { it.concept?.mentionedFiles.orEmpty() }.map { it.lowercase() }.toSet()
        needed.keys.filter { it.lowercase() !in used && it.lowercase() !in mentioned }.forEach {
            fileIssues += warning("\"_images_needed\"-এ ছবি আছে কিন্তু কোনো প্রশ্ন সেটা ব্যবহার করে না: $it")
        }
        used.filter { u -> needed.isNotEmpty() && needed.keys.none { it.lowercase() == u } }.forEach {
            fileIssues += warning("ছবি ব্যবহার হয়েছে কিন্তু \"_images_needed\"-এ নেই: $it")
        }
        questions.flatMap { q -> q.conceptImageFiles.map { FolderImageMatcher.key(it) }.distinct() }
            .groupingBy { it }.eachCount().filter { it.value > 1 }.keys.forEach {
                fileIssues += warning("একই কনসেপ্টের ছবির নাম একাধিক প্রশ্নে আছে: $it")
            }
        return ImportParseResult.Success(ImportDocument(questions, fileIssues, aiNotes, needed))
    }

    /** "১২টি প্রশ্ন, ৩টিতে ভুল, ২টিতে সতর্কতা" (plan 6.3). */
    fun summary(doc: ImportDocument): String {
        val parts = arrayListOf("${doc.questions.size.toBengali()}টি প্রশ্ন")
        if (doc.errorCount > 0) parts += "${doc.errorCount.toBengali()}টিতে ভুল"
        if (doc.warningCount > 0) parts += "${doc.warningCount.toBengali()}টিতে সতর্কতা"
        return parts.joinToString(", ")
    }

    /** The reference object joined into one line: source, পৃষ্ঠা …, প্রশ্ন নং …, note (plan 13.1). Blank parts are left out. */
    fun joinReference(source: String?, page: String?, questionNo: String?, note: String?): String? {
        val parts = listOfNotNull(
            source?.trim()?.takeIf { it.isNotEmpty() },
            page?.trim()?.takeIf { it.isNotEmpty() }?.let { "পৃষ্ঠা $it" },
            questionNo?.trim()?.takeIf { it.isNotEmpty() }?.let { "প্রশ্ন নং $it" },
            note?.trim()?.takeIf { it.isNotEmpty() },
        )
        return parts.joinToString(", ").ifEmpty { null }
    }

    // ---------------------------------------------------------------- question

    private fun parseQuestion(index: Int, raw: Any?): ImportQuestion {
        val issues = ArrayList<ImportIssue>()
        if (raw !is Map<*, *>) {
            issues += err("প্রশ্ন #$index একটি বস্তু ({ }) নয়।")
            return ImportQuestion(index, "", null, emptyList(), issues)
        }
        val map = raw.asStringMap()
        val id = (map["id"] as? String)?.trim().orEmpty()
        val name = id.ifBlank { "প্রশ্ন #$index" }
        if (map["id"] != null && map["id"] !is String) issues += err("id লেখা (\"q01\") হতে হবে।")
        if (id.isEmpty()) issues += err("id ফাঁকা বা নেই।")
        unknownKeys(map.keys, QUESTION_KEYS, "$name-এ")?.let { issues += warning(it) }

        val stimulus = map["stimulus"]?.let { parseStimulus(it, name, issues) }
        val subs = ArrayList<ImportSub>()
        for ((key, label) in LABEL_KEYS) {
            val rawSub = map[key] ?: continue
            parseSub(label, key, rawSub, name, issues)?.let { subs += it }
        }

        val stimulusHasContent = stimulus != null && (stimulus.text.isNotBlank() || stimulus.images.isNotEmpty())
        val anySubHasText = subs.any { it.text.isNotBlank() }
        if (!stimulusHasContent && !anySubHasText) {
            issues += err("উদ্দীপক ও ক খ গ ঘ — সবই ফাঁকা; তৈরি করার মতো কিছু নেই।")
        }

        // Pictures: one file used twice is allowed but reported (plan part 5).
        val files = buildList {
            stimulus?.images?.forEach { add(it.file) }
            subs.forEach { s -> s.solution.forEach { if (it is ImportSolutionPart.Image) add(it.file) } }
        }
        files.groupBy { it.lowercase() }.filter { it.value.size > 1 }.keys.forEach {
            issues += warning("একই ছবি একাধিক জায়গায় ব্যবহার হয়েছে: $it")
        }
        // Concept problems are WARNINGs only (plan §0: the question always comes first).
        val concept = ConceptImportParser.parse(map["concept"], name)
        concept.textWarnings.forEach { issues += warning(it) }
        concept.concept?.issues?.forEach { issues += warning(it) }
        return ImportQuestion(index, id, stimulus, subs, issues, concept.concept)
    }

    /** A second (or later) question with an id that is already used: every question with that id gets an ERROR (plan part 5). */
    private fun markDuplicateIds(questions: MutableList<ImportQuestion>) {
        val dup = questions.map { it.id.lowercase() }.filter { it.isNotEmpty() }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
        if (dup.isEmpty()) return
        for (i in questions.indices) {
            val q = questions[i]
            if (q.id.lowercase() in dup) {
                questions[i] = q.copy(issues = q.issues + err("id \"${q.id}\" একাধিক প্রশ্নে আছে — প্রতিটি id আলাদা হতে হবে।"))
            }
        }
    }

    // ---------------------------------------------------------------- stimulus

    private fun parseStimulus(raw: Any?, name: String, issues: MutableList<ImportIssue>): ImportStimulus? {
        if (raw !is Map<*, *>) {
            issues += err("$name: stimulus একটি বস্তু ({ }) হতে হবে।")
            return null
        }
        val map = raw.asStringMap()
        unknownKeys(map.keys, STIMULUS_KEYS, "$name-এর stimulus-এ")?.let { issues += warning(it) }
        val text = readText(map["text"], "$name: stimulus.text", issues)
        checkControlChars(text, "$name: stimulus.text", issues)
        if (text.isBlank()) issues += warning("$name: stimulus.text ফাঁকা।")
        val reference = parseReference(map["reference"], name, issues)
        val boards = parseBoards(map["boards"], "$name: stimulus.boards", issues)
        val images = parseStimulusImages(map["images"], name, issues)
        return ImportStimulus(text, reference, boards, images)
    }

    private fun parseReference(raw: Any?, name: String, issues: MutableList<ImportIssue>): String? = when (raw) {
        null -> null
        is String -> raw.trim().ifEmpty { null }
        is Map<*, *> -> {
            val map = raw.asStringMap()
            unknownKeys(map.keys, REFERENCE_KEYS, "$name-এর reference-এ")?.let { issues += warning(it) }
            fun str(key: String): String? = when (val v = map[key]) {
                null -> null
                is String -> v
                // A page or question number written as a JSON number (page: 123) is accepted as it is.
                is Long, is Double -> v.toString().removeSuffix(".0")
                else -> { issues += err("$name: reference.$key লেখা হতে হবে।"); null }
            }
            joinReference(str("source"), str("page"), str("question_no"), str("note"))
        }
        else -> {
            issues += err("$name: reference লেখা, অথবা { \"source\", \"page\", \"question_no\", \"note\" } বস্তু হতে হবে।")
            null
        }
    }

    private fun parseStimulusImages(raw: Any?, name: String, issues: MutableList<ImportIssue>): List<ImportImageRef> {
        if (raw == null) return emptyList()
        if (raw !is List<*>) {
            issues += err("$name: stimulus.images তালিকা ([ ]) হতে হবে।")
            return emptyList()
        }
        val out = ArrayList<ImportImageRef>()
        raw.forEachIndexed { i, item ->
            val where = "$name: stimulus.images[${i + 1}]"
            if (item !is Map<*, *>) {
                issues += err("$where একটি বস্তু ({ \"file\", \"placement\" }) হতে হবে।")
                return@forEachIndexed
            }
            val map = item.asStringMap()
            unknownKeys(map.keys, IMAGE_KEYS, "$where-এ")?.let { issues += warning(it) }
            val file = (map["file"] as? String)?.trim().orEmpty()
            if (file.isEmpty()) issues += err("$where: file নেই।")
            val placement = when ((map["placement"] as? String)) {
                "TOP" -> ImagePlacement.TOP
                "BOTTOM" -> ImagePlacement.BOTTOM
                else -> {
                    issues += err("$where: placement শুধু \"TOP\" বা \"BOTTOM\" হতে পারে (বড় হাতের অক্ষরে)।")
                    null
                }
            }
            if (file.isNotEmpty() && placement != null) out += ImportImageRef(file, placement)
        }
        return out
    }

    // ---------------------------------------------------------------- sub-question

    private fun parseSub(label: CqLabel, key: String, raw: Any?, name: String, issues: MutableList<ImportIssue>): ImportSub? {
        val where = "$name ($key)"
        if (raw !is Map<*, *>) {
            issues += err("$where একটি বস্তু ({ }) হতে হবে।")
            return null
        }
        val map = raw.asStringMap()
        unknownKeys(map.keys, SUB_KEYS, "$where-এ")?.let { issues += warning(it) }
        val text = readText(map["text"], "$where: text", issues)
        val answer = readText(map["answer"], "$where: answer", issues)
        checkControlChars(text, "$where: text", issues)
        checkControlChars(answer, "$where: answer", issues)

        val marks: Double? = when (val m = map["marks"]) {
            null -> null
            is Long -> m.toDouble().takeIf { it > 0 }
            is Double -> m.takeIf { it > 0 && it.isFinite() }
            else -> null
        }
        if (map["marks"] != null && marks == null) issues += err("$where: marks শূন্যের চেয়ে বড় একটি সংখ্যা হতে হবে।")

        val boards = parseBoards(map["boards"], "$where: boards", issues)
        val solution = parseSolution(map["solution"], where, issues)

        if (text.isBlank() && (answer.isNotBlank() || boards.isNotEmpty() || solution.isNotEmpty())) {
            issues += warning("$where: প্রশ্নের লেখা নেই, শুধু উত্তর/বোর্ড/সমাধান আছে — লেখা ছাড়া এই দাগ সংরক্ষণ হবে না।")
        }
        return ImportSub(label, text, answer, marks, boards, solution)
    }

    internal fun parseSolution(raw: Any?, where: String, issues: MutableList<ImportIssue>): List<ImportSolutionPart> {
        if (raw == null) return emptyList()
        if (raw !is List<*>) {
            issues += err("$where: solution তালিকা ([ ]) হতে হবে।")
            return emptyList()
        }
        val out = ArrayList<ImportSolutionPart>()
        raw.forEachIndexed { i, item ->
            val at = "$where: solution[${i + 1}]"
            if (item !is Map<*, *>) {
                issues += err("$at একটি বস্তু ({ \"type\", ... }) হতে হবে।")
                return@forEachIndexed
            }
            val map = item.asStringMap()
            unknownKeys(map.keys, PART_KEYS, "$at-এ")?.let { issues += warning(it) }
            when (val type = map["type"] as? String) {
                "text" -> {
                    val value = map["value"]
                    if (value !is String) {
                        issues += err("$at: type \"text\"-এ value (লেখা) নেই।")
                    } else {
                        if (value.isBlank()) issues += warning("$at: সমাধানের লেখা ফাঁকা।")
                        checkControlChars(value, at, issues)
                        out += ImportSolutionPart.Text(value)
                    }
                }
                "image" -> {
                    val file = (map["file"] as? String)?.trim().orEmpty()
                    if (file.isEmpty()) issues += err("$at: type \"image\"-এ file (ছবির নাম) নেই।") else out += ImportSolutionPart.Image(file)
                }
                else -> issues += err("$at: type শুধু \"text\" বা \"image\" হতে পারে (পাওয়া গেছে: ${type ?: "নেই"})।")
            }
        }
        return out
    }

    // ---------------------------------------------------------------- boards

    internal fun parseBoards(raw: Any?, where: String, issues: MutableList<ImportIssue>): List<ImportBoardRef> {
        if (raw == null) return emptyList()
        if (raw !is List<*>) {
            issues += err("$where তালিকা ([ ]) হতে হবে।")
            return emptyList()
        }
        val out = ArrayList<ImportBoardRef>()
        var pairs = 0
        raw.forEachIndexed { i, item ->
            val at = "$where[${i + 1}]"
            if (item !is Map<*, *>) {
                issues += err("$at একটি বস্তু ({ \"board\", \"years\" }) হতে হবে।")
                return@forEachIndexed
            }
            val map = item.asStringMap()
            unknownKeys(map.keys, BOARD_KEYS, "$at-এ")?.let { issues += warning(it) }
            val board = (map["board"] as? String)?.trim().orEmpty()
            if (board.isEmpty()) issues += err("$at: board (কোড বা বাংলা নাম) নেই।")
            if (looksLikeSeveralBoards(board)) {
                issues += err("$at: \"$board\"-এ একাধিক বোর্ড কমা বা সেমিকোলন দিয়ে একসাথে লেখা হয়েছে। প্রতিটি বোর্ড আলাদা বস্তুতে ({ \"board\", \"years\" }) লিখুন।")
            }
            val yearsRaw = map["years"]
            val years = ArrayList<Int>()
            if (yearsRaw !is List<*> || yearsRaw.isEmpty()) {
                issues += err("$at: years খালি বা নেই — অন্তত একটি সাল দিন।")
            } else {
                for (y in yearsRaw) {
                    val year = when (y) {
                        is Long -> if (y in BoardRules.MIN_YEAR..BoardRules.MAX_YEAR) y.toInt() else null
                        is String -> BoardRules.parseYear(y)
                        else -> null
                    }
                    if (year == null) {
                        issues += err("$at: সাল ঠিক নেই (${y ?: "ফাঁকা"}); চার অঙ্কের সাল, ${BoardRules.MIN_YEAR.toBengali()}–${BoardRules.MAX_YEAR.toBengali()}।")
                    } else if (year !in years) {
                        years += year
                    }
                }
            }
            pairs += years.size
            if (board.isNotEmpty() && years.isNotEmpty()) out += ImportBoardRef(board, years)
        }
        if (pairs > BoardRules.MAX_TAGS_PER_BLOCK) {
            issues += err("$where: ${pairs.toBengali()}টি বোর্ড-সালের জোড়া আছে; সর্বোচ্চ ${BoardRules.MAX_TAGS_PER_BLOCK.toBengali()}টি।")
        }
        return out
    }

    /** Built-in board codes, the book's abbreviations and the Bengali short names, compared without case, dots, spaces and a trailing year. */
    private val KNOWN_BOARD_WORDS: Set<String> = setOf(
        "dha", "raj", "com", "jes", "ctg", "bar", "syl", "din", "mym", "mad", "tec",
        "db", "rb", "cb", "jb", "ctgb", "bb", "sb", "dinb", "mb", "madb",
        "ঢাকা", "রাজশাহী", "কুমিল্লা", "যশোর", "চট্টগ্রাম", "বরিশাল", "সিলেট", "দিনাজপুর", "ময়মনসিংহ", "মাদ্রাসা", "কারিগরি",
    )

    private fun boardWordKey(part: String): String =
        part.trim().lowercase().replace(Regex("[\\s.]"), "").replace(Regex("[\\u2019'`]*\\d*$"), "")

    /**
     * One "board" holds ONE board. A comma may belong to a college name ("... কলেজ, মাগুরা"), so a text is refused only when, split at
     * "," or ";", at least TWO of its parts are known boards (for example "DB, RB" or "ঢাকা; রাজশাহী").
     */
    internal fun looksLikeSeveralBoards(board: String): Boolean {
        if (!board.contains(',') && !board.contains(';')) return false
        return board.split(',', ';').count { boardWordKey(it) in KNOWN_BOARD_WORDS } >= 2
    }

    // ---------------------------------------------------------------- helpers

    private fun readText(raw: Any?, where: String, issues: MutableList<ImportIssue>): String = when (raw) {
        null -> ""
        is String -> raw
        else -> { issues += err("$where লেখা (\" \") হতে হবে।"); "" }
    }

    /**
     * A tab, form-feed, backspace, carriage return or line feed in a text almost always means a single backslash was written before a
     * letter in LaTeX (\theta became a tab, \frac a form-feed, \nu a line break): plan part 5.
     */
    private fun checkControlChars(text: String, where: String, issues: MutableList<ImportIssue>) {
        if (text.any { it < ' ' }) {
            issues += warning("$where: লেখায় ট্যাব/নিয়ন্ত্রণ অক্ষর আছে — LaTeX-এ \\frac, \\theta, \\nu লিখতে গিয়ে ব্যাকস্ল্যাশ একটি রয়ে গেছে? JSON-এ দ্বিগুণ (\\\\frac) লিখতে হয়।")
        }
    }

    /** Keys that neither belong to the structure nor start with "_" (a note). A misspelled key, such as "bords", ends up here. */
    private fun unknownKeys(keys: Set<String>, known: Set<String>, where: String): String? {
        val bad = keys.filter { it !in known && !it.startsWith("_") }
        return if (bad.isEmpty()) null else "$where অচেনা ঘর আছে (বানান ভুল?): ${bad.joinToString(", ")}"
    }

    @Suppress("UNCHECKED_CAST")
    private fun Map<*, *>.asStringMap(): Map<String, Any?> = this as Map<String, Any?>

    private fun err(message: String) = ImportIssue(ImportSeverity.ERROR, message)
    private fun warning(message: String) = ImportIssue(ImportSeverity.WARNING, message)
}
