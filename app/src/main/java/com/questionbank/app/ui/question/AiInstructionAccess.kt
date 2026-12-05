package com.questionbank.app.ui.question

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import com.questionbank.app.domain.cqimport.AiInstructionFile

/**
 * Step 7ক of the plan 2026-11-30 (12.1): the Android side of the AI instruction file: read it from the app's assets (no internet),
 * copy it, share it. Writing it into the import folder is [AiInstructionFile.saveTo] (pure Kotlin).
 */
internal object AiInstructionAccess {
    /** The shipped text, or null when the asset cannot be read (the window then says so). */
    fun loadText(context: Context): String? = try {
        context.assets.open(AiInstructionFile.ASSET_NAME).use { it.readBytes().toString(Charsets.UTF_8) }
    } catch (_: Exception) {
        null
    }

    fun copy(context: Context, text: String): Boolean = try {
        val cm = context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager
        cm.setPrimaryClip(ClipData.newPlainText(AiInstructionFile.FILE_NAME, text))
        true
    } catch (_: Exception) {
        false
    }

    /** Shares the text itself (no file, so no FileProvider is needed). */
    fun share(context: Context, text: String): Boolean = try {
        val send = Intent(Intent.ACTION_SEND).apply {
            type = "text/plain"
            putExtra(Intent.EXTRA_SUBJECT, AiInstructionFile.FILE_NAME)
            putExtra(Intent.EXTRA_TEXT, text)
        }
        context.startActivity(Intent.createChooser(send, "এআই-এর জন্য নির্দেশ").addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        true
    } catch (_: Exception) {
        false
    }
}
