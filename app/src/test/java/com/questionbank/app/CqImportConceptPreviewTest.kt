package com.questionbank.app

import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.CqImportPreview
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.PreviewConcept
import com.questionbank.app.domain.cqimport.PreviewItem
import com.questionbank.app.ui.question.importSummaryLine
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan ফ৩: what the preview says about concepts. A concept never changes whether a question can be added. */
class CqImportConceptPreviewTest {
    private val concept = ""","concept":[{"heading":"শিরোনাম"},{"text":"লেখা"}]"""
    private val stimulus = ""","stimulus":{"text":"উদ্দীপক"}"""

    private fun items(vararg bodies: String): List<PreviewItem> {
        val questions = bodies.mapIndexed { i, b -> """{"id":"q${i + 1}"$b}""" }.joinToString(",")
        val r = CqImportParser.parse("""{"version":1,"questions":[$questions]}""") as ImportParseResult.Success
        return CqImportPreview.buildAll(r.document) { BoardResolution.Dropped }
    }

    private val ka = ""","ka":{"text":"প্রশ্ন ক"}"""
    private val kha = ""","kha":{"text":"প্রশ্ন খ"}"""

    @Test fun noneReadyAndDroppedAreToldApartAndAllCanBeAdded() {
        val list = items(ka, ka + concept, ka + ""","concept":5""")
        assertEquals(PreviewConcept.None, list[0].concept)
        assertTrue(list[1].concept is PreviewConcept.Ready)
        assertEquals(PreviewConcept.Dropped, list[2].concept)
        assertTrue(list.all { it.canAdd })
        val counts = CqImportPreview.counts(list)
        assertEquals(1, counts.conceptDropped)
        assertTrue(importSummaryLine(counts).endsWith("১টির কনসেপ্ট বাদ যাবে"))
    }

    @Test fun severalBlocksWithoutAStimulusDropTheConceptWithAWarning() {
        val item = items(ka + kha + concept).single()
        assertEquals(PreviewConcept.Dropped, item.concept)
        assertTrue(CqImportPreview.CONCEPT_NO_SINGLE_CARD in item.warnings)
        assertTrue(item.canAdd)
    }

    @Test fun oneBlockOrAStimulusKeepsTheConcept() {
        val list = items(ka + concept, stimulus + ka + kha + concept)
        assertTrue(list.all { it.concept is PreviewConcept.Ready && it.warnings.isEmpty() })
    }

    @Test fun editingKeepsTheConceptAndRemovingTakesItAlong() {
        val item = items(stimulus + ka + concept).single()
        val edited = CqImportPreview.withEditedDraft(item, item.draft.draft, emptySet())
        assertEquals(item.concept, edited.concept)
        val split = CqImportPreview.split(listOf(edited), setOf(edited.draft.source.index))
        assertEquals(item.concept, split.removed.single().concept)
    }
}
