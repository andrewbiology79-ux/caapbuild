package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.EditorDraftRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqDraftOwnerGuard
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** v0.2.123: a queued draft write must not recreate a draft whose owner (Chapter/card) was already deleted. NOT RUN in this delivery. */
@RunWith(AndroidJUnit4::class)
class EditorDraftOrphanGuardTest {
    private val dbName = "editor_draft_orphan_guard_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private val json = "{\"x\":1}"

    @Test
    fun write_for_deleted_owner_leaves_no_draft_row() = runBlocking {
        val repo = EditorDraftRepositoryImpl(db.sharedDataDao(), ownerExists = { _, _ -> false })
        repo.save("chapter_cq", "new:ghost-chapter", json)
        assertNull(repo.load("chapter_cq", "new:ghost-chapter"))
    }

    @Test
    fun write_for_existing_owner_is_kept() = runBlocking {
        val repo = EditorDraftRepositoryImpl(db.sharedDataDao(), ownerExists = { _, _ -> true })
        repo.save("chapter_cq", "new:live-chapter", json)
        assertEquals(json, repo.load("chapter_cq", "new:live-chapter"))
    }

    @Test
    fun default_guard_keeps_existing_behavior() = runBlocking {
        val repo = EditorDraftRepositoryImpl(db.sharedDataDao())
        repo.save("type_cq", "topic-1", json)
        assertNotNull(repo.load("type_cq", "topic-1"))
    }


    @Test
    fun scope_guard_keeps_type_cq_fail_open_behavior() = runBlocking {
        val dao = db.chapterCqDataDao()
        assertEquals(true, ChapterCqDraftOwnerGuard.ownerExistsForScope(dao, "type_cq", "any-owner-id"))
    }

    @Test
    fun scope_guard_rejects_ghost_chapter_owner() = runBlocking {
        val dao = db.chapterCqDataDao()
        assertEquals(false, ChapterCqDraftOwnerGuard.ownerExistsForScope(dao, "chapter_cq", "new:ghost-chapter"))
    }

    @Test
    fun scope_guard_keeps_live_chapter_owner() = runBlocking {
        val dao = db.chapterCqDataDao()
        dao.insertSubject(ChapterCqSubjectsEntity("owner-guard-subject", "Owner Guard Subject", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("owner-guard-chapter", "owner-guard-subject", "Owner Guard Chapter", 0, 1, 1))

        assertEquals(true, ChapterCqDraftOwnerGuard.ownerExistsForScope(dao, "chapter_cq", "new:owner-guard-chapter"))
    }

    @Test
    fun container_owner_guard_rejects_unknown_and_malformed_chapter_owners() = runBlocking {
        val dao = db.chapterCqDataDao()
        assertEquals(0, dao.chapterExists("ghost-chapter"))
        assertEquals(0, dao.questionRowExists("ghost-question"))
        assertEquals(0, dao.stimulusRowExists("ghost-stimulus"))
        listOf(
            "new:ghost-chapter",
            "legacy:new:ghost-chapter",
            "legacy:new:ghost-chapter:group:ghost-stimulus",
            "edit:q-ghost-question",
            "edit:s-ghost-stimulus",
            "edit:malformed-key",
            "legacy:edit:ghost-question",
            "unrecognized-owner",
        ).forEach { ownerId -> assertFalse("owner should be rejected: $ownerId", ChapterCqDraftOwnerGuard.ownerExists(dao, ownerId)) }
    }
}
