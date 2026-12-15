package com.questionbank.app

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqexport.CqExportBuilder
import com.questionbank.app.domain.cqexport.CqExportCard
import com.questionbank.app.domain.cqexport.CqExportZip
import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.FolderLoadResult
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.QuestionSolutionPart
import com.questionbank.app.domain.question.QuestionStimulusImage
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import java.io.File
import java.util.zip.ZipFile
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

/** The export is checked by reading it back with the real folder import. */
class CqExportTest {
    @get:Rule val temp = TemporaryFolder()

    private val text = "বেগ \$v = \\frac{s}{t}\$ \"ধ্রুব\"<br>পরের লাইন"

    private fun sub(label: CqLabel?, solution: List<QuestionSolutionPart> = emptyList()) = SavedSubQuestion(
        id = "s-${label?.letter}", label = label, marks = label?.marks ?: 1.0, text = text, shortAnswer = "উত্তর",
        rating = 5, boards = listOf(BoardTag("DHA", 2025), BoardTag("DHA", 2022)), categoryIds = listOf("cat"),
        orderedSolutionParts = solution,
    )

    private val card = CqExportCard(
        SavedGroup(
            stimulusId = "st", stimulusText = text, referenceText = "বই, পৃষ্ঠা ৩", stimulusRating = 4,
            stimulusBoards = listOf(BoardTag("RAJ", 2021)),
            stimulusImages = listOf(QuestionStimulusImage("a", "BOTTOM", 0)),
            subQuestions = listOf(
                sub(CqLabel.KA),
                sub(
                    CqLabel.GA,
                    listOf(QuestionSolutionPart("p1", "TEXT", 0, textContent = text), QuestionSolutionPart("p2", "IMAGE", 1, imageId = "b")),
                ),
            ),
        ),
        Concept(
            id = "c", groupKey = "s-st", categoryId = "cc", createdAt = 1, updatedAt = 1,
            parts = listOf(
                ConceptPart(ConceptPartKind.HEADING, text = "মূল সূত্র"),
                ConceptPart(ConceptPartKind.TEXT, text = text),
                ConceptPart(ConceptPartKind.IMAGE, imageId = "c"),
            ),
        ),
    )

    private fun jpeg(name: String) = temp.newFile(name).apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2, 3)) }

    @Test
    fun anExportedZipIsReadBackByTheFolderImport() {
        val files = mapOf("a" to jpeg("a"), "b" to jpeg("b"), "c" to jpeg("c"))
        val result = CqExportBuilder.build(listOf(card)) { CqExportZip.extensionOf(files[it]) }
        val zip = CqExportZip.write(result, { files[it] }, temp.newFolder("out"), "অধ্যায়")

        val folder = temp.newFolder("in")
        ZipFile(zip).use { z ->
            z.entries().asSequence().forEach { e -> File(folder, e.name).outputStream().use { z.getInputStream(e).copyTo(it) } }
        }
        val loaded = CqImportFolder.load(folder) as FolderLoadResult.Loaded
        assertEquals(0, loaded.document.errorCount)
        assertEquals(0, loaded.document.warningCount)
        assertEquals(3, loaded.images.size)

        val question = loaded.document.questions.single()
        val draft = CqImportDraftAdapter.toDraft(question) { it }.draft
        assertEquals(text, draft.stimulus)
        assertEquals("বই, পৃষ্ঠা ৩", draft.referenceText)
        assertEquals(listOf(text, "", text, ""), draft.texts)
        assertEquals(listOf("উত্তর", "", "উত্তর", ""), draft.answers)
        assertEquals(card.group.stimulusBoards, draft.stimulusBoards)
        assertEquals(setOf(BoardTag("DHA", 2025), BoardTag("DHA", 2022)), draft.boards[0].toSet())
        assertEquals("BOTTOM", draft.stimulusImages!!.single().placement)
        assertEquals(listOf("TEXT", "IMAGE"), draft.solutionPartsByLabel!![2].map { it.partType })
        assertEquals(3, question.concept!!.parts.size)
        assertFalse(result.json.contains("rating"))
        assertFalse(result.json.contains("category"))
    }

    @Test
    fun aMissingPictureIsLeftOutAndSaid() {
        val result = CqExportBuilder.build(listOf(card)) { null }
        assertEquals(1, result.questionCount)
        assertTrue(result.images.isEmpty())
        assertEquals(3, result.notes.size)
    }

    @Test
    fun anExistingZipIsNeverReplaced() {
        val result = CqExportBuilder.build(listOf(card)) { null }
        val folder = temp.newFolder("twice")
        val first = CqExportZip.write(result, { null }, folder, "নাম")
        val second = CqExportZip.write(result, { null }, folder, "নাম")
        assertEquals("নাম.zip", first.name)
        assertEquals("নাম (2).zip", second.name)
        assertEquals(2, folder.list()!!.size)
    }
}
