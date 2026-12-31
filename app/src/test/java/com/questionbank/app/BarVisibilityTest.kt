package com.questionbank.app

import com.questionbank.app.ui.navigation.Routes
import com.questionbank.app.ui.navigation.hidesBottomBar
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class BarVisibilityTest {
    @Test
    fun onlyQuestionListsLoseTheBottomBar() {
        assertTrue(hidesBottomBar(Routes.QUESTIONS, true))
        assertTrue(hidesBottomBar(Routes.CHAPTER_CQ_QUESTIONS, true))
        assertFalse(hidesBottomBar(Routes.QUESTIONS, false))
        assertFalse(hidesBottomBar(Routes.SUBJECTS, true))
        assertFalse(hidesBottomBar(null, true))
    }
}
