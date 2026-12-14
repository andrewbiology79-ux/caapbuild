package com.questionbank.app

import android.content.Context
import android.net.Uri
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptDraftRepositoryImpl
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.repository.ConceptDraftRepository
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.media.recovery.ImageReferenceResolver
import com.questionbank.app.ui.concept.ConceptEditorLoad
import com.questionbank.app.ui.concept.ConceptEditorViewModel
import kotlinx.coroutines.CompletableDeferred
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

/**
 * Step C3-গ-খ (logic part): the editor ViewModel stores a picked picture, puts it into the editor, writes it into the draft,
 * and cleans up the pictures it no longer holds. The picture import is replaced by a fake that returns ids of picture rows
 * seeded here; deleting goes to a recorder. Both scopes; no screen.
 */
@RunWith(AndroidJUnit4::class)
class ConceptEditorPictureTest {
    private val dbName = "concept_editor_picture_test.db"
    private lateinit var db: QuestionBankDatabase
    private lateinit var scopeJob: CoroutineScope
    private lateinit var resolver: ImageReferenceResolver

    private class Side(val spec: CqScopeSpec, val concepts: ConceptRepository, val drafts: ConceptDraftRepository) {
        val dropped = mutableListOf<String>()
        val imported = mutableListOf<Uri>()
        var nextIds = ArrayDeque<String>()
        var failWith: Exception? = null
        var gate: CompletableDeferred<Unit>? = null
    }

    private lateinit var sides: List<Side>

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        scopeJob = CoroutineScope(SupervisorJob() + Dispatchers.Default)
        resolver = ImageReferenceResolver(db.mediaDataDao(), db.sharedDataDao())
        val type = ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao())
        val chapter = ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao())
        sides = listOf(CqScopeSpec.TYPE to type, CqScopeSpec.CHAPTER to chapter).map { (spec, concepts) ->
            Side(spec, concepts, ConceptDraftRepositoryImpl(db.sharedDataDao(), spec, { concepts.cardExists(it) }))
        }
        seedConceptCards(db)
        runBlocking {
            db.useWriterConnection { c ->
                for (p in listOf("type_cq", "chapter_cq")) for ((id, ch) in listOf("img2" to "b", "img3" to "c")) {
                    c.exec(
                        "INSERT INTO ${p}_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
                            "VALUES('$id','media/$p/$id.jpg','','$id.jpg','image/jpeg',10,10,5,'${ch.repeat(64)}','READY',1,1)"
                    )
                }
            }
        }
    }

    @After
    fun tearDown() {
        scopeJob.cancel()
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun vm(side: Side, key: String = "s-st") = ConceptEditorViewModel(
        repository = side.concepts, drafts = side.drafts, groupKey = key, draftScope = scopeJob,
        draftDelayMs = 20L, uiScope = scopeJob,
        importImage = { picked ->
            side.imported.add(picked)
            side.gate?.await()
            side.failWith?.let { throw it }
            side.nextIds.removeFirst()
        },
        dropImage = { id -> synchronized(side.dropped) { side.dropped.add(id) } },
    )

    private suspend fun waitFor(what: String, check: suspend () -> Boolean) {
        repeat(200) {
            if (check()) return
            delay(25)
        }
        throw AssertionError("Timed out: $what")
    }

    private suspend fun ready(vm: ConceptEditorViewModel) = waitFor("editor ready") { vm.load == ConceptEditorLoad.READY }

    private suspend fun draftStored(side: Side, key: String = "s-st"): Boolean = side.drafts.load(key) != null

    private val uri: Uri = Uri.parse("content://test/picture")

    @Test
    fun aPickedPictureBecomesABoxAndIsKeptInTheDraft() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("box added") { vm.editor?.imageIds() == setOf("img") }
            waitFor("not importing") { !vm.importing }
            assertNull(side.spec.scopeId, vm.imageError)
            assertEquals(side.spec.scopeId, ConceptPartKind.IMAGE, vm.editor!!.parts.last().kind)
            waitFor("draft written") { draftStored(side) }
            assertEquals(side.spec.scopeId, 1, resolver.referenceCount("img", side.spec.imageScope))
            assertTrue(side.spec.scopeId, side.dropped.isEmpty())
        }
    }

    @Test
    fun aFailedImportShowsAMessageAndChangesNothing() = runBlocking {
        for (side in sides) {
            side.failWith = IllegalStateException("ফাইলটি সমর্থিত ছবি নয়")
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("error shown") { vm.imageError != null }
            assertEquals(side.spec.scopeId, "ছবি যোগ করা যায়নি: ফাইলটি সমর্থিত ছবি নয়", vm.imageError)
            assertFalse(side.spec.scopeId, vm.importing)
            assertTrue(side.spec.scopeId, vm.editor!!.imageIds().isEmpty())
            assertFalse(side.spec.scopeId, vm.hasUnsavedChanges)
            vm.addText() // the next change clears the message
            assertNull(side.spec.scopeId, vm.imageError)
        }
    }

    @Test
    fun onlyOnePictureIsStoredAtATime() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img", "img2"))
            side.gate = CompletableDeferred()
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("importing") { vm.importing }
            vm.addPicture(uri) // ignored: one is still being stored
            side.gate!!.complete(Unit)
            waitFor("done") { !vm.importing && vm.editor?.imageIds()?.isNotEmpty() == true }
            assertEquals(side.spec.scopeId, 1, side.imported.size)
            assertEquals(side.spec.scopeId, setOf("img"), vm.editor!!.imageIds())
        }
    }

    @Test
    fun replacingAPictureKeepsTheBoxAndDropsTheOldSessionPicture() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img", "img2"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("first picture") { vm.editor?.imageIds() == setOf("img") }
            waitFor("idle") { !vm.importing }
            val key = vm.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key
            vm.replacePicture(key, uri)
            waitFor("second picture") { vm.editor?.imageIds() == setOf("img2") }
            assertEquals(side.spec.scopeId, key, vm.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key)
            waitFor("old picture dropped") { synchronized(side.dropped) { "img" in side.dropped } }
            assertFalse(side.spec.scopeId, "img2" in side.dropped)
        }
    }

    @Test
    fun removingAPictureBoxDropsThePictureOfThisSession() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("picture box") { vm.editor?.imageIds() == setOf("img") }
            waitFor("idle") { !vm.importing }
            vm.remove(vm.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key)
            waitFor("dropped") { synchronized(side.dropped) { "img" in side.dropped } }
        }
    }

    @Test
    fun discardingDropsEveryPictureOfTheSession() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("picture box") { vm.editor?.imageIds() == setOf("img") }
            waitFor("idle") { !vm.importing }
            vm.discard()
            waitFor("dropped") { synchronized(side.dropped) { "img" in side.dropped } }
            waitFor("draft gone") { !draftStored(side) }
        }
    }

    @Test
    fun savingKeepsTheUsedPictureAndDropsTheReplacedOne() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img", "img2"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("first picture") { vm.editor?.imageIds() == setOf("img") }
            waitFor("idle") { !vm.importing }
            val key = vm.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key
            vm.replacePicture(key, uri)
            waitFor("second picture") { vm.editor?.imageIds() == setOf("img2") }
            waitFor("idle again") { !vm.importing }
            vm.save()
            waitFor("saved") { vm.saved }
            waitFor("draft gone") { !draftStored(side) }
            val stored = side.concepts.load("s-st")
            assertNotNull(side.spec.scopeId, stored)
            assertEquals(side.spec.scopeId, listOf("img2"), stored!!.parts.mapNotNull { it.imageId })
            assertFalse(side.spec.scopeId, "img2" in side.dropped)
            assertEquals(side.spec.scopeId, 1, resolver.referenceCount("img2", side.spec.imageScope))
        }
    }

    @Test
    fun withoutAnImporterPicturesCannotBeAdded() = runBlocking {
        for (side in sides) {
            val plain = ConceptEditorViewModel(side.concepts, side.drafts, "s-st", scopeJob, draftDelayMs = 20L, uiScope = scopeJob)
            ready(plain)
            plain.addPicture(uri)
            delay(100)
            assertFalse(side.spec.scopeId, plain.importing)
            assertTrue(side.spec.scopeId, plain.editor!!.imageIds().isEmpty())
        }
    }

    @Test
    fun anEditedCopyTakesTheBoxAndTheCopyBeforeItGoes() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img"))
            val vm = vm(side)
            ready(vm)
            vm.addPicture(uri)
            waitFor("first picture") { vm.editor?.imageIds() == setOf("img") && !vm.importing }
            val key = vm.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key
            vm.usePictureEdit(key, "img2")
            waitFor("edited copy") { vm.editor?.imageIds() == setOf("img2") }
            waitFor("old one dropped") { synchronized(side.dropped) { "img" in side.dropped } }
        }
    }

    @Test
    fun aStoredPictureRemovedAndSavedIsHandedToTheCleanup() = runBlocking {
        for (side in sides) {
            side.nextIds = ArrayDeque(listOf("img3"))
            val first = vm(side)
            ready(first)
            first.addPicture(uri)
            waitFor("added") { first.editor?.imageIds() == setOf("img3") && !first.importing }
            first.save()
            waitFor("saved") { first.saved }

            val second = vm(side)
            ready(second)
            second.remove(second.editor!!.parts.last { it.kind == ConceptPartKind.IMAGE }.key)
            second.addText()
            second.editText(second.editor!!.parts.last().key, "লেখা")
            assertFalse(side.spec.scopeId, synchronized(side.dropped) { "img3" in side.dropped })
            second.save()
            waitFor("dropped after save") { synchronized(side.dropped) { "img3" in side.dropped } }
        }
    }
}
