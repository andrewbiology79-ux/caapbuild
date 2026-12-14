package com.questionbank.app.domain.cqimport

import java.text.Normalizer

/**
 * Step 3 of the plan 2026-11-29 (parts 4 and 5): matches the image names written in the JSON with the files of the folder.
 * Pure Kotlin, works on NAMES only (a list of file names), so a JVM unit test needs no folder.
 *
 * Rules (plan part 4): the match ignores upper/lower case (and compares Bengali names in Unicode NFC, so a name typed on another
 * keyboard still matches); two folder files that match one JSON name = ERROR; the type must be png, jpg, jpeg or webp.
 * ERRORs go on the question that uses the picture (that question is not created); a folder picture no question uses is a
 * file-level WARNING.
 * Concept pictures (plan ফ২) are judged apart: their problems are WARNINGs and only drop the concept.
 */
object FolderImageMatcher {
    val SUPPORTED_EXTENSIONS: Set<String> = setOf("png", "jpg", "jpeg", "webp")

    /**
     * [document] with the folder problems added, and [resolved]: normalized JSON name -> the real file name in the folder, for every
     * picture that was found and is readable. The later steps (4 and 7) look a picture up with [key].
     */
    data class Result(val document: ImportDocument, val resolved: Map<String, String>)

    /** The comparison key of an image name: Unicode NFC, then lower case. */
    fun key(name: String): String = Normalizer.normalize(name.trim(), Normalizer.Form.NFC).lowercase()

    fun extensionOf(name: String): String = name.substringAfterLast('.', "").lowercase()

    fun isImageName(name: String): Boolean = extensionOf(name) in SUPPORTED_EXTENSIONS

    /**
     * @param folderFileNames every file name of the folder (other files and the JSON itself are ignored here).
     * @param isReadable asked with the real folder file name of a matched picture; false = broken picture (plan part 5, ERROR).
     *   The real decoder lives in the Android layer; the default only trusts the match.
     */
    fun check(
        document: ImportDocument,
        folderFileNames: Collection<String>,
        isReadable: (String) -> Boolean = { true },
    ): Result {
        val byKey: Map<String, List<String>> = folderFileNames.filter { isImageName(it) }.groupBy { key(it) }
        val resolved = LinkedHashMap<String, String>()

        val questions = document.questions.map { q ->
            val extra = ArrayList<ImportIssue>()
            for (file in q.imageFiles.distinctBy { key(it) }) {
                val k = key(file)
                if (!isImageName(file)) {
                    extra += err("ছবির ধরন সমর্থিত নয় (শুধু png, jpg, jpeg, webp): $file")
                    continue
                }
                val matches = byKey[k].orEmpty()
                when {
                    matches.isEmpty() -> extra += err("ছবি ফোল্ডারে নেই: $file")
                    matches.size > 1 -> extra += err(
                        "ফোল্ডারে এই নামে একাধিক ছবি আছে (বড়/ছোট হাতের অক্ষর আলাদা ধরা হয় না): ${matches.sorted().joinToString(", ")}",
                    )
                    else -> {
                        val actual = matches.single()
                        if (isReadable(actual)) resolved[k] = actual else extra += err("ছবির ফাইল নষ্ট বা পড়া যায় না: $actual")
                    }
                }
            }
            // Concept pictures: any problem drops the whole concept with a WARNING; the question stays as it is.
            var concept = q.concept
            val faults = ArrayList<String>()
            val found = LinkedHashMap<String, String>()
            for (file in q.conceptImageFiles.distinctBy { key(it) }) {
                val k = key(file)
                val matches = byKey[k].orEmpty()
                when {
                    !isImageName(file) -> faults += "ছবির ধরন সমর্থিত নয়: $file"
                    matches.isEmpty() -> faults += "ছবি ফোল্ডারে নেই: $file"
                    matches.size > 1 -> faults += "এই নামে একাধিক ছবি: ${matches.sorted().joinToString(", ")}"
                    isReadable(matches.single()) -> found[k] = matches.single()
                    else -> faults += "ছবির ফাইল নষ্ট বা পড়া যায় না: ${matches.single()}"
                }
            }
            if (faults.isEmpty()) {
                resolved.putAll(found)
            } else {
                val message = ConceptImportParser.droppedMessage(q.displayName, faults)
                concept = concept?.copy(parts = emptyList(), issues = concept.issues + message)
                extra += warn(message)
            }
            if (extra.isEmpty()) q else q.copy(issues = q.issues + extra, concept = concept)
        }

        val usedKeys = document.questions
            .flatMap { it.imageFiles + it.concept?.mentionedFiles.orEmpty() }.map { key(it) }.toSet()
        val unused = byKey.filterKeys { it !in usedKeys }.values.flatten().sorted()
        val fileIssues = document.fileIssues +
            unused.map { warn("ফোল্ডারে ছবি আছে কিন্তু কোনো প্রশ্ন সেটা ব্যবহার করেনি: $it") }

        return Result(document.copy(questions = questions, fileIssues = fileIssues), resolved)
    }

    private fun err(message: String) = ImportIssue(ImportSeverity.ERROR, message)
    private fun warn(message: String) = ImportIssue(ImportSeverity.WARNING, message)
}
