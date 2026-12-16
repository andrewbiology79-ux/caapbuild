package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import java.io.File

/** A question the person left out of the import: its topic, its position in that topic's file and its name. */
data class MultiRemoved(val key: MultiQuestionKey, val name: String)

/** One topic of the preview: the heading, then the questions of that topic. */
data class MultiSection(
    val topic: MultiTopic,
    val jsonName: String,
    val items: List<PreviewItem>,
    val counts: PreviewCounts,
    val fileIssues: List<ImportIssue>,
    val aiNotes: List<String>,
    /** [FolderImageMatcher.key] -> picture file, from THIS topic's folder. */
    val imageFiles: Map<String, File>,
    val removed: List<MultiRemoved>,
    val duplicates: Map<Int, DuplicateKind>,
)

/** What the person decided so far; it is applied on top of what the folders hold. Kept in memory only. */
data class MultiChoices(
    val removed: Set<MultiQuestionKey> = emptySet(),
    val edits: Map<MultiQuestionKey, DraftText> = emptyMap(),
    val added: Set<MultiQuestionKey> = emptySet(),
    val editBases: Map<MultiQuestionKey, DraftText> = emptyMap(),
    val picks: Map<MultiQuestionKey, List<(DraftText) -> DraftText>> = emptyMap(),
)

/**
 * The preview of the multi-topic import (pure Kotlin). It reuses the pieces of "ফোল্ডার থেকে প্রশ্ন" ([CqImportPreview], [CqImportBoards],
 * [CqImportDuplicates]) unchanged and only adds the split by topic. The board decisions are ONE set for all topics: a board written in
 * several topics is decided once.
 */
object CqMultiImportPreview {
    /**
     * @param existing the cards each topic already holds (topic id -> cards), for the duplicate warning; a topic missing from the map has none.
     */
    fun sections(
        loaded: List<MultiTopicRead.Loaded>,
        boards: List<BoardItem>,
        decisions: Map<String, BoardDecision>,
        choices: MultiChoices,
        existing: Map<String, List<SavedGroup>>,
    ): List<MultiSection> {
        val resolver = CqImportBoards.resolver(boards, decisions)
        return loaded.map { read ->
            val topicId = read.topic.id
            fun key(index: Int) = MultiQuestionKey(topicId, index)
            val built = CqImportPreview.buildAll(read.document, resolver).map { item ->
                val shown = choices.edits[key(item.draft.source.index)]
                    ?.let { CqImportPreview.withEditedDraft(item, it, read.images.keys, choices.editBases[key(item.draft.source.index)]) }
                    ?: item
                CqImportPreview.withPicks(shown, choices.picks[key(item.draft.source.index)])
            }
            val notAdded = built.filter { key(it.draft.source.index) !in choices.added }
            val gone = choices.removed.filter { it.topicId == topicId }.map { it.index }.toSet()
            val split = CqImportPreview.split(notAdded, gone)
            MultiSection(
                topic = read.topic,
                jsonName = read.jsonName,
                items = split.kept,
                counts = CqImportPreview.counts(split.kept, read.document.fileWarningCount),
                fileIssues = read.document.fileIssues,
                aiNotes = read.document.aiNotes,
                imageFiles = read.images,
                removed = split.removed.map { MultiRemoved(key(it.draft.source.index), it.displayName) },
                duplicates = CqImportDuplicates.find(split.kept, existing[topicId].orEmpty()),
            )
        }
    }

    /**
     * The "নতুন বোর্ড" list over every topic at once. A removed, edited or already added question no longer asks for a board decision
     * (same rule as the single-topic page); a board written in several topics is one row, counted over all the questions that write it.
     */
    fun newBoards(
        loaded: List<MultiTopicRead.Loaded>,
        boards: List<BoardItem>,
        choices: MultiChoices,
        decisions: Map<String, BoardDecision> = emptyMap(),
    ): List<NewBoard> {
        val questions = loaded.flatMap { read ->
            read.document.questions.filter { q ->
                val key = MultiQuestionKey(read.topic.id, q.index)
                key !in choices.removed && key !in choices.added
            }
        }
        return CqImportBoards.newBoards(questions, boards, decisions)
    }

    /** The one-line numbers over all topics (the page formats them with [com.questionbank.app.ui.question.importSummaryLine]). */
    fun totals(sections: List<MultiSection>): PreviewCounts = PreviewCounts(
        total = sections.sumOf { it.counts.total },
        blocked = sections.sumOf { it.counts.blocked },
        warned = sections.sumOf { it.counts.warned },
        fileWarnings = sections.sumOf { it.counts.fileWarnings },
        conceptDropped = sections.sumOf { it.counts.conceptDropped },
    )

    /** How many questions "যুক্ত করুন" would try now. */
    fun addable(sections: List<MultiSection>): Int = sections.sumOf { s -> s.items.count { it.canAdd } }
}

/** What "যুক্ত করুন" did for one topic. */
data class MultiTopicSaveReport(val topic: MultiTopic, val report: ImportSaveReport)

/** What "যুক্ত করুন" did for every topic, in the order of the page; the summary is by topic. */
data class MultiSaveReport(val topics: List<MultiTopicSaveReport>) {
    val added: Int get() = topics.sumOf { it.report.added }
    val failed: Int get() = topics.sumOf { it.report.failed }
    val notTried: Int get() = topics.sumOf { it.report.notTried }

    /** Positions of the saved questions, with their topic: the page drops them. */
    val addedKeys: Set<MultiQuestionKey>
        get() = topics.flatMap { t -> t.report.addedIndexes.map { MultiQuestionKey(t.topic.id, it) } }.toSet()
}

/** The questions of one topic that "যুক্ত করুন" tries. */
data class MultiSaveSection(val topic: MultiTopic, val items: List<PreviewItem>)

/**
 * "যুক্ত করুন" for many topics: one [CqImportSaver] per topic, so every question is still saved on its own (one transaction per question,
 * a failed one never stops the others), and a picture is imported once per topic folder. [importImage] gets the topic id and the
 * [FolderImageMatcher.key], because two topics may have a picture of the same name.
 */
class CqMultiImportSaver(
    private val catalogCodes: suspend () -> Set<String>,
    private val importImage: suspend (topicId: String, key: String) -> String,
    private val conceptSaver: CqImportConceptSaver,
) {
    suspend fun run(sections: List<MultiSaveSection>, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): MultiSaveReport {
        val total = sections.sumOf { s -> s.items.count { it.canAdd } }
        var finished = 0
        onProgress(0, total)
        val reports = ArrayList<MultiTopicSaveReport>(sections.size)
        for (section in sections) {
            val saver = CqImportSaver(
                topicId = section.topic.id,
                catalogCodes = catalogCodes,
                importImage = { key -> importImage(section.topic.id, key) },
                conceptSaver = conceptSaver,
            )
            val base = finished
            val report = saver.run(section.items) { done, _ -> onProgress(base + done, total) }
            finished += report.added + report.failed
            reports += MultiTopicSaveReport(section.topic, report)
        }
        return MultiSaveReport(reports)
    }
}
