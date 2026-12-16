package com.questionbank.app

import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.CqMultiImportFolder
import com.questionbank.app.domain.cqimport.CqMultiImportPreview
import com.questionbank.app.domain.cqimport.CqMultiImportSaver
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiChoices
import com.questionbank.app.domain.cqimport.MultiCreateResult
import com.questionbank.app.domain.cqimport.MultiImportNames
import com.questionbank.app.domain.cqimport.MultiLoadResult
import com.questionbank.app.domain.cqimport.MultiQuestionKey
import com.questionbank.app.domain.cqimport.MultiSaveSection
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.domain.cqimport.MultiTopicRead
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.ui.question.createNote
import com.questionbank.app.ui.question.multiResultLine
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File

/**
 * Edge cases of the multi-topic import that the first two test classes do not reach (0.2.107): the limits of the folder names, odd folder
 * contents, an empty chapter, the board rows after removing / editing, the progress numbers when a topic has nothing to add, and the exact words
 * of the folder note. Pure JVM; the expected values of the name rules were also checked by a line-by-line Java copy of the functions.
 */
class CqMultiImportEdgeCasesTest {
    @get:Rule val tmp = TemporaryFolder()

    private val catalog = listOf(BoardItem("DHA", "ঢাকা", isCustom = false, isArchived = false))

    private val good = """{"version":1,"questions":[{"id":"q1","stimulus":{"text":"u"},"ga":{"text":"a"}}]}"""

    private fun topic(id: String, name: String) = MultiTopic(id, name)

    private fun chapter(vararg topics: MultiTopic) = MultiChapter("অধ্যায় ১", topics.toList())

    private fun done(r: MultiLoadResult): MultiLoadResult.Done {
        assertTrue("expected Done but got $r", r is MultiLoadResult.Done)
        return r as MultiLoadResult.Done
    }

    private fun doc(json: String) = (CqImportParser.parse(json) as ImportParseResult.Success).document

    private fun q(id: String, text: String = "প্রশ্ন $id", board: String? = null, picture: String? = null): String {
        val boards = if (board == null) "" else ""","boards":[{"board":"$board","years":[2022]}]"""
        val images = if (picture == null) "" else ""","images":[{"file":"$picture","placement":"TOP"}]"""
        return """{"id":"$id","stimulus":{"text":"উদ্দীপক $id"$images},"ga":{"text":"$text"$boards}}"""
    }

    private fun file(vararg questions: String) = """{"version":1,"questions":[${questions.joinToString(",")}]}"""

    private fun loaded(id: String, name: String, json: String, images: Map<String, File> = emptyMap()) =
        MultiTopicRead.Loaded(
            MultiTopic(id, name), File("/x/$name"), "$id.json",
            FolderImageMatcher.check(doc(json), images.values.map { it.name }).document, images,
        )

    private fun sectionsOf(reads: List<MultiTopicRead.Loaded>, choices: MultiChoices = MultiChoices()) =
        CqMultiImportPreview.sections(reads, catalog, emptyMap(), choices, emptyMap())

    // ------------------------------------------------------------------ name limits

    @Test fun aNameOfExactlyTheLimitIsKeptAndOneCharacterMoreIsCut() {
        assertEquals(MultiImportNames.MAX_NAME_LENGTH, MultiImportNames.safeName("ক".repeat(MultiImportNames.MAX_NAME_LENGTH)).length)
        assertEquals(MultiImportNames.MAX_NAME_LENGTH, MultiImportNames.safeName("ক".repeat(MultiImportNames.MAX_NAME_LENGTH + 1)).length)
    }

    @Test fun cuttingAndThenTrimmingNeverLeavesATrailingSpaceOrDot() {
        // 79 letters, then a space (the 80th character), then one more letter: the cut ends on the space.
        assertEquals("a".repeat(79), MultiImportNames.safeName("a".repeat(79) + " b"))
        // the same with a dot
        assertEquals("a".repeat(79), MultiImportNames.safeName("a".repeat(79) + ".b"))
    }

    @Test fun aCutNeverSplitsAnEmojiInHalf() {
        val name = "x".repeat(79) + "\uD83D\uDE00" + "y"
        val cleaned = MultiImportNames.safeName(name)
        assertEquals("x".repeat(79), cleaned)
        assertFalse(cleaned.any { it.isSurrogate() })
    }

    @Test fun aNameOfOnlyIllegalCharactersIsNotBlank() {
        assertEquals("___", MultiImportNames.safeName("///"))
    }

    @Test fun aNameOfOnlyDotsAndSpacesBecomesAnUnderscore() {
        assertEquals("_", MultiImportNames.safeName(". . ."))
    }

    @Test fun outerSpacesAreRemovedButInnerSpacesStay() {
        assertEquals("a", MultiImportNames.safeName(" a "))
        assertEquals("গতি  ও", MultiImportNames.safeName("গতি  ও"))
        assertEquals("x", MultiImportNames.safeName(" .x"))
        assertEquals("name", MultiImportNames.safeName("name ."))
    }

    @Test fun theYaWithNuktaIsOneNameInEitherForm() {
        assertEquals("\u09AF\u09BC", MultiImportNames.safeName("\u09DF"))
    }

    @Test fun keyIgnoresLetterCaseAndUnicodeForm() {
        assertEquals(MultiImportNames.key("Force"), MultiImportNames.key("FORCE"))
        assertEquals(MultiImportNames.key("A\u0308"), MultiImportNames.key("\u00C4"))
    }

    @Test fun twoNamesThatBecomeTheSameAfterCleaningGetDifferentFolders() {
        val names = MultiImportNames.folderNames(listOf(topic("1", "a/b"), topic("2", "a:b")))
        assertEquals(listOf("a_b", "a_b (2)"), names)
    }

    @Test fun aSuffixThatIsTakenTooGetsAnotherSuffix() {
        val names = MultiImportNames.folderNames(listOf(topic("1", "A"), topic("2", "A (2)"), topic("3", "A (2)")))
        assertEquals(listOf("A", "A (2)", "A (2) (2)"), names)
    }

    @Test fun noTopicsGiveNoFolderNames() {
        assertTrue(MultiImportNames.folderNames(emptyList()).isEmpty())
    }

    @Test fun aChapterNameWithASlashStaysOneFolderLevel() {
        val base = File(tmp.root, "Create QA")
        val folder = CqMultiImportFolder.chapterFolder("অধ্যায়/১", base)
        assertEquals("অধ্যায়_১", folder.name)
        assertEquals(CqMultiImportFolder.rootFolder(base), folder.parentFile)
    }

    // ------------------------------------------------------------------ folders

    @Test fun createFoldersForAChapterWithoutTopicsMakesNothing() {
        val base = File(tmp.root, "Create QA")
        val r = CqMultiImportFolder.createFolders(MultiChapter("অধ্যায় ১", emptyList()), base)
        assertEquals(0, r.created)
        assertEquals(0, r.alreadyThere)
        assertTrue(r.ok)
        assertFalse(File(base, "Multi Create").exists())
    }

    @Test fun twoTopicsWithTheSameNameReadTheirOwnFolders() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"), topic("t2", "গতি"))
        val made = CqMultiImportFolder.createFolders(c, base)
        assertEquals(2, made.created)
        assertTrue(File(base, "Multi Create/অধ্যায় ১/গতি").isDirectory)
        assertTrue(File(base, "Multi Create/অধ্যায় ১/গতি (2)").isDirectory)
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText(good)
        File(base, "Multi Create/অধ্যায় ১/গতি (2)/b.json").writeText(good)
        val loaded = done(CqMultiImportFolder.load(c, base)).topics.filterIsInstance<MultiTopicRead.Loaded>()
        assertEquals(listOf("t1", "t2"), loaded.map { it.topic.id })
        assertEquals(listOf("a.json", "b.json"), loaded.map { it.jsonName })
    }

    @Test fun aTopicNameWithASlashIsMadeAndReadAsOneFolder() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "বল/ভর"))
        assertEquals(1, CqMultiImportFolder.createFolders(c, base).created)
        assertTrue(File(base, "Multi Create/অধ্যায় ১/বল_ভর").isDirectory)
        File(base, "Multi Create/অধ্যায় ১/বল_ভর/a.json").writeText(good)
        assertTrue(done(CqMultiImportFolder.load(c, base)).topics.single() is MultiTopicRead.Loaded)
    }

    @Test fun aChapterPathThatIsAFileIsAProblem() {
        val base = File(tmp.root, "Create QA")
        File(base, "Multi Create").mkdirs()
        File(base, "Multi Create/অধ্যায় ১").writeText("a file where the chapter folder should be")
        val r = CqMultiImportFolder.load(chapter(topic("t1", "গতি")), base)
        assertTrue(r is MultiLoadResult.Problem)
        assertTrue((r as MultiLoadResult.Problem).message.contains("ফোল্ডার নয়"))
    }

    @Test fun aTopicPathThatIsAFileIsSkippedAndTheNextTopicIsStillRead() {
        val base = File(tmp.root, "Create QA")
        val chapterDir = File(base, "Multi Create/অধ্যায় ১").also { it.mkdirs() }
        File(chapterDir, "গতি").writeText("a file where the topic folder should be")
        File(chapterDir, "বল").mkdirs()
        File(chapterDir, "বল/b.json").writeText(good)
        val d = done(CqMultiImportFolder.load(chapter(topic("t1", "গতি"), topic("t2", "বল")), base))
        val first = d.topics[0] as MultiTopicRead.Skipped
        assertTrue(first.reason.contains("ফোল্ডার নয়"))
        assertTrue(d.topics[1] is MultiTopicRead.Loaded)
        assertTrue("a plain file is not a folder of an unknown topic", d.unknownFolders.isEmpty())
    }

    @Test fun aStrayFileInsideTheChapterFolderIsNotAnUnknownFolder() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/notes.txt").writeText("hello")
        File(base, "Multi Create/অধ্যায় ১/গতি/a.json").writeText(good)
        assertTrue(done(CqMultiImportFolder.load(c, base)).unknownFolders.isEmpty())
    }

    @Test fun unknownFoldersAreListedInAlphabeticalOrder() {
        val base = File(tmp.root, "Create QA")
        val c = chapter(topic("t1", "গতি"))
        CqMultiImportFolder.createFolders(c, base)
        File(base, "Multi Create/অধ্যায় ১/b").mkdirs()
        File(base, "Multi Create/অধ্যায় ১/a").mkdirs()
        assertEquals(listOf("a", "b"), done(CqMultiImportFolder.load(c, base)).unknownFolders)
    }

    // ------------------------------------------------------------------ preview

    @Test fun noTopicsGiveAnEmptyPreview() {
        val s = sectionsOf(emptyList())
        assertTrue(s.isEmpty())
        val totals = CqMultiImportPreview.totals(s)
        assertEquals(0, totals.total)
        assertEquals(0, totals.blocked)
        assertEquals(0, totals.warned)
        assertEquals(0, CqMultiImportPreview.addable(s))
        assertTrue(CqMultiImportPreview.newBoards(emptyList(), catalog, MultiChoices()).isEmpty())
    }

    @Test fun anEditForAQuestionThatIsNotInTheFileIsIgnored() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"))))
        val draft = sectionsOf(reads)[0].items.single().draft.draft
        val s = sectionsOf(reads, MultiChoices(edits = mapOf(MultiQuestionKey("t1", 99) to draft)))
        assertEquals(1, s[0].items.size)
        assertFalse(s[0].items.single().edited)
    }

    @Test fun removingOneOfTwoQuestionsWithTheSameNewBoardLowersTheCountOnly() {
        val reads = listOf(loaded("t1", "গতি", file(q("a", board = "নতুন কলেজ"), q("b", board = "নতুন কলেজ"))))
        val before = CqMultiImportPreview.newBoards(reads, catalog, MultiChoices())
        assertEquals(1, before.size)
        assertEquals(2, before.single().questionCount)
        val after = CqMultiImportPreview.newBoards(reads, catalog, MultiChoices(removed = setOf(MultiQuestionKey("t1", 1))))
        assertEquals(1, after.size)
        assertEquals(1, after.single().questionCount)
    }

    @Test fun anEditedQuestionStillAsksForABoardDecisionButAnAddedOneDoesNot() {
        val reads = listOf(loaded("t1", "গতি", file(q("a", board = "নতুন কলেজ"))))
        val draft = sectionsOf(reads)[0].items.single().draft.draft
        val key = MultiQuestionKey("t1", 1)
        assertEquals(1, CqMultiImportPreview.newBoards(reads, catalog, MultiChoices(edits = mapOf(key to draft))).size)
        assertTrue(CqMultiImportPreview.newBoards(reads, catalog, MultiChoices(added = setOf(key))).isEmpty())
    }

    // ------------------------------------------------------------------ saving: progress and sentences

    private fun saver() = CqMultiImportSaver(
        catalogCodes = { setOf("DHA") },
        importImage = { topicId, key -> "img_${topicId}_$key" },
        conceptSaver = PlainCqImportConceptSaver(save = { SaveResult.Saved("s", listOf("q")) }),
    )

    @Test fun theProgressTotalCountsOnlyTheQuestionsThatCanBeAdded() {
        val reads = listOf(loaded("t1", "গতি", file(q("bad", picture = "missing.png"), q("a"))))
        val seen = ArrayList<Pair<Int, Int>>()
        val report = runBlocking {
            saver().run(sectionsOf(reads).map { MultiSaveSection(it.topic, it.items) }) { done, total -> seen += done to total }
        }
        assertEquals(1, report.added)
        assertEquals(1, report.notTried)
        assertEquals(0 to 1, seen.first())
        assertEquals(1 to 1, seen.last())
        assertTrue(seen.all { it.second == 1 })
    }

    @Test fun aTopicWithNothingToAddDoesNotStopTheNextOne() {
        val reads = listOf(
            loaded("t1", "গতি", file(q("bad", picture = "missing.png"))),
            loaded("t2", "বল", file(q("c"))),
        )
        val seen = ArrayList<Pair<Int, Int>>()
        val report = runBlocking {
            saver().run(sectionsOf(reads).map { MultiSaveSection(it.topic, it.items) }) { done, total -> seen += done to total }
        }
        assertEquals(2, report.topics.size)
        assertEquals(1, report.added)
        assertEquals(1, report.notTried)
        assertEquals(setOf(MultiQuestionKey("t2", 1)), report.addedKeys)
        assertEquals(1 to 1, seen.last())
    }

    @Test fun theResultSentenceMentionsTheQuestionsThatWereNotTried() {
        val reads = listOf(loaded("t1", "গতি", file(q("bad", picture = "missing.png"), q("a"))))
        val report = runBlocking { saver().run(sectionsOf(reads).map { MultiSaveSection(it.topic, it.items) }) }
        assertEquals("মোট ১টি প্রশ্ন যুক্ত হয়েছে · ১টি ভুলের কারণে বাকি আছে", multiResultLine(report))
    }

    @Test fun theFolderNoteInEveryCombination() {
        val chapterFolder = File("/x/Multi Create/অধ্যায় ১")
        val path = chapterFolder.path
        assertEquals("কোনো টপিক নেই। পথ: $path", createNote(MultiCreateResult(chapterFolder, 0, 0, emptyList())))
        assertEquals("২টি আগে থেকেই ছিল। পথ: $path", createNote(MultiCreateResult(chapterFolder, 0, 2, emptyList())))
        assertEquals(
            "১টি তৈরি করা যায়নি (অনুমতি দেওয়া আছে?): গতি। পথ: $path",
            createNote(MultiCreateResult(chapterFolder, 0, 0, listOf("গতি"))),
        )
        assertEquals(
            "২টি টপিক ফোল্ডার তৈরি হয়েছে · ২টি তৈরি করা যায়নি (অনুমতি দেওয়া আছে?): a, b। পথ: $path",
            createNote(MultiCreateResult(chapterFolder, 2, 0, listOf("a", "b"))),
        )
    }
}
