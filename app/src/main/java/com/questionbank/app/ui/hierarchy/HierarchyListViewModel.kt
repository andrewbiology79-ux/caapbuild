package com.questionbank.app.ui.hierarchy

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.hierarchy.AddResult
import com.questionbank.app.domain.hierarchy.CascadeDeleteResult
import com.questionbank.app.domain.hierarchy.DeleteCounts
import com.questionbank.app.domain.hierarchy.EditResult
import com.questionbank.app.domain.hierarchy.HierarchyImportResult
import com.questionbank.app.domain.hierarchy.HierarchyJsonImport
import com.questionbank.app.domain.hierarchy.HierarchyRow
import com.questionbank.app.domain.hierarchy.JsonSubject
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

/** What is wrong with a name typed into the add or rename dialog. */
enum class HierarchyProblem { BLANK, TOO_LONG, DUPLICATE, NOT_FOUND, FAILED }

/**
 * One ViewModel for the three hierarchy lists (subjects, chapters, topics): they differ only in the flows
 * and in the four functions, which come from the repository.
 * [items] is null until the first database result arrives (loading state).
 * [ancestors] are the names above this list, nearest last (chapter list: [subject]; topic list: [subject, chapter]).
 */
class HierarchyListViewModel(
    rowsFlow: Flow<List<HierarchyRow>>,
    ancestorsFlow: Flow<List<String>>,
    private val addItem: suspend (String) -> AddResult,
    private val renameItem: suspend (String, String) -> EditResult,
    private val deleteItem: suspend (String) -> EditResult,
    private val reorderItems: suspend (List<String>) -> EditResult,
    /** Only the Type CQ subject list gives this (plan v3, step 3: paste a JSON); null = the list cannot import. */
    private val importItems: (suspend (List<JsonSubject>) -> HierarchyImportResult)? = null,
    /** Only the Type CQ subject list gives these two (plan v7, step 6: delete the selected subjects with everything inside). */
    private val countContents: (suspend (List<String>) -> DeleteCounts)? = null,
    private val deleteContents: (suspend (List<String>) -> CascadeDeleteResult)? = null,
    private val previewImportWarnings: (List<JsonSubject>) -> List<String> = { emptyList() },
    /** Chapter CQ has no topic level: its delete texts must not print "০ টি টপিক". */
    val hasTopics: Boolean = true,
    /** Topic list (Type CQ) and chapter list (Chapter CQ): does this item have its own concept? */
    private val itemHasConcept: suspend (String) -> Boolean = { false },
) : ViewModel() {

    /** A failed check counts as "has one", so the warning is never silently missing. */
    suspend fun hasConcept(id: String): Boolean = try {
        itemHasConcept(id)
    } catch (e: kotlin.coroutines.cancellation.CancellationException) {
        throw e
    } catch (_: Exception) {
        true
    }

    val canDeleteContents: Boolean get() = countContents != null && deleteContents != null

    val canImportJson: Boolean get() = importItems != null

    /** Destination-specific warnings shown before the user confirms a JSON import. */
    fun importPreviewWarnings(subjects: List<JsonSubject>): List<String> = previewImportWarnings(subjects)

    val items: StateFlow<List<HierarchyRow>?> = rowsFlow
        .map<List<HierarchyRow>, List<HierarchyRow>?> { it }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)

    val ancestors: StateFlow<List<String>> = ancestorsFlow
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    private val _problem = MutableStateFlow<HierarchyProblem?>(null)
    /** Shown inside the open add / rename dialog. */
    val problem: StateFlow<HierarchyProblem?> = _problem

    private val _message = MutableStateFlow<String?>(null)
    /** One-line notice for the snackbar (a delete or reorder that did not happen). */
    val message: StateFlow<String?> = _message

    fun add(rawName: String, onAdded: () -> Unit) {
        viewModelScope.launch {
            val result = addItem(rawName)
            if (result is AddResult.Added) {
                _problem.value = null
                onAdded()
            } else {
                _problem.value = when (result) {
                    AddResult.Blank -> HierarchyProblem.BLANK
                    AddResult.TooLong -> HierarchyProblem.TOO_LONG
                    AddResult.Duplicate -> HierarchyProblem.DUPLICATE
                    AddResult.ParentMissing -> HierarchyProblem.NOT_FOUND
                    else -> HierarchyProblem.FAILED
                }
            }
        }
    }

    fun rename(id: String, rawName: String, onRenamed: () -> Unit) {
        viewModelScope.launch {
            val result = renameItem(id, rawName)
            if (result == EditResult.Done) {
                _problem.value = null
                onRenamed()
            } else {
                _problem.value = when (result) {
                    EditResult.Blank -> HierarchyProblem.BLANK
                    EditResult.TooLong -> HierarchyProblem.TOO_LONG
                    EditResult.Duplicate -> HierarchyProblem.DUPLICATE
                    EditResult.NotFound -> HierarchyProblem.NOT_FOUND
                    else -> HierarchyProblem.FAILED
                }
            }
        }
    }

    fun delete(id: String) {
        viewModelScope.launch {
            when (deleteItem(id)) {
                EditResult.Done, EditResult.NotFound -> Unit // the list updates itself; a vanished item needs no message
                is EditResult.NotEmpty -> _message.value = "এখন আর খালি নয়, তাই মুছে ফেলা হয়নি।"
                else -> _message.value = "মুছে ফেলা যায়নি।"
            }
        }
    }

    /** [onFinished] runs in every case: the screen leaves reorder mode and shows the database order again. */
    fun reorder(orderedIds: List<String>, onFinished: () -> Unit) {
        viewModelScope.launch {
            when (reorderItems(orderedIds)) {
                EditResult.Done -> Unit
                EditResult.NotFound -> _message.value = "তালিকা বদলে গেছে, ক্রম সংরক্ষণ হয়নি। আবার চেষ্টা করুন।"
                else -> _message.value = "ক্রম সংরক্ষণ করা যায়নি।"
            }
            onFinished()
        }
    }

    /** Saves the pasted subjects; [onFinished] gets true when they were written (the dialog closes), false when nothing was. */
    fun importJson(subjects: List<JsonSubject>, onFinished: (Boolean) -> Unit) {
        val save = importItems
        if (save == null) {
            onFinished(false)
            return
        }
        viewModelScope.launch {
            when (val result = save(subjects)) {
                is HierarchyImportResult.Done -> {
                    _message.value = listOf(result.plan.doneText(), HierarchyJsonImport.limited(result.warnings).joinToString(" "))
                        .filter { it.isNotBlank() }.joinToString(" ")
                    onFinished(true)
                }
                is HierarchyImportResult.Failed -> {
                    _message.value = "যোগ করা যায়নি, কিছুই লেখা হয়নি।"
                    onFinished(false)
                }
            }
        }
    }

    /** Counts what deleting [ids] would remove. [onCounts] gets null (and a notice is shown) when the count failed. */
    fun loadDeleteCounts(ids: List<String>, onCounts: (DeleteCounts?) -> Unit) {
        val count = countContents
        if (count == null) {
            onCounts(null)
            return
        }
        viewModelScope.launch {
            val counts = try {
                count(ids)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (_: Exception) {
                null
            }
            if (counts == null || counts.isEmpty) _message.value = if (counts == null) DELETE_COUNT_FAILED_TEXT else DELETE_NOT_FOUND_TEXT
            onCounts(counts?.takeUnless { it.isEmpty })
        }
    }

    /** Deletes [ids] with everything inside. [onFinished] gets true when something was deleted; the notice tells the rest. */
    fun deleteWithContents(ids: List<String>, onFinished: (Boolean) -> Unit) {
        val delete = deleteContents
        if (delete == null) {
            onFinished(false)
            return
        }
        viewModelScope.launch {
            val result = try {
                delete(ids)
            } catch (e: kotlin.coroutines.cancellation.CancellationException) {
                throw e
            } catch (e: Exception) {
                CascadeDeleteResult.Failed(e.message ?: e.javaClass.simpleName)
            }
            when (result) {
                is CascadeDeleteResult.Done -> {
                    _message.value = deleteDoneText(result.counts, hasTopics)
                    onFinished(true)
                }
                CascadeDeleteResult.NotFound -> {
                    _message.value = DELETE_NOT_FOUND_TEXT
                    onFinished(false)
                }
                is CascadeDeleteResult.Failed -> {
                    _message.value = DELETE_FAILED_TEXT
                    onFinished(false)
                }
            }
        }
    }

    fun clearProblem() {
        _problem.value = null
    }

    fun clearMessage() {
        _message.value = null
    }

    companion object {
        fun factory(create: () -> HierarchyListViewModel) = viewModelFactory { initializer { create() } }
    }
}
