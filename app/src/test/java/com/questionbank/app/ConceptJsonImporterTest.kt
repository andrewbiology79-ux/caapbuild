package com.questionbank.app

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptBadge
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.concept.ConceptJsonCategories
import com.questionbank.app.domain.concept.ConceptJsonCategoryChoice
import com.questionbank.app.domain.concept.ConceptJsonCategoryMatch
import com.questionbank.app.domain.concept.ConceptJsonDraft
import com.questionbank.app.domain.concept.ConceptJsonImporter
import com.questionbank.app.domain.concept.ConceptJsonOutcome
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPalette
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.concept.ConceptSaveResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.emptyFlow
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C6-ক: category matching and the apply step of the concept JSON paste, on a fake repository (no Room). */
class ConceptJsonImporterTest {
    private class FakeRepo(
        val categories: MutableList<ConceptCategory> = mutableListOf(),
        var cardPresent: Boolean = true,
        var existing: Concept? = null,
        var saveResult: (String?) -> ConceptSaveResult = { ConceptSaveResult.Saved("concept-1") },
    ) : ConceptRepository {
        var savedCategoryId: String? = "unset"
        var savedParts: List<ConceptPart> = emptyList()
        var saveCalls = 0
        val deletedCategories = mutableListOf<String>()
        var addFails = false

        override fun observeBadges(containerId: String): Flow<Map<String, ConceptBadge>> = emptyFlow()
        override fun observePage(containerId: String): Flow<List<ConceptPageCard>> = emptyFlow()
        override fun observeLevel(subjectId: String?, chapterId: String?, topicId: String?): Flow<List<ConceptPageCard>> = emptyFlow()
        override suspend fun load(groupKey: String): Concept? = existing
        override suspend fun cardExists(groupKey: String): Boolean = cardPresent
        override suspend fun save(groupKey: String, parts: List<ConceptPart>, categoryId: String?): ConceptSaveResult {
            saveCalls++
            savedParts = parts
            savedCategoryId = categoryId
            return saveResult(categoryId)
        }
        override suspend fun delete(groupKey: String): Boolean = true
        override suspend fun activeCategories(): List<ConceptCategory> = categories.filter { !it.archived }
        override suspend fun allCategories(): List<ConceptCategory> = categories.toList()
        override suspend fun addCategory(name: String, color: String): ConceptCategoryResult {
            if (addFails) return ConceptCategoryResult.Failed("disk")
            val made = ConceptCategory("cat-${categories.size + 1}", name, color, categories.size.toLong(), false)
            categories += made
            return ConceptCategoryResult.Done(made)
        }
        override suspend fun updateCategory(id: String, name: String, color: String): ConceptCategoryResult = error("not used")
        override suspend fun setCategoryArchived(id: String, archived: Boolean): Boolean = error("not used")
        override suspend fun reorderCategories(orderedIds: List<String>): Boolean = error("not used")
        override fun observeContainerBadge(containerId: String) = kotlinx.coroutines.flow.flowOf<com.questionbank.app.domain.concept.ConceptBadge?>(null)
        override suspend fun conceptCountInCategory(id: String): Int = 0
        override suspend fun deleteCategory(id: String): Boolean {
            deletedCategories += id
            return categories.removeAll { it.id == id }
        }
    }

    private fun category(id: String, name: String, color: String = "#2E7D32", archived: Boolean = false) =
        ConceptCategory(id, name, color, 0L, archived)

    private fun draft(category: String?) = ConceptJsonDraft(
        categoryName = category,
        parts = listOf(
            ConceptPart(ConceptPartKind.HEADING, text = "সূত্র"),
            ConceptPart(ConceptPartKind.TEXT, text = "লেখা"),
        ),
    )

    private fun apply(repo: FakeRepo, draft: ConceptJsonDraft, choice: ConceptJsonCategoryChoice? = null): ConceptJsonOutcome =
        runBlocking { ConceptJsonImporter(repo).apply("s-1", draft, choice) }

    @Test
    fun matchingFindsActiveArchivedMissingAndNoneNamed() {
        val all = listOf(category("a", "কঠিন"), category("b", "পুরোনো", archived = true))
        assertEquals(ConceptJsonCategoryMatch.NoneNamed, ConceptJsonCategories.match(null, all))
        assertEquals(ConceptJsonCategoryMatch.NoneNamed, ConceptJsonCategories.match("   ", all))
        assertEquals(ConceptJsonCategoryMatch.Found(all[0]), ConceptJsonCategories.match("কঠিন", all))
        assertEquals(ConceptJsonCategoryMatch.Found(all[0]), ConceptJsonCategories.match("  কঠিন ", all))
        assertEquals(ConceptJsonCategoryMatch.Archived(all[1]), ConceptJsonCategories.match("পুরোনো", all))
        assertEquals(ConceptJsonCategoryMatch.Missing("নতুন"), ConceptJsonCategories.match("নতুন", all))
    }

    @Test
    fun theNewCategoryColourIsTheFirstPaletteColourNobodyUses() {
        assertEquals(ConceptPalette.colors[0], ConceptJsonCategories.nextFreeColor(emptyList()))
        val used = listOf(category("a", "ক", ConceptPalette.colors[0].lowercase()), category("b", "খ", ConceptPalette.colors[1]))
        assertEquals(ConceptPalette.colors[2], ConceptJsonCategories.nextFreeColor(used))
        val every = ConceptPalette.colors.mapIndexed { i, c -> category("c$i", "n$i", c) }
        assertEquals(ConceptPalette.colors[0], ConceptJsonCategories.nextFreeColor(every))
    }

    @Test
    fun anExistingActiveCategoryIsUsedWithoutAskingAndNothingIsCreated() {
        val repo = FakeRepo(categories = mutableListOf(category("a", "কঠিন")))
        val outcome = apply(repo, draft("কঠিন"))
        assertEquals(ConceptJsonOutcome.Added("concept-1", createdCategory = false), outcome)
        assertEquals("a", repo.savedCategoryId)
        assertEquals(1, repo.categories.size)
        assertEquals(2, repo.savedParts.size)
    }

    @Test
    fun noCategoryNamedSavesWithoutACategory() {
        val repo = FakeRepo()
        assertTrue(apply(repo, draft(null)) is ConceptJsonOutcome.Added)
        assertNull(repo.savedCategoryId)
    }

    @Test
    fun aMissingCategoryIsNeverCreatedByItselfAndNothingIsSaved() {
        val repo = FakeRepo()
        val outcome = apply(repo, draft("নতুন"))
        assertEquals(ConceptJsonOutcome.NeedsChoice(ConceptJsonCategoryMatch.Missing("নতুন")), outcome)
        assertEquals(0, repo.saveCalls)
        assertTrue(repo.categories.isEmpty())
    }

    @Test
    fun chooseCreateMakesTheCategoryAndUsesIt() {
        val repo = FakeRepo()
        val outcome = apply(repo, draft("নতুন"), ConceptJsonCategoryChoice.CREATE)
        assertEquals(ConceptJsonOutcome.Added("concept-1", createdCategory = true), outcome)
        assertEquals(1, repo.categories.size)
        assertEquals("নতুন", repo.categories[0].name)
        assertEquals(ConceptPalette.colors[0], repo.categories[0].color)
        assertEquals(repo.categories[0].id, repo.savedCategoryId)
    }

    @Test
    fun chooseWithoutKeepsTheConceptCategoryFreeAndCreatesNothing() {
        val repo = FakeRepo()
        val outcome = apply(repo, draft("নতুন"), ConceptJsonCategoryChoice.WITHOUT)
        assertEquals(ConceptJsonOutcome.Added("concept-1", createdCategory = false), outcome)
        assertNull(repo.savedCategoryId)
        assertTrue(repo.categories.isEmpty())
    }

    @Test
    fun anArchivedCategoryIsNotReusedSilentlyAndCannotBeChosenToCreate() {
        val archived = category("b", "পুরোনো", archived = true)
        val repo = FakeRepo(categories = mutableListOf(archived))
        assertEquals(ConceptJsonOutcome.NeedsChoice(ConceptJsonCategoryMatch.Archived(archived)), apply(repo, draft("পুরোনো")))
        assertEquals(0, repo.saveCalls)
        // CREATE would clash with the archived name, so it is not offered: only WITHOUT goes on.
        assertTrue(apply(repo, draft("পুরোনো"), ConceptJsonCategoryChoice.CREATE) is ConceptJsonOutcome.NeedsChoice)
        assertEquals(0, repo.saveCalls)
        assertTrue(apply(repo, draft("পুরোনো"), ConceptJsonCategoryChoice.WITHOUT) is ConceptJsonOutcome.Added)
        assertNull(repo.savedCategoryId)
        assertEquals(1, repo.categories.size)
    }

    @Test
    fun aFailedSaveRemovesTheCategoryThatWasMadeForThisPaste() {
        val repo = FakeRepo(saveResult = { ConceptSaveResult.Failed("disk full") })
        val outcome = apply(repo, draft("নতুন"), ConceptJsonCategoryChoice.CREATE)
        assertEquals(ConceptJsonOutcome.Failed("disk full"), outcome)
        assertEquals(1, repo.deletedCategories.size)
        assertTrue(repo.categories.isEmpty())
    }

    @Test
    fun aFailedSaveLeavesAnExistingCategoryAlone() {
        val repo = FakeRepo(categories = mutableListOf(category("a", "কঠিন")), saveResult = { ConceptSaveResult.Failed("x") })
        assertTrue(apply(repo, draft("কঠিন")) is ConceptJsonOutcome.Failed)
        assertTrue(repo.deletedCategories.isEmpty())
        assertEquals(1, repo.categories.size)
    }

    @Test
    fun aCategoryThatCannotBeMadeStopsBeforeAnySave() {
        val repo = FakeRepo().also { it.addFails = true }
        val outcome = apply(repo, draft("নতুন"), ConceptJsonCategoryChoice.CREATE)
        assertTrue(outcome is ConceptJsonOutcome.Failed)
        assertEquals(0, repo.saveCalls)
    }

    @Test
    fun aMissingCardWritesNothing() {
        val repo = FakeRepo(cardPresent = false)
        assertEquals(ConceptJsonOutcome.CardMissing, apply(repo, draft("নতুন"), ConceptJsonCategoryChoice.CREATE))
        assertEquals(0, repo.saveCalls)
        assertTrue(repo.categories.isEmpty())
    }

    @Test
    fun everySaveRefusalBecomesAnOutcomeThatSaysNothingWasSaved() {
        assertEquals(ConceptJsonOutcome.Empty, apply(FakeRepo(saveResult = { ConceptSaveResult.Empty }), draft(null)))
        assertEquals(ConceptJsonOutcome.CardMissing, apply(FakeRepo(saveResult = { ConceptSaveResult.CardMissing }), draft(null)))
        assertTrue(apply(FakeRepo(saveResult = { ConceptSaveResult.CategoryMissing }), draft(null)) is ConceptJsonOutcome.Failed)
        assertTrue(apply(FakeRepo(saveResult = { ConceptSaveResult.ImageMissing }), draft(null)) is ConceptJsonOutcome.Failed)
        assertTrue(ConceptJsonImporter.problemText(ConceptJsonOutcome.Empty).contains("কিছু সংরক্ষণ হয়নি"))
    }

    @Test
    fun aThrownRepositoryErrorBecomesFailedNotACrash() {
        val repo = FakeRepo(saveResult = { throw IllegalStateException("boom") })
        val outcome = apply(repo, draft(null))
        assertEquals(ConceptJsonOutcome.Failed("boom"), outcome)
    }

    @Test
    fun cardHasConceptReflectsTheStoredConcept() {
        val stored = Concept("c", "s-1", null, listOf(ConceptPart(ConceptPartKind.TEXT, text = "ক")), 1L, 1L)
        assertFalse(runBlocking { ConceptJsonImporter(FakeRepo()).cardHasConcept("s-1") })
        assertTrue(runBlocking { ConceptJsonImporter(FakeRepo(existing = stored)).cardHasConcept("s-1") })
    }
}
