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
 * The concept window of ONE card (step C2: read only). [repository] is the repository of the card's own scope, so a Type CQ
 * window never reads a Chapter CQ concept and the other way round (plan §1.8).
 */
class ConceptWindowViewModel(
    private val repository: ConceptRepository,
    private val groupKey: String,
) : ViewModel() {
    var state by mutableStateOf<ConceptWindowState>(ConceptWindowState.Loading)
        private set

    init {
        load()
    }

    /** Reads the concept again (also used by "আবার চেষ্টা করুন"; the editor of step C3 will call it after a save). */
    fun load() {
        state = ConceptWindowState.Loading
        viewModelScope.launch {
            state = try {
                val concept = repository.load(groupKey)
                // allCategories includes archived ones: an archived category keeps its colour on the concept (plan §1.6).
                val category = concept?.categoryId?.let { id -> repository.allCategories().firstOrNull { it.id == id } }
                ConceptWindowState.Ready(concept, category)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                ConceptWindowState.Failed
            }
        }
    }

    companion object {
        fun factory(create: () -> ConceptWindowViewModel) = viewModelFactory { initializer { create() } }
    }
}
