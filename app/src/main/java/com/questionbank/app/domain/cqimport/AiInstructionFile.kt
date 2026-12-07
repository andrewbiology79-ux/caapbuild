package com.questionbank.app.domain.cqimport

import java.io.File
import java.io.IOException
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/** What saving the AI instruction file into the import folder gave. */
sealed interface AiInstructionSave {
    data class Created(val file: File) : AiInstructionSave
    /** A file of that name was there with other content; it was replaced by the app's current text. */
    data class Updated(val file: File) : AiInstructionSave
    /** A file of that name was there with exactly this content; nothing was written. */
    data class Unchanged(val file: File) : AiInstructionSave
    data class Failed(val message: String) : AiInstructionSave
}

/**
 * Step 7ক of the plan 2026-11-30 (parts 12.1, 12.6): the instruction + sample JSON for another AI, shipped inside the app
 * (src/main/assets/[FILE_NAME]). This object is the pure part: the file name and writing the text into the import folder.
 * Plain java.io, so a JVM test can use a temporary folder; reading the asset, copying and sharing are Android code (AiInstructionAccess).
 *
 * The file is valid input for the importer on purpose (every key starting with "_" is a note, part 12.3): put in the folder, it
 * creates the sample questions, which is a quick way to test the whole flow.
 */
object AiInstructionFile {
    const val FILE_NAME = "AI_Instruction_Sample.json"

    /** Name of the asset inside the APK (same as the file name the person sees in the folder). */
    const val ASSET_NAME = FILE_NAME

    private fun tempName(fileName: String) = ".$fileName.tmp"

    /**
     * Writes [content] as [FILE_NAME] in [folder] (UTF-8, no byte-order mark). The folder is created when it is missing (never any other
     * file). The text goes to a temporary file first and replaces the real one in a single step, so a failure never leaves a half-written
     * instruction file. The app deletes nothing of the person's.
     */
    fun saveTo(folder: File, content: String): AiInstructionSave = saveTo(folder, FILE_NAME, content)

    /**
     * Same as [saveTo] for any plain file name (no path): the two guide files of "ফোল্ডার থেকে প্রশ্ন" ([ImportGuide]) go to the
     * Download folder this way. [fileName] must be a bare name; anything with a path separator is refused.
     */
    fun saveTo(folder: File, fileName: String, content: String): AiInstructionSave {
        if (fileName.isBlank() || fileName.contains('/') || fileName.contains('\\')) {
            return AiInstructionSave.Failed("ফাইলের নাম ঠিক নেই: $fileName")
        }
        try {
            if (!folder.exists() && !folder.mkdirs()) {
                return AiInstructionSave.Failed("ফোল্ডার তৈরি করা যায়নি (সব ফাইলের অনুমতি দেওয়া আছে?)। পথ: ${folder.path}")
            }
            if (!folder.isDirectory) return AiInstructionSave.Failed("এই পথটি ফোল্ডার নয়: ${folder.path}")
            val target = File(folder, fileName)
            val existed = target.exists()
            if (existed) {
                if (!target.isFile) return AiInstructionSave.Failed("$fileName নামে একটি ফোল্ডার আছে; ফাইল লেখা যায়নি।")
                if (target.readText(Charsets.UTF_8) == content) return AiInstructionSave.Unchanged(target)
            }
            val temp = File(folder, tempName(fileName))
            try {
                temp.writeText(content, Charsets.UTF_8)
                if (temp.readText(Charsets.UTF_8) != content) throw IOException("লেখার পর যাচাইয়ে মেলেনি")
                try {
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING)
                } catch (_: IOException) {
                    // Some shared-storage file systems refuse an atomic rename; the plain replace is still done before the temp file is removed.
                    Files.move(temp.toPath(), target.toPath(), StandardCopyOption.REPLACE_EXISTING)
                }
            } finally {
                if (temp.exists()) temp.delete()
            }
            return if (existed) AiInstructionSave.Updated(target) else AiInstructionSave.Created(target)
        } catch (e: IOException) {
            return AiInstructionSave.Failed("ফাইল সংরক্ষণ করা যায়নি: ${e.message ?: e.javaClass.simpleName}")
        } catch (e: SecurityException) {
            return AiInstructionSave.Failed("ফাইল সংরক্ষণের অনুমতি নেই: ${e.message ?: ""}".trim())
        }
    }

    /** The sentence the window shows after [saveTo]. */
    fun message(result: AiInstructionSave): String = when (result) {
        is AiInstructionSave.Created -> "সংরক্ষিত হয়েছে: ${result.file.path}"
        is AiInstructionSave.Updated -> "ফোল্ডারের আগের ${result.file.name} নতুন লেখা দিয়ে বদলানো হয়েছে: ${result.file.path}"
        is AiInstructionSave.Unchanged -> "${result.file.name} ফোল্ডারে আগে থেকেই একই লেখায় আছে: ${result.file.path}"
        is AiInstructionSave.Failed -> result.message
    }

    /** True for a result that put (or found) the file in the folder. */
    fun isOk(result: AiInstructionSave): Boolean = result !is AiInstructionSave.Failed
}
