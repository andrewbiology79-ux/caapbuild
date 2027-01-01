package com.questionbank.app

import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ShortImportQuestion
import com.questionbank.app.domain.cqimport.ShortImportVariant
import com.questionbank.app.domain.cqimport.planShortImport
import com.questionbank.app.domain.question.BoardItem
import org.junit.Assert.assertEquals
import org.junit.Test

class ShortImportPlanTest {
    private val question = ShortImportQuestion(
        "k01", "ka", listOf(ShortImportVariant("প্রশ্ন", listOf(ImportBoardRef("সম্ভাব্য", listOf(2026))), emptyList())), emptyList(),
    )

    @Test fun anUnknownBoardHoldsTheQuestionBack() {
        val plan = planShortImport(listOf(question), emptyList())
        assertEquals(0, plan.cards.size)
        assertEquals(listOf("সম্ভাব্য"), plan.unknownBoards)
    }

    @Test fun aKnownBoardMakesACard() {
        val plan = planShortImport(listOf(question), listOf(BoardItem("সম্ভাব্য", "সম্ভাব্য", true, false)))
        assertEquals("KA", plan.cards.single().kind)
        assertEquals(2026, plan.cards.single().tags.single().single().year)
    }
}
