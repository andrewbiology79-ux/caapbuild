package com.questionbank.app

import com.questionbank.app.domain.cqimport.ConceptWrite
import com.questionbank.app.domain.cqimport.ImportItemOutcome
import com.questionbank.app.domain.cqimport.ImportSaveReport
import com.questionbank.app.ui.question.importConceptLines
import com.questionbank.app.ui.question.importResultLine
import org.junit.Assert.assertEquals
import org.junit.Test

/** Plan ফ৪-ক-২: the words about the concept after "যুক্ত করুন". */
class ImportConceptResultTextTest {
    private fun added(name: String, concept: ConceptWrite) = ImportItemOutcome.Added(1, name, 2, concept)

    @Test
    fun countsAndOneLinePerAddedQuestion() {
        val report = ImportSaveReport(
            listOf(added("q1", ConceptWrite.Written(4, 2)), added("q2", ConceptWrite.None), added("q3", ConceptWrite.Skipped("কারণ"))),
        )
        assertEquals("৩টি প্রশ্ন যুক্ত হয়েছে · ১টিতে কনসেপ্টসহ · ১টিতে কনসেপ্ট যোগ হয়নি", importResultLine(report))
        assertEquals(
            listOf(
                "q1: প্রশ্ন ও কনসেপ্ট যোগ হয়েছে (৪টি অংশ, ২টি ছবি)",
                "q2: প্রশ্ন যোগ হয়েছে, কনসেপ্ট ছিল না",
                "q3: প্রশ্ন যোগ হয়েছে, কনসেপ্ট যোগ হয়নি: কারণ",
            ),
            importConceptLines(report),
        )
    }

    @Test
    fun aRunWithoutAnyConceptSaysNothingAboutConcepts() {
        val report = ImportSaveReport(listOf(added("q1", ConceptWrite.None)))
        assertEquals("১টি প্রশ্ন যুক্ত হয়েছে", importResultLine(report))
        assertEquals(emptyList<String>(), importConceptLines(report))
    }
}
