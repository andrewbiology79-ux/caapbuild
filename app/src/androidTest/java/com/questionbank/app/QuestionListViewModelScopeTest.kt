package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.domain.cq.TypeCqHierarchySource
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SubQuestionInput
import com.questionbank.app.ui.question.QuestionListViewModel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.concurrent.CountDownLatch
import java.util.concurrent.TimeUnit

/** Type CQ regression for plan P2a: the scope-aware shared list ViewModel behaves as before for Type CQ. */
@RunWith(AndroidJUnit4::class)
class QuestionListViewModelScopeTest {
    private val dbName = "question_list_vm_scope_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var hierarchy: TypeCqHierarchyRepositoryImpl
    private lateinit var topicA: String
    private lateinit var topicB: String

    @Before fun setUp() = runBlocking {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao(), beforeWrite = { db.forceFullSync() }, ftsMatch = { id, m -> db.typeCqFtsMatch(id, m) })
        hierarchy = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
        val s = (hierarchy.addSubject("রসায়ন") as AddResult.Added).id
        val c = (hierarchy.addChapter(s, "অধ্যায় ১") as AddResult.Added).id
        topicA = (hierarchy.addTopic(c, "টপিক এ") as AddResult.Added).id
        topicB = (hierarchy.addTopic(c, "টপিক বি") as AddResult.Added).id
    }

    @After fun tearDown() { db.close(); context.deleteDatabase(dbName) }

    private fun newVm(topic: String): QuestionListViewModel {
        var vm: QuestionListViewModel? = null
        InstrumentationRegistry.getInstrumentation().runOnMainSync {
            vm = QuestionListViewModel(topic, repo, TypeCqHierarchySource(hierarchy, topic).observeCrumbs())
        }
        return vm!!
    }

    private fun onMain(block: () -> Unit) = InstrumentationRegistry.getInstrumentation().runOnMainSync(block)

    @Test fun crumbsShowSubjectChapterTopic() = runBlocking {
        val vm = newVm(topicA)
        val crumbs = withTimeout(5_000) { var r: List<com.questionbank.app.domain.cq.CqCrumb>? = null; while (r.isNullOrEmpty()) { r = TypeCqHierarchySource(hierarchy, topicA).observeCrumbs().first() }; r }
        assertEquals(listOf("রসায়ন", "অধ্যায় ১", "টপিক এ"), crumbs.map { it.label })
        assertEquals(topicA, crumbs.last().id)
        assertTrue(vm.crumbs.value == null || vm.crumbs.value!!.isNotEmpty())
    }

    @Test fun copyPasteStillCopiesBetweenTypeTopics() = runBlocking {
        val saved = repo.saveGroup(QuestionGroupInput(topicA, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
        assertTrue(saved is SaveResult.Saved)
        val key = "s-" + (saved as SaveResult.Saved).stimulusId
        val vm = newVm(topicB)
        val done = CountDownLatch(1)
        var clear: Boolean? = null
        onMain { vm.pasteCards(CardClipboard.Content(listOf(CardClipboard.Entry("type_cq", topicA, key)), cut = false)) { clear = it; done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(false, clear)
        assertEquals(1, repo.observeGroups(topicB).first().size)
        assertEquals(1, repo.observeGroups(topicA).first().size)
    }

    @Test fun copyPastedAfterItselfKeepsTheOriginal() = runBlocking {
        val saved = repo.saveGroup(QuestionGroupInput(topicA, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
        val key = "s-" + (saved as SaveResult.Saved).stimulusId
        val vm = newVm(topicA)
        val done = CountDownLatch(1)
        val content = CardClipboard.Content(listOf(CardClipboard.Entry("type_cq", topicA, key)), cut = false)
        onMain { vm.pasteCards(content, com.questionbank.app.domain.question.PasteAnchor(key, true)) { done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(2, repo.observeGroups(topicA).first().size)
    }

    @Test fun cutPasteMovesTheCardAndAskToClearClipboard() = runBlocking {
        val saved = repo.saveGroup(QuestionGroupInput(topicA, "উদ্দীপক", listOf(SubQuestionInput(CqLabel.KA, "প্রশ্ন", ""))))
        val key = "s-" + (saved as SaveResult.Saved).stimulusId
        val vm = newVm(topicB)
        val done = CountDownLatch(1)
        var clear: Boolean? = null
        onMain { vm.pasteCards(CardClipboard.Content(listOf(CardClipboard.Entry("type_cq", topicA, key)), cut = true)) { clear = it; done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(true, clear)
        assertEquals(1, repo.observeGroups(topicB).first().size)
        assertTrue(repo.observeGroups(topicA).first().isEmpty())
    }

    @Test fun chapterScopeClipboardIsRefusedInTypeList() = runBlocking {
        val vm = newVm(topicB)
        val done = CountDownLatch(1)
        var clear: Boolean? = null
        onMain { vm.pasteCards(CardClipboard.Content(listOf(CardClipboard.Entry("chapter_cq", "cc1", "s-x")), cut = false)) { clear = it; done.countDown() } }
        assertTrue(done.await(10, TimeUnit.SECONDS))
        assertEquals(false, clear)
        assertTrue(repo.observeGroups(topicB).first().isEmpty())
        assertTrue(vm.deleteMessage.isNotBlank())
    }
}
