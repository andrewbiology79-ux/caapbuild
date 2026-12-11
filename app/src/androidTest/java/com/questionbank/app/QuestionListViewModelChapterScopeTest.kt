package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.cq.ChapterCqQuestionRepositoryAdapter
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.domain.cq.ChapterCqHierarchySource
import com.questionbank.app.domain.cq.CqLegacyEntityBridge
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.ui.question.CqListProfile
import com.questionbank.app.ui.question.QuestionListViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/**
 * Plan P2b (T5-1 / T5-2): the shared list ViewModel behaves correctly for the Chapter scope. Chapter data comes through the same
 * adapter the app uses; the Type side of the same ViewModel is covered by QuestionListViewModelScopeTest.
 */
@RunWith(AndroidJUnit4::class)
class QuestionListViewModelChapterScopeTest {
    private val dbName = "question_list_vm_chapter_scope_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var store: ChapterCqQuestionStoreImpl
    private lateinit var hierarchy: ChapterCqHierarchySource
    private lateinit var clipboard: CardClipboard

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        val dao = db.chapterCqDataDao()
        store = ChapterCqQuestionStoreImpl(
            dao = dao,
            sharedDao = db.sharedDataDao(),
            ftsMatch = { chapterId, match -> db.chapterCqFtsMatch(chapterId, match) },
        )
        hierarchy = ChapterCqHierarchySource(ChapterCqRepositoryImpl(dao), "cs1", "cc1")
        dao.insertSubject(ChapterCqSubjectsEntity("cs1", "রসায়ন", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc1", "cs1", "অধ্যায় ১", 0, 1, 1))
        dao.insertChapter(ChapterCqChaptersEntity("cc2", "cs1", "অধ্যায় ২", 1, 1, 1))
        clipboard = CardClipboard()
    }

    @After fun tearDown() { db.close(); context.deleteDatabase(dbName) }

    private fun newVm(chapterId: String): QuestionListViewModel {
        var vm: QuestionListViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            vm = QuestionListViewModel(
                topicId = chapterId,
                repository = ChapterCqQuestionRepositoryAdapter(store, store, store, store, hierarchy),
                crumbsFlow = hierarchy.observeCrumbs(),
                categoriesFlow = store.observeCategories().map(CqLegacyEntityBridge::categories),
                questionTypesFlow = store.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes),
                scopeSpec = CqScopeSpec.CHAPTER,
                profile = CqListProfile.CHAPTER,
                clipboard = clipboard,
            )
        }
        return vm!!
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    private suspend fun saveCard(chapterId: String, text: String): String {
        val saved = store.saveGroup(chapterId, QuestionGroupInput(chapterId, text, listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
        return "s-" + (saved as SaveResult.Saved).stimulusId
    }

    private suspend fun waitForMessage(vm: QuestionListViewModel): String = withTimeout(10_000) {
        while (vm.deleteMessage.isBlank()) kotlinx.coroutines.delay(25)
        vm.deleteMessage
    }

    @Test fun crumbsShowSubjectAndChapterOnly() = runBlocking {
        val vm = newVm("cc1")
        val crumbs = withTimeout(5_000) { vm.crumbs.first { !it.isNullOrEmpty() }!! }
        assertEquals(listOf("রসায়ন", "অধ্যায় ১"), crumbs.map { it.label })
        assertEquals("cc1", crumbs.last().id)
    }

    @Test fun listsOnlyTheCardsOfItsOwnChapter() = runBlocking {
        saveCard("cc1", "এক")
        saveCard("cc2", "দুই")
        val vm = newVm("cc1")
        val shown = withTimeout(5_000) { vm.visibleGroups.first { it.isNotEmpty() } }
        assertEquals(1, shown.size)
        assertEquals(1, withTimeout(5_000) { vm.groups.first { it != null }!! }.size)
    }

    @Test fun deletingCardsAlsoRemovesThemFromTheClipboard() = runBlocking {
        val keep = saveCard("cc1", "থাকবে")
        val gone = saveCard("cc1", "মুছবে")
        clipboard.put(
            listOf(CardClipboard.Entry("chapter_cq", "cc1", gone), CardClipboard.Entry("chapter_cq", "cc1", keep)),
            cut = false,
        )
        val vm = newVm("cc1")
        val groups = withTimeout(5_000) { vm.groups.first { it?.size == 2 }!! }
        val target = groups.first { com.questionbank.app.domain.question.QuestionGroupKey.of(it) == gone }
        onMain { vm.deleteGroup(target) }
        assertEquals("প্রশ্ন কার্ড মুছে ফেলা হয়েছে।", waitForMessage(vm))
        assertEquals(listOf(keep), clipboard.content.value!!.entries.map { it.groupKey })
        assertEquals(1, store.observeGroups("cc1").first().size)
    }

    @Test fun deletingTheLastClipboardCardEmptiesTheClipboard() = runBlocking {
        val only = saveCard("cc1", "একটাই")
        clipboard.put(listOf(CardClipboard.Entry("chapter_cq", "cc1", only)), cut = true)
        val vm = newVm("cc1")
        withTimeout(5_000) { vm.groups.first { it?.size == 1 } }
        onMain { vm.deleteGroups(listOf(only)) }
        waitForMessage(vm)
        assertNull(clipboard.content.value)
    }

    @Test fun typeScopeClipboardIsRefusedInChapterList() = runBlocking {
        val vm = newVm("cc1")
        val done = CountDownLatch(1)
        var clear: Boolean? = null
        onMain { vm.pasteCards(CardClipboard.Content(listOf(CardClipboard.Entry("type_cq", "t1", "s-x")), cut = false)) { clear = it; done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(false, clear)
        assertTrue(store.observeGroups("cc1").first().isEmpty())
        assertTrue(vm.deleteMessage.isNotBlank())
    }

    @Test fun searchRunsAndFindsTheCardInTheChapter() = runBlocking {
        saveCard("cc1", "অনন্যশব্দ")
        saveCard("cc1", "অন্যকিছু")
        val vm = newVm("cc1")
        withTimeout(5_000) { vm.groups.first { it?.size == 2 } }
        onMain { vm.onQueryChange("অনন্যশব্দ") }
        val shown = withTimeout(10_000) { vm.visibleGroups.first { it.size == 1 } }
        assertEquals(1, shown.size)
    }

    // ---- Plan P3 (T9): copy, cut, paste and duplicate in the Chapter list, same behaviour as the Type list ----

    private fun paste(vm: QuestionListViewModel, content: CardClipboard.Content): Boolean {
        val done = CountDownLatch(1)
        var clear: Boolean? = null
        onMain { vm.pasteCards(content) { clear = it; done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        return clear!!
    }

    private fun entry(chapter: String, key: String) = CardClipboard.Entry("chapter_cq", chapter, key)

    @Test fun t91CopyPasteCopiesToAnotherChapterAndKeepsTheSource() = runBlocking {
        val key = saveCard("cc1", "কপি")
        val clear = paste(newVm("cc2"), CardClipboard.Content(listOf(entry("cc1", key)), cut = false))
        assertEquals(false, clear)
        assertEquals(1, store.observeGroups("cc1").first().size)
        assertEquals(1, store.observeGroups("cc2").first().size)
    }

    @Test fun t92SeveralCardsArePastedTogether() = runBlocking {
        val a = saveCard("cc1", "এক")
        val b = saveCard("cc1", "দুই")
        val clear = paste(newVm("cc2"), CardClipboard.Content(listOf(entry("cc1", a), entry("cc1", b)), cut = false))
        assertEquals(false, clear)
        assertEquals(2, store.observeGroups("cc2").first().size)
        assertEquals(2, store.observeGroups("cc1").first().size)
    }

    @Test fun t93CutPasteMovesTheCardsAndAsksToClearTheClipboard() = runBlocking {
        val a = saveCard("cc1", "এক")
        val b = saveCard("cc1", "দুই")
        val clear = paste(newVm("cc2"), CardClipboard.Content(listOf(entry("cc1", a), entry("cc1", b)), cut = true))
        assertEquals(true, clear)
        assertEquals(2, store.observeGroups("cc2").first().size)
        assertTrue(store.observeGroups("cc1").first().isEmpty())
    }

    @Test fun t94CutPasteIntoTheSameChapterMovesNothing() = runBlocking {
        val a = saveCard("cc1", "এক")
        val clear = paste(newVm("cc1"), CardClipboard.Content(listOf(entry("cc1", a)), cut = true))
        assertEquals(true, clear)
        assertEquals(1, store.observeGroups("cc1").first().size)
    }

    @Test fun t95PartialCutKeepsTheClipboardAndOnlyRemovesWhatWasCopied() = runBlocking {
        val real = saveCard("cc1", "আছে")
        val clear = paste(newVm("cc2"), CardClipboard.Content(listOf(entry("cc1", real), entry("cc1", "s-missing")), cut = true))
        // One card could not be copied: the clipboard must stay so the user can look again; the copied card was moved.
        assertEquals(false, clear)
        assertEquals(1, store.observeGroups("cc2").first().size)
        assertTrue(store.observeGroups("cc1").first().isEmpty())
    }

    @Test fun t96DuplicateAddsAFullCopyInTheSameChapter() = runBlocking {
        saveCard("cc1", "মূল")
        val vm = newVm("cc1")
        val group = withTimeout(5_000) { vm.groups.first { it?.size == 1 }!!.single() }
        onMain { vm.duplicateGroup(group) }
        assertEquals("প্রশ্ন কার্ডের সম্পূর্ণ কপি তৈরি হয়েছে।", waitForMessage(vm))
        assertEquals(2, store.observeGroups("cc1").first().size)
    }
}
