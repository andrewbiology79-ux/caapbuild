package com.questionbank.app.data.settings

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import com.questionbank.app.domain.paper.NewPaperField
import com.questionbank.app.domain.paper.NewPaperFormInput
import com.questionbank.app.domain.paper.NewPaperHistory
import com.questionbank.app.domain.paper.NewPaperHistoryMap
import com.questionbank.app.ui.settings.SpacingPolicy
import com.questionbank.app.ui.settings.TextSizePolicy
import com.questionbank.app.ui.question.EditorMode

/**
 * Owner-chosen first-frame preferences: theme, text size, default editor mode and search term highlighting.
 *
 * Kept in SharedPreferences ON PURPOSE, like [com.questionbank.app.data.backup.BackupPrefs]: the theme must be known at the
 * first frame, before the database is opened (cold start, requirement N-1). The values are Compose state, so the whole UI
 * changes the moment the owner changes them. These preferences remain in SharedPreferences and are not included in the
 * database/media backup archive; that is intentional because theme is needed before the database is opened.
 */
class AppSettings(context: Context) {
    private val prefs = context.applicationContext.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    var darkTheme by mutableStateOf(prefs.getBoolean(KEY_DARK, false))
        private set

    var textSize by mutableIntStateOf(TextSizePolicy.clamp(prefs.getInt(KEY_TEXT_SIZE, TextSizePolicy.DEFAULT)))
        private set

    var defaultEditorMode by mutableStateOf(
        runCatching { EditorMode.valueOf(prefs.getString(KEY_EDITOR_MODE, EditorMode.MINIMUM.name) ?: EditorMode.MINIMUM.name) }
            .getOrDefault(EditorMode.MINIMUM)
    )
        private set

    var highlightSearchTerms by mutableStateOf(prefs.getBoolean(KEY_SEARCH_HIGHLIGHT, true))
        private set

    var highContrast by mutableStateOf(prefs.getBoolean(KEY_HIGH_CONTRAST, false))
        private set

    /** P2: the header and the bottom bar of the question lists are hidden. */
    var barsHidden by mutableStateOf(prefs.getBoolean(KEY_BARS_HIDDEN, false))
        private set

    fun updateBarsHidden(hidden: Boolean) {
        barsHidden = hidden
        prefs.edit().putBoolean(KEY_BARS_HIDDEN, hidden).apply()
    }

    /** Shows "ফোল্ডার থেকে সিঙ্ক করুন" in the ⋮ menu of the subject lists. */
    var folderSyncEnabled by mutableStateOf(prefs.getBoolean(KEY_FOLDER_SYNC, true))
        private set

    fun updateFolderSyncEnabled(enabled: Boolean) {
        folderSyncEnabled = enabled
        prefs.edit().putBoolean(KEY_FOLDER_SYNC, enabled).apply()
    }

    /** Line height of ordinary text as a percent of the font size (see [SpacingPolicy]). */
    var lineSpacingPercent by mutableIntStateOf(SpacingPolicy.clampLine(prefs.getInt(KEY_LINE_SPACING, SpacingPolicy.LINE_DEFAULT)))
        private set

    /** Extra gap in dp between lines split with the manual "<br>" marker. */
    var breakGapDp by mutableIntStateOf(SpacingPolicy.clampBreakGap(prefs.getInt(KEY_BREAK_GAP, SpacingPolicy.BREAK_GAP_DEFAULT)))
        private set

    /** Gap in dp above and below a display formula written with double dollar signs. */
    var blockGapDp by mutableIntStateOf(SpacingPolicy.clampBlockGap(prefs.getInt(KEY_BLOCK_GAP, SpacingPolicy.BLOCK_GAP_DEFAULT)))
        private set

    /**
     * Title a new question paper starts with (plan 2026-11-30, step A). Empty means "not chosen": [effectiveDefaultPaperTitle]
     * then gives the built-in [DEFAULT_PAPER_TITLE], like the old app.
     */
    var defaultPaperTitle by mutableStateOf(prefs.getString(KEY_PAPER_TITLE, "").orEmpty().take(MAX_PAPER_TITLE))
        private set

    /**
     * Note ("দ্রষ্টব্য") a new question paper starts with. Never chosen = [DEFAULT_PAPER_NOTE] (empty); chosen empty = no note
     * (the old app's "ফাঁকা রাখলে কোনো দ্রষ্টব্য আসবে না").
     */
    var defaultPaperNote by mutableStateOf(
        if (prefs.contains(KEY_PAPER_NOTE)) prefs.getString(KEY_PAPER_NOTE, "").orEmpty().take(MAX_PAPER_NOTE) else DEFAULT_PAPER_NOTE
    )
        private set

    /**
     * Texts the new-paper form remembers, per box, newest first (at most [NewPaperHistory.MAX_ENTRIES] each). Only a saved form
     * adds to them. Kept here like the other form defaults (a Compose state, so the form's lists change at once).
     */
    var paperFormHistory: NewPaperHistoryMap by mutableStateOf(
        NewPaperField.values().associateWith { NewPaperHistory.decode(prefs.getString(historyKey(it), null)) }.filterValues { it.isNotEmpty() }
    )
        private set

    /** Remembers the texts of a form that was just saved (blank boxes are skipped). */
    fun rememberPaperForm(input: NewPaperFormInput) {
        saveHistory(NewPaperHistory.rememberForm(paperFormHistory, input))
    }

    /** Removes one remembered text of one box (no confirmation, as asked). */
    fun removePaperFormHistory(field: NewPaperField, text: String) {
        saveHistory(NewPaperHistory.removeFrom(paperFormHistory, field, text))
    }

    private fun saveHistory(after: NewPaperHistoryMap) {
        paperFormHistory = after
        val editor = prefs.edit()
        NewPaperField.values().forEach { field ->
            val list = after[field].orEmpty()
            if (list.isEmpty()) editor.remove(historyKey(field)) else editor.putString(historyKey(field), NewPaperHistory.encode(list))
        }
        editor.apply()
    }

    val effectiveDefaultPaperTitle: String
        get() = defaultPaperTitle.trim().ifEmpty { DEFAULT_PAPER_TITLE }

    fun updateDefaultPaperTitle(title: String) {
        val value = title.trim().take(MAX_PAPER_TITLE)
        defaultPaperTitle = value
        prefs.edit().putString(KEY_PAPER_TITLE, value).apply()
    }

    fun updateDefaultPaperNote(note: String) {
        val value = note.trim().take(MAX_PAPER_NOTE)
        defaultPaperNote = value
        prefs.edit().putString(KEY_PAPER_NOTE, value).apply()
    }

    fun updateDarkTheme(dark: Boolean) {
        darkTheme = dark
        prefs.edit().putBoolean(KEY_DARK, dark).apply()
    }

    fun updateTextSize(size: Int) {
        val value = TextSizePolicy.clamp(size)
        textSize = value
        prefs.edit().putInt(KEY_TEXT_SIZE, value).apply()
    }

    fun updateLineSpacing(percent: Int) {
        val value = SpacingPolicy.clampLine(percent)
        lineSpacingPercent = value
        prefs.edit().putInt(KEY_LINE_SPACING, value).apply()
    }

    fun updateBreakGap(dp: Int) {
        val value = SpacingPolicy.clampBreakGap(dp)
        breakGapDp = value
        prefs.edit().putInt(KEY_BREAK_GAP, value).apply()
    }

    fun updateBlockGap(dp: Int) {
        val value = SpacingPolicy.clampBlockGap(dp)
        blockGapDp = value
        prefs.edit().putInt(KEY_BLOCK_GAP, value).apply()
    }

    fun updateDefaultEditorMode(mode: EditorMode) {
        defaultEditorMode = mode
        prefs.edit().putString(KEY_EDITOR_MODE, mode.name).apply()
    }

    fun updateHighlightSearchTerms(enabled: Boolean) {
        highlightSearchTerms = enabled
        prefs.edit().putBoolean(KEY_SEARCH_HIGHLIGHT, enabled).apply()
    }

    fun updateHighContrast(enabled: Boolean) {
        highContrast = enabled
        prefs.edit().putBoolean(KEY_HIGH_CONTRAST, enabled).apply()
    }

    companion object {
        const val PREFS_NAME = "app_settings"

        /** A new paper starts with NO note: the owner writes it (the text is shown exactly as written). */
        const val DEFAULT_PAPER_NOTE = ""

        /** The old app's title for a new paper when none was chosen in the settings. */
        const val DEFAULT_PAPER_TITLE = "পদার্থবিজ্ঞান ১ম পত্র - মডেল টেস্ট"
        const val MAX_PAPER_TITLE = 200
        const val MAX_PAPER_NOTE = 500
        private const val KEY_BARS_HIDDEN = "bars_hidden"
        private const val KEY_FOLDER_SYNC = "folder_sync_enabled"
        private const val KEY_DARK = "dark_theme"
        private const val KEY_TEXT_SIZE = "text_size"
        private const val KEY_EDITOR_MODE = "default_editor_mode"
        private const val KEY_SEARCH_HIGHLIGHT = "search_highlight_terms"
        private const val KEY_HIGH_CONTRAST = "high_contrast"
        private const val KEY_LINE_SPACING = "line_spacing_percent"
        private const val KEY_BREAK_GAP = "break_gap_dp"
        private const val KEY_BLOCK_GAP = "block_gap_dp"
        private const val KEY_PAPER_TITLE = "default_paper_title"
        private const val KEY_PAPER_NOTE = "default_paper_note"
        private fun historyKey(field: NewPaperField) = "paper_form_history_" + field.storageKey
    }
}
