package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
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
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.domain.question.UpdateResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T8-2, T8-3, T8-4 (plan v3.45, step P5b) for the Chapter CQ editor path (store level; the screens use this store through the
 * shared editor ViewModels):
 *  - T8-2  a real save deletes the editor draft in the SAME transaction; a failed save keeps it.
 *  - T8-3  updateGroup: a label can be added or removed, kept questions keep their ids, a failure rolls everything back.
 *  - T8-4  a broken group key (the Detail / Edit route argument) never crashes: it reads as "not found".
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqEditorSaveTest {
    private val dbName = "chapter_cq_editor_save_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl

    private val newDraftKey get() = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.newDraftOwnerId("cc1"))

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

    private suspend fun putDraft(key: String, json: String = "{\"draft\":true}") =
        db.sharedDataDao().putMetadata(AppMetadataEntity(key, json, 5L))

    private suspend fun draft(key: String): String? = db.sharedDataDao().metadata(key)

    private fun newGroup(text: String = "প্রথম প্রশ্ন", draftKey: String? = null, stimulus: String = "উদ্দীপক") = QuestionGroupInput(
        topicId = "cc1",
        stimulusText = stimulus,
        subQuestions = listOf(SubQuestionInput(CqLabel.KA, text, "উত্তর"), SubQuestionInput(CqLabel.GA, "গ প্রশ্ন", "")),
        editorDraftKey = draftKey,
    )

    private suspend fun create(): SaveResult.Saved {
        val result = store.saveGroup("cc1", newGroup())
        assertTrue("create failed: $result", result is SaveResult.Saved)
        return result as SaveResult.Saved
    }

    private fun edit(
        key: String,
        stimulus: String,
        subs: List<SubQuestionInput>,
        deleted: Set<String> = emptySet(),
        draftKey: String? = null,
    ) = GroupEditInput(
        topicId = "cc1",
        groupKey = key,
        stimulusText = stimulus,
        subQuestions = subs,
        deletedQuestionIds = deleted,
        editorDraftKey = draftKey,
    )

    private fun blank(label: CqLabel) = SubQuestionInput(label, "", "")

    // ---------------------------------------------------------------- T8-2

    @Test fun aSuccessfulNewSaveDeletesTheNewEditorDraft() = runBlocking {
        putDraft(newDraftKey)
        assertNotNull(draft(newDraftKey))
        val result = store.saveGroup("cc1", newGroup(draftKey = newDraftKey))
        assertTrue("save failed: $result", result is SaveResult.Saved)
        assertNull("the draft must be gone after a real save", draft(newDraftKey))
        assertEquals(1, store.observeGroups("cc1").first().size)
    }

    @Test fun aSaveWithoutADraftKeyNeverTouchesAnotherDraft() = runBlocking {
        putDraft(newDraftKey)
        val other = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.newDraftOwnerId("some-other-chapter"))
        putDraft(other)
        assertTrue(store.saveGroup("cc1", newGroup(draftKey = null)) is SaveResult.Saved)
        assertNotNull(draft(newDraftKey))
        assertNotNull(draft(other))
    }

    @Test fun anEmptyOrInvalidSaveKeepsTheDraft() = runBlocking {
        putDraft(newDraftKey)
        // nothing typed
        val empty = store.saveGroup("cc1", QuestionGroupInput("cc1", "", listOf(SubQuestionInput(CqLabel.KA, "", "")), editorDraftKey = newDraftKey))
        assertEquals(SaveResult.Empty, empty)
        // a short answer without its question text
        val missing = store.saveGroup("cc1", QuestionGroupInput("cc1", "", listOf(SubQuestionInput(CqLabel.KA, "", "উত্তর")), editorDraftKey = newDraftKey))
        assertTrue(missing is SaveResult.MissingQuestionText)
        // a chapter that is gone
        val gone = store.saveGroup("no-such-chapter", newGroup(draftKey = newDraftKey))
        assertEquals(SaveResult.TopicMissing, gone)
        assertNotNull("the draft must survive every refused save", draft(newDraftKey))
        assertEquals(0, store.observeGroups("cc1").first().size)
    }

    @Test fun aFailureInsideTheWriteRollsBackAndKeepsTheDraft() = runBlocking {
        putDraft(newDraftKey)
        db.useWriterConnection { c ->
            c.exec(
                "CREATE TRIGGER t8_fail_insert BEFORE INSERT ON chapter_cq_questions WHEN NEW.subquestion_label = '${CqLabel.GA.letter}' " +
                    "BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
            )
        }
        val result = store.saveGroup("cc1", newGroup(draftKey = newDraftKey))
        assertTrue("expected Failed but was $result", result is SaveResult.Failed)
        assertNotNull("a failed save must keep the draft", draft(newDraftKey))
        // nothing half-saved: no stimulus, no question, no full-text row
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_stimuli"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_question_fts"))
    }

    @Test fun aSuccessfulEditDeletesItsEditDraft() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val editDraftKey = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.editDraftOwnerId(key))
        putDraft(editDraftKey)
        val result = store.updateGroup(
            "cc1",
            edit(key, "পরিবর্তিত উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "পরিবর্তিত ক", "উত্তর"), SubQuestionInput(CqLabel.GA, "গ প্রশ্ন", "")), draftKey = editDraftKey),
        )
        assertEquals(UpdateResult.Updated, result)
        assertNull(draft(editDraftKey))
        assertEquals("পরিবর্তিত উদ্দীপক", store.loadGroup("cc1", key)!!.stimulusText)
    }

    @Test fun aRefusedEditKeepsItsDraft() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val editDraftKey = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.editDraftOwnerId(key))
        putDraft(editDraftKey)
        // blanking the stimulus of a card that has one is refused
        val blankedStimulus = store.updateGroup("cc1", edit(key, "   ", listOf(SubQuestionInput(CqLabel.KA, "প্রথম প্রশ্ন", "উত্তর")), draftKey = editDraftKey))
        assertEquals(UpdateResult.BlankedStimulus, blankedStimulus)
        // blanking a stored question's text is refused
        val blankedQuestion = store.updateGroup("cc1", edit(key, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "", "উত্তর")), draftKey = editDraftKey))
        assertTrue(blankedQuestion is UpdateResult.BlankedQuestion)
        assertNotNull("the draft must survive a refused edit", draft(editDraftKey))
    }

    // ---------------------------------------------------------------- T8-3

    @Test fun updateGroupKeepsIdsOfKeptQuestionsAndCanAddALabel() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val before = store.loadGroup("cc1", key)!!
        val idByLabel = before.subQuestions.associate { it.label!! to it.id }
        assertEquals(setOf(CqLabel.KA, CqLabel.GA), idByLabel.keys)

        val result = store.updateGroup(
            "cc1",
            edit(
                key, "উদ্দীপক",
                listOf(
                    SubQuestionInput(CqLabel.KA, "প্রথম প্রশ্ন", "উত্তর"),
                    SubQuestionInput(CqLabel.KHA, "নতুন খ প্রশ্ন", "খ উত্তর"),
                    SubQuestionInput(CqLabel.GA, "গ প্রশ্ন", ""),
                    blank(CqLabel.GHA),
                ),
            ),
        )
        assertEquals(UpdateResult.Updated, result)
        val after = store.loadGroup("cc1", key)!!
        assertEquals(setOf(CqLabel.KA, CqLabel.KHA, CqLabel.GA), after.subQuestions.map { it.label }.toSet())
        assertEquals(3, after.subQuestions.size)
        assertEquals(idByLabel[CqLabel.KA], after.subQuestions.first { it.label == CqLabel.KA }.id)
        assertEquals(idByLabel[CqLabel.GA], after.subQuestions.first { it.label == CqLabel.GA }.id)
        assertEquals("নতুন খ প্রশ্ন", after.subQuestions.first { it.label == CqLabel.KHA }.text)
        assertEquals(saved.stimulusId, after.stimulusId)
        assertEquals(3L, count("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='cc1'"))
        assertEquals(3L, count("SELECT COUNT(DISTINCT fts_id) FROM chapter_cq_questions WHERE chapter_id='cc1'"))
    }

    @Test fun updateGroupCanRemoveALabelByExplicitDeletionAndKeepsTheOtherId() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val before = store.loadGroup("cc1", key)!!
        val kaId = before.subQuestions.first { it.label == CqLabel.KA }.id
        val gaId = before.subQuestions.first { it.label == CqLabel.GA }.id

        val result = store.updateGroup(
            "cc1",
            edit(key, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রথম প্রশ্ন", "উত্তর"), blank(CqLabel.GA)), deleted = setOf(gaId)),
        )
        assertEquals(UpdateResult.Updated, result)
        val after = store.loadGroup("cc1", key)!!
        assertEquals(listOf(kaId), after.subQuestions.map { it.id })
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_questions WHERE question_id='$gaId'"))
        assertEquals(0L, count("SELECT COUNT(*) FROM chapter_cq_question_fts WHERE rowid NOT IN (SELECT fts_id FROM chapter_cq_questions)"))
    }

    @Test fun updateGroupRefusesToDeleteEveryQuestionOfACardOrAnUnknownQuestion() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val ids = store.loadGroup("cc1", key)!!.subQuestions.map { it.id }.toSet()
        val all = store.updateGroup("cc1", edit(key, "উদ্দীপক", listOf(blank(CqLabel.KA), blank(CqLabel.GA)), deleted = ids))
        assertTrue("deleting every question must be refused, got $all", all is UpdateResult.Failed)
        val unknown = store.updateGroup("cc1", edit(key, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রথম প্রশ্ন", "উত্তর")), deleted = setOf("not-a-question-of-this-card")))
        assertTrue("deleting a foreign question must be refused, got $unknown", unknown is UpdateResult.Failed)
        assertEquals(ids, store.loadGroup("cc1", key)!!.subQuestions.map { it.id }.toSet())
    }

    @Test fun aFailureInsideUpdateGroupRollsEverythingBackAndKeepsTheDraft() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        val before = store.loadGroup("cc1", key)!!
        val editDraftKey = CqScopeSpec.CHAPTER.editorDraftKey(CqScopeSpec.CHAPTER.editDraftOwnerId(key))
        putDraft(editDraftKey)
        // the new "ঘ" row is rejected by the database in the middle of the transaction
        db.useWriterConnection { c ->
            c.exec(
                "CREATE TRIGGER t8_fail_update BEFORE INSERT ON chapter_cq_questions WHEN NEW.subquestion_label = '${CqLabel.GHA.letter}' " +
                    "BEGIN SELECT RAISE(ABORT, 'forced failure'); END",
            )
        }
        val result = store.updateGroup(
            "cc1",
            edit(
                key, "পরিবর্তিত উদ্দীপক",
                listOf(
                    SubQuestionInput(CqLabel.KA, "পরিবর্তিত ক", "উত্তর"),
                    SubQuestionInput(CqLabel.GA, "পরিবর্তিত গ", ""),
                    SubQuestionInput(CqLabel.GHA, "নতুন ঘ", ""),
                ),
                draftKey = editDraftKey,
            ),
        )
        assertTrue("expected Failed but was $result", result is UpdateResult.Failed)
        // nothing changed: same stimulus text, same question texts, same ids, draft still there
        val after = store.loadGroup("cc1", key)!!
        assertEquals(before.stimulusText, after.stimulusText)
        assertEquals(before.subQuestions.map { it.id to it.text }, after.subQuestions.map { it.id to it.text })
        assertNotNull(draft(editDraftKey))
        assertEquals(2L, count("SELECT COUNT(*) FROM chapter_cq_questions WHERE chapter_id='cc1'"))
    }

    // ---------------------------------------------------------------- T8-4

    @Test fun brokenGroupKeysReadAsNotFoundAndNeverCrash() = runBlocking {
        create()
        val broken = listOf("", " ", "s-", "q-", "x", "xx", "s", "q", "s- ", "z-abc", "S-abc", "s-no-such-stimulus", "q-no-such-question", "s-s-nested", "\u0000", "s-ক খ")
        for (key in broken) {
            assertNull("loadGroup('$key') must be null", store.loadGroup("cc1", key))
            val update = store.updateGroup("cc1", edit(key, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
            assertEquals("updateGroup('$key')", UpdateResult.GroupMissing, update)
            assertFalse("deleteGroup('$key')", store.deleteGroup("cc1", key))
            val copy = store.duplicateGroup("cc1", key)
            assertFalse("duplicateGroup('$key') must not save, got $copy", copy is SaveResult.Saved)
        }
        assertEquals(1, store.observeGroups("cc1").first().size)
        assertEquals(2L, count("SELECT COUNT(*) FROM chapter_cq_questions"))
    }

    @Test fun aGroupKeyOfAnotherChapterOrABlankChapterReadsAsNotFound() = runBlocking {
        val saved = create()
        val key = "s-${saved.stimulusId}"
        db.chapterCqDataDao().insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "Chapter 2", 1, 1, 1))
        assertNull(store.loadGroup("cc2", key))
        assertNull(store.loadGroup("", key))
        assertNull(store.loadGroup("no-such-chapter", key))
        assertEquals(UpdateResult.GroupMissing, store.updateGroup("cc2", edit(key, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", "")))))
        assertFalse(store.deleteGroup("cc2", key))
        assertNotNull(store.loadGroup("cc1", key))
    }

    @Test fun theGroupKeyParserAndTheDraftOwnerRuleAgree() {
        assertTrue(QuestionGroupKey.parse("s-abc") is QuestionGroupKey.Parsed.Stimulus)
        assertTrue(QuestionGroupKey.parse("q-abc") is QuestionGroupKey.Parsed.Single)
        listOf("", "s-", "q-", "abc", "x-abc", "s- ").forEach { assertNull("parse('$it')", QuestionGroupKey.parse(it)) }
        assertEquals("edit:s-abc", CqScopeSpec.CHAPTER.editDraftOwnerId("s-abc"))
        val failed = runCatching { CqScopeSpec.CHAPTER.editDraftOwnerId("broken") }.exceptionOrNull()
        assertTrue("a broken key must be refused before a draft key is built", failed is IllegalArgumentException)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }
}
