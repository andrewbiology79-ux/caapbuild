package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.cq.CqScopeSpec
import java.io.File
import java.io.IOException

/** What reading the import folder gave. */
sealed interface FolderLoadResult {
    /** The folder, the JSON or a file could not be used at all: nothing is shown but [message] (Bengali, says which path was searched). */
    data class Problem(val message: String) : FolderLoadResult

    /**
     * [document] is the parsed JSON with the folder check already applied (missing pictures, unused pictures);
     * [images] maps [FolderImageMatcher.key] of a JSON image name to the real file, for every picture found and readable.
     */
    data class Loaded(val jsonFile: File, val document: ImportDocument, val images: Map<String, File>) : FolderLoadResult

    /** The folder has more than one JSON file (plan Q২): the window shows [jsonNames] and the person picks one; then [CqImportFolder.load] is called with `jsonName`. */
    data class ChooseJson(val folder: File, val jsonNames: List<String>) : FolderLoadResult
}

/**
 * Step 3 of the plan 2026-11-29 (parts 6.2 and 8): finds the JSON and the pictures in the import folder and runs the check.
 * Uses only java.io.File, so a JVM test can use a temporary folder. The all-files permission (MANAGE_EXTERNAL_STORAGE) is checked by
 * the caller (the window of step 5), because that needs Android; here a folder that cannot be listed is reported as a problem.
 */
object CqImportFolder {
    /**
     * The parent of the two import folders (plan part 8, plan ফ১). It is NOT an import folder itself any more: nothing is read from
     * it directly. Use [folderFor] to get the folder of one scope.
     */
    const val DEFAULT_PATH = "/storage/emulated/0/Download/00. QB Collection SQL/00. Create QA"

    /**
     * The folder one scope reads: `<root>/Type CQ` or `<root>/Chapter CQ` (plan ফ১). The two never share a file, so a picture
     * with the same name in both folders stays two independent pictures. Multi Create lives inside the Type CQ folder.
     */
    fun folderFor(scope: CqScopeSpec, root: File = File(DEFAULT_PATH)): File = File(root, scope.importFolderName)

    /**
     * @param isReadable decides whether a matched picture is a good image file (the Android window passes a bounds-only decode);
     *   the default only refuses an empty file.
     * @param jsonName the JSON file the person picked when the folder holds several; null = the folder's only JSON (with several
     *   and no name the result is [FolderLoadResult.ChooseJson]).
     */
    fun load(
        folder: File,
        isReadable: (File) -> Boolean = { it.length() > 0L },
        jsonName: String? = null,
        createIfMissing: Boolean = false,
    ): FolderLoadResult {
        val searched = "খোঁজা হয়েছে: ${folder.path}"
        if (!folder.exists()) {
            // The app only creates the empty folder (never any file in it); if it cannot, the person is told and can create it by hand.
            val created = createIfMissing && try { folder.mkdirs() } catch (_: SecurityException) { false }
            return FolderLoadResult.Problem(
                if (created) "ফোল্ডার ছিল না, তাই তৈরি করা হয়েছে। এতে JSON ফাইল ও ছবি রেখে \"আবার চেষ্টা\" চাপুন। $searched"
                else "ফোল্ডার পাওয়া যায়নি" + (if (createIfMissing) " এবং তৈরি করা যায়নি (অনুমতি দেওয়া আছে?)" else "") + "। $searched",
            )
        }
        if (!folder.isDirectory) return FolderLoadResult.Problem("এই পথটি ফোল্ডার নয়। $searched")
        val entries = folder.listFiles()
            ?: return FolderLoadResult.Problem("ফোল্ডার পড়া যায়নি (সব ফাইলের অনুমতি দেওয়া আছে?)। $searched")
        val files = entries.filter { it.isFile }.sortedBy { it.name }

        val jsons = files.filter { it.extension.equals("json", ignoreCase = true) }
        if (jsons.isEmpty()) return FolderLoadResult.Problem("ফোল্ডারে কোনো JSON ফাইল নেই। $searched")
        val jsonFile = when {
            jsonName != null -> jsons.firstOrNull { it.name == jsonName }
                ?: return FolderLoadResult.Problem("JSON ফাইল পাওয়া যায়নি: $jsonName। $searched")
            jsons.size > 1 -> return FolderLoadResult.ChooseJson(folder, jsons.map { it.name })
            else -> jsons.single()
        }
        val text = try {
            jsonFile.readText(Charsets.UTF_8)
        } catch (e: IOException) {
            return FolderLoadResult.Problem("JSON ফাইল পড়া যায়নি (${jsonFile.name}): ${e.message}")
        }

        val parsed = when (val r = CqImportParser.parse(text)) {
            is ImportParseResult.Failure -> return FolderLoadResult.Problem("${jsonFile.name}: ${r.message}")
            is ImportParseResult.Success -> r.document
        }
        val byName = files.associateBy { it.name }
        val checked = FolderImageMatcher.check(parsed, files.map { it.name }) { name -> byName[name]?.let(isReadable) ?: false }
        val images = checked.resolved.mapValues { (_, name) -> byName.getValue(name) }
        return FolderLoadResult.Loaded(jsonFile, checked.document, images)
    }
}
