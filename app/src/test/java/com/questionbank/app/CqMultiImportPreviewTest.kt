package com.questionbank.app

import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.CqMultiImportPreview
import com.questionbank.app.domain.cqimport.CqMultiImportSaver
import com.questionbank.app.domain.cqimport.PlainCqImportConceptSaver
import com.questionbank.app.domain.cqimport.DuplicateKind
import com.questionbank.app.domain.cqimport.FolderImageMatcher
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.MultiChoices
import com.questionbank.app.domain.cqimport.MultiQuestionKey
import com.questionbank.app.domain.cqimport.MultiSaveSection
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.domain.cqimport.MultiTopicRead
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.ui.question.createNote
import com.questionbank.app.ui.question.multiFailureLines
import com.questionbank.app.ui.question.multiResultLine
import com.questionbank.app.ui.question.multiResultTopicLines
import com.questionbank.app.ui.question.multiSummaryLine
import com.questionbank.app.domain.cqimport.MultiCreateResult
import com.questionbank.app.ui.hierarchy.TOPIC_MENU_MULTI_CREATE_INDEX
import com.questionbank.app.ui.hierarchy.topicHeaderMenuLabels
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** The multi-topic preview (split by topic), the one set of board decisions, topic-by-topic saving and the sentences. Pure JVM, with fakes. */
class CqMultiImportPreviewTest {
    private val dha = BoardItem("DHA", "ঢাকা", isCustom = false, isArchived = false)
    private val catalog = listOf(dha)

    private fun doc(json: String) = (CqImportParser.parse(json) as ImportParseResult.Success).document

    private fun q(id: String, text: String = "প্রশ্ন $id", board: String? = null, picture: String? = null): String {
        val boards = if (board == null) "" else ""","boards":[{"board":"$board","years":[2022]}]"""
        val images = if (picture == null) "" else ""","images":[{"file":"$picture","placement":"TOP"}]"""
        return """{"id":"$id","stimulus":{"text":"উদ্দীপক $id"$images},"ga":{"text":"$text"$boards}}"""
    }

    private fun file(vararg questions: String) = """{"version":1,"questions":[${questions.joinToString(",")}]}"""

    /** Like the folder reader does: the JSON is parsed, then the pictures of THIS topic's folder are checked against it. */
    private fun loaded(id: String, name: String, json: String, images: Map<String, File> = emptyMap()) =
        MultiTopicRead.Loaded(
            MultiTopic(id, name), File("/x/$name"), "$id.json",
            FolderImageMatcher.check(doc(json), images.values.map { it.name }).document, images,
        )

    private fun sections(
        reads: List<MultiTopicRead.Loaded>,
        decisions: Map<String, BoardDecision> = emptyMap(),
        choices: MultiChoices = MultiChoices(),
        existing: Map<String, List<SavedGroup>> = emptyMap(),
    ) = CqMultiImportPreview.sections(reads, catalog, decisions, choices, existing)

    // ------------------------------------------------------------------ preview split by topic

    @Test fun everyTopicIsOneSectionWithItsOwnQuestionsInTheOrderGiven() {
        val s = sections(listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c")))))
        assertEquals(listOf("গতি", "বল"), s.map { it.topic.name })
        assertEquals(listOf(2, 1), s.map { it.items.size })
        assertEquals(listOf("a", "b"), s[0].items.map { it.displayName })
        assertEquals(listOf("c"), s[1].items.map { it.displayName })
    }

    @Test fun theTotalsAddUpOverAllTopics() {
        val bad = q("bad", picture = "missing.png")
        val s = sections(listOf(loaded("t1", "গতি", file(q("a"), bad)), loaded("t2", "বল", file(q("c")))))
        val totals = CqMultiImportPreview.totals(s)
        assertEquals(3, totals.total)
        assertEquals(s.sumOf { it.counts.blocked }, totals.blocked)
        assertEquals(2, CqMultiImportPreview.addable(s))
        assertTrue(multiSummaryLine(s, totals).startsWith("২টি টপিক · ৩টি প্রশ্ন"))
    }

    @Test fun removingAQuestionOfOneTopicDoesNotTouchTheSameNumberInAnotherTopic() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"), q("d"))))
        val s = sections(reads, choices = MultiChoices(removed = setOf(MultiQuestionKey("t1", 1))))
        assertEquals(listOf("b"), s[0].items.map { it.displayName })
        assertEquals(listOf("c", "d"), s[1].items.map { it.displayName })
        assertEquals(listOf(MultiQuestionKey("t1", 1)), s[0].removed.map { it.key })
        assertTrue(s[1].removed.isEmpty())
    }

    @Test fun anAddedQuestionLeavesOnlyItsOwnTopic() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"), q("d"))))
        val s = sections(reads, choices = MultiChoices(added = setOf(MultiQuestionKey("t2", 2))))
        assertEquals(2, s[0].items.size)
        assertEquals(listOf("c"), s[1].items.map { it.displayName })
    }

    @Test fun anEditOfOneTopicsQuestionIsAppliedOnlyThere() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"))), loaded("t2", "বল", file(q("c"))))
        val base = sections(reads)
        val draft: DraftText = base[0].items.single().draft.draft.let { it.copy(stimulus = "বদলানো উদ্দীপক") }
        val s = sections(reads, choices = MultiChoices(edits = mapOf(MultiQuestionKey("t1", 1) to draft)))
        assertTrue(s[0].items.single().edited)
        assertFalse(s[1].items.single().edited)
    }

    // ------------------------------------------------------------------ boards: one decision for all topics

    @Test fun aBoardWrittenInTwoTopicsIsOneRowCountedOverBothTopics() {
        val reads = listOf(
            loaded("t1", "গতি", file(q("a", board = "নতুন কলেজ"))),
            loaded("t2", "বল", file(q("c", board = "নতুন কলেজ"), q("d", board = "ঢাকা"))),
        )
        val rows = CqMultiImportPreview.newBoards(reads, catalog, MultiChoices())
        assertEquals(1, rows.size)
        assertEquals(2, rows.single().questionCount)
    }

    @Test fun oneDecisionMakesTheQuestionsOfEveryTopicAddable() {
        val reads = listOf(
            loaded("t1", "গতি", file(q("a", board = "নতুন কলেজ"))),
            loaded("t2", "বল", file(q("c", board = "নতুন কলেজ"))),
        )
        val before = sections(reads)
        assertEquals(0, CqMultiImportPreview.addable(before))
        val key = BoardRules.boardMatchKey("নতুন কলেজ")
        val after = sections(reads, decisions = mapOf(key to BoardDecision.Drop))
        assertEquals(2, CqMultiImportPreview.addable(after))
    }

    @Test fun aRemovedQuestionNoLongerAsksForABoardDecision() {
        val reads = listOf(loaded("t1", "গতি", file(q("a", board = "নতুন কলেজ"))))
        val rows = CqMultiImportPreview.newBoards(reads, catalog, MultiChoices(removed = setOf(MultiQuestionKey("t1", 1))))
        assertTrue(rows.isEmpty())
    }

    // ------------------------------------------------------------------ duplicates are checked against the question's own topic

    @Test fun aDuplicateIsFoundOnlyInTheTopicThatHoldsTheCard() {
        val reads = listOf(loaded("t1", "গতি", file(q("a", text = "একই লেখা"))), loaded("t2", "বল", file(q("c", text = "একই লেখা"))))
        val first = sections(reads)
        val card = first[0].items.single().cards.single()
        val existing = mapOf(
            "t1" to listOf(
                SavedGroup(
                    stimulusId = "s",
                    stimulusText = card.stimulusText,
                    subQuestions = card.subQuestions.map { it.copy(id = "real-${it.id}") },
                ),
            ),
        )
        val s = sections(reads, existing = existing)
        assertEquals(mapOf(1 to DuplicateKind.IN_TOPIC), s[0].duplicates)
        assertTrue(s[1].duplicates.isEmpty())
    }

    // ------------------------------------------------------------------ saving topic by topic

    private class Fakes(val failTopics: Set<String> = emptySet(), val failImages: Set<String> = emptySet()) {
        val saved = ArrayList<QuestionGroupInput>()
        val imported = ArrayList<Pair<String, String>>()
        val calls = ArrayList<String>()
        fun saver() = CqMultiImportSaver(
            catalogCodes = { setOf("DHA") },
            importImage = { topicId, key ->
                if (key in failImages) throw IllegalStateException("ছবি নষ্ট")
                imported += topicId to key
                "img_${topicId}_$key"
            },
            conceptSaver = PlainCqImportConceptSaver(save = { input ->
                calls += input.topicId
                if (input.topicId in failTopics) SaveResult.Failed("ডেটাবেস ব্যর্থ")
                else { saved += input; SaveResult.Saved("s", listOf("q")) }
            }),
        )
    }

    private fun run(fakes: Fakes, reads: List<MultiTopicRead.Loaded>, onProgress: (Int, Int) -> Unit = { _, _ -> }) = runBlocking {
        val s = sections(reads)
        fakes.saver().run(s.map { MultiSaveSection(it.topic, it.items) }, onProgress)
    }

    @Test fun everyQuestionIsSavedInItsOwnTopic() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"))))
        val fakes = Fakes()
        val report = run(fakes, reads)
        assertEquals(listOf("t1", "t1", "t2"), fakes.saved.map { it.topicId })
        assertEquals(3, report.added)
        assertEquals(0, report.failed)
        assertEquals(setOf(MultiQuestionKey("t1", 1), MultiQuestionKey("t1", 2), MultiQuestionKey("t2", 1)), report.addedKeys)
    }

    @Test fun aTopicThatFailsDoesNotStopTheNextTopic() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"))))
        val fakes = Fakes(failTopics = setOf("t1"))
        val report = run(fakes, reads)
        assertEquals(1, report.added)
        assertEquals(2, report.failed)
        assertEquals(listOf("t1", "t1", "t2"), fakes.calls)
        assertEquals(setOf(MultiQuestionKey("t2", 1)), report.addedKeys)
        assertEquals(2, multiFailureLines(report).size)
        assertTrue(multiFailureLines(report).all { it.startsWith("গতি › ") })
    }

    @Test fun aBlockedQuestionIsNotTriedButTheOthersAre() {
        val blocked = q("bad", picture = "missing.png")
        val reads = listOf(loaded("t1", "গতি", file(blocked, q("a"))))
        val fakes = Fakes()
        val report = run(fakes, reads)
        assertEquals(1, report.added)
        assertEquals(1, report.notTried)
        assertEquals(1, fakes.saved.size)
    }

    @Test fun aPictureOfTheSameNameInTwoTopicsIsImportedForEachTopic() {
        val pic = mapOf("fig.png" to File("/x/fig.png"))
        val reads = listOf(
            loaded("t1", "গতি", file(q("a", picture = "fig.png")), pic),
            loaded("t2", "বল", file(q("c", picture = "fig.png")), pic),
        )
        val fakes = Fakes()
        run(fakes, reads)
        assertEquals(listOf("t1", "t2"), fakes.imported.map { it.first })
    }

    @Test fun aBrokenPictureFailsOnlyThatQuestion() {
        val pic = mapOf("fig.png" to File("/x/fig.png"))
        val reads = listOf(
            loaded("t1", "গতি", file(q("a", picture = "fig.png")), pic),
            loaded("t2", "বল", file(q("c")), emptyMap()),
        )
        val fakes = Fakes(failImages = setOf("fig.png"))
        val report = run(fakes, reads)
        assertEquals(1, report.failed)
        assertEquals(1, report.added)
    }

    @Test fun progressRunsFromZeroToTheTotalOverAllTopics() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"))))
        val seen = ArrayList<Pair<Int, Int>>()
        run(Fakes(), reads) { done, total -> seen += done to total }
        assertEquals(0 to 3, seen.first())
        assertEquals(3 to 3, seen.last())
        assertEquals(seen.map { it.first }, seen.map { it.first }.sorted())
        assertTrue(seen.all { it.second == 3 })
    }

    // ------------------------------------------------------------------ the sentences

    @Test fun theResultSentenceAndTheLinesByTopic() {
        val reads = listOf(loaded("t1", "গতি", file(q("a"), q("b"))), loaded("t2", "বল", file(q("c"))))
        val report = run(Fakes(failTopics = setOf("t1")), reads)
        assertEquals("মোট ১টি প্রশ্ন যুক্ত হয়েছে · ২টি যুক্ত করা যায়নি", multiResultLine(report))
        val lines = multiResultTopicLines(report)
        assertEquals(2, lines.size)
        assertTrue(lines[0].startsWith("গতি: "))
        assertTrue(lines[1].startsWith("বল: ১টি প্রশ্ন যুক্ত হয়েছে"))
    }

    @Test fun anEmptyRunSaysThereWasNothingToAdd() {
        val report = runBlocking { Fakes().saver().run(emptyList()) }
        assertEquals("যুক্ত করার মতো কোনো প্রশ্ন নেই।", multiResultLine(report))
    }

    @Test fun theFolderNoteSaysWhatWasMadeWhatWasThereAndWhatFailed() {
        val chapter = File("/x/Multi Create/অধ্যায় ১")
        assertEquals("৩টি টপিক ফোল্ডার তৈরি হয়েছে। পথ: ${chapter.path}", createNote(MultiCreateResult(chapter, 3, 0, emptyList())))
        val mixed = createNote(MultiCreateResult(chapter, 1, 2, listOf("গতি")))
        assertTrue(mixed.contains("১টি টপিক ফোল্ডার তৈরি হয়েছে") && mixed.contains("২টি আগে থেকেই ছিল") && mixed.contains("১টি তৈরি করা যায়নি") && mixed.contains("গতি"))
    }

    // ------------------------------------------------------------------ the menu

    @Test fun theTopicHeaderMenuHasTheMultiCreateOption() {
        assertEquals("ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর", topicHeaderMenuLabels()[TOPIC_MENU_MULTI_CREATE_INDEX])
        assertNull(topicHeaderMenuLabels().getOrNull(1))
    }
}
