package com.questionbank.app

import org.junit.Assert.assertFalse
import com.questionbank.app.domain.repository.BoardEditResult
import android.content.Context
import androidx.room.useReaderConnection
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.BoardFilter
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.BoardsInput
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.GroupEditInput
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.domain.question.UpdateResult
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Boards and years (catalog, save, edit, read-back) on the REAL Room database (v0.2.30c, step 1: data layer). */
@RunWith(AndroidJUnit4::class)
class QuestionBoardTest {
    private val dbName = "question_board_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var topicId: String
    private var now = 1_000L

    private val dhaka2019 = BoardTag("DHA", 2019)
    private val dhaka2020 = BoardTag("DHA", 2020)
    private val raj2020 = BoardTag("RAJ", 2020)
    private val ctg2021 = BoardTag("CTG", 2021)

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = TypeCqQuestionRepositoryImpl(
            db.typeCqQuestionDao(),
            clock = { now },
            ftsMatch = { topic, match -> db.typeCqFtsMatch(topic, match) },
        )
        runBlocking {
            val h = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
            val s = (h.addSubject("পদার্থবিজ্ঞান") as AddResult.Added).id
            val c = (h.addChapter(s, "আলো") as AddResult.Added).id
            topicId = (h.addTopic(c, "প্রতিফলন") as AddResult.Added).id
        }
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private suspend fun save(stimulus: String, boards: BoardsInput?, vararg subs: Pair<CqLabel, String>): SaveResult =
        repo.saveGroup(QuestionGroupInput(topicId, stimulus, subs.map { SubQuestionInput(it.first, it.second, "") }, null, boards))

    private suspend fun saveOk(stimulus: String, boards: BoardsInput?, vararg subs: Pair<CqLabel, String>) {
        val result = save(stimulus, boards, *subs)
        assertTrue("expected Saved but was $result", result is SaveResult.Saved)
    }

    private suspend fun newest(): SavedGroup = repo.observeGroups(topicId).first().last()

    private fun editInput(key: String, boards: BoardsInput?, vararg subs: Pair<CqLabel, String>) =
        GroupEditInput(topicId, key, "উদ্দীপক", subs.map { SubQuestionInput(it.first, it.second, "") }, null, boards)

    private suspend fun count(sql: String): Long = db.useReaderConnection { it.scalarLong(sql) }

    private suspend fun updatedAtOfQuestion(id: String): Long =
        db.useReaderConnection { it.scalarLong("SELECT updated_at FROM type_cq_questions WHERE question_id = ?", id) }

    @Test
    fun theBuiltinBoardsAreSeededOnceOnOpen() = runBlocking {
        val boards = repo.observeBoards().first()
        assertEquals(11, boards.size)
        assertEquals("DHA", boards[0].code)
        assertTrue(boards.none { it.isCustom || it.isArchived })
        // The seed runs on create AND on open; INSERT OR IGNORE keeps it at 11 rows.
        assertEquals(11L, count("SELECT COUNT(*) FROM board_catalog"))
    }

    private fun catalog() = com.questionbank.app.data.repository.TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao())

    @Test
    fun aChangedCodeReachesTheTagsAndAClashIsRefused() = runBlocking {
        saveOk("উদ্দীপক", BoardsInput(stimulus = listOf(dhaka2019), byLabel = mapOf(CqLabel.KA to listOf(dhaka2020))), CqLabel.KA to "প্রশ্ন")
        assertEquals(BoardEditResult.CODE_EXISTS, catalog().updateBoard("brd_DHA", "raj", "ঢাকা"))
        assertEquals(BoardEditResult.EMPTY, catalog().updateBoard("brd_DHA", "  ", "ঢাকা"))
        assertEquals(BoardEditResult.SAVED, catalog().updateBoard("brd_DHA", "ঢা", "ঢাকা নতুন"))
        assertEquals(listOf(BoardTag("ঢা", 2019)), newest().stimulusBoards)
        assertEquals(listOf(BoardTag("ঢা", 2020)), newest().subQuestions[0].boards)
        // The seed runs again on open and must not bring the old code back as a second board.
        db.useWriterConnection { c -> com.questionbank.app.data.local.SeedData.boardStatements.forEach { c.exec(it) } }
        assertEquals(11L, count("SELECT COUNT(*) FROM board_catalog"))
        assertEquals(0L, count("SELECT COUNT(*) FROM board_catalog WHERE code = 'DHA'"))
    }

    @Test
    fun deletingACustomBoardRemovesItsTagsButABuiltInStays() = runBlocking {
        val board = (repo.addCustomBoard("tmp", "অস্থায়ী") as AddBoardResult.Added).board
        val tag = BoardTag(board.code, 2022)
        saveOk("উদ্দীপক", BoardsInput(stimulus = listOf(tag), byLabel = mapOf(CqLabel.KA to listOf(tag, dhaka2019))), CqLabel.KA to "প্রশ্ন")
        val id = catalog().observeBoards().first().first { it.code == "tmp" }.boardId
        assertFalse(catalog().deleteBoard("brd_DHA"))
        assertTrue(catalog().deleteBoard(id))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_stimulus_boards"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_question_boards"))
        assertEquals(11L, count("SELECT COUNT(*) FROM board_catalog"))
    }

    @Test
    fun savedBoardsAreReadBackInTheChosenOrder() = runBlocking {
        val boards = BoardsInput(
            stimulus = listOf(raj2020, dhaka2019, dhaka2020),
            byLabel = mapOf(CqLabel.KA to listOf(ctg2021), CqLabel.KHA to listOf(dhaka2020, dhaka2019)),
        )
        saveOk("উদ্দীপক", boards, CqLabel.KA to "প্রথম", CqLabel.KHA to "দ্বিতীয়")
        val g = newest()
        assertEquals(listOf(raj2020, dhaka2019, dhaka2020), g.stimulusBoards)
        assertEquals(listOf(listOf(ctg2021), listOf(dhaka2020, dhaka2019)), g.subQuestions.map { it.boards })
    }

    @Test
    fun boardsForABlockWithoutTextOrAMissingStimulusAreNotStored() = runBlocking {
        val boards = BoardsInput(
            stimulus = listOf(dhaka2019),
            byLabel = mapOf(CqLabel.KA to listOf(raj2020), CqLabel.GA to listOf(ctg2021)),
        )
        saveOk("", boards, CqLabel.KA to "শুধু ক")
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_stimulus_boards"))
        assertEquals(1L, count("SELECT COUNT(*) FROM type_cq_question_boards"))
        assertEquals(listOf(raj2020), newest().subQuestions[0].boards)
    }

    @Test
    fun aBoardOnlyEditIsSavedWithoutTouchingTextOrFtsRows() = runBlocking {
        saveOk("উদ্দীপক", BoardsInput(stimulus = listOf(ctg2021), byLabel = mapOf(CqLabel.KA to listOf(dhaka2019))), CqLabel.KA to "আলোর প্রতিফলন কী?")
        val g = newest()
        val key = QuestionGroupKey.of(g)!!
        val questionId = g.subQuestions[0].id
        val ftsBefore = count("SELECT COUNT(*) FROM type_cq_question_fts")
        now = 2_000L

        val changed = repo.updateGroup(
            editInput(key, BoardsInput(stimulus = listOf(ctg2021, raj2020), byLabel = mapOf(CqLabel.KA to listOf(raj2020, dhaka2019))), CqLabel.KA to "আলোর প্রতিফলন কী?"),
        )
        assertEquals(UpdateResult.Updated, changed)
        val after = newest()
        assertEquals("আলোর প্রতিফলন কী?", after.subQuestions[0].text)
        assertEquals(listOf(ctg2021, raj2020), after.stimulusBoards)
        assertEquals(listOf(raj2020, dhaka2019), after.subQuestions[0].boards)
        assertEquals(ftsBefore, count("SELECT COUNT(*) FROM type_cq_question_fts"))
        assertEquals(2_000L, updatedAtOfQuestion(questionId))

        // null keeps every stored tag; the same tags again are "no change"; an empty list clears.
        assertEquals(UpdateResult.NoChange, repo.updateGroup(editInput(key, null, CqLabel.KA to "আলোর প্রতিফলন কী?")))
        assertEquals(
            UpdateResult.NoChange,
            repo.updateGroup(editInput(key, BoardsInput(stimulus = listOf(ctg2021, raj2020), byLabel = mapOf(CqLabel.KA to listOf(raj2020, dhaka2019))), CqLabel.KA to "আলোর প্রতিফলন কী?")),
        )
        val cleared = repo.updateGroup(editInput(key, BoardsInput(stimulus = emptyList(), byLabel = mapOf(CqLabel.KA to emptyList())), CqLabel.KA to "আলোর প্রতিফলন কী?"))
        assertEquals(UpdateResult.Updated, cleared)
        val end = newest()
        assertTrue(end.stimulusBoards.isEmpty())
        assertTrue(end.subQuestions[0].boards.isEmpty())
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_stimulus_boards"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_question_boards"))
    }

    @Test
    fun anUnknownBoardCodeIsRefusedAndNothingIsWritten() = runBlocking {
        val result = save("উদ্দীপক", BoardsInput(stimulus = listOf(BoardTag("ZZZ", 2020))), CqLabel.KA to "প্রথম")
        assertTrue("expected Failed but was $result", result is SaveResult.Failed)
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_stimuli"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_questions"))

        saveOk("উদ্দীপক", BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(dhaka2019))), CqLabel.KA to "প্রথম")
        val key = QuestionGroupKey.of(newest())!!
        val edit = repo.updateGroup(editInput(key, BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(BoardTag("ZZZ", 2020)))), CqLabel.KA to "প্রথম"))
        assertTrue("expected Failed but was $edit", edit is UpdateResult.Failed)
        assertEquals(listOf(dhaka2019), newest().subQuestions[0].boards) // unchanged
    }

    @Test
    fun aYearOutsideTheRangeIsRefusedAndNothingIsWritten() = runBlocking {
        val result = save("", BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(BoardTag("DHA", 1899)))), CqLabel.KA to "প্রথম")
        assertTrue("expected Failed but was $result", result is SaveResult.Failed)
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_questions"))
        assertEquals(0L, count("SELECT COUNT(*) FROM type_cq_question_boards"))
    }

    @Test
    fun customBoardsAreAddedCheckedAndUsable() = runBlocking {
        val added = repo.addCustomBoard("my_board", "  আমার   বোর্ড ")
        assertTrue("expected Added but was $added", added is AddBoardResult.Added)
        val item = (added as AddBoardResult.Added).board
        assertEquals("my_board", item.code)
        assertEquals("আমার বোর্ড", item.displayName)
        assertTrue(item.isCustom && !item.isArchived)
        val list = repo.observeBoards().first()
        assertEquals(12, list.size)
        assertEquals("my_board", list.last().code)

        assertEquals(AddBoardResult.CodeExists, repo.addCustomBoard("MY_BOARD", "অন্য নাম"))
        assertEquals(AddBoardResult.CodeExists, repo.addCustomBoard("dha", "অন্য নাম"))
        assertEquals(AddBoardResult.NameExists, repo.addCustomBoard("X1", " আমার বোর্ড "))
        assertEquals(AddBoardResult.BadCode, repo.addCustomBoard("", "নাম"))
        assertEquals(AddBoardResult.BadName, repo.addCustomBoard("X2", "   "))
        assertEquals(12L, count("SELECT COUNT(*) FROM board_catalog"))

        val myBoard2022 = BoardTag("my_board", 2022)
        saveOk("", BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(myBoard2022))), CqLabel.KA to "নিজের বোর্ডের প্রশ্ন")
        assertEquals(listOf(myBoard2022), newest().subQuestions[0].boards)

        // Any text is a code now, and it may equal the name.
        assertTrue(repo.addCustomBoard("ঢাকা২", "ঢাকা২") is AddBoardResult.Added)
    }

    @Test
    fun aBoardAddedByNameHasTheNameAsItsCodeAndRefusesTheSameNameInAnySpelling() = runBlocking {
        val added = repo.addBoardByName("  নটর   ডেম কলেজ ")
        assertTrue("expected Added but was $added", added is AddBoardResult.Added)
        val item = (added as AddBoardResult.Added).board
        assertEquals("নটর ডেম কলেজ", item.code)
        assertEquals("নটর ডেম কলেজ", item.displayName)
        assertTrue(item.isCustom && !item.isArchived)
        assertEquals(12, repo.observeBoards().first().size)

        assertEquals(AddBoardResult.NameExists, repo.addBoardByName("নটর ডেম কলেজ বোর্ড")) // the word বোর্ড is ignored
        assertEquals(AddBoardResult.NameExists, repo.addBoardByName("ঢাকা বোর্ড")) // a built-in name
        assertEquals(AddBoardResult.CodeExists, repo.addBoardByName("dha")) // a built-in code, any case
        assertEquals(AddBoardResult.BadName, repo.addBoardByName("   "))
        assertEquals(12L, count("SELECT COUNT(*) FROM board_catalog"))
        assertEquals(11L, count("SELECT COUNT(*) FROM board_catalog WHERE board_kind = 'BUILTIN'"))

        val tag = BoardTag("নটর ডেম কলেজ", 2022)
        saveOk("", BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(tag))), CqLabel.KA to "কলেজের প্রশ্ন")
        assertEquals(listOf(tag), newest().subQuestions[0].boards)

        assertTrue(repo.addBoardByName("ঢাকা/১") is AddBoardResult.Added)
    }

    @Test
    fun loadGroupAndSearchCarryTheBoards() = runBlocking {
        saveOk("উদ্দীপক", BoardsInput(stimulus = listOf(raj2020), byLabel = mapOf(CqLabel.KA to listOf(dhaka2019))), CqLabel.KA to "আলোর প্রতিফলন")
        val key = QuestionGroupKey.of(newest())!!

        val loaded = repo.loadGroup(topicId, key)!!
        assertEquals(listOf(raj2020), loaded.stimulusBoards)
        assertEquals(listOf(dhaka2019), loaded.subQuestions[0].boards)

        val found = repo.search(topicId, "আলোর")
        assertTrue("expected Found but was $found", found is SearchOutcome.Found)
        val groups = (found as SearchOutcome.Found).groups
        assertEquals(1, groups.size)
        assertEquals(listOf(raj2020), groups[0].stimulusBoards)
        assertEquals(listOf(dhaka2019), groups[0].subQuestions[0].boards)
    }

    @Test
    fun draftsCarryBoardsAndOldDraftsWithoutBoardsStillLoad() = runBlocking {
        val key = "s-bd1"
        val draft = DraftText(
            stimulus = "উদ্দীপক",
            texts = listOf("ক", "", "", "ঘ"),
            stimulusBoards = listOf(ctg2021, dhaka2019),
            boards = listOf(listOf(dhaka2019, raj2020), emptyList(), emptyList(), listOf(raj2020)),
        )
        repo.saveEditDraft(key, draft)
        assertEquals(draft, repo.loadEditDraft(key))

        // The new-question draft keeps the tags too (a blank draft is never stored, so the text is not blank here).
        repo.saveDraft(topicId, draft)
        assertEquals(draft, repo.loadDraft(topicId))

        // A draft written by v0.2.30b has no board fields.
        db.useWriterConnection {
            it.exec(
                "INSERT OR REPLACE INTO app_metadata(\"key\", value_json, updated_at) VALUES(?, ?, 1)",
                TypeCqQuestionRepositoryImpl.editDraftKey("s-old"),
                "{\"v\":1,\"stimulus\":\"পুরোনো\",\"texts\":[\"ক\",\"\",\"\",\"\"],\"answers\":[\"\",\"\",\"\",\"\"],\"stimulusRating\":4,\"ratings\":[2,0,0,0]}",
            )
        }
        val old = repo.loadEditDraft("s-old")!!
        assertEquals(emptyList<BoardTag>(), old.stimulusBoards)
        assertEquals(List(4) { emptyList<BoardTag>() }, old.boards)
        assertEquals(4, old.stimulusRating)
    }

    @Test
    fun badTagsInADraftAreSkippedAndTheSameTagIsKeptOnce() = runBlocking {
        db.useWriterConnection {
            it.exec(
                "INSERT OR REPLACE INTO app_metadata(\"key\", value_json, updated_at) VALUES(?, ?, 1)",
                TypeCqQuestionRepositoryImpl.editDraftKey("s-bad"),
                "{\"v\":1,\"stimulus\":\"উ\",\"texts\":[\"ক\",\"\",\"\",\"\"],\"answers\":[\"\",\"\",\"\",\"\"]," +
                    "\"stimulusBoards\":[{\"b\":\"DHA\",\"y\":2019},{\"b\":\"DHA\",\"y\":2019},{\"b\":\"\",\"y\":2019},{\"b\":\"RAJ\",\"y\":1800}]," +
                    "\"boards\":[[{\"b\":\"CTG\",\"y\":2021}],[],[],[]]}",
            )
        }
        val d = repo.loadEditDraft("s-bad")!!
        assertEquals(listOf(dhaka2019), d.stimulusBoards)
        assertEquals(listOf(ctg2021), d.boards[0])
    }

    private suspend fun seedSearchRows() {
        // Group A: stimulus tagged DHA 2019; ক tagged RAJ 2020; খ untagged. Group B: a single question tagged DHA 2020.
        saveOk(
            "উদ্দীপক এক",
            BoardsInput(stimulus = listOf(dhaka2019), byLabel = mapOf(CqLabel.KA to listOf(raj2020))),
            CqLabel.KA to "আলোর প্রতিফলন", CqLabel.KHA to "প্রতিসরণ",
        )
        saveOk("", BoardsInput(byLabel = mapOf(CqLabel.KA to listOf(dhaka2020))), CqLabel.KA to "আলোর বেগ")
    }

    private fun foundTexts(outcome: SearchOutcome): Set<String> {
        assertTrue("expected Found but was $outcome", outcome is SearchOutcome.Found)
        return (outcome as SearchOutcome.Found).groups.flatMap { g -> g.subQuestions.map { it.text } }.toSet()
    }

    @Test
    fun searchByBoardAndYearWithoutText() = runBlocking {
        seedSearchRows()
        // DHA: the stimulus tag keeps ক and খ of group A; group B has DHA 2020.
        assertEquals(setOf("আলোর প্রতিফলন", "প্রতিসরণ", "আলোর বেগ"), foundTexts(repo.search(topicId, "", BoardFilter(boardCode = "DHA"))))
        // Year 2020: ক of A (RAJ 2020) and B; খ of A has no 2020 tag and the stimulus is 2019.
        assertEquals(setOf("আলোর প্রতিফলন", "আলোর বেগ"), foundTexts(repo.search(topicId, "", BoardFilter(year = 2020))))
        // DHA and 2020 must be ONE tag: only B. (A has DHA 2019 on the stimulus and RAJ 2020 on ক.)
        assertEquals(setOf("আলোর বেগ"), foundTexts(repo.search(topicId, "", BoardFilter("DHA", 2020))))
        assertEquals(emptySet<String>(), foundTexts(repo.search(topicId, "", BoardFilter("CTG"))))
    }

    @Test
    fun searchTextAndFilterTogetherAndTheOldSearchIsUnchanged() = runBlocking {
        seedSearchRows()
        // Text "আলোর" fits ক of A and B; the DHA filter keeps both (A through its stimulus tag).
        assertEquals(setOf("আলোর প্রতিফলন", "আলোর বেগ"), foundTexts(repo.search(topicId, "আলোর", BoardFilter(boardCode = "DHA"))))
        // Text and 2019: only the stimulus of A is 2019, and the text fits ক only.
        assertEquals(setOf("আলোর প্রতিফলন"), foundTexts(repo.search(topicId, "আলোর", BoardFilter(year = 2019))))
        // No filter, or an empty one: the same result as before v0.2.30c-3.
        val plain = foundTexts(repo.search(topicId, "আলোর"))
        assertEquals(setOf("আলোর প্রতিফলন", "আলোর বেগ"), plain)
        assertEquals(plain, foundTexts(repo.search(topicId, "আলোর", BoardFilter())))
    }

    @Test
    fun searchWithoutUsableTextIsStillNoTerms() = runBlocking {
        seedSearchRows()
        assertEquals(SearchOutcome.NoTerms, repo.search(topicId, ""))
        assertEquals(SearchOutcome.NoTerms, repo.search(topicId, "", BoardFilter()))
        assertEquals(SearchOutcome.NoTerms, repo.search(topicId, " ... ", BoardFilter(boardCode = "DHA")))
    }
}
