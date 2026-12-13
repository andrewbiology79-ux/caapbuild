package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimuliEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.SearchOutcome
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T6-1 ... T6-6 (plan v3.45, step P5): the Chapter search is a mix of FTS5 (plain words) and in-memory matching (hashtag words,
 * stimulus text, board / year filter). Type CQ has QuestionSearchTest for the same rules; this file covers the Chapter path.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqSearchTest {
    private val dbName = "chapter_cq_search_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl
    private lateinit var repository: ChapterCqRepositoryImpl
    private var nextFts = 40_000L

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        repository = ChapterCqRepositoryImpl(dao)
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "Chapter 1", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "Chapter 2", 1, 1, 1))
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    /** T6-1: "#word" finds only a text that really contains "#word" (also "#wordএর"), never the bare word. */
    @Test fun hashtagWordMatchesOnlyTextWithTheHash() = runBlocking {
        save(question("q-hash", "cc1", "ক", 1, text = "প্রশ্ন #আলো"))
        save(question("q-hash-long", "cc1", "খ", 2, text = "প্রশ্ন #আলোর গতি"))
        save(question("q-bare", "cc1", "গ", 3, text = "প্রশ্ন আলো"))
        assertEquals(setOf("q-hash", "q-hash-long"), ids(store.search("cc1", "#আলো")))
    }

    /** T6-2: every word must match (AND); the last word is a prefix. */
    @Test fun allWordsMustMatchAndTheLastWordIsAPrefix() = runBlocking {
        save(question("q-fast", "cc1", "ক", 1, text = "আলো গতি দ্রুত"))
        save(question("q-slow", "cc1", "খ", 2, text = "আলোর ধীর"))
        assertEquals(setOf("q-fast", "q-slow"), ids(store.search("cc1", "আল")))
        assertEquals(setOf("q-fast"), ids(store.search("cc1", "আলো গতি")))
        assertEquals(emptySet<String>(), ids(store.search("cc1", "আলো নেই")))
    }

    /** T6-3: a hashtag-only query (no FTS part at all) and a hashtag mixed with a plain word. */
    @Test fun hashtagOnlyAndHashtagWithPlainWord() = runBlocking {
        save(question("q-tagged", "cc1", "ক", 1, text = "আলো #গতি"))
        save(question("q-plain", "cc1", "খ", 2, text = "আলো গতি"))
        assertEquals(setOf("q-tagged"), ids(store.search("cc1", "#গতি")))
        assertEquals(setOf("q-tagged"), ids(store.search("cc1", "আলো #গতি")))
        // "#" alone finds every text that has a hash.
        assertEquals(setOf("q-tagged"), ids(store.search("cc1", "#")))
    }

    /** T6-4: a match in the stimulus text brings the whole card (all its sub-questions). */
    @Test fun aMatchInTheStimulusReturnsAllSubQuestionsOfTheCard() = runBlocking {
        db.chapterCqDataDao().insertStimulus(ChapterCqStimuliEntity("stim-s", "cc1", "বিশেষ শব্দ আছে এখানে", null, "", 1, 1))
        save(question("q-s1", "cc1", "ক", 1, stimulusId = "stim-s", text = "একটি প্রশ্ন"))
        save(question("q-s2", "cc1", "খ", 2, stimulusId = "stim-s", text = "আরেকটি প্রশ্ন"))
        save(question("q-other", "cc1", "ক", 3, text = "অন্য কার্ড"))
        assertEquals(setOf("q-s1", "q-s2"), ids(store.search("cc1", "বিশেষ")))
    }

    /** T6-5: board / year filter together with the search text; a card keeps its full data. */
    @Test fun searchTogetherWithBoardAndYearFilter() = runBlocking {
        db.sharedDataDao().insertBoard(BoardCatalogEntity("board1", "ZQBTEST01", "পরীক্ষা বোর্ড", "CUSTOM", 0, 0, 1, 1))
        val dao = db.chapterCqDataDao()
        save(question("q-board", "cc1", "ক", 1, text = "আলো প্রশ্ন"))
        save(question("q-noboard", "cc1", "খ", 2, text = "আলো প্রশ্ন"))
        dao.insertQuestionBoard(ChapterCqQuestionBoardsEntity("qb1", "q-board", "ZQBTEST01", 2024, 0))
        val groups = store.observeGroups("cc1").first()

        val matching = store.search("cc1", "আলো", BoardFilter(boardCode = "ZQBTEST01", year = 2024), groups)
        assertEquals(setOf("q-board"), ids(matching))
        val card = (matching as SearchOutcome.Found).groups.single().subQuestions.single()
        assertEquals("ZQBTEST01", card.boards.single().boardCode)
        assertEquals(2024, card.boards.single().year)

        // Right board, wrong year: nothing.
        assertEquals(emptySet<String>(), ids(store.search("cc1", "আলো", BoardFilter(boardCode = "ZQBTEST01", year = 2020), groups)))
    }

    /** T6-6: the same word in two chapters; each search sees only its own chapter, for the FTS path and for the hashtag path. */
    @Test fun theSameWordInTwoChaptersNeverCrosses() = runBlocking {
        save(question("q-c1", "cc1", "ক", 1, text = "আলো #সাধারণ"))
        save(question("q-c2", "cc2", "ক", 1, text = "আলো #সাধারণ"))
        assertEquals(setOf("q-c1"), ids(store.search("cc1", "আলো")))
        assertEquals(setOf("q-c2"), ids(store.search("cc2", "আলো")))
        assertEquals(setOf("q-c1"), ids(store.search("cc1", "#সাধারণ")))
        assertEquals(setOf("q-c2"), ids(store.search("cc2", "#সাধারণ")))
    }

    /** A blank or word-less query gives NoTerms (not an empty list), like Type. */
    @Test fun aQueryWithoutAnyWordIsNoTerms() = runBlocking {
        save(question("q-any", "cc1", "ক", 1, text = "আলো"))
        assertTrue(store.search("cc1", "   ") is SearchOutcome.NoTerms)
        assertTrue(store.search("cc1", "!!! ???") is SearchOutcome.NoTerms)
    }

    private suspend fun save(entity: ChapterCqQuestionsEntity) {
        assertTrue("save ${entity.questionId}", repository.saveQuestion(entity))
    }

    private fun ids(outcome: SearchOutcome): Set<String> {
        assertTrue("expected Found but was $outcome", outcome is SearchOutcome.Found)
        return (outcome as SearchOutcome.Found).groups.flatMap { it.subQuestions }.map { it.id }.toSet()
    }

    private fun question(
        id: String,
        chapterId: String,
        label: String,
        sortOrder: Long,
        stimulusId: String? = null,
        text: String,
    ) = ChapterCqQuestionsEntity(
        questionId = id,
        ftsId = nextFts++,
        stimulusId = stimulusId,
        chapterId = chapterId,
        subquestionLabel = label,
        marks = 1.0,
        questionText = text,
        shortAnswer = "",
        rating = null,
        sortOrder = sortOrder,
        createdAt = 1,
        updatedAt = 1,
    )
}
