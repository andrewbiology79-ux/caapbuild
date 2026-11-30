package com.questionbank.app

import android.content.Context
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.SelectedQuestionStore
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan 2026-11-30, step D, on the REAL Room database: the global question selection is saved in app_metadata, survives a new
 * store (an app restart), drops cards whose questions were deleted, and removes its row when emptied.
 */
@RunWith(AndroidJUnit4::class)
class SelectedQuestionStoreTest {
    private val dbName = "selected_question_store_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var scope: CoroutineScope

    private val type1 = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-q1")
    private val typeGhost = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "q-ghost")
    private val typeGhostStimulus = SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, "s-ghost")
    private val chapterGhost = SelectedQuestionRef(SelectedQuestions.SCOPE_CHAPTER_CQ, "q-ghost")

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        scope = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        runBlocking {
            db.useWriterConnection {
                it.seedHierarchy()
                it.exec(TestDb.INSERT_QUESTION, "q1", "t1", "ক", 1.0, "প্রশ্ন", "উত্তর", 1)
            }
        }
    }

    @After
    fun tearDown() {
        scope.cancel()
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun store() = SelectedQuestionStore(db.sharedDataDao(), scope)

    /** The saving runs behind the in-memory change, so wait (at most ~5 s) until the saved text is what is expected. */
    private fun waitForSaved(expected: String?) = runBlocking {
        var last: String? = "?"
        repeat(100) {
            last = db.sharedDataDao().metadata(SelectedQuestionStore.KEY)
            if (last == expected) return@runBlocking
            delay(50)
        }
        assertEquals(expected, last)
    }

    private fun <T> waitFor(read: () -> T, expected: T) = runBlocking {
        var last = read()
        repeat(100) {
            last = read()
            if (last == expected) return@runBlocking
            delay(50)
        }
        assertEquals(expected, last)
    }

    @Test
    fun selectionIsSavedAndComesBackInANewStore() {
        val first = store()
        first.toggle(type1)
        first.toggle(chapterGhost)
        assertEquals(listOf(type1, chapterGhost), first.items.value)
        waitForSaved(SelectedQuestions.encode(listOf(type1, chapterGhost)))

        // a new store on the same database = the app started again
        val second = store()
        waitFor({ second.items.value }, listOf(type1, chapterGhost))
    }

    @Test
    fun unselectingKeepsTheOrderOfTheRest() {
        val s = store()
        s.setAll(listOf(type1, chapterGhost, typeGhost), true)
        s.toggle(chapterGhost)
        assertEquals(listOf(type1, typeGhost), s.items.value)
        s.setAll(listOf(typeGhost), false)
        assertEquals(listOf(type1), s.items.value)
        waitForSaved(SelectedQuestions.encode(listOf(type1)))
    }

    @Test
    fun pruneDropsCardsWhoseQuestionsAreGone() = runBlocking {
        val s = store()
        s.setAll(listOf(type1, typeGhost, typeGhostStimulus, chapterGhost), true)
        s.pruneMissing()
        // only the real Type CQ question stays; the stimulus without questions and the Chapter CQ ghost are dropped
        assertEquals(listOf(type1), s.items.value)
        waitForSaved(SelectedQuestions.encode(listOf(type1)))
    }

    @Test
    fun pruneFollowsADelete() = runBlocking {
        val s = store()
        s.toggle(type1)
        s.pruneMissing()
        assertEquals(listOf(type1), s.items.value)
        db.useWriterConnection { it.exec("DELETE FROM type_cq_questions WHERE question_id = 'q1'") }
        s.pruneMissing()
        assertEquals(emptyList<SelectedQuestionRef>(), s.items.value)
    }

    @Test
    fun clearingRemovesTheSavedRow() {
        val s = store()
        s.toggle(type1)
        waitForSaved(SelectedQuestions.encode(listOf(type1)))
        s.clear()
        assertEquals(emptyList<SelectedQuestionRef>(), s.items.value)
        waitForSaved(null)
        runBlocking { assertNull(db.sharedDataDao().metadata(SelectedQuestionStore.KEY)) }
    }

    @Test
    fun theSavedRowUsesTheAppMetadataTable() {
        val s = store()
        s.toggle(type1)
        waitForSaved(SelectedQuestions.encode(listOf(type1)))
        runBlocking { assertNotNull(db.sharedDataDao().metadata("create:selected_questions")) }
    }
}
