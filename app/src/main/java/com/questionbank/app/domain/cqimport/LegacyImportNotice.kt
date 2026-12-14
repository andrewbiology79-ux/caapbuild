package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.cq.CqScopeSpec
import java.io.File

/**
 * What an old version of the app left directly in the import root ("00. Create QA"): JSON files, pictures and the old "Multi Create" folder.
 * Since plan ফ১-ক nobody reads them (each screen reads only its own scope folder), so the person is told to move them by hand.
 */
data class LegacyImportFiles(val jsonCount: Int, val pictureCount: Int, val hasOldMultiCreate: Boolean) {
    val isEmpty: Boolean get() = jsonCount == 0 && pictureCount == 0 && !hasOldMultiCreate
}

/**
 * Plan ফ১-খ. Pure java.io.File, so a JVM test can use a temporary folder.
 *
 * It only LOOKS: it never moves, copies, renames or deletes anything (the gate `check_import_scope_folders.py` forbids those calls here).
 * Only what the old app really put in the root is counted: `.json` files, picture files (png, jpg, jpeg, webp, gif, bmp) and a folder
 * named "Multi Create" (the old place of the multi-topic import). Hidden entries (a name starting with ".", such as ".nomedia"), other
 * files (a PDF, a note) and other folders are the person's own and are not mentioned. The two scope folders are never counted.
 */
object LegacyImportNotice {
    private val PICTURE_EXTENSIONS = setOf("png", "jpg", "jpeg", "webp", "gif", "bmp")

    /** The two scope folders, in the order Type then Chapter. */
    private val SCOPES = listOf(CqScopeSpec.TYPE, CqScopeSpec.CHAPTER)

    /** What lies in [root] (the parent of the scope folders). A root that is missing, not a folder or cannot be listed gives an empty result. */
    fun scan(root: File): LegacyImportFiles {
        if (!root.isDirectory) return LegacyImportFiles(0, 0, false)
        val listed: Array<File>? = try { root.listFiles() } catch (_: SecurityException) { null }
        val entries = listed ?: return LegacyImportFiles(0, 0, false)
        val scopeNames = SCOPES.map { it.importFolderName.lowercase() }.toSet()
        var json = 0
        var pictures = 0
        var oldMulti = false
        for (e in entries) {
            val name = e.name
            if (name.startsWith(".")) continue
            if (e.isDirectory) {
                if (name.lowercase() in scopeNames) continue
                if (name.equals(MultiImportNames.ROOT_FOLDER_NAME, ignoreCase = true)) oldMulti = true
            } else if (e.isFile) {
                val ext = e.extension.lowercase()
                if (ext == "json") json++ else if (ext in PICTURE_EXTENSIONS) pictures++
            }
        }
        return LegacyImportFiles(json, pictures, oldMulti)
    }

    /** The Bengali message for [found], or null when there is nothing to say. */
    fun message(found: LegacyImportFiles): String? {
        if (found.isEmpty) return null
        val parts = buildList {
            if (found.jsonCount > 0) add("${bn(found.jsonCount)}টি JSON ফাইল")
            if (found.pictureCount > 0) add("${bn(found.pictureCount)}টি ছবি")
            if (found.hasOldMultiCreate) add("পুরোনো \"${MultiImportNames.ROOT_FOLDER_NAME}\" ফোল্ডার")
        }
        val targets = SCOPES.joinToString(" বা ") { it.importFolderName }
        return "আগের ফাইল/ফোল্ডার নতুন ফোল্ডারে ($targets) সরান। \"00. Create QA\"-র গোড়ায় পড়ে আছে: " +
            parts.joinToString(", ") + "। এগুলো এখন আর পড়া হয় না। অ্যাপ কিছু সরায় বা মোছে না।"
    }

    /** [scan] then [message]. */
    fun messageFor(root: File): String? = message(scan(root))

    private fun bn(n: Int): String = n.toString().map { c -> if (c in '0'..'9') ('০' + (c - '0')) else c }.joinToString("")
}
