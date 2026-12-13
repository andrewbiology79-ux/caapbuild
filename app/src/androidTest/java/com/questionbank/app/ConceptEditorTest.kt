package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptDraftRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptEditorDraft
import com.questionbank.app.domain.concept.ConceptEditorDraftCodec
import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.editor.EditorMode
import com.questionbank.app.domain.repository.ConceptDraftRepository
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.ui.concept.ConceptEditorLoad
import com.questionbank.app.ui.concept.ConceptEditorViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.delay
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

/** Step C3-ক: concept-editor drafts and ViewModel on the real Room database, both scopes. */
@RunWith(AndroidJUnit4::class)
class ConceptEditorTest {
    private val dbName = "concept_editor_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var scopeJob: CoroutineScope

    private class Side(val spec: CqScopeSpec, val concepts: ConceptRepository, val drafts: ConceptDraftRepository)
    private lateinit var sides: List<Side>

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        scopeJob = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        val type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        val chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        sides = listOf(
            Side(CqScopeSpec.TYPE, type, ConceptDraftRepositoryImpl(db.sharedDataDao(), CqScopeSpec.TYPE, { type.cardExists(it) })),
            Side(CqScopeSpec.CHAPTER, chapter, ConceptDraftRepositoryImpl(db.sharedDataDao(), CqScopeSpec.CHAPTER, { chapter.cardExists(it) })),
        )
        seedConceptCards(db)
    }

    @After
    fun tearDown() {
        scopeJob.cancel()
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun vm(side: Side, key: String) = ConceptEditorViewModel(
        repository = side.concepts, drafts = side.drafts, groupKey = key, draftScope = scopeJob,
        draftDelayMs = 20L, uiScope = scopeJob,
    )

    private suspend fun waitFor(what: String, check: suspend () -> Boolean) {
        repeat(200) {
            if (check()) return
            delay(25)
        }
        throw AssertionError("Timed out: $what")
    }

    private suspend fun draftRows(): Long =
        db.useReaderConnection { it.scalarLong("SELECT COUNT(*) FROM app_metadata WHERE `key` LIKE 'draft:%:concept:%'") }

    @Test
    fun draftCodecRoundTripsAndRejectsGarbage() {
        val draft = ConceptEditorDraft(
            "s-st", "cat", EditorMode.FULL,
            listOf(
                ConceptEditorPart("a", ConceptPartKind.HEADING, "শিরোনাম", savedId = "p1"),
                ConceptEditorPart("b", ConceptPartKind.TEXT, "লেখা \$x\$"),
                ConceptEditorPart("c", ConceptPartKind.IMAGE, imageId = "img"),
            ),
            baseUpdatedAt = 7L,
        )
        assertEquals(draft, ConceptEditorDraftCodec.decode(ConceptEditorDraftCodec.encode(draft)))
        assertEquals(setOf("img"), draft.imageIds())
        val noBase = draft.copy(categoryId = null, baseUpdatedAt = null)
        assertEquals(noBase, ConceptEditorDraftCodec.decode(ConceptEditorDraftCodec.encode(noBase)))
        assertNull(ConceptEditorDraftCodec.decode(null))
        assertNull(ConceptEditorDraftCodec.decode("not json"))
        assertNull(ConceptEditorDraftCodec.decode("{\"schemaVersion\":9,\"groupKey\":\"s-st\",\"parts\":[]}"))
        assertNull(ConceptEditorDraftCodec.decode("{\"schemaVersion\":1,\"groupKey\":\"s-st\",\"parts\":[]}"))
    }

    @Test
    fun draftStoreKeepsScopesAndCardsApartAndIgnoresDeletedCards() = runBlocking {
        val (type, chapter) = sides
        type.drafts.save("s-st", "{\"x\":1}")
        assertNotNull(type.drafts.load("s-st"))
        assertNull(type.drafts.load("q-q"))
        assertNull(chapter.drafts.load("s-st"))
        // A card that does not exist never gets a draft (a late write after the card was deleted).
        type.drafts.save("s-gone", "{\"x\":1}")
        assertNull(type.drafts.load("s-gone"))
        type.drafts.discard("s-st")
        assertNull(type.drafts.load("s-st"))
        assertEquals(0L, draftRows())
    }

    @Test
    fun newConceptIsTypedDraftedAndSaved() = runBlocking {
        for (side in sides) {
            val editor = vm(side, "s-st")
            waitFor("opened") { editor.load == ConceptEditorLoad.READY }
            assertFalse(editor.hasUnsavedChanges)
            val first = editor.editor!!.parts[0].key
            editor.editText(first, "প্রথম লেখা")
            assertTrue(editor.hasUnsavedChanges)
            waitFor("draft written") { side.drafts.load("s-st") != null }

            // Typing it away again removes the draft.
            editor.editText(first, "")
            waitFor("draft removed") { side.drafts.load("s-st") == null }

            editor.editText(first, "প্রথম লেখা")
            editor.addHeading()
            val heading = editor.editor!!.parts.last().key
            editor.editText(heading, "  শিরোনাম ")
            editor.save()
            waitFor("saved") { editor.saved }
            assertTrue(editor.finished)
            val concept = side.concepts.load("s-st")!!
            assertEquals(listOf(ConceptPartKind.TEXT, ConceptPartKind.HEADING), concept.parts.map { it.kind })
            assertEquals(listOf("প্রথম লেখা", "শিরোনাম"), concept.parts.map { it.text })
            assertNull(side.drafts.load("s-st"))
            side.concepts.delete("s-st")
        }
    }

    @Test
    fun closedEditorComesBackFromItsDraftAndDiscardRemovesIt() = runBlocking {
        for (side in sides) {
            val first = vm(side, "q-q")
            waitFor("opened") { first.load == ConceptEditorLoad.READY }
            first.editText(first.editor!!.parts[0].key, "অসমাপ্ত লেখা")
            first.setMode(EditorMode.FULL)
            waitFor("draft written") { side.drafts.load("q-q")?.contains("অসমাপ্ত") == true }

            val second = vm(side, "q-q")
            waitFor("reopened") { second.load == ConceptEditorLoad.READY }
            assertTrue(second.restoredFromDraft)
            assertEquals("অসমাপ্ত লেখা", second.editor!!.parts[0].text)
            assertEquals(EditorMode.FULL, second.editor!!.mode)
            assertTrue(second.hasUnsavedChanges)

            second.discard()
            waitFor("draft gone") { side.drafts.load("q-q") == null }
            assertTrue(second.finished)
            val third = vm(side, "q-q")
            waitFor("third") { third.load == ConceptEditorLoad.READY }
            assertFalse(third.restoredFromDraft)
            assertEquals("", third.editor!!.parts[0].text)
        }
    }

    @Test
    fun editingStoredConceptKeepsItsIdsAndEmptyEditorShowsAMessage() = runBlocking {
        for (side in sides) {
            val category = (side.concepts.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
            val ok = side.concepts.save(
                "s-st",
                listOf(ConceptPart(ConceptPartKind.HEADING, "শিরোনাম"), ConceptPart(ConceptPartKind.TEXT, "পুরোনো")),
                category.id,
            )
            assertTrue(ok is ConceptSaveResult.Saved)
            val before = side.concepts.load("s-st")!!

            val editor = vm(side, "s-st")
            waitFor("opened") { editor.load == ConceptEditorLoad.READY }
            assertEquals(category.id, editor.currentCategory?.id)
            assertEquals(listOf(category.id), editor.categories.map { it.id })
            editor.editText(editor.editor!!.parts[1].key, "নতুন")
            editor.save()
            waitFor("saved") { editor.saved }
            val after = side.concepts.load("s-st")!!
            assertEquals(before.id, after.id)
            assertEquals(before.parts.map { it.id }, after.parts.map { it.id })
            assertEquals("নতুন", after.parts[1].text)
            assertEquals(category.id, after.categoryId)

            // A blank editor cannot be saved: a message, nothing is lost, the editor stays open.
            val blank = vm(side, "q-q")
            waitFor("blank opened") { blank.load == ConceptEditorLoad.READY }
            blank.save()
            waitFor("message") { blank.saveError != null }
            assertFalse(blank.finished)
            assertFalse(blank.saving)
            assertNull(side.concepts.load("q-q"))
        }
    }

    @Test
    fun archivedCategoryStaysChosenButIsNotOffered() = runBlocking {
        for (side in sides) {
            val kept = (side.concepts.addCategory("আর্কাইভ", "#1565C0") as ConceptCategoryResult.Done).category
            val other = (side.concepts.addCategory("চালু", "#2E7D32") as ConceptCategoryResult.Done).category
            side.concepts.save("s-st", listOf(ConceptPart(ConceptPartKind.TEXT, "ক")), kept.id)
            side.concepts.setCategoryArchived(kept.id, true)

            val editor = vm(side, "s-st")
            waitFor("opened") { editor.load == ConceptEditorLoad.READY }
            assertEquals(kept.id, editor.currentCategory?.id)
            assertEquals(listOf(other.id), editor.categories.map { it.id })
            assertFalse(editor.hasUnsavedChanges)
            side.concepts.delete("s-st")
        }
    }

    @Test
    fun missingCardOpensAsMissingAndLeavesNoDraft() = runBlocking {
        for (side in sides) {
            val editor = vm(side, "s-nothing")
            waitFor("missing") { editor.load == ConceptEditorLoad.CARD_MISSING }
            assertNull(editor.editor)
        }
        assertEquals(0L, draftRows())
    }
}
