package com.questionbank.app

import android.content.Context
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.useReaderConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.backup.BackupInspector
import com.questionbank.app.data.backup.DatabaseSnapshot
import com.questionbank.app.data.backup.RestoreSwap
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import java.io.File
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Step C1-গ: concepts, their parts (with pictures) and concept categories (archived ones too) survive
 * backup -> restore in both scopes, on the real Room database with the production configuration. Plan T6: the same for the
 * topic's ("t-t") and the chapter's ("c-c") own concept, which live in their own tables.
 */
@RunWith(AndroidJUnit4::class)
class BackupRestoreConceptTest {
    private val sourceName = "backup_concept_source_test.db"
    private val liveName = "backup_concept_live_test.db"
    private lateinit var context: Context
    private lateinit var source: QuestionBankDatabase
    private val opened = mutableListOf<QuestionBankDatabase>()
    private val tempFiles = mutableListOf<File>()

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext()
        cleanDbFiles(liveName)
        source = TestDb.open(context, sourceName)
        opened += source
        seedConceptCards(source)
    }

    @After
    fun tearDown() {
        opened.forEach { runCatching { it.close() } }
        listOf(sourceName, liveName).forEach { cleanDbFiles(it) }
        tempFiles.forEach { f -> f.delete(); BackupInspector.deleteSidecars(f) }
    }

    private fun cleanDbFiles(name: String) {
        context.deleteDatabase(name)
        val f = context.getDatabasePath(name)
        listOf("", RestoreSwap.PENDING_SUFFIX, RestoreSwap.REPLACED_SUFFIX).forEach { suffix ->
            listOf("", "-wal", "-shm").forEach { side -> File(f.path + suffix + side).delete() }
        }
    }

    private fun openKeeping(name: String): QuestionBankDatabase =
        Room.databaseBuilder(context, QuestionBankDatabase::class.java, name)
            .setDriver(BundledSQLiteDriver())
            .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
            .addCallback(QuestionBankDatabase.CANONICAL_OBJECTS_CALLBACK)
            .build()
            .also { opened += it }

    private fun count(db: QuestionBankDatabase, sql: String): Long = runBlocking { db.useReaderConnection { it.scalarLong(sql) } }

    private fun repos(db: QuestionBankDatabase): List<Pair<String, ConceptRepository>> = listOf(
        "type_cq" to ConceptRepositoryImpl.typeCq(db.typeCqConceptDao(), db.mediaDataDao()),
        "chapter_cq" to ConceptRepositoryImpl.chapterCq(db.chapterCqConceptDao(), db.mediaDataDao()),
    )

    private fun containerKey(prefix: String) = if (prefix == "type_cq") "t-t" else "c-c"

    @Test
    fun conceptsPartsPicturesAndCategoriesSurviveBackupAndRestore() = runBlocking {
        val colors = mutableMapOf<String, String>()
        for ((prefix, repo) in repos(source)) {
            val hard = (repo.addCategory("কঠিন", "#C62828") as ConceptCategoryResult.Done).category
            val easy = (repo.addCategory("সহজ", "#2E7D32") as ConceptCategoryResult.Done).category
            colors[prefix] = hard.color
            // The first concept uses a category that is archived afterwards: the colour must survive.
            val first = repo.save(
                "s-st",
                listOf(
                    ConceptPart(ConceptPartKind.HEADING, "সূত্র"),
                    ConceptPart(ConceptPartKind.TEXT, "\$x^2 + y^2\$ এর মান"),
                    ConceptPart(ConceptPartKind.IMAGE, imageId = "img"),
                ),
                hard.id,
            )
            assertTrue("$prefix: $first", first is ConceptSaveResult.Saved)
            val second = repo.save("q-q", listOf(ConceptPart(ConceptPartKind.TEXT, "একক প্রশ্নের কনসেপ্ট")), easy.id)
            assertTrue("$prefix: $second", second is ConceptSaveResult.Saved)
            val own = repo.save(
                containerKey(prefix),
                listOf(ConceptPart(ConceptPartKind.TEXT, "নিজস্ব কনসেপ্ট"), ConceptPart(ConceptPartKind.IMAGE, imageId = "img")),
                hard.id,
            )
            assertTrue("$prefix: $own", own is ConceptSaveResult.Saved)
            assertTrue(repo.setCategoryArchived(hard.id, true))
        }
        val expectedParts = listOf("type_cq", "chapter_cq").associateWith { count(source, "SELECT COUNT(*) FROM ${it}_concept_parts") }
        assertEquals(mapOf("type_cq" to 4L, "chapter_cq" to 4L), expectedParts)

        // 1) snapshot of the live database passes inspection
        val snapshot = File(context.cacheDir, "backup_concept_snapshot.db").also { tempFiles += it }
        DatabaseSnapshot.create(source, snapshot)
        val check = BackupInspector.inspect(snapshot, expectedHash = DatabaseSnapshot.liveIdentityHash(source))
        assertTrue("inspection failed: ${check.problem}", check.ok)

        // 2) restore into a different database file, as the app does (swap while the live database is closed)
        var live = openKeeping(liveName)
        live.close()
        val liveFile = context.getDatabasePath(liveName)
        snapshot.copyTo(RestoreSwap.pendingFile(liveFile), overwrite = true)
        assertEquals(RestoreSwap.Outcome.Applied, RestoreSwap.applyIfPending(liveFile) { BackupInspector.inspect(it) })
        live = openKeeping(liveName)

        // 3) everything is back
        for ((prefix, repo) in repos(live)) {
            assertEquals("$prefix concepts", 2L, count(live, "SELECT COUNT(*) FROM ${prefix}_concepts"))
            assertEquals("$prefix parts", 4L, count(live, "SELECT COUNT(*) FROM ${prefix}_concept_parts"))
            assertEquals("$prefix categories", 2L, count(live, "SELECT COUNT(*) FROM ${prefix}_concept_categories"))

            val concept = repo.load("s-st")
            assertNotNull("$prefix: concept lost", concept)
            concept!!
            assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT, ConceptPartKind.IMAGE), concept.parts.map { it.kind })
            assertEquals(listOf<String?>("সূত্র", "\$x^2 + y^2\$ এর মান", null), concept.parts.map { it.text })
            assertEquals("img", concept.parts.last().imageId)
            // the picture row it points at came back too (the part would not exist without it: RESTRICT foreign key)
            assertEquals(1L, count(live, "SELECT COUNT(*) FROM ${prefix}_images WHERE image_id = 'img'"))

            // the archived category is not offered any more, but is still there and still colours the card badge
            assertEquals(listOf("সহজ"), repo.activeCategories().map { it.name })
            val all = repo.allCategories()
            assertEquals(setOf("কঠিন", "সহজ"), all.map { it.name }.toSet())
            val hard = all.first { it.name == "কঠিন" }
            assertTrue(hard.archived)
            assertEquals(colors[prefix], hard.color)
            assertEquals(hard.id, concept.categoryId)

            val container = if (prefix == "type_cq") "t" else "c"
            val own = repo.load(containerKey(prefix))
            assertNotNull("$prefix: topic / chapter concept lost", own)
            assertEquals(listOf(ConceptPartKind.TEXT, ConceptPartKind.IMAGE), own!!.parts.map { it.kind })
            assertEquals(listOf<String?>("নিজস্ব কনসেপ্ট", null), own.parts.map { it.text })
            assertEquals("img", own.parts.last().imageId)
            assertEquals(hard.id, own.categoryId)
            assertEquals(hard.color, repo.observeContainerBadge(container).first()!!.color)
            val badges = repo.observeBadges(container).first()
            assertEquals(setOf("s-st", "q-q"), badges.keys)
            assertEquals(hard.color, badges.getValue("s-st").color)
        }
        assertEquals("ok", live.useReaderConnection { it.scalarText("PRAGMA integrity_check") })
        assertEquals(0L, count(live, "SELECT COUNT(*) FROM pragma_foreign_key_check"))
    }

    @Test
    fun aBackupWithNoConceptsStillRestoresToEmptyConceptTables() = runBlocking {
        val snapshot = File(context.cacheDir, "backup_concept_empty_snapshot.db").also { tempFiles += it }
        DatabaseSnapshot.create(source, snapshot)
        var live = openKeeping(liveName)
        live.close()
        val liveFile = context.getDatabasePath(liveName)
        snapshot.copyTo(RestoreSwap.pendingFile(liveFile), overwrite = true)
        assertEquals(RestoreSwap.Outcome.Applied, RestoreSwap.applyIfPending(liveFile) { BackupInspector.inspect(it) })
        live = openKeeping(liveName)
        for (prefix in listOf("type_cq", "chapter_cq")) {
            assertEquals(0L, count(live, "SELECT COUNT(*) FROM ${prefix}_concepts"))
            assertEquals(0L, count(live, "SELECT COUNT(*) FROM ${prefix}_concept_parts"))
            assertEquals(0L, count(live, "SELECT COUNT(*) FROM ${prefix}_concept_categories"))
            val own = if (prefix == "type_cq") "type_cq_topic" else "chapter_cq_chapter"
            assertEquals(0L, count(live, "SELECT COUNT(*) FROM ${own}_concepts"))
            assertEquals(0L, count(live, "SELECT COUNT(*) FROM ${own}_concept_parts"))
        }
    }
}
