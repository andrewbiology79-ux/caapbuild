package com.questionbank.app

import android.content.Context
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onAllNodesWithTag
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performClick
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.ui.concept.ConceptCategoryManageScreen
import com.questionbank.app.ui.concept.ConceptCategoryManageViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

@RunWith(AndroidJUnit4::class)
class ConceptCategoryManageTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val dbName = "concept_category_manage_test.db"
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    @Test
    fun orderArchiveRestoreAndDeleteFromThePage() {
        val repository = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        runBlocking {
            repository.addCategory("সহজ", "#2E7D32")
            repository.addCategory("কঠিন", "#C62828")
        }
        val (first, second) = runBlocking { repository.allCategories().map { it.id } }
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                ConceptCategoryManageScreen(ConceptCategoryManageViewModel(repository), "Type Wise", onBack = {})
            }
        }
        fun stored() = runBlocking { repository.allCategories() }
        fun click(tag: String) {
            composeRule.waitUntil(10_000) { composeRule.onAllNodesWithTag(tag).fetchSemanticsNodes().isNotEmpty() }
            composeRule.onNodeWithTag(tag).performClick()
        }
        click("concept_up_$second")
        composeRule.waitUntil(10_000) { stored().first().id == second }
        click("concept_archive_$first")
        composeRule.waitUntil(10_000) { stored().first { it.id == first }.archived }
        click("concept_restore_$first")
        composeRule.waitUntil(10_000) { !stored().first { it.id == first }.archived }
        click("concept_delete_$first")
        click("concept_delete_confirm")
        composeRule.waitUntil(10_000) { stored().size == 1 }
        assertEquals(second, stored().single().id)
        assertTrue(!stored().single().archived)
    }
}
