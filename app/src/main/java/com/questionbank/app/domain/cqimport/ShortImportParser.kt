package com.questionbank.app.domain.cqimport

/** One wording of a ক/খ question: the main one or an "অথবা" one. */
data class ShortImportVariant(val text: String, val boards: List<ImportBoardRef>, val answer: List<ImportSolutionPart>)

/** [kind] is "ka" or "kha". The first of [variants] is the main question, the rest are "অথবা". */
data class ShortImportQuestion(val id: String, val kind: String, val variants: List<ShortImportVariant>, val issues: List<ImportIssue>) {
    val hasErrors: Boolean get() = issues.any { it.severity == ImportSeverity.ERROR }
}

sealed interface ShortImportResult {
    data class Success(val questions: List<ShortImportQuestion>, val aiNotes: List<String>) : ShortImportResult
    data class Failure(val message: String) : ShortImportResult
}

/** Reads the ক/খ JSON. Pure Kotlin, writes nothing. Boards and answer parts follow the CQ rules. */
object ShortImportParser {

    fun parse(text: String): ShortImportResult {
        val root = try {
            MiniJson.parse(text) as? Map<*, *>
        } catch (e: MiniJsonException) {
            return ShortImportResult.Failure("JSON পড়া যায়নি: ${e.message}")
        } ?: return ShortImportResult.Failure("JSON-এর শুরুতে { } হওয়ার কথা।")
        if (root["version"] != 1L || root["type"] != "short") {
            return ShortImportResult.Failure("ক-খ ফাইলে \"version\": 1 এবং \"type\": \"short\" থাকতে হবে।")
        }
        val raw = root["questions"] as? List<*>
        if (raw.isNullOrEmpty()) return ShortImportResult.Failure("\"questions\" তালিকা নেই বা খালি।")

        val seen = HashSet<String>()
        val questions = raw.mapIndexed { i, item ->
            val map = item as? Map<*, *>
            val id = (map?.get("id") as? String)?.trim().orEmpty()
            val name = id.ifBlank { "প্রশ্ন #${i + 1}" }
            val issues = ArrayList<ImportIssue>()
            fun error(message: String) { issues += ImportIssue(ImportSeverity.ERROR, "$name: $message") }

            if (map == null) error("একটি বস্তু { } হতে হবে।")
            if (id.isNotEmpty() && !seen.add(id)) error("এই id আগে ব্যবহার হয়েছে।")
            val kind = map?.get("kind") as? String
            if (kind != "ka" && kind != "kha") error("\"kind\" শুধু \"ka\" বা \"kha\" হতে পারে।")

            val others = map?.get("alternatives")
            if (others != null && others !is List<*>) error("\"alternatives\" তালিকা [ ] হতে হবে।")
            val sources = listOf<Any?>(map) + (others as? List<*>).orEmpty()
            val variants = sources.mapIndexed { n, source ->
                val where = if (n == 0) name else "$name অথবা $n"
                val v = source as? Map<*, *>
                val question = (v?.get("text") as? String)?.trim().orEmpty()
                if (question.isEmpty()) issues += ImportIssue(ImportSeverity.ERROR, "$where: প্রশ্নের লেখা নেই।")
                ShortImportVariant(
                    text = question,
                    boards = CqImportParser.parseBoards(v?.get("boards"), "$where: boards", issues),
                    answer = CqImportParser.parseSolution(v?.get("answer"), "$where: answer", issues),
                )
            }
            ShortImportQuestion(id, kind.orEmpty(), variants, issues)
        }
        val notes = (root["_issues"] as? List<*>).orEmpty().filterIsInstance<String>()
        return ShortImportResult.Success(questions, notes)
    }
}
