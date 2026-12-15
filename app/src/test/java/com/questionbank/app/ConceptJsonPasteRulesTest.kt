package com.questionbank.app

import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptJsonCategoryChoice
import com.questionbank.app.domain.concept.ConceptJsonCategoryMatch
import com.questionbank.app.domain.concept.ConceptJsonDraft
import com.questionbank.app.domain.concept.ConceptJsonPasteRules
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C6-খ: what the JSON paste dialog decides and says (pure rules; the dialog and the ViewModel only call them). */
class ConceptJsonPasteRulesTest {
    private val category = ConceptCategory("k1", "কঠিন", "#C62828", 0, archived = false)
    private val archived = ConceptCategory("k2", "পুরোনো", "#1565C0", 1, archived = true)
    private val draft = ConceptJsonDraft(
        categoryName = null,
        parts = listOf(
            ConceptPart(ConceptPartKind.HEADING, text = "হেডিং"),
            ConceptPart(ConceptPartKind.TEXT, text = "লেখা"),
            ConceptPart(ConceptPartKind.TEXT, text = "আরেক লেখা"),
        ),
    )

    private val none = ConceptJsonCategoryMatch.NoneNamed
    private val found = ConceptJsonCategoryMatch.Found(category)
    private val gone = ConceptJsonCategoryMatch.Archived(archived)
    private val missing = ConceptJsonCategoryMatch.Missing("নতুন")

    @Test
    fun aMissingCategoryOffersCreateAndWithoutAnArchivedOneOnlyWithoutAndTheRestNothing() {
        assertEquals(listOf(ConceptJsonCategoryChoice.CREATE, ConceptJsonCategoryChoice.WITHOUT), ConceptJsonPasteRules.choicesFor(missing))
        assertEquals(listOf(ConceptJsonCategoryChoice.WITHOUT), ConceptJsonPasteRules.choicesFor(gone))
        assertTrue(ConceptJsonPasteRules.choicesFor(none).isEmpty())
        assertTrue(ConceptJsonPasteRules.choicesFor(found).isEmpty())
        assertTrue(ConceptJsonPasteRules.choicesFor(null).isEmpty())
    }

    @Test
    fun onlyAMissingCategoryNeedsThePersonsPick() {
        assertTrue(ConceptJsonPasteRules.mustChoose(missing))
        assertFalse(ConceptJsonPasteRules.mustChoose(gone))
        assertFalse(ConceptJsonPasteRules.mustChoose(found))
        assertFalse(ConceptJsonPasteRules.mustChoose(none))
        assertFalse(ConceptJsonPasteRules.mustChoose(null))
    }

    @Test
    fun theChoiceThatGoesToTheImporterIsWithoutForAnArchivedCategoryTheClickForAMissingOneAndNothingElse() {
        assertEquals(ConceptJsonCategoryChoice.WITHOUT, ConceptJsonPasteRules.effectiveChoice(gone, null))
        // Even a stale CREATE can never reach an archived category (the importer would refuse it anyway).
        assertEquals(ConceptJsonCategoryChoice.WITHOUT, ConceptJsonPasteRules.effectiveChoice(gone, ConceptJsonCategoryChoice.CREATE))
        assertNull(ConceptJsonPasteRules.effectiveChoice(missing, null))
        assertEquals(ConceptJsonCategoryChoice.CREATE, ConceptJsonPasteRules.effectiveChoice(missing, ConceptJsonCategoryChoice.CREATE))
        assertEquals(ConceptJsonCategoryChoice.WITHOUT, ConceptJsonPasteRules.effectiveChoice(missing, ConceptJsonCategoryChoice.WITHOUT))
        assertNull(ConceptJsonPasteRules.effectiveChoice(found, ConceptJsonCategoryChoice.CREATE))
        assertNull(ConceptJsonPasteRules.effectiveChoice(none, ConceptJsonCategoryChoice.WITHOUT))
    }

    @Test
    fun aChoiceFromAnEarlierTextIsKeptOnlyWhenTheNewStateOffersIt() {
        assertEquals(ConceptJsonCategoryChoice.CREATE, ConceptJsonPasteRules.keepChoice(missing, ConceptJsonCategoryChoice.CREATE))
        assertNull(ConceptJsonPasteRules.keepChoice(gone, ConceptJsonCategoryChoice.CREATE))
        assertNull(ConceptJsonPasteRules.keepChoice(found, ConceptJsonCategoryChoice.WITHOUT))
        assertNull(ConceptJsonPasteRules.keepChoice(missing, null))
    }

    @Test
    fun addNeedsACleanPasteAKnownCategoryStateAndNothingRunning() {
        assertTrue(ConceptJsonPasteRules.canSubmit(draft, none, null, busy = false))
        assertTrue(ConceptJsonPasteRules.canSubmit(draft, found, null, busy = false))
        assertTrue(ConceptJsonPasteRules.canSubmit(draft, gone, null, busy = false))
        assertFalse("a faulty or empty paste has no draft", ConceptJsonPasteRules.canSubmit(null, none, null, busy = false))
        assertFalse("the category state is not read yet", ConceptJsonPasteRules.canSubmit(draft, null, null, busy = false))
        assertFalse("a save is already running", ConceptJsonPasteRules.canSubmit(draft, none, null, busy = true))
    }

    @Test
    fun aMissingCategoryBlocksAddUntilThePersonPicks() {
        assertFalse(ConceptJsonPasteRules.canSubmit(draft, missing, null, busy = false))
        assertTrue(ConceptJsonPasteRules.canSubmit(draft, missing, ConceptJsonCategoryChoice.CREATE, busy = false))
        assertTrue(ConceptJsonPasteRules.canSubmit(draft, missing, ConceptJsonCategoryChoice.WITHOUT, busy = false))
    }

    @Test
    fun theCountsLineCountsHeadingsAndTextsInBengaliDigits() {
        assertEquals("১টি হেডিং, ২টি লেখা", ConceptJsonPasteRules.countsLine(draft))
    }

    @Test
    fun theCategoryLineSaysWhatWillHappenInEveryState() {
        assertNull(ConceptJsonPasteRules.categoryLine(null))
        assertTrue(ConceptJsonPasteRules.categoryLine(none)!!.contains("ক্যাটাগরিহীন"))
        assertEquals("ক্যাটাগরি: কঠিন", ConceptJsonPasteRules.categoryLine(found))
        val archivedLine = ConceptJsonPasteRules.categoryLine(gone)!!
        assertTrue(archivedLine.contains("পুরোনো") && archivedLine.contains("আর্কাইভ") && archivedLine.contains("ক্যাটাগরিহীন"))
        val missingLine = ConceptJsonPasteRules.categoryLine(missing)!!
        assertTrue(missingLine.contains("নতুন") && missingLine.contains("নেই"))
    }

    @Test
    fun theChoiceLabelsNameTheCategory() {
        assertTrue(ConceptJsonPasteRules.choiceLabel(ConceptJsonCategoryChoice.CREATE, "নতুন").contains("\"নতুন\""))
        assertTrue(ConceptJsonPasteRules.choiceLabel(ConceptJsonCategoryChoice.WITHOUT, "নতুন").contains("ক্যাটাগরিহীন"))
    }

    @Test
    fun theReplaceTextSaysThatThePicturesGoToo() {
        assertTrue(ConceptJsonPasteRules.REPLACE_TEXT.contains("ছবি"))
        assertTrue(ConceptJsonPasteRules.REPLACE_TEXT.contains("ফেরানো যাবে না"))
    }

    @Test
    fun theDoneMessageMentionsANewCategoryOnlyWhenThePasteMadeOne() {
        assertEquals("কনসেপ্ট যোগ হয়েছে।", ConceptJsonPasteRules.doneText(null))
        assertTrue(ConceptJsonPasteRules.doneText("নতুন").contains("\"নতুন\""))
    }
}
