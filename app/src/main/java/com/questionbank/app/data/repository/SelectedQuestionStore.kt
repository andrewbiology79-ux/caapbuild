package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestionRules
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * App-wide CQ selection. It is shared by Type CQ, Chapter CQ and Create, and persists in the existing app_metadata table
 * so it survives tab changes, screen recreation and process restarts without a Room schema migration.
 */
class SelectedQuestionStore(
    private val dao: SharedDataDao,
    private val appScope: CoroutineScope,
    private val beforeWrite: suspend () -> Unit = {},
) {
    private val lock = Any()
    private val writeMutex = Mutex()
    private val _selected = MutableStateFlow<List<SelectedQuestionRef>>(emptyList())
    val selected: StateFlow<List<SelectedQuestionRef>> = _selected.asStateFlow()
    private var loaded = false
    private val pendingBeforeLoad = linkedMapOf<SelectedQuestionRef, Boolean>()

    init {
        appScope.launch(Dispatchers.IO) {
            val stored = runCatching { SelectedQuestionRules.decode(dao.metadata(METADATA_KEY)) }
                .getOrDefault(emptyList())
            val mustPersist: Boolean
            synchronized(lock) {
                var merged = stored
                pendingBeforeLoad.forEach { (ref, wanted) ->
                    merged = SelectedQuestionRules.setSelected(merged, listOf(ref), wanted)
                }
                _selected.value = merged
                mustPersist = pendingBeforeLoad.isNotEmpty()
                pendingBeforeLoad.clear()
                loaded = true
            }
            if (mustPersist) persistLatest()
        }
    }

    fun toggle(ref: SelectedQuestionRef) {
        synchronized(lock) {
            val next = SelectedQuestionRules.toggle(_selected.value, ref)
            _selected.value = next
            recordOrPersist(ref, ref in next)
        }
    }

    fun setSelected(ref: SelectedQuestionRef, wanted: Boolean) {
        synchronized(lock) {
            _selected.value = SelectedQuestionRules.setSelected(_selected.value, listOf(ref), wanted)
            recordOrPersist(ref, wanted)
        }
    }

    fun setSelected(refs: List<SelectedQuestionRef>, wanted: Boolean) {
        val valid = refs.filter(SelectedQuestionRules::isValid).distinct()
        if (valid.isEmpty()) return
        synchronized(lock) {
            _selected.value = SelectedQuestionRules.setSelected(_selected.value, valid, wanted)
            valid.forEach { recordOrPersist(it, wanted) }
        }
    }

    fun remove(ref: SelectedQuestionRef) = setSelected(ref, false)

    private fun recordOrPersist(ref: SelectedQuestionRef, wanted: Boolean) {
        if (loaded) {
            appScope.launch(Dispatchers.IO) { persistLatest() }
        } else {
            pendingBeforeLoad[ref] = wanted
        }
    }

    private suspend fun persistLatest() {
        writeMutex.withLock {
            val snapshot = _selected.value
            runCatching {
                beforeWrite()
                dao.putMetadata(
                    AppMetadataEntity(
                        key = METADATA_KEY,
                        valueJson = SelectedQuestionRules.encode(snapshot),
                        updatedAt = System.currentTimeMillis(),
                    )
                )
            }
        }
    }

    companion object {
        const val METADATA_KEY = "create:selected_questions:v1"
    }
}
