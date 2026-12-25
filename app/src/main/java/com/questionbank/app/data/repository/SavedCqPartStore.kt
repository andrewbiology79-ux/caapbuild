package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SavedCqLocationRow
import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.domain.question.SavedCqPart
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Persistent, independent bookmarks for CQ sub-parts ক and খ. Never shares state with Create's selected-card store. */
class SavedCqPartStore(
    private val dao: SharedDataDao,
    private val scope: CoroutineScope,
    private val clock: () -> Long = System::currentTimeMillis,
) {
    private val mutableItems = MutableStateFlow<List<SavedCqPart>>(emptyList())
    val items: StateFlow<List<SavedCqPart>> = mutableItems.asStateFlow()
    private val lock = Any()
    private val writeMutex = Mutex()
    private val loaded = CompletableDeferred<Unit>()
    private var touched = false

    init { scope.launch { load() } }

    private suspend fun load() {
        try {
            val stored = runCatching { SavedCqPart.decode(dao.metadata(SavedCqPart.METADATA_KEY)) }.getOrDefault(emptyList())
            synchronized(lock) {
                mutableItems.value = if (touched) (stored + mutableItems.value).distinctBy { it.key } else stored
            }
        } finally {
            loaded.complete(Unit)
        }
    }

    fun contains(scopeName: String, questionId: String): Boolean =
        mutableItems.value.any { it.scope == scopeName && it.questionId == questionId }

    fun toggle(item: SavedCqPart) {
        if (!SavedCqPart.isValid(item)) return
        val changed = synchronized(lock) {
            touched = true
            val current = mutableItems.value
            val next = if (current.any { it.key == item.key }) current.filterNot { it.key == item.key }
            else current + item.copy(savedAt = clock())
            if (next == current) false else { mutableItems.value = next; true }
        }
        if (changed) persist()
    }

    fun remove(item: SavedCqPart) {
        val changed = synchronized(lock) {
            touched = true
            val current = mutableItems.value
            val next = current.filterNot { it.key == item.key }
            if (next == current) false else { mutableItems.value = next; true }
        }
        if (changed) persist()
    }

    /** The bookmarks of these sub-questions, read after the stored list has loaded. Take them before a cut deletes the originals. */
    suspend fun partsFor(scopeName: String, questionIds: Set<String>): List<SavedCqPart> {
        loaded.await()
        return mutableItems.value.filter { it.scope == scopeName && it.questionId in questionIds }
    }

    /** Re-points bookmarks of cut cards at their pasted copies, even if a prune has already dropped the old ones. */
    suspend fun relocate(moves: List<SavedCqMove>, containerId: String) {
        if (moves.isEmpty()) return
        loaded.await()
        val type = moves.first().old.scope == SavedCqPart.TYPE_CQ
        // A failed name lookup must not lose the bookmark: the old names are kept.
        val place = runCatching {
            if (type) dao.typeCqSavedLocation(containerId) else dao.chapterCqSavedLocation(containerId)
        }.getOrNull()
        synchronized(lock) {
            touched = true
            mutableItems.value = relocateSavedCqParts(mutableItems.value, moves, containerId, place)
        }
        persist()
    }

    fun clear() {
        val changed = synchronized(lock) {
            touched = true
            if (mutableItems.value.isEmpty()) false else { mutableItems.value = emptyList(); true }
        }
        if (changed) persist()
    }

    private fun persist() {
        scope.launch {
            loaded.await()
            writeMutex.withLock {
                val snapshot = mutableItems.value
                runCatching {
                    if (snapshot.isEmpty()) dao.deleteMetadata(SavedCqPart.METADATA_KEY)
                    else dao.putMetadata(AppMetadataEntity(SavedCqPart.METADATA_KEY, SavedCqPart.encode(snapshot), clock()))
                }
            }
        }
    }

    /** Remove bookmarks whose underlying sub-question no longer exists; a failed scope check never clears that scope. */
    fun requestPrune() { scope.launch { pruneMissing() } }

    suspend fun pruneMissing() {
        // The store is created lazily, so a delete can be the first thing that touches it.
        loaded.await()
        val snapshot = mutableItems.value
        if (snapshot.isEmpty()) return
        // Keep the exact keys covered by the DAO lookups. New bookmarks added while those
        // lookups are running have not been checked yet and must not be pruned as "missing".
        val checkedKeys = snapshot.mapTo(HashSet()) { it.key }
        val alive = HashMap<String, Set<String>>()
        for (scopeName in listOf(SavedCqPart.TYPE_CQ, SavedCqPart.CHAPTER_CQ)) {
            val ids = snapshot.filter { it.scope == scopeName }.map { it.questionId }.distinct()
            if (ids.isEmpty()) continue
            val found = runCatching {
                ids.chunked(400).flatMap { chunk ->
                    if (scopeName == SavedCqPart.TYPE_CQ) dao.typeCqQuestionsExisting(chunk)
                    else dao.chapterCqQuestionsExisting(chunk)
                }.toSet()
            }.getOrNull() ?: continue
            alive[scopeName] = found
        }
        val changed = synchronized(lock) {
            val current = mutableItems.value
            val next = pruneCheckedSavedCqParts(current, checkedKeys, alive)
            if (next == current) false else { touched = true; mutableItems.value = next; true }
        }
        if (changed) persist()
    }
}


/** A saved sub-question and the id / card key of its pasted copy. */
data class SavedCqMove(val old: SavedCqPart, val newQuestionId: String, val newGroupKey: String)

internal fun relocateSavedCqParts(
    current: List<SavedCqPart>,
    moves: List<SavedCqMove>,
    containerId: String,
    place: SavedCqLocationRow?,
): List<SavedCqPart> {
    val oldKeys = moves.mapTo(HashSet()) { it.old.key }
    val moved = moves.map { move ->
        move.old.copy(
            questionId = move.newQuestionId,
            groupKey = move.newGroupKey,
            containerId = containerId,
            // Type CQ bookmarks carry no subject id (same as when they are first saved).
            subjectId = if (move.old.scope == SavedCqPart.CHAPTER_CQ) place?.subjectId ?: move.old.subjectId else move.old.subjectId,
            subjectName = place?.subjectName ?: move.old.subjectName,
            chapterName = place?.chapterName ?: move.old.chapterName,
            containerName = place?.containerName ?: move.old.containerName,
        )
    }
    return current.filterNot { it.key in oldKeys } + moved
}

/** Keeps new/unverified bookmarks and bookmarks from a scope whose DAO lookup failed. */
internal fun pruneCheckedSavedCqParts(
    current: List<SavedCqPart>,
    checkedKeys: Set<String>,
    aliveQuestionIds: Map<String, Set<String>>,
): List<SavedCqPart> = current.filter { item ->
    item.key !in checkedKeys || (aliveQuestionIds[item.scope]?.contains(item.questionId) ?: true)
}
