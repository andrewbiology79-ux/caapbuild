package com.questionbank.app

import com.questionbank.app.ui.navigation.ListFocus
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** A concept page asks a question list to scroll to one card; only that list sees the request, once. */
class ListFocusTest {
    @Test
    fun onlyTheNamedListSeesTheRequest() {
        val focus = ListFocus()
        focus.request("topic-1", "s-a")
        assertEquals("s-a", focus.keyFor("topic-1"))
        assertNull(focus.keyFor("topic-2"))
    }

    @Test
    fun clearingTheOwnListEndsTheRequestButAnotherListCannotClearIt() {
        val focus = ListFocus()
        focus.request("topic-1", "q-b")
        focus.clear("topic-2")
        assertEquals("q-b", focus.keyFor("topic-1"))
        focus.clear("topic-1")
        assertNull(focus.keyFor("topic-1"))
    }

    @Test
    fun aNewRequestReplacesTheOldOne() {
        val focus = ListFocus()
        focus.request("topic-1", "q-b")
        focus.request("topic-3", "s-c")
        assertNull(focus.keyFor("topic-1"))
        assertEquals("s-c", focus.keyFor("topic-3"))
    }
}
