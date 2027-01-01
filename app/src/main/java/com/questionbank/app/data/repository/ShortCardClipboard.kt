package com.questionbank.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory clipboard of one ক or খ card. It is separate from [CardClipboard], so a CQ list never sees (or drops) these
 * entries. Not saved: empty after an app restart.
 */
class ShortCardClipboard {
    data class Entry(val chapter: Boolean, val kind: String, val cardId: String, val cut: Boolean)

    private val state = MutableStateFlow<Entry?>(null)
    val content: StateFlow<Entry?> = state

    fun put(entry: Entry) {
        state.value = entry
    }

    fun clear() {
        state.value = null
    }

    /** A deleted card leaves the clipboard. */
    fun remove(cardId: String) {
        if (state.value?.cardId == cardId) state.value = null
    }
}
