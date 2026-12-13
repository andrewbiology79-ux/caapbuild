package com.questionbank.app.domain.cqimport

import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.DraftText
import com.questionbank.app.domain.question.QuestionGroupInput
import com.questionbank.app.domain.question.SaveFailureText
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.SavedGroup
import kotlinx.coroutines.CancellationException
import java.text.Normalizer

/**
 * Step 7, part 1 of the plan 2026-11-30 (v8): the "যুক্ত করুন" logic WITHOUT any Android or database code.
 * Everything that touches the outside world is passed in as a function, so this file is plain Kotlin and the unit tests run it with fakes.
 * Part 2 supplies the real functions (ImagePipeline with sha256, TypeCqQuestionRepository.saveGroup, the board catalog) and the button.
 */
sealed interface ImportItemOutcome {
    /** Position of the question in the file ([ImportQuestion.index]). */
    val index: Int
    val name: String

    /** The question is in the database. [savedQuestions] = how many sub-question rows were written. */
    data class Added(override val index: Int, override val name: String, val savedQuestions: Int) : ImportItemOutcome

    /** The question was tried and NOTHING of it was stored (plan part 7: one transaction per group). It stays on the preview page. */
    data class Failed(override val index: Int, override val name: String, val reason: String) : ImportItemOutcome

    /** The question was not tried because the preview already marks it as not addable (error, unresolved board). */
    data class NotTried(override val index: Int, override val name: String) : ImportItemOutcome
}

/** What "যুক্ত করুন" did, question by question, in the order of the page. */
data class ImportSaveReport(val outcomes: List<ImportItemOutcome>) {
    val added: Int get() = outcomes.count { it is ImportItemOutcome.Added }
    val failed: Int get() = outcomes.count { it is ImportItemOutcome.Failed }
    val notTried: Int get() = outcomes.count { it is ImportItemOutcome.NotTried }
    val failedItems: List<ImportItemOutcome.Failed> get() = outcomes.filterIsInstance<ImportItemOutcome.Failed>()

    /** File positions of the questions that are saved now: the page drops them (part 6.7: the rest stay). */
    val addedIndexes: Set<Int> get() = outcomes.filterIsInstance<ImportItemOutcome.Added>().map { it.index }.toSet()
}

/**
 * Plan part 7 (decision "(আ)" of 15.6): question by question. For each addable question, in this order:
 *  1. every board code it uses must be in the board catalog RIGHT NOW (findings RISK 4: a board can be archived or restored between
 *     the preview and the save); otherwise the question fails and no picture is imported for it;
 *  2. its pictures are imported ([importImage]: key -> real image id). A picture used by several questions is imported once
 *     (the key -> id answers are kept for the whole run);
 *  3. the draft gets the real image ids ([CqImportDraftAdapter.withImportedImages]) and becomes the existing save input
 *     ([CqImportDraftAdapter.toGroupInput]);
 *  4. [save] stores the whole group in one transaction (the existing path, TypeCqQuestionRepository.saveGroup).
 * A failure in one question never stops the others and never leaves half a question: the group is stored whole or not at all.
 * A picture that was imported for a question that then failed is kept in the cache for a retry; if it is never used, the existing
 * orphan collector removes it later.
 *
 * @param catalogCodes every board code of the catalog now (called once per question, right before it is saved).
 * @param importImage imports the folder picture with this [FolderImageMatcher.key]; returns the real image id or throws.
 */
class CqImportSaver(
    private val topicId: String,
    private val catalogCodes: suspend () -> Set<String>,
    private val importImage: suspend (key: String) -> String,
    private val save: suspend (QuestionGroupInput) -> SaveResult,
    /** Plan P4: what a missing container is called in the failure text. Default = Type CQ's text; Chapter CQ passes "অধ্যায়টি আর পাওয়া যাচ্ছে না।". */
    private val containerMissingText: String = "টপিকটি আর পাওয়া যাচ্ছে না।",
) {
    private val importedIds = HashMap<String, String>()

    suspend fun run(items: List<PreviewItem>, onProgress: (done: Int, total: Int) -> Unit = { _, _ -> }): ImportSaveReport {
        val total = items.count { it.canAdd }
        var done = 0
        onProgress(0, total)
        val outcomes = ArrayList<ImportItemOutcome>(items.size)
        for (item in items) {
            val index = item.draft.source.index
            val name = item.displayName
            if (!item.canAdd) {
                outcomes += ImportItemOutcome.NotTried(index, name)
                continue
            }
            outcomes += saveOne(item, index, name)
            done += 1
            onProgress(done, total)
        }
        return ImportSaveReport(outcomes)
    }

    private suspend fun saveOne(item: PreviewItem, index: Int, name: String): ImportItemOutcome =
        try {
            attempt(item.draft.draft, index, name)
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (error: Exception) {
            ImportItemOutcome.Failed(index, name, SaveFailureText.explain(error.message))
        }

    private suspend fun attempt(draft: DraftText, index: Int, name: String): ImportItemOutcome {
        fun failed(reason: String) = ImportItemOutcome.Failed(index, name, reason)

        val known = catalogCodes()
        val missing = boardCodesOf(draft).filter { it !in known }
        if (missing.isNotEmpty()) {
            return failed("বোর্ড ${missing.joinToString(", ")} এখন বোর্ডের তালিকায় নেই; প্রিভিউ আবার পড়ে বোর্ড ঠিক করুন।")
        }

        for (key in CqImportDraftAdapter.pendingKeysOf(draft)) {
            if (key in importedIds) continue
            importedIds[key] = try {
                importImage(key)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (error: Exception) {
                return failed("ছবি আমদানি করা যায়নি ($key): ${error.message ?: "কারণ জানা যায়নি"}")
            }
        }

        val real = CqImportDraftAdapter.withImportedImages(draft, importedIds) ?: return failed("কোনো ছবি আমদানি হয়নি।")
        return when (val result = save(CqImportDraftAdapter.toGroupInput(topicId, real))) {
            is SaveResult.Saved -> ImportItemOutcome.Added(index, name, result.questionIds.size)
            SaveResult.Empty -> failed("কোনো দাগে প্রশ্নের লেখা নেই।")
            is SaveResult.MissingQuestionText -> failed("${result.label.letter}) এর উত্তর লেখা আছে, কিন্তু প্রশ্ন খালি।")
            is SaveResult.TooLong -> failed("${result.field} অনেক বড়।")
            SaveResult.TopicMissing -> failed(containerMissingText)
            is SaveResult.Failed -> failed(SaveFailureText.explain(result.reason))
        }
    }

    companion object {
        /** Every board code the draft tags (stimulus and the four blocks), without repeats. */
        fun boardCodesOf(draft: DraftText): List<String> =
            (draft.stimulusBoards + draft.boards.flatten()).map(BoardTag::boardCode).distinct()
    }
}

/** Where a possible duplicate was found (findings RISK 7). Only a warning: the question can still be added (plan Q৩). */
enum class DuplicateKind(val message: String) {
    IN_TOPIC("এই টপিকে একই লেখার প্রশ্ন আগে থেকেই আছে বলে মনে হচ্ছে।"),
    IN_FILE("ফাইলের আরেকটি প্রশ্নের সাথে লেখা হুবহু এক।");

    /**
     * Plan P4: the same warning for a container with another name. [containerLocative] is "টপিকে" (Type, = [message]) or "অধ্যায়ে" (Chapter).
     * [IN_FILE] does not name a container and is returned as it is.
     */
    fun messageIn(containerLocative: String): String =
        if (this == IN_TOPIC) "এই $containerLocative একই লেখার প্রশ্ন আগে থেকেই আছে বলে মনে হচ্ছে।" else message
}

/**
 * Plan part 7: "উদ্দীপক+প্রশ্নের লেখা মিললে চিহ্ন". A card with a stimulus is compared by its stimulus text, its reference and the
 * texts of its sub-questions; a card without a stimulus by the question text alone. Spaces, line breaks and Unicode form are ignored.
 */
object CqImportDuplicates {
    fun normalize(text: String): String =
        Normalizer.normalize(text, Normalizer.Form.NFC)
            .split(' ', '\n', '\r', '\t', '\u00A0')
            .filter { it.isNotEmpty() }
            .joinToString(" ")
            .lowercase()

    /** The comparison keys of one card; a stimulus-less preview card holds one question, so it has one key. */
    fun signatures(card: SavedGroup): List<String> =
        if (card.stimulusId != null) {
            val subs = card.subQuestions.joinToString("|") { "${it.label?.letter.orEmpty()}:${normalize(it.text)}" }
            listOf("S|${normalize(card.stimulusText)}|${normalize(card.referenceText)}|$subs")
        } else {
            card.subQuestions.map { "Q|${normalize(it.text)}" }
        }

    /**
     * Key = [ImportQuestion.index]. Only questions that can be added are checked. [existing] are the cards of the topic now
     * ([TypeCqQuestionRepository.observeGroups]). A match in the topic wins over a match in the file.
     */
    fun find(items: List<PreviewItem>, existing: List<SavedGroup>): Map<Int, DuplicateKind> {
        val inTopic = existing.flatMap { signatures(it) }.toSet()
        val seenInFile = HashSet<String>()
        val found = LinkedHashMap<Int, DuplicateKind>()
        for (item in items) {
            if (!item.canAdd) continue
            val keys = item.cards.flatMap { signatures(it) }
            when {
                keys.any { it in inTopic } -> found[item.draft.source.index] = DuplicateKind.IN_TOPIC
                keys.any { it in seenInFile } -> found[item.draft.source.index] = DuplicateKind.IN_FILE
            }
            seenInFile += keys
        }
        return found
    }
}
