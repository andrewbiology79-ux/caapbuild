package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionSolutionPart
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.domain.question.UpdateResult
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Plan v3.48, step P5c.
 *
 *  - G23  When the DAO refuses an edit (it only answers true/false) the Chapter store now names the reason, like Type CQ:
 *         a missing stimulus image and a missing solution image each get their own message, and nothing is written.
 *  - G24  Type CQ passes two draft keys on an edit (the old per-group edit-draft key and the canonical editor-draft key).
 *         Chapter has exactly one: the canonical one. Its legacy edit-draft calls are no-ops, so no second key can exist.
 *         These tests pin that: the canonical key is removed with the save whether or not the caller passed it.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqUpdateRefusalTest {
    private val dbName = "chapter_cq_update_refusal_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "Chapter 1", 0, 1, 1))
    }

    @After fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private suspend fun create(): String {
        val result = store.saveGroup(
            "cc1",
            QuestionGroupInput(
                topicId = "cc1",
                stimulusText = "উদ্দীপক",
                subQuestions = listOf(SubQuestionInput(CqLabel.KA, "ক প্রশ্ন", "উত্তর"), SubQuestionInput(CqLabel.GA, "গ প্রশ্ন", "")),
            ),
        )
        assertTrue("create failed: $result", result is SaveResult.Saved)
        return "s-${(result as SaveResult.Saved).stimulusId}"
    }

    private fun keepSubs(kaText: String = "ক প্রশ্ন") =
        listOf(SubQuestionInput(CqLabel.KA, kaText, "উত্তর"), SubQuestionInput(CqLabel.GA, "গ প্রশ্ন", ""))

    private fun editDraftKey(groupKey: String) = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.editDraftOwnerId(groupKey))

    private suspend fun putDraft(key: String) = db.sharedDataDao().putMetadata(AppMetadataEntity(key, "{\"draft\":true}", 5L))

    private suspend fun draft(key: String): String? = db.sharedDataDao().metadata(key)

    // ---------------------------------------------------------------- G23

    @Test fun aMissingStimulusImageIsNamedAndNothingIsWritten() = runBlocking {
        val key = create()
        val draftKey = editDraftKey(key)
        putDraft(draftKey)
        val result = store.updateGroup(
            "cc1",
            GroupEditInput(
                topicId = "cc1", groupKey = key, stimulusText = "বদলানো উদ্দীপক", subQuestions = keepSubs(),
                stimulusImages = listOf(QuestionStimulusImage("no-such-image")), editorDraftKey = draftKey,
            ),
        )
        assertTrue("expected a named failure, got $result", result is UpdateResult.Failed)
        assertTrue("the reason must be about the stimulus image: $result", (result as UpdateResult.Failed).reason.contains("উদ্দীপকের কোনো ছবির"))
        assertEquals("উদ্দীপক", store.loadGroup("cc1", key)!!.stimulusText)
        assertNotNull("a refused edit keeps its draft", draft(draftKey))
    }

    @Test fun aMissingSolutionImageIsNamedAndNothingIsWritten() = runBlocking {
        val key = create()
        val draftKey = editDraftKey(key)
        putDraft(draftKey)
        val result = store.updateGroup(
            "cc1",
            GroupEditInput(
                topicId = "cc1", groupKey = key, stimulusText = "উদ্দীপক", subQuestions = keepSubs("বদলানো ক"),
                solutionPartsByLabel = mapOf(CqLabel.KA to listOf(QuestionSolutionPart("p-ghost", "IMAGE", 0, imageId = "no-such-image"))),
                editorDraftKey = draftKey,
            ),
        )
        assertTrue("expected a named failure, got $result", result is UpdateResult.Failed)
        assertTrue("the reason must be about the solution image: $result", (result as UpdateResult.Failed).reason.contains("সমাধানের কোনো ছবির"))
        assertEquals("ক প্রশ্ন", store.loadGroup("cc1", key)!!.subQuestions.first { it.label == CqLabel.KA }.text)
        assertNotNull(draft(draftKey))
    }

    @Test fun aChapterThatIsGoneStillReadsAsGroupMissing() = runBlocking {
        val key = create()
        assertEquals(UpdateResult.GroupMissing, store.updateGroup("no-such-chapter", GroupEditInput("no-such-chapter", key, "x", keepSubs())))
    }

    // ---------------------------------------------------------------- G24

    @Test fun theCanonicalEditDraftIsRemovedWithTheSaveWhetherOrNotTheCallerPassedItsKey() = runBlocking {
        val key = create()
        val draftKey = editDraftKey(key)
        putDraft(draftKey)
        val withoutKey = store.updateGroup("cc1", GroupEditInput("cc1", key, "উদ্দীপক ২", keepSubs()))
        assertEquals(UpdateResult.Updated, withoutKey)
        assertNull("no key passed: the canonical edit draft must still go", draft(draftKey))

        putDraft(draftKey)
        val withKey = store.updateGroup("cc1", GroupEditInput("cc1", key, "উদ্দীপক ৩", keepSubs(), editorDraftKey = draftKey))
        assertEquals(UpdateResult.Updated, withKey)
        assertNull(draft(draftKey))
    }

    @Test fun noSecondLegacyEditDraftKeyIsEverWrittenForAChapterGroup() = runBlocking {
        val key = create()
        val legacyKey = "draft:chapter_cq:edit:$key"
        assertEquals(UpdateResult.Updated, store.updateGroup("cc1", GroupEditInput("cc1", key, "উদ্দীপক ২", keepSubs())))
        assertNull("Chapter never uses the old per-group edit-draft key", draft(legacyKey))
    }
}
