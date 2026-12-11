package com.questionbank.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * In-memory clipboard of the Type CQ list menu ("নির্বাচিত কপি / কাট করুন" then "পেস্ট করুন"). It remembers which cards
 * (topic + card key) were copied or cut, so they can be pasted into another topic. It is not saved: it is empty after an app restart.
 */
class CardClipboard {
    /** Clipboard entries never cross CQ scopes. [containerId] is a topic for Type CQ and a chapter for Chapter CQ. */
    data class Entry(val scope: String, val containerId: String, val groupKey: String) {
        init {
            require(scope == "type_cq" || scope == "chapter_cq")
            require(containerId.isNotBlank() && groupKey.isNotBlank())
        }
        // No two-argument constructor on purpose (plan P2a): the scope must always be passed, so a Chapter card can
        // never be put on the clipboard under the Type CQ scope by mistake.
        val topicId: String get() = containerId
    }
    data class Content(val entries: List<Entry>, val cut: Boolean) {
        /** True only for a non-empty clipboard whose every entry belongs to one CQ scope. */
        fun isExclusiveTo(scope: String): Boolean =
            scope.isNotBlank() && entries.isNotEmpty() && entries.all { it.scope == scope }
    }

    private val state = MutableStateFlow<Content?>(null)
    val content: StateFlow<Content?> = state

    fun put(entries: List<Entry>, cut: Boolean) {
        state.value = if (entries.isEmpty()) null else Content(entries.distinct(), cut)
    }

    fun clear() {
        state.value = null
    }

    /** Remove entries whose source containers were deleted, preserving other-scope clipboard entries. */
    fun removeContainers(scope: String, containerIds: Set<String>) {
        if (scope.isBlank() || containerIds.isEmpty()) return
        val current = state.value ?: return
        val remaining = current.entries.filterNot { it.scope == scope && it.containerId in containerIds }
        state.value = remaining.takeIf { it.isNotEmpty() }?.let { Content(it, current.cut) }
    }

    /** Remove deleted cards only from the matching scope/container; unrelated clipboard entries survive. */
    fun removeGroups(scope: String, containerId: String, groupKeys: Set<String>) {
        if (scope.isBlank() || containerId.isBlank() || groupKeys.isEmpty()) return
        val current = state.value ?: return
        val remaining = current.entries.filterNot {
            it.scope == scope && it.containerId == containerId && it.groupKey in groupKeys
        }
        state.value = remaining.takeIf { it.isNotEmpty() }?.let { Content(it, current.cut) }
    }
}
