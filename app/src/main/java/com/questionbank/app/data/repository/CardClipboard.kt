package com.questionbank.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory clipboard of the Type CQ list menu ("নির্বাচিত কপি / কাট করুন" then "পেস্ট করুন"). It remembers which cards
 * (topic + card key) were copied or cut, so they can be pasted into another topic. It is not saved: it is empty after an app restart.
 */
class CardClipboard {
    data class Entry(val topicId: String, val groupKey: String)
    data class Content(val entries: List<Entry>, val cut: Boolean)

    private val state = MutableStateFlow<Content?>(null)
    val content: StateFlow<Content?> = state

    fun put(entries: List<Entry>, cut: Boolean) {
        state.value = if (entries.isEmpty()) null else Content(entries.distinct(), cut)
    }

    fun clear() {
        state.value = null
    }
}
