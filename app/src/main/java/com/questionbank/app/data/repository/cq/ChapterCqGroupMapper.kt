package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.dao.ChapterCqPaperCategoryUsageDb
import com.questionbank.app.data.local.dao.ChapterCqQuestionCardDb
import com.questionbank.app.data.local.entity.*
import com.questionbank.app.domain.question.*
import kotlin.math.round

/** Pure mapper for Chapter CQ card rows. It deliberately does not read Type CQ tables or repositories. */
object ChapterCqGroupMapper {
    fun map(
        rows: List<ChapterCqQuestionCardDb>,
        questionBoards: Map<String, List<ChapterCqQuestionBoardsEntity>> = emptyMap(),
        questionCategories: Map<String, List<ChapterCqQuestionCategoryLinksEntity>> = emptyMap(),
        solutionParts: Map<String, List<ChapterCqSolutionPartsEntity>> = emptyMap(),
        paperUsages: Map<String, List<ChapterCqPaperCategoryUsageDb>> = emptyMap(),
        stimulusBoards: Map<String, List<ChapterCqStimulusBoardsEntity>> = emptyMap(),
        stimulusImages: Map<String, List<QuestionStimulusImage>> = emptyMap(),
        stimulusReferences: Map<String, String> = emptyMap(),
        stimulusCategories: Map<String, List<String>> = emptyMap(),
    ): List<SavedGroup> {
        if (rows.isEmpty()) return emptyList()

        val buckets = LinkedHashMap<String, MutableList<ChapterCqQuestionCardDb>>()
        rows.forEach { row ->
            val key = row.stimulusId ?: "single:${row.questionId}"
            buckets.getOrPut(key) { ArrayList() }.add(row)
        }

        return buckets.values.map { unsorted ->
            val sorted = unsorted.sortedWith(
                compareBy<ChapterCqQuestionCardDb> { CqLabel.fromLetter(it.label)?.sortOrder ?: 9 }
                    .thenBy { it.questionId },
            )
            val first = sorted.first()
            val stimulusId = first.stimulusId
            val questions = sorted.map { row ->
                val label = CqLabel.fromLetter(row.label)
                val parts = solutionParts[row.questionId].orEmpty()
                    .sortedWith(compareBy<ChapterCqSolutionPartsEntity> { it.position }.thenBy { it.partId })
                    .map { part ->
                        QuestionSolutionPart(
                            partId = part.partId,
                            partType = part.partType,
                            position = part.position,
                            textContent = part.textContent,
                            imageId = part.imageId,
                        )
                    }
                SavedSubQuestion(
                    id = row.questionId,
                    label = label,
                    marks = row.marks,
                    text = row.questionText,
                    shortAnswer = row.shortAnswer,
                    rating = row.rating?.toInt(),
                    boards = questionBoards[row.questionId].orEmpty()
                        .sortedWith(compareBy<ChapterCqQuestionBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
                        .map { BoardTag(it.boardCode, it.year.toInt()) },
                    // Chapter CQ has no question_type_id column. The fixed label carries its display/sort type.
                    questionTypeId = label?.typeId.orEmpty(),
                    solutionParts = parts.filter { it.partType == "TEXT" }.mapNotNull { it.textContent },
                    categoryIds = questionCategories[row.questionId].orEmpty()
                        .sortedWith(compareBy<ChapterCqQuestionCategoryLinksEntity> { it.assignedAt }.thenBy { it.categoryId })
                        .map { it.categoryId },
                    orderedSolutionParts = parts,
                )
            }
            val fallbackRatings = sorted.mapNotNull { it.rating?.toInt() }
            val paperCategoryUsages = latestPaperCategoryUsages(
                questions.flatMap { question ->
                    paperUsages[question.id].orEmpty().map { usage ->
                        PaperUsage(
                            paperId = usage.paperId,
                            shortName = usage.shortName,
                            title = usage.title,
                            categoryId = usage.categoryId,
                            categoryName = usage.categoryName,
                            linkedAt = usage.linkedAt,
                        )
                    }
                },
            )
            SavedGroup(
                stimulusId = stimulusId,
                stimulusText = first.stimulusText.orEmpty(),
                subQuestions = questions,
                stimulusRating = first.stimulusRating?.toInt(),
                stimulusBoards = stimulusId?.let { stimulusBoards[it] }.orEmpty()
                    .sortedWith(compareBy<ChapterCqStimulusBoardsEntity> { it.sortOrder }.thenBy { it.year }.thenBy { it.boardCode })
                    .map { BoardTag(it.boardCode, it.year.toInt()) },
                referenceText = stimulusId?.let { stimulusReferences[it] }.orEmpty(),
                stimulusImages = stimulusId?.let { stimulusImages[it] }.orEmpty()
                    .sortedWith(compareBy<QuestionStimulusImage> { it.position }.thenBy { it.imageId }),
                unfilteredFallbackRating = fallbackRatings.takeIf { it.isNotEmpty() }
                    ?.let { round(it.average()).toInt() }, // ties-to-even, same as Type CQ (plan S1)
                paperUsages = paperCategoryUsages,
                stimulusCategoryIds = stimulusId?.let { stimulusCategories[it] }.orEmpty(),
            )
        }
    }
}
