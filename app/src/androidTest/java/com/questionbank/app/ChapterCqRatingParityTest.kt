package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.TypeCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.data.repository.cq.TypeCqQuestionStoreAdapter
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.RatingsInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** T4-1: the same ratings give the same card fallback rating in Type CQ and Chapter CQ (ties-to-even, plan S1). */
@RunWith(AndroidJUnit4::class)
class ChapterCqRatingParityTest {
    private val dbName = "chapter_cq_rating_parity_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var typeStore: TypeCqQuestionStoreAdapter
    private lateinit var chapterStore: ChapterCqQuestionStoreImpl
    private lateinit var topicId: String

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        val repo = TypeCqQuestionRepositoryImpl(
            dao = db.typeCqQuestionDao(),
            beforeWrite = { db.forceFullSync() },
            ftsMatch = { id, match -> db.typeCqFtsMatch(id, match) },
        )
        typeStore = TypeCqQuestionStoreAdapter(repo, TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao()))
        val h = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
        val subject = (h.addSubject("রসায়ন") as AddResult.Added).id
        val chapter = (h.addChapter(subject, "অধ্যায় ১") as AddResult.Added).id
        topicId = (h.addTopic(chapter, "টপিক ১") as AddResult.Added).id
        val dao = db.chapterCqDataDao()
        chapterStore = ChapterCqQuestionStoreImpl(dao, db.sharedDataDao(), ftsMatch = { id, match -> db.chapterCqFtsMatch(id, match) })
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "Chapter 1", 0, 1, 1))
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private fun input(container: String, vararg ratings: Int): QuestionGroupInput {
        val labels = CqLabel.entries.take(ratings.size)
        return QuestionGroupInput(
            topicId = container,
            stimulusText = "উদ্দীপক",
            subQuestions = labels.map { SubQuestionInput(it, "প্রশ্ন ${it.letter}", "") },
            ratings = RatingsInput(stimulus = null, byLabel = labels.zip(ratings.toList()).toMap()),
        )
    }

    private suspend fun fallbackBoth(vararg ratings: Int): Pair<Int?, Int?> {
        // A fresh stimulus card in each scope per call; the newest card is the one just saved.
        val t = typeStore.saveGroup(topicId, input(topicId, *ratings))
        val c = chapterStore.saveGroup("cc1", input("cc1", *ratings))
        assertTrue("type save: $t", t is SaveResult.Saved)
        assertTrue("chapter save: $c", c is SaveResult.Saved)
        val typeKey = "s-" + (t as SaveResult.Saved).stimulusId
        val chapterKey = "s-" + (c as SaveResult.Saved).stimulusId
        val typeGroup = typeStore.loadGroup(topicId, typeKey)!!
        val chapterGroup = chapterStore.loadGroup("cc1", chapterKey)!!
        return typeGroup.unfilteredFallbackRating to chapterGroup.unfilteredFallbackRating
    }

    @Test fun exactHalvesRoundToEvenInBothScopes() = runBlocking {
        assertEquals(2 to 2, fallbackBoth(2, 3).let { it.first to it.second })
        assertEquals(4 to 4, fallbackBoth(4, 5).let { it.first to it.second })
        assertEquals(2 to 2, fallbackBoth(1, 2).let { it.first to it.second })
    }

    @Test fun nonTiesAndSingleRatingMatchToo() = runBlocking {
        val three = fallbackBoth(3, 4, 5)
        assertEquals(4, three.first); assertEquals(three.first, three.second)
        val single = fallbackBoth(3)
        assertEquals(3, single.first); assertEquals(single.first, single.second)
    }
}
