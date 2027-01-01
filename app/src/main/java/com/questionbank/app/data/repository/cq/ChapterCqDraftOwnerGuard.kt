package com.questionbank.app.data.repository.cq

import com.questionbank.app.data.local.dao.ChapterCqDataDao
import com.questionbank.app.domain.question.QuestionGroupKey

/** Resolves every Chapter CQ editor draft owner to a live Chapter/card row; unknown formats fail closed. */
internal object ChapterCqDraftOwnerGuard {
    /** Preserve Type CQ's existing fail-open behavior while validating Chapter CQ owners against Chapter rows. */
    suspend fun ownerExistsForScope(dao: ChapterCqDataDao, scope: String, ownerId: String): Boolean =
        if (scope != "chapter_cq") true else ownerExists(dao, ownerId)

    suspend fun ownerExists(dao: ChapterCqDataDao, ownerId: String): Boolean = when {
        ownerId.startsWith("new:") -> ownerId.removePrefix("new:").let { chapterId ->
            chapterId.isNotBlank() && dao.chapterExists(chapterId) > 0
        }
        ownerId.startsWith("legacy:new:") -> {
            val owner = ownerId.removePrefix("legacy:new:")
            val chapterId = owner.substringBefore(":group:")
            val hasGroup = ":group:" in owner
            val stimulusId = owner.substringAfter(":group:", missingDelimiterValue = "")
            chapterId.isNotBlank() && dao.chapterExists(chapterId) > 0 &&
                (!hasGroup || (stimulusId.isNotBlank() && dao.stimulusBelongsToChapter(stimulusId, chapterId) > 0))
        }
        ownerId.startsWith("edit:") -> when (val key = QuestionGroupKey.parse(ownerId.removePrefix("edit:"))) {
            is QuestionGroupKey.Parsed.Stimulus -> dao.stimulusRowExists(key.id) > 0
            is QuestionGroupKey.Parsed.Single -> dao.questionRowExists(key.id) > 0
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> false
            null -> false
        }
        ownerId.startsWith("legacy:edit:") -> ownerId.removePrefix("legacy:edit:").let { questionId ->
            questionId.isNotBlank() && dao.questionRowExists(questionId) > 0
        }
        else -> false
    }
}
