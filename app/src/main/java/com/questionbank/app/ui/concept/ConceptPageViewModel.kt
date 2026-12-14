package com.questionbank.app.ui.concept

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.ConceptPageCard
import com.questionbank.app.domain.concept.ConceptPageOpen
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

sealed interface ConceptPageState {
    data object Loading : ConceptPageState

    /** The rows could not be read (nothing was changed). */
    data object Failed : ConceptPageState

    /** [cards] may be empty: no card of the container has a concept yet. */
    data class Ready(val cards: List<ConceptPageCard>) : ConceptPageState
}

/**
 * The all-concepts page of ONE container (a topic for Type CQ, a chapter for Chapter CQ). [repository] is the repository of
 * its own scope, so a Type page never shows a Chapter concept and the other way round (plan §1.8).
 *
 * It follows the repository's flow, so a concept saved elsewhere, a changed category colour or a moved card shows here
 * without reading again. Which rows are open lives here ([open]); every row starts closed, and a row that disappears is
 * dropped from the open set.
 */
class ConceptPageViewModel(
    private val repository: ConceptRepository,
    private val containerId: String,
) : ViewModel() {
    var state by mutableStateOf<ConceptPageState>(ConceptPageState.Loading)
        private set

    var open by mutableStateOf(ConceptPageOpen())
        private set

    private var job: Job? = null

    init {
        start()
    }

    /** Starts reading (also used by "আবার চেষ্টা করুন"). */
    fun start() {
        job?.cancel()
        state = ConceptPageState.Loading
        job = viewModelScope.launch {
            try {
                repository.observePage(containerId).collect { cards ->
                    open = open.keepOnly(cards)
                    state = ConceptPageState.Ready(cards)
                }
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (_: Exception) {
                // A failure after the first rows arrived leaves them on screen; only a page that never had rows shows the error.
                if (state !is ConceptPageState.Ready) state = ConceptPageState.Failed
            }
        }
    }

    fun toggle(groupKey: String) {
        open = open.toggle(groupKey)
    }

    /** The top option: opens every row, or closes every row when all are already open. */
    fun toggleAll() {
        val cards = (state as? ConceptPageState.Ready)?.cards ?: return
        open = if (open.allOpen(cards)) open.closeAll() else open.openAll(cards)
    }

    companion object {
        fun factory(create: () -> ConceptPageViewModel) = viewModelFactory { initializer { create() } }
    }
}
