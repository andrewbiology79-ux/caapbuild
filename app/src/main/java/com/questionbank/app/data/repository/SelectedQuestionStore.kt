package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * Plan 2026-11-30, step D: the questions picked for a new paper, in the order they were picked. One entry = one full CQ card
 * (scope + card key, see [SelectedQuestionRef]). The Type CQ and Chapter CQ lists write here, the Create window reads it,
 * so the selection survives a tab change and an app restart.
 *
 * Saved in the existing `app_metadata` table under [KEY] (no Room schema change). The state changes at once in memory;
 * the saving runs behind it, one write at a time. A database error never reaches the screen: the selection then simply
 * stays in memory for this run.
 */
class SelectedQuestionStore(
    private val dao: SharedDataDao,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val state = MutableStateFlow<List<SelectedQuestionRef>>(emptyList())

    /** The selected cards in selection order. */
    val items: StateFlow<List<SelectedQuestionRef>> = state

    private val lock = Any()
    private val writeMutex = Mutex()

    // Completed when the first read of the saved list is over. Saving waits for it: otherwise a save could finish first and the late
    // read would then bring back a card that was just unselected ("সব বাদ দিন" right after a pick).
    private val loaded = CompletableDeferred<Unit>()

    // True once the person has changed the selection before the saved list arrived; the saved list is then merged, not replaced.
    private var touched = false

    init {
        scope.launch { load() }
    }

    private suspend fun load() {
        try {
            val stored = runCatching { SelectedQuestions.decode(dao.metadata(KEY)) }.getOrDefault(emptyList())
            if (stored.isEmpty()) return
            synchronized(lock) {
                state.value = if (touched) SelectedQuestions.merge(stored, state.value) else stored
            }
        } finally {
            loaded.complete(Unit)
        }
    }

    fun toggle(ref: SelectedQuestionRef) = change { SelectedQuestions.toggle(it, ref) }

    /** Selects or unselects every one of [refs]. */
    fun setAll(refs: Collection<SelectedQuestionRef>, on: Boolean) =
        change { if (on) SelectedQuestions.addAll(it, refs) else SelectedQuestions.removeAll(it, refs) }

    fun clear() = change { emptyList() }

    private fun change(transform: (List<SelectedQuestionRef>) -> List<SelectedQuestionRef>) {
        val changed = synchronized(lock) {
            touched = true
            val before = state.value
            val after = transform(before)
            if (after == before) false else { state.value = after; true }
        }
        if (changed) persist()
    }

    private fun persist() {
        scope.launch {
            loaded.await()
            writeMutex.withLock {
                val snapshot = state.value
                runCatching {
                    if (snapshot.isEmpty()) dao.deleteMetadata(KEY)
                    else dao.putMetadata(AppMetadataEntity(KEY, SelectedQuestions.encode(snapshot), clock()))
                }
            }
        }
    }

    /** Starts [pruneMissing] in the background (for a screen that has just seen a delete). */
    fun requestPrune() {
        scope.launch { pruneMissing() }
    }

    /**
     * Drops every selected card whose questions were deleted ("প্রশ্ন মুছে গেলে নির্বাচন থেকে বাদ"). A scope whose check fails
     * is left alone, so an error never empties the selection.
     */
    suspend fun pruneMissing() {
        val current = state.value
        if (current.isEmpty()) return
        val alive = HashMap<String, Set<String>>()
        for (scopeName in listOf(SelectedQuestions.SCOPE_TYPE_CQ, SelectedQuestions.SCOPE_CHAPTER_CQ)) {
            val keys = current.filter { it.scope == scopeName }.map { it.key }
            if (keys.isEmpty()) continue
            runCatching { aliveKeys(scopeName, keys) }.getOrNull()?.let { alive[scopeName] = it }
        }
        change { SelectedQuestions.prune(it, alive) }
    }

    private suspend fun aliveKeys(scopeName: String, keys: List<String>): Set<String> {
        val type = scopeName == SelectedQuestions.SCOPE_TYPE_CQ
        val result = HashSet<String>()
        val stimulusIds = keys.filter { it.startsWith("s-") }.map { it.removePrefix("s-") }
        val questionIds = keys.filter { it.startsWith("q-") }.map { it.removePrefix("q-") }
        // SQLite allows a limited number of ? in one statement, so ask in chunks.
        stimulusIds.chunked(CHUNK).forEach { chunk ->
            val found = if (type) dao.typeCqStimuliWithQuestions(chunk) else dao.chapterCqStimuliWithQuestions(chunk)
            found.forEach { result += "s-$it" }
        }
        questionIds.chunked(CHUNK).forEach { chunk ->
            val found = if (type) dao.typeCqQuestionsExisting(chunk) else dao.chapterCqQuestionsExisting(chunk)
            found.forEach { result += "q-$it" }
        }
        return result
    }

    companion object {
        /** app_metadata key of the saved selection. */
        const val KEY = "create:selected_questions"
        private const val CHUNK = 400
    }
}
