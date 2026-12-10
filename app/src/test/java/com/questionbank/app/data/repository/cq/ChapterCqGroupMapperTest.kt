package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.dao.ChapterCqPaperCategoryUsageDb
import com.questionbank.app.data.local.dao.ChapterCqQuestionCardDb
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.domain.question.CqLabel
import org.junit.Assert.*
import org.junit.Test

class ChapterCqGroupMapperTest {
    @Test
    fun `maps stimulus group in label order with all batch metadata`() {
        val rows = listOf(
            card("q-gha", "s-1", "ঘ", rating = 5),
            card("q-ka", "s-1", "ক", rating = 3),
            card("q-single", null, "খ", rating = null),
            card("q-kha", "s-1", "খ", rating = 4),
        )
        val mapped = ChapterCqGroupMapper.map(
            rows = rows,
            questionBoards = mapOf(
                "q-ka" to listOf(ChapterCqQuestionBoardsEntity("b1", "q-ka", "DHA", 2024, 0)),
            ),
            questionCategories = mapOf(
                "q-ka" to listOf(ChapterCqQuestionCategoryLinksEntity("q-ka", "cat-a", 10)),
            ),
            solutionParts = mapOf(
                "q-ka" to listOf(
                    part("p2", "q-ka", 1, "IMAGE", null, "img-sol"),
                    part("p1", "q-ka", 0, "TEXT", "সমাধান", null),
                ),
            ),
            paperUsages = mapOf(
                "q-ka" to listOf(
                    paper("q-ka", "p-old", "পুরোনো", "cat-1", "পরীক্ষা", 5),
                    paper("q-kha", "p-new", "নতুন", "cat-1", "পরীক্ষা", 20),
                    paper("q-gha", "p-other", "অন্য", "cat-2", "মডেল", 10),
                ),
            ),
            stimulusBoards = mapOf(
                "s-1" to listOf(ChapterCqStimulusBoardsEntity("sb1", "s-1", "DHA", 2023, 0)),
            ),
            stimulusImages = mapOf("s-1" to listOf(com.questionbank.app.domain.question.QuestionStimulusImage("img-stim", "TOP", 0, 800, 600))),
            stimulusReferences = mapOf("s-1" to "উৎস তথ্য"),
        )

        assertEquals(2, mapped.size)
        val group = mapped.first()
        assertEquals("s-1", group.stimulusId)
        assertEquals(listOf(CqLabel.KA, CqLabel.KHA, CqLabel.GHA), group.subQuestions.map { it.label })
        assertEquals(listOf("qt_knowledge", "qt_comprehension", "qt_higher_order"), group.subQuestions.map { it.questionTypeId })
        assertEquals("উৎস তথ্য", group.referenceText)
        assertEquals(800L, group.stimulusImages.single().width)
        assertEquals("DHA", group.stimulusBoards.single().boardCode)
        assertEquals(listOf("cat-a"), group.subQuestions.first().categoryIds)
        assertEquals(listOf("সমাধান"), group.subQuestions.first().solutionParts)
        assertEquals(listOf("TEXT", "IMAGE"), group.subQuestions.first().orderedSolutionParts.map { it.partType })
        assertEquals(setOf("cat-1", "cat-2"), group.paperUsages.map { it.categoryId }.toSet())
        assertEquals("p-new", group.paperUsages.first { it.categoryId == "cat-1" }.paperId)
        assertEquals(4, group.unfilteredFallbackRating)

        val single = mapped.last()
        assertNull(single.stimulusId)
        assertEquals(1, single.subQuestions.size)
        assertNull(single.unfilteredFallbackRating)
    }

    @Test
    fun `preserves unknown label instead of silently coercing it`() {
        val mapped = ChapterCqGroupMapper.map(listOf(card("q-x", null, "অজানা")))
        assertNull(mapped.single().subQuestions.single().label)
        assertEquals("", mapped.single().subQuestions.single().questionTypeId)
    }

    @Test
    fun `fallback rating rounds an exact half up as rule U-1 states`() {
        fun fallback(vararg ratings: Long): Int? = ChapterCqGroupMapper.map(
            ratings.mapIndexed { index, rating -> card("q-$index", "s-tie", listOf("ক", "খ", "গ", "ঘ")[index], rating = rating) },
        ).single().unfilteredFallbackRating

        assertEquals(3, fallback(2, 3))
        assertEquals(5, fallback(4, 5))
        assertEquals(2, fallback(1, 2))
        assertEquals(4, fallback(3, 4, 5))
        assertEquals(3, fallback(3))
    }

    private fun card(id: String, stimulusId: String?, label: String, rating: Long? = null) =
        ChapterCqQuestionCardDb(id, stimulusId, if (stimulusId == null) null else "উদ্দীপক", label, 1.0, "প্রশ্ন $label", "উত্তর", rating, null)

    private fun part(id: String, questionId: String, position: Long, type: String, text: String?, imageId: String?) =
        ChapterCqSolutionPartsEntity(id, questionId, position, type, text, imageId, 1)

    private fun paper(questionId: String, paperId: String, title: String, categoryId: String, categoryName: String, linkedAt: Long) =
        ChapterCqPaperCategoryUsageDb(questionId, paperId, "পরীক্ষা", title, categoryId, categoryName, linkedAt)
}
