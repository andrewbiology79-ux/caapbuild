package com.questionbank.app.ui.concept

import com.questionbank.app.domain.question.QuestionGroupKey
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import androidx.lifecycle.viewmodel.initializer
import androidx.lifecycle.viewmodel.viewModelFactory
import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptCategory
import com.questionbank.app.domain.concept.ConceptJsonCategoryChoice
import com.questionbank.app.domain.concept.ConceptJsonCategoryMatch
import com.questionbank.app.domain.concept.ConceptJsonDraft
import com.questionbank.app.domain.concept.ConceptJsonImporter
import com.questionbank.app.domain.concept.ConceptJsonOutcome
import com.questionbank.app.domain.concept.ConceptJsonParser
import com.questionbank.app.domain.concept.ConceptJsonPasteRules
import com.questionbank.app.domain.concept.ConceptJsonResult
import com.questionbank.app.domain.repository.ConceptRepository
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

sealed interface ConceptWindowState {
    data object Loading : ConceptWindowState

    /** The concept could not be read (the card itself is untouched). */
    data object Failed : ConceptWindowState

    /** [concept] is null when the card has none (the empty window). [category] is null without a category, or when it was deleted. */
    data class Ready(val concept: Concept?, val category: ConceptCategory?) : ConceptWindowState
}

/**
 * Everything the JSON paste dialog shows (step C6-খ). [draft] is set only while [text] is a clean paste and [match] says how its
 * category relates to the categories of this card's own scope; [error] is the Bengali sentence for a faulty paste; [problem] is the
 * reason the last "add" wrote nothing.
 */
data class ConceptJsonPasteUi(
    val open: Boolean = false,
    val text: String = "",
    val draft: ConceptJsonDraft? = null,
    val error: String? = null,
    val match: ConceptJsonCategoryMatch? = null,
    val choice: ConceptJsonCategoryChoice? = null,
    /** The card already has a concept: waiting for the person to confirm the replacement. */
    val askReplace: Boolean = false,
    val busy: Boolean = false,
    val problem: String? = null,
) {
    val canSubmit: Boolean get() = !askReplace && ConceptJsonPasteRules.canSubmit(draft, match, choice, busy)
}

/**
 * The concept window of ONE card (step C2: read only; the editor of step C3-খ asks it to read again after a save). [repository] is the repository of the card's own scope, so a Type CQ
 * window never reads a Chapter CQ concept and the other way round (plan §1.8).
 */
class ConceptWindowViewModel(
    private val repository: ConceptRepository,
    private val groupKey: String,
) : ViewModel() {
    /** True for the concept of a whole topic / chapter; the screens then word their messages for that. */
    val isContainer: Boolean get() = QuestionGroupKey.isContainer(groupKey)

    var state by mutableStateOf<ConceptWindowState>(ConceptWindowState.Loading)
        private set

    /** True while a delete is running (the buttons wait). */
    var deleting by mutableStateOf(false)
        private set

    /** Set when the last delete did not go through; cleared by the next try or [dismissDeleteError]. */
    var deleteFailed by mutableStateOf(false)
        private set

    // The importer works on the repository of THIS scope only, so a Type CQ paste never touches Chapter CQ rows (plan §1.8).
    private val importer = ConceptJsonImporter(repository)
    private var parseJob: Job? = null

    /** The state of the JSON paste dialog (step C6-খ). It lives here, so a screen turn does not lose the pasted text. */
    var paste by mutableStateOf(ConceptJsonPasteUi())
        private set

    /** Set after a successful paste; the screen shows it once and calls [consumePasteDone]. */
    var pasteDoneMessage by mutableStateOf<String?>(null)
        private set

    init {
        load()
    }

    fun openPaste() {
        if (paste.open) return
        paste = ConceptJsonPasteUi(open = true)
    }

    /** Closes the dialog and forgets the text. Does nothing while a save runs (a save must not lose its screen). */
    fun closePaste() {
        if (paste.busy) return
        parseJob?.cancel()
        paste = ConceptJsonPasteUi()
    }

    fun consumePasteDone() {
        pasteDoneMessage = null
    }

    /** A new text: it is read again (off the main thread) and the category state is looked up in this scope. */
    fun setPasteText(text: String) {
        if (!paste.open || paste.busy) return
        parseJob?.cancel()
        paste = paste.copy(text = text, draft = null, error = null, match = null, problem = null, askReplace = false)
        if (text.isBlank()) return
        parseJob = viewModelScope.launch {
            val result = withContext(Dispatchers.Default) { ConceptJsonParser.parse(text) }
            when (result) {
                is ConceptJsonResult.Failure -> {
                    paste = paste.copy(draft = null, error = result.message, match = null, choice = null)
                }
                is ConceptJsonResult.Success -> {
                    val match = try {
                        importer.matchCategory(result.draft)
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    }
                    paste = if (match == null) {
                        paste.copy(draft = null, error = ConceptJsonPasteRules.CATEGORY_UNREADABLE, match = null, choice = null)
                    } else {
                        paste.copy(draft = result.draft, error = null, match = match, choice = ConceptJsonPasteRules.keepChoice(match, paste.choice))
                    }
                }
            }
        }
    }

    fun chooseCategory(choice: ConceptJsonCategoryChoice) {
        if (paste.busy) return
        if (choice in ConceptJsonPasteRules.choicesFor(paste.match)) paste = paste.copy(choice = choice, problem = null)
    }

    /** "যোগ করুন": asks first when the card already has a concept, otherwise adds. */
    fun submitPaste() {
        val ui = paste
        val draft = ui.draft ?: return
        if (!ui.canSubmit) return
        paste = ui.copy(busy = true, problem = null)
        viewModelScope.launch {
            val has = try {
                importer.cardHasConcept(groupKey)
            } catch (cancelled: CancellationException) {
                throw cancelled
            } catch (e: Exception) {
                paste = paste.copy(busy = false, problem = ConceptJsonImporter.problemText(ConceptJsonOutcome.Failed(e.message ?: "অপ্রত্যাশিত সমস্যা")))
                return@launch
            }
            if (has) {
                paste = paste.copy(busy = false, askReplace = true)
            } else {
                applyPaste(draft)
            }
        }
    }

    fun cancelReplace() {
        if (!paste.busy) paste = paste.copy(askReplace = false)
    }

    /** The person confirmed that the old concept (with its pictures) may be replaced. */
    fun confirmReplace() {
        val draft = paste.draft ?: return
        if (paste.busy || !paste.askReplace) return
        paste = paste.copy(askReplace = false, busy = true, problem = null)
        viewModelScope.launch { applyPaste(draft) }
    }

    private suspend fun applyPaste(draft: ConceptJsonDraft) {
        paste = paste.copy(busy = true)
        val outcome = importer.apply(groupKey, draft, ConceptJsonPasteRules.effectiveChoice(paste.match, paste.choice))
        when (outcome) {
            is ConceptJsonOutcome.Added -> {
                val createdName = if (outcome.createdCategory) draft.categoryName else null
                parseJob?.cancel()
                paste = ConceptJsonPasteUi()
                pasteDoneMessage = ConceptJsonPasteRules.doneText(createdName)
                refresh()
            }
            is ConceptJsonOutcome.NeedsChoice -> {
                // The categories changed while the dialog was open: show the new state and ask again.
                paste = paste.copy(
                    busy = false,
                    match = outcome.match,
                    choice = ConceptJsonPasteRules.keepChoice(outcome.match, paste.choice),
                    problem = ConceptJsonPasteRules.CATEGORY_CHANGED,
                )
            }
            else -> {
                paste = paste.copy(busy = false, problem = ConceptJsonImporter.problemText(outcome))
            }
        }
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
