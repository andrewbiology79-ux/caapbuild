package com.questionbank.app

import com.questionbank.app.ui.question.ImportLeave
import com.questionbank.app.ui.question.importLeave
import org.junit.Assert.assertEquals
import org.junit.Test

class ImportLeaveTest {
    @Test
    fun backAsksOnlyWhenSomethingWouldBeLost() {
        assertEquals(ImportLeave.GO, importLeave(changed = false, boardDecided = false, allAdded = false, saving = false))
        assertEquals(ImportLeave.ASK, importLeave(changed = true, boardDecided = false, allAdded = false, saving = false))
        assertEquals(ImportLeave.ASK, importLeave(changed = false, boardDecided = true, allAdded = false, saving = false))
        assertEquals(ImportLeave.GO, importLeave(changed = false, boardDecided = true, allAdded = true, saving = false))
        assertEquals(ImportLeave.WAIT, importLeave(changed = true, boardDecided = false, allAdded = false, saving = true))
    }
}
