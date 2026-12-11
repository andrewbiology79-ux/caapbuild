package com.questionbank.app.data.repository.cq

import com.questionbank.app.domain.cq.*
import com.questionbank.app.domain.question.*
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.runBlocking
import org.junit.Assert.*
import org.junit.Test

/** T3-1: every Type-repository call reaches the Chapter store 1:1. T3-2: legacy draft methods are inert. */
class ChapterCqQuestionRepositoryAdapterTest {
    private class FakeStore : CqQuestionEditorStore, CqQuestionSearchStore, CqQuestionClipboardStore, CqStimulusCategoryStore {
        val calls = mutableListOf<String>()
        private val group = SavedGroup(null, "", emptyList())
        override fun observeGroups(containerId: String): Flow<List<SavedGroup>> { calls += "observeGroups:$containerId"; return flowOf(listOf(group)) }
        override fun observeBoards(): Flow<List<BoardItem>> { calls += "observeBoards"; return flowOf(emptyList()) }
        override fun observeCategories(): Flow<List<CqCategory>> { calls += "observeCategories"; return flowOf(emptyList()) }
        override fun observeQuestionTypes(): Flow<List<CqQuestionTypeOption>> { calls += "observeQuestionTypes"; return flowOf(emptyList()) }
        override suspend fun loadGroup(containerId: String, groupKey: String): SavedGroup? { calls += "loadGroup:$containerId:$groupKey"; return group }
        override suspend fun deleteGroup(containerId: String, groupKey: String): Boolean { calls += "deleteGroup:$containerId:$groupKey"; return true }
        override suspend fun deleteGroups(containerId: String, groupKeys: List<String>): Boolean { calls += "deleteGroups:$containerId:${groupKeys.joinToString(",")}"; return true }
        override suspend fun addCustomBoard(rawCode: String, rawName: String): AddBoardResult { calls += "addCustomBoard:$rawCode:$rawName"; return AddBoardResult.BadCode }
        override suspend fun addBoardByName(rawName: String): AddBoardResult { calls += "addBoardByName:$rawName"; return AddBoardResult.BadName }
        override suspend fun saveGroup(containerId: String, input: QuestionGroupInput): SaveResult { calls += "saveGroup:$containerId:${input.topicId}"; return SaveResult.Failed("fake") }
        override suspend fun updateGroup(containerId: String, input: GroupEditInput): UpdateResult { calls += "updateGroup:$containerId:${input.topicId}"; return UpdateResult.NoChange }
        override suspend fun search(containerId: String, rawQuery: String, filter: BoardFilter?, sourceGroups: List<SavedGroup>?): SearchOutcome {
            calls += "search:$containerId:$rawQuery"; return SearchOutcome.Failed("fake")
        }
        override suspend fun duplicateGroup(containerId: String, groupKey: String): SaveResult { calls += "duplicate:$containerId:$groupKey"; return SaveResult.Failed("fake") }
        override suspend fun copyGroupToContainer(sourceContainerId: String, groupKey: String, targetContainerId: String): SaveResult {
            calls += "copy:$sourceContainerId:$groupKey:$targetContainerId"; return SaveResult.Failed("fake")
        }
        override suspend fun setStimulusCategories(containerId: String, stimulusId: String?, singleQuestionId: String?, categoryIds: List<String>): Boolean {
            calls += "setCategories:$containerId:$stimulusId:$singleQuestionId:${categoryIds.joinToString(",")}"; return true
        }
    }

    private fun adapter(store: FakeStore) = ChapterCqQuestionRepositoryAdapter(store, store, store, store) { flowOf(emptyList()) }

    @Test fun readsWritesAndClipboardGoToTheChapterStoreOneToOne() = runBlocking {
        val store = FakeStore()
        val a = adapter(store)
        a.observeGroups("ch1")
        a.loadGroup("ch1", "s-x")
        a.deleteGroup("ch1", "s-x")
        a.deleteGroups("ch1", listOf("s-a", "q-b"))
        a.duplicateGroup("ch1", "s-x")
        a.copyGroupToTopic("ch1", "s-x", "ch2")
        a.setStimulusCategories("ch1", "x", null, listOf("c1", "c2"))
        a.search("ch1", "word", null, null)
        a.observeBoards()
        a.addCustomBoard("ABC", "Name")
        a.addBoardByName("Name")
        assertEquals(
            listOf(
                "observeGroups:ch1", "loadGroup:ch1:s-x", "deleteGroup:ch1:s-x", "deleteGroups:ch1:s-a,q-b",
                "duplicate:ch1:s-x", "copy:ch1:s-x:ch2", "setCategories:ch1:x:null:c1,c2", "search:ch1:word",
                "observeBoards", "addCustomBoard:ABC:Name", "addBoardByName:Name",
            ),
            store.calls,
        )
    }

    @Test fun saveAndUpdateUseTheContainerFromTheInput() = runBlocking {
        val store = FakeStore()
        val a = adapter(store)
        a.saveGroup(QuestionGroupInput(topicId = "ch9", stimulusText = "", subQuestions = emptyList()))
        a.updateGroup(GroupEditInput(topicId = "ch9", groupKey = "s-x", stimulusText = "", subQuestions = emptyList()))
        assertEquals(listOf("saveGroup:ch9:ch9", "updateGroup:ch9:ch9"), store.calls)
    }

    @Test fun legacyDraftMethodsAreInertAndTouchNoStore() = runBlocking {
        val store = FakeStore()
        val a = adapter(store)
        assertNull(a.loadDraft("ch1"))
        assertNull(a.loadEditDraft("s-x"))
        a.saveDraft("ch1", DraftText(stimulus = "x"))
        a.saveEditDraft("s-x", DraftText(stimulus = "x"))
        a.discardEditDraft("s-x")
        assertEquals(emptyList<String>(), store.calls)
    }
}
