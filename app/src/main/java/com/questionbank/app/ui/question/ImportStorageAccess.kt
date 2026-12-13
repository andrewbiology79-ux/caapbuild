package com.questionbank.app.ui.question

import android.content.Context
import android.content.Intent
import android.graphics.BitmapFactory
import android.net.Uri
import android.os.Build
import android.os.Environment
import android.provider.Settings
import java.io.File

/**
 * Android side of "ফোল্ডার থেকে প্রশ্ন তৈরি কর" (plan 2026-11-29, step 5, parts 8 and 5): the all-files permission check, the
 * Settings intent, and the bounds-only picture check. The permission itself (MANAGE_EXTERNAL_STORAGE) is already declared and asked
 * for by MainActivity; nothing new is requested here.
 */
internal object ImportStorageAccess {
    /**
     * Android 11+ needs the all-files access to list the Download folder. Below it the folder is read as it is (the startup prompt asks
     * for the old storage permission there); if the folder cannot be read, [com.questionbank.app.domain.cqimport.CqImportFolder] says so.
     */
    fun hasAllFilesAccess(): Boolean =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) Environment.isExternalStorageManager() else true

    /** The Settings screens of this app's all-files access, in the order to try; empty below Android 11 (nothing to open). */
    fun settingsIntents(context: Context): List<Intent> =
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.R) {
            listOf(
                Intent(Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION).apply { data = Uri.parse("package:${context.packageName}") },
                Intent(Settings.ACTION_MANAGE_ALL_FILES_ACCESS_PERMISSION),
            )
        } else emptyList()

    /** Tries the intents in order; true when one opened. */
    fun openSettings(context: Context): Boolean {
        for (intent in settingsIntents(context)) {
            try {
                context.startActivity(intent)
                return true
            } catch (_: Exception) {
                // try the next one
            }
        }
        return false
    }

    /** A picture file is good when it is not empty and an image decoder can read its size (no pixels are decoded). */
    fun isDecodableImage(file: File): Boolean {
        if (!file.isFile || file.length() <= 0L) return false
        return try {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeFile(file.absolutePath, bounds)
            bounds.outWidth > 0 && bounds.outHeight > 0
        } catch (_: Exception) {
            false
        }
    }
}
