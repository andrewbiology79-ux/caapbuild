package com.questionbank.app.ui.concept

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptCategoryResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch

/** The message of a refused add or edit, or null when it was done. */
internal fun conceptCategoryMessage(result: ConceptCategoryResult): String? = when (result) {
    is ConceptCategoryResult.Done -> null
    ConceptCategoryResult.Blank -> "নাম লিখুন।"
    ConceptCategoryResult.TooLong -> "নামটি বেশি লম্বা।"
    is ConceptCategoryResult.Duplicate ->
        if (result.archived) "এই নামের ক্যাটাগরি আর্কাইভে আছে। অন্য নাম দিন।" else "এই নামের ক্যাটাগরি আগে থেকেই আছে।"
    ConceptCategoryResult.BadColor -> "তালিকা থেকে একটি রং বাছুন।"
    ConceptCategoryResult.NotFound -> "ক্যাটাগরিটি আর পাওয়া যাচ্ছে না।"
    is ConceptCategoryResult.Failed -> "ক্যাটাগরি সংরক্ষণ করা যায়নি: ${result.message}"
}

/** The concept categories of ONE scope (plan §1.6): add, edit, order, archive, delete. */
class ConceptCategoryManageViewModel(
    private val repository: ConceptRepository,
    /** Tests give their own scope; the app uses viewModelScope. */
    uiScope: CoroutineScope? = null,
) : ViewModel() {
    private val scope: CoroutineScope = uiScope ?: viewModelScope

    var categories by mutableStateOf<List<ConceptCategory>>(emptyList())
        private set
    var error by mutableStateOf<String?>(null)
        private set

    init {
        scope.launch { read() }
    }

    private suspend fun read() {
        try {
            categories = repository.allCategories()
        } catch (cancelled: CancellationException) {
            throw cancelled
        } catch (_: Exception) {
            error = "ক্যাটাগরির তালিকা পড়া যায়নি।"
        }
    }

    suspend fun add(name: String, color: String): String? =
        conceptCategoryMessage(repository.addCategory(name, color)).also { read() }

    suspend fun edit(id: String, name: String, color: String): String? =
        conceptCategoryMessage(repository.updateCategory(id, name, color)).also { read() }

    fun setArchived(id: String, archived: Boolean) = act { repository.setCategoryArchived(id, archived) }

    /** Moves an active category one place up (-1) or down (+1). */
    fun move(id: String, delta: Int) = act {
        val ids = categories.filterNot { it.archived }.map { it.id }.toMutableList()
        val from = ids.indexOf(id)
        val to = from + delta
        if (from < 0 || to !in ids.indices) {
            true
        } else {
            ids.add(to, ids.removeAt(from))
            repository.reorderCategories(ids)
        }
    }

    /** How many concepts would lose their category. */
    suspend fun conceptCount(id: String): Int = repository.conceptCountInCategory(id)

    fun delete(id: String) = act { repository.deleteCategory(id) }

    private fun act(block: suspend () -> Boolean) {
        scope.launch {
            val done = try {
                block()
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                false
            }
            error = if (done) null else "কাজটি করা যায়নি। আবার চেষ্টা করুন।"
            read()
        }
    }

    companion object {
        fun factory(create: () -> ConceptCategoryManageViewModel) = viewModelFactory { initializer { create() } }
    }
}
