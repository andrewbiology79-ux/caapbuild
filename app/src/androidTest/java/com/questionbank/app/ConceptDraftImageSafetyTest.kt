package com.questionbank.app

import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptDraftRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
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
import com.questionbank.app.media.recovery.ImageReferenceResolver
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step C3-গ-ক: a picture that only an unsaved concept draft holds must count as used (so it is never deleted under
 * the person's hands), a picture a draft lets go of is handed back for cleanup, and a Type CQ card delete removes the
 * card's concept draft. Both scopes, real Room database. No screen is involved.
 */
@RunWith(AndroidJUnit4::class)
class ConceptDraftImageSafetyTest {
    private val dbName = "concept_draft_image_safety_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var resolver: ImageReferenceResolver

    private class Side(val spec: CqScopeSpec, val concepts: ConceptRepository, val drafts: ConceptDraftRepository) {
        val released = mutableListOf<Set<String>>()
        val prefix get() = spec.draftOwnerType
    }

    private lateinit var sides: List<Side>

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        resolver = ImageReferenceResolver(db.mediaDataDao(), db.sharedDataDao())
        val type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        val chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        sides = listOf(CqScopeSpec.TYPE to type, CqScopeSpec.CHAPTER to chapter).map { (spec, concepts) ->
            lateinit var side: Side
            val drafts = ConceptDraftRepositoryImpl(
                dao = db.sharedDataDao(), scope = spec, cardExists = { concepts.cardExists(it) },
                releaseDraftImages = { ids -> side.released.add(ids) },
            )
            side = Side(spec, concepts, drafts)
            side
        }
        seedConceptCards(db)
        // A second picture row per scope, for the "replace the picture" test.
        runBlocking {
            db.useWriterConnection { c ->
                for (p in listOf("type_cq", "chapter_cq")) {
                    c.exec(
                        "INSERT INTO ${p}_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
                            "VALUES('img2','media/$p/img2.jpg','','img2.jpg','image/jpeg',10,10,5,'${"b".repeat(64)}','READY',1,1)"
                    )
                }
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun count(sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun draftJson(groupKey: String, vararg imageIds: String): String = ConceptEditorDraftCodec.encode(
        ConceptEditorDraft(
            groupKey = groupKey, categoryId = null, mode = EditorMode.MINIMUM,
            parts = imageIds.mapIndexed { i, id -> ConceptEditorPart(key = "k$i", kind = ConceptPartKind.IMAGE, imageId = id) },
            baseUpdatedAt = null,
        ),
    )

    private fun imageRows(side: Side): Long = count("SELECT COUNT(*) FROM ${side.prefix}_images")

    @Test
    fun aPictureHeldOnlyByADraftCountsAsUsedAndIsNotDeleted() = runBlocking {
        for (side in sides) {
            side.drafts.save("s-st", draftJson("s-st", "img"))
            assertEquals(side.prefix, 1, resolver.referenceCount("img", side.spec.imageScope))
            assertFalse(side.prefix, resolver.deleteIfUnreferenced("img", side.spec.imageScope))
            assertEquals(side.prefix, 2L, imageRows(side)) // img and img2 both still there
            // The other scope has its own picture row with the same id and must not be counted.
            val other = sides.first { it !== side }
            assertEquals(other.prefix, 0, resolver.referenceCount("img", other.spec.imageScope))
            side.drafts.discard("s-st")
        }
    }

    @Test
    fun afterTheDraftIsDiscardedThePictureIsHandedBackAndCanBeDeleted() = runBlocking {
        for (side in sides) {
            side.drafts.save("s-st", draftJson("s-st", "img"))
            side.drafts.discard("s-st")
            assertEquals(side.prefix, listOf(setOf("img")), side.released)
            assertEquals(side.prefix, 0, resolver.referenceCount("img", side.spec.imageScope))
            assertTrue(side.prefix, resolver.deleteIfUnreferenced("img", side.spec.imageScope))
            assertEquals(side.prefix, 1L, imageRows(side)) // only img2 is left
        }
    }

    @Test
    fun aSavedConceptAndADraftOfTheSamePictureCountTwice() = runBlocking {
        for (side in sides) {
            val saved = side.concepts.save("s-st", listOf(ConceptPart(ConceptPartKind.IMAGE, imageId = "img")), null)
            assertTrue(side.prefix, saved is ConceptSaveResult.Saved)
            assertEquals(side.prefix, 1, resolver.referenceCount("img", side.spec.imageScope))
            side.drafts.save("s-st", draftJson("s-st", "img"))
            assertEquals(side.prefix, 2, resolver.referenceCount("img", side.spec.imageScope))
            side.drafts.discard("s-st")
            assertEquals(side.prefix, 1, resolver.referenceCount("img", side.spec.imageScope))
            assertFalse(side.prefix, resolver.deleteIfUnreferenced("img", side.spec.imageScope))
        }
    }

    @Test
    fun replacingThePictureInADraftHandsBackOnlyTheOldOne() = runBlocking {
        for (side in sides) {
            side.drafts.save("s-st", draftJson("s-st", "img"))
            assertTrue(side.prefix, side.released.isEmpty())
            side.drafts.save("s-st", draftJson("s-st", "img2"))
            assertEquals(side.prefix, listOf(setOf("img")), side.released)
            assertEquals(side.prefix, 0, resolver.referenceCount("img", side.spec.imageScope))
            assertEquals(side.prefix, 1, resolver.referenceCount("img2", side.spec.imageScope))
        }
    }

    @Test
    fun aDraftForACardThatIsGoneIsDroppedAndItsPicturesAreHandedBack() = runBlocking {
        for (side in sides) {
            side.drafts.save("s-gone", draftJson("s-gone", "img"))
            assertEquals(side.prefix, 0L, count("SELECT COUNT(*) FROM app_metadata WHERE key = '${side.spec.conceptDraftKey("s-gone")}'"))
            assertEquals(side.prefix, listOf(setOf("img")), side.released)
            assertEquals(side.prefix, 0, resolver.referenceCount("img", side.spec.imageScope))
        }
    }

    @Test
    fun anUnreadableDraftHoldsNoPicture() = runBlocking {
        for (side in sides) {
            db.useWriterConnection {
                it.exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES(?, '{}', 1)", side.spec.conceptDraftKey("s-st"))
            }
            assertEquals(side.prefix, 0, resolver.referenceCount("img", side.spec.imageScope))
        }
    }

    private fun putDrafts() = runBlocking {
        db.useWriterConnection { c ->
            for (p in listOf("type_cq", "chapter_cq")) for (key in listOf("s-st", "q-q")) {
                c.exec("INSERT INTO app_metadata(key, value_json, updated_at) VALUES('draft:$p:concept:$key', '{}', 1)")
            }
        }
    }

    private fun draftCount(p: String): Long = count("SELECT COUNT(*) FROM app_metadata WHERE key LIKE 'draft:$p:concept:%'")

    @Test
    fun deletingOneTypeCardRemovesOnlyItsConceptDraft() = runBlocking {
        putDrafts()
        assertTrue(db.typeCqQuestionDao().deleteGroup("t", "st", listOf("child")))
        assertEquals(0L, count("SELECT COUNT(*) FROM app_metadata WHERE key = 'draft:type_cq:concept:s-st'"))
        assertEquals(1L, count("SELECT COUNT(*) FROM app_metadata WHERE key = 'draft:type_cq:concept:q-q'"))
        assertEquals(2L, draftCount("chapter_cq"))
        assertTrue(db.typeCqQuestionDao().deleteGroup("t", null, listOf("q")))
        assertEquals(0L, draftCount("type_cq"))
        assertEquals(2L, draftCount("chapter_cq"))
    }

    @Test
    fun deletingSeveralTypeCardsRemovesTheirConceptDrafts() = runBlocking {
        putDrafts()
        assertTrue(db.typeCqQuestionDao().deleteQuestionGroups("t", listOf("child", "q")))
        assertEquals(0L, draftCount("type_cq"))
        assertEquals(2L, draftCount("chapter_cq"))
    }

    @Test
    fun aFailedTypeCardDeleteKeepsTheConceptDraft() = runBlocking {
        putDrafts()
        // Wrong topic: the delete refuses and nothing is touched.
        assertFalse(db.typeCqQuestionDao().deleteGroup("other-topic", "st", listOf("child")))
        assertEquals(2L, draftCount("type_cq"))
    }
}
