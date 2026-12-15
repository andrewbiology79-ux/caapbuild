package com.questionbank.app.domain.cqexport

import com.questionbank.app.domain.paper.PdfExportFolder
import java.io.File
import java.io.FileOutputStream
import java.io.IOException
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/**
 * Writes an export as one ZIP: "questions.json" and the pictures, all at the top level (the folder import reads one flat folder).
 * An existing file is never replaced, and a half-written ZIP never stays under the final name. Pure java.io / java.util.zip.
 */
object CqExportZip {
    const val JSON_NAME = "questions.json"

    /** "jpg", "png" or "webp" from the first bytes of [file]; null when it is missing or none of these. */
    fun extensionOf(file: File?): String? {
        if (file == null || !file.isFile) return null
        val head = ByteArray(12)
        val read = file.inputStream().use { it.read(head) }
        if (read < 4) return null
        fun byte(i: Int) = head[i].toInt() and 0xFF
        return when {
            byte(0) == 0xFF && byte(1) == 0xD8 -> "jpg"
            byte(0) == 0x89 && byte(1) == 0x50 && byte(2) == 0x4E && byte(3) == 0x47 -> "png"
            read >= 12 && String(head, 0, 4, Charsets.US_ASCII) == "RIFF" && String(head, 8, 4, Charsets.US_ASCII) == "WEBP" -> "webp"
            else -> null
        }
    }

    /** Saves [result] into [folder] as "<name>.zip" ("<name> (2).zip" ... when taken). Throws [IOException] on any failure. */
    fun write(result: CqExportResult, imageFile: (String) -> File?, folder: File, name: String): File {
        if (!(folder.isDirectory || folder.mkdirs())) throw IOException("ফোল্ডার বানানো যায়নি: ${folder.path}")
        val base = PdfExportFolder.safeName(name, "প্রশ্ন")
        var target = File(folder, "$base.zip")
        var number = 2
        while (target.exists()) target = File(folder, "$base (${number++}).zip")
        val temp = File(folder, "${target.name}.part")
        var done = false
        try {
            ZipOutputStream(FileOutputStream(temp)).use { zip ->
                zip.putNextEntry(ZipEntry(JSON_NAME))
                zip.write(result.json.toByteArray(Charsets.UTF_8))
                zip.closeEntry()
                for (image in result.images) {
                    val source = imageFile(image.imageId) ?: throw IOException("ছবি পাওয়া যায়নি: ${image.fileName}")
                    zip.putNextEntry(ZipEntry(image.fileName))
                    source.inputStream().use { it.copyTo(zip) }
                    zip.closeEntry()
                }
            }
            if (!temp.renameTo(target)) throw IOException("ZIP ফাইলের নাম বসানো যায়নি")
            done = true
            return target
        } finally {
            if (!done) temp.delete()
        }
    }
}
