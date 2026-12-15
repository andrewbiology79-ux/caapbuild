package com.questionbank.app

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.cqexport.CqSelectedExport
import com.questionbank.app.domain.question.CqLabel
import com.questionbank.app.domain.question.SavedGroup
import com.questionbank.app.domain.question.SavedSubQuestion
import java.util.zip.ZipFile
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class CqSelectedExportTest {
    @get:Rule val temp = TemporaryFolder()

    @Test
    fun eachCardGetsItsOwnConceptAndPictures() = runBlocking {
        fun group(id: String) = SavedGroup(null, "", listOf(SavedSubQuestion(id, CqLabel.KA, 1.0, "প্রশ্ন $id", "")))
        val picture = temp.newFile("p").apply { writeBytes(byteArrayOf(0xFF.toByte(), 0xD8.toByte(), 1, 2)) }
        val asked = ArrayList<String>()

        val saved = CqSelectedExport.run(
            groups = listOf(group("one"), group("two")),
            loadConcept = { key ->
                asked += key
                if (key == "q-two") Concept("c", key, null, listOf(ConceptPart(ConceptPartKind.IMAGE, imageId = "i")), 1, 1) else null
            },
            imageFile = { picture },
            folder = temp.newFolder("out"),
            name = "টাইপ",
        )

        assertEquals(listOf("q-one", "q-two"), asked)
        assertEquals(2, saved.questionCount)
        val entries = ZipFile(saved.file).use { zip -> zip.entries().asSequence().map { it.name }.toList() }
        assertEquals(listOf("questions.json", "q02_concept_1.jpg"), entries)
    }
}
