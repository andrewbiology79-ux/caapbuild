package com.questionbank.app.ui.concept

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.launch

sealed interface ConceptWindowState {
    data object Loading : ConceptWindowState

    /** The concept could not be read (the card itself is untouched). */
    data object Failed : ConceptWindowState

    /** [concept] is null when the card has none (the empty window). [category] is null without a category, or when it was deleted. */
    data class Ready(val concept: Concept?, val category: ConceptCategory?) : ConceptWindowState
}

/**
 * The concept window of ONE card (step C2: read only; the editor of step C3-খ asks it to read again after a save). [repository] is the repository of the card's own scope, so a Type CQ
 * window never reads a Chapter CQ concept and the other way round (plan §1.8).
 */
class ConceptWindowViewModel(
    private val repository: ConceptRepository,
    private val groupKey: String,
) : ViewModel() {
    var state by mutableStateOf<ConceptWindowState>(ConceptWindowState.Loading)
        private set

    /** True while a delete is running (the buttons wait). */
    var deleting by mutableStateOf(false)
        private set

    /** Set when the last delete did not go through; cleared by the next try or [dismissDeleteError]. */
    var deleteFailed by mutableStateOf(false)
        private set

    init {
        load()
    }

    fun dismissDeleteError() {
        deleteFailed = false
    }

    /** Deletes the concept of this card (the card itself is untouched) and shows the empty window. */
    fun delete() {
        if (deleting) return
        deleting = true
        deleteFailed = false
        viewModelScope.launch {
            try {
                if (repository.delete(groupKey)) {
                    state = ConceptWindowState.Ready(null, null)
                } else {
                    deleteFailed = true
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                deleteFailed = true
            } finally {
                deleting = false
            }
        }
    }

    /** Reads the concept again and shows a spinner meanwhile (also used by "আবার চেষ্টা করুন"). */
    fun load() {
        state = ConceptWindowState.Loading
        read(keepOnFailure = false)
    }

    /**
     * Reads the concept again without a spinner: the window keeps showing what it has, so its scroll place stays. The concept
     * editor (step C3-খ) asks for this after a save. A failed read leaves the old picture of the concept on screen.
     */
    fun refresh() {
        read(keepOnFailure = true)
    }

    private fun read(keepOnFailure: Boolean) {
        viewModelScope.launch {
            val before = state
            state = try {
                val concept = repository.load(groupKey)
                // allCategories includes archived ones: an archived category keeps its colour on the concept (plan §1.6).
                val category = concept?.categoryId?.let { id -> repository.allCategories().firstOrNull { it.id == id } }
                ConceptWindowState.Ready(concept, category)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                if (keepOnFailure && before is ConceptWindowState.Ready) before else ConceptWindowState.Failed
            }
        }
    }

    companion object {
        fun factory(create: () -> ConceptWindowViewModel) = viewModelFactory { initializer { create() } }
    }
}
