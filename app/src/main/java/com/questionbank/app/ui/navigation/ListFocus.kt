package com.questionbank.app.ui.navigation

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue

/**
 * "Scroll the question list of [containerId] to the card [groupKey]" (the concept pages ask for it when the number "প্রশ্ন N"
 * is tapped). The list reads it, scrolls once and clears it. One request at a time; plain state, so it works whether the list
 * was already open under the concept page or is opened fresh.
 */
class ListFocus {
    private var containerId by mutableStateOf<String?>(null)
    private var groupKey by mutableStateOf<String?>(null)

    fun request(containerId: String, groupKey: String) {
        this.containerId = containerId
        this.groupKey = groupKey
    }

    /** The card the list of [containerId] should scroll to, or null. */
    fun keyFor(containerId: String): String? = if (this.containerId == containerId) groupKey else null

    fun clear(containerId: String) {
        if (this.containerId == containerId) {
            this.containerId = null
            this.groupKey = null
        }
    }
}
