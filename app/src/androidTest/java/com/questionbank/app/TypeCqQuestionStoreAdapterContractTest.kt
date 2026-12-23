package com.questionbank.app

import android.content.Context
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.TypeCqRepositoryImpl
import com.questionbank.app.data.repository.cq.TypeCqQuestionStoreAdapter
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.question.AddBoardResult
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SearchOutcome
import com.questionbank.app.domain.question.SubQuestionInput
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/**
 * Direct contract test for [TypeCqQuestionStoreAdapter] on the real Room database (Part 1 gap, plan v3.20).
 * It proves that the neutral CQ ports delegate 1:1 to the unchanged Type CQ repositories: core read/delete, search,
 * editor, stimulus-category, clipboard and legacy-draft capabilities, plus the catalog field mapping.
 */
@RunWith(AndroidJUnit4::class)
class TypeCqQuestionStoreAdapterContractTest {
    private val dbName = "type_cq_store_adapter_contract_test.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var repo: TypeCqQuestionRepositoryImpl
    private lateinit var catalog: TypeCqRepositoryImpl
    private lateinit var adapter: TypeCqQuestionStoreAdapter
    private lateinit var topicId: String
    private lateinit var otherTopicId: String

    @Before
    fun setUp() {
        context = ApplicationProvider.getApplicationContext<Context>()
        db = TestDb.open(context, dbName)
        repo = TypeCqQuestionRepositoryImpl(
            dao = db.typeCqQuestionDao(),
            beforeWrite = { db.forceFullSync() },
            ftsMatch = { id, match -> db.typeCqFtsMatch(id, match) },
        )
        catalog = TypeCqRepositoryImpl(db.typeCqReferenceDao(), db.categoryDataDao(), db.sharedDataDao())
        adapter = TypeCqQuestionStoreAdapter(repo, catalog)
        val topics = runBlocking { createTopics(db) }
        topicId = topics.first
        otherTopicId = topics.second
    }

    @After
    fun tearDown() {
        db.close()
        context.deleteDatabase(dbName)
    }

    private suspend fun createTopics(database: QuestionBankDatabase): Pair<String, String> {
        val h = TypeCqHierarchyRepositoryImpl(database.typeCqSubjectDao(), database.typeCqChapterDao(), database.typeCqTopicDao())
        val s = (h.addSubject("রসায়ন") as AddResult.Added).id
        val c = (h.addChapter(s, "অধ্যায় ২") as AddResult.Added).id
        val first = (h.addTopic(c, "টপিক ১") as AddResult.Added).id
        val second = (h.addTopic(c, "টপিক ২") as AddResult.Added).id
        return first to second
    }

    /** The Filter tab saves a rating through the adapter; the default of the port saves nothing. */
    @Test
    fun cardRatingIsSavedThroughTheAdapter() = runBlocking<Unit> {
        assertTrue(adapter.saveGroup(topicId, input("উদ্দীপক", "রেটিং প্রশ্ন")) is SaveResult.Saved)
        val stimulusId = adapter.observeGroups(topicId).first().single().stimulusId!!
        assertTrue(adapter.setCardRating(topicId, stimulusId, null, 5))
        assertEquals(5, adapter.observeGroups(topicId).first().single().stimulusRating)
    }

    private fun input(stimulus: String, text: String, topic: String = topicId) =
        QuestionGroupInput(topic, stimulus, listOf(SubQuestionInput(CqLabel.KA, text, "")))

    @Test
    fun editorCapabilitySavesIntoTheContainerAndCoreReadsItBack() = runBlocking {
        val saved = adapter.saveGroup(topicId, input("উদ্দীপক এক", "প্রশ্ন এক", topic = "wrong-topic"))
        assertTrue("expected Saved but was $saved", saved is SaveResult.Saved)

        val groups = adapter.observeGroups(topicId).first()
        assertEquals(1, groups.size)
        assertEquals("উদ্দীপক এক", groups.single().stimulusText)
        assertEquals(repo.observeGroups(topicId).first(), groups)
        assertTrue(adapter.observeGroups("wrong-topic").first().isEmpty())
    }

    @Test
    fun loadGroupAndDeleteGroupsUseGroupKeysForBothCardShapes() = runBlocking {
        assertTrue(adapter.saveGroup(topicId, input("উদ্দীপক দুই", "প্রশ্ন দুই")) is SaveResult.Saved)
        assertTrue(adapter.saveGroup(topicId, input("", "একক প্রশ্ন তিন")) is SaveResult.Saved)

        val groups = adapter.observeGroups(topicId).first()
        assertEquals(2, groups.size)
        val keys = groups.map { QuestionGroupKey.of(it)!! }
        val loaded = adapter.loadGroup(topicId, keys.first())
        assertEquals(groups.first().subQuestions.map { it.id }, loaded?.subQuestions?.map { it.id })
        assertNull(adapter.loadGroup(topicId, "q-missing"))

        assertTrue(adapter.deleteGroups(topicId, keys))
        assertTrue(adapter.observeGroups(topicId).first().isEmpty())
    }

    @Test
    fun searchCapabilityDelegatesToTheTypeCqRepository() = runBlocking {
        assertTrue(adapter.saveGroup(topicId, input("", "alphaword question")) is SaveResult.Saved)
        assertTrue(adapter.saveGroup(topicId, input("", "betaword question")) is SaveResult.Saved)

        val outcome = adapter.search(topicId, "alphaword")
        assertTrue("expected Found but was $outcome", outcome is SearchOutcome.Found)
        assertEquals(1, (outcome as SearchOutcome.Found).groups.size)
        assertEquals(SearchOutcome.NoTerms, adapter.search(topicId, "   "))
    }

    @Test
    fun catalogMappingKeepsEveryQuestionTypeAndCategoryField() = runBlocking {
        assertTrue(catalog.addCategory("ক্যাটাগরি পরীক্ষা"))

        val categoryRows = catalog.observeCategories().first()
        val categories = adapter.observeCategories().first()
        assertEquals(categoryRows.map { it.categoryId }, categories.map { it.id })
        assertEquals(categoryRows.map { it.isArchived != 0L }, categories.map { it.archived })
        assertTrue(categories.any { it.name == "ক্যাটাগরি পরীক্ষা" && !it.archived })

        val typeRows = catalog.observeQuestionTypes().first()
        val types = adapter.observeQuestionTypes().first()
        assertTrue(types.isNotEmpty())
        assertEquals(typeRows.map { it.questionTypeId }, types.map { it.id })
        assertEquals(typeRows.map { it.label }, types.map { it.label })
        assertEquals(typeRows.map { it.code }, types.map { it.code })
        assertEquals(typeRows.map { it.sortOrder }, types.map { it.sortOrder })
        assertEquals(typeRows.map { it.isActive != 0L }, types.map { it.active })
    }

    @Test
    fun boardCatalogDelegatesAndRejectsADuplicateCode() = runBlocking {
        val added = adapter.addCustomBoard("ZZCQ1", "ZZ Contract Board")
        assertTrue("expected Added but was $added", added is AddBoardResult.Added)
        assertEquals("ZZCQ1", (added as AddBoardResult.Added).board.code)
        assertTrue(adapter.observeBoards().first().any { it.code == "ZZCQ1" && it.isCustom })
        assertEquals(AddBoardResult.CodeExists, adapter.addCustomBoard("ZZCQ1", "Another Contract Board"))
    }

    @Test
    fun legacyDraftCapabilityRoundTripsAndDiscards() = runBlocking {
        adapter.saveDraft(topicId, DraftText(stimulus = "খসড়া উদ্দীপক"))
        assertEquals("খসড়া উদ্দীপক", adapter.loadDraft(topicId)?.stimulus)

        adapter.saveEditDraft("q-draft-key", DraftText(texts = listOf("সম্পাদনা", "", "", "")))
        assertEquals("সম্পাদনা", adapter.loadEditDraft("q-draft-key")?.texts?.first())
        adapter.discardEditDraft("q-draft-key")
        assertNull(adapter.loadEditDraft("q-draft-key"))
    }

    @Test
    fun clipboardCapabilityDuplicatesAndCopiesWithoutMovingTheSource() = runBlocking {
        val saved = adapter.saveGroup(topicId, input("উদ্দীপক কপি", "প্রশ্ন কপি"))
        assertTrue("expected Saved but was $saved", saved is SaveResult.Saved)
        val key = "s-${(saved as SaveResult.Saved).stimulusId}"

        val duplicate = adapter.duplicateGroup(topicId, key)
        assertTrue("expected Saved but was $duplicate", duplicate is SaveResult.Saved)
        assertEquals(2, adapter.observeGroups(topicId).first().size)

        val copied = adapter.copyGroupToContainer(topicId, key, otherTopicId)
        assertTrue("expected Saved but was $copied", copied is SaveResult.Saved)
        assertEquals(1, adapter.observeGroups(otherTopicId).first().size)
        assertEquals(2, adapter.observeGroups(topicId).first().size)
    }

    @Test
    fun stimulusCategoryCapabilityLinksAnActiveCategory() = runBlocking {
        assertTrue(catalog.addCategory("ক্যাটাগরি লিঙ্ক"))
        val categoryId = catalog.observeCategories().first().first { it.name == "ক্যাটাগরি লিঙ্ক" }.categoryId

        val saved = adapter.saveGroup(topicId, input("উদ্দীপক ক্যাটাগরি", "প্রশ্ন ক্যাটাগরি"))
        val stimulusId = (saved as SaveResult.Saved).stimulusId!!

        assertTrue(adapter.setStimulusCategories(topicId, stimulusId, null, listOf(categoryId)))
        assertEquals(listOf(categoryId), adapter.observeGroups(topicId).first().single().stimulusCategoryIds)
    }
}
