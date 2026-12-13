package com.questionbank.app.ui.navigation

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.navigation.NavBackStackEntry
import androidx.navigation.NavHostController
import com.questionbank.app.ui.concept.ConceptWindowViewModel

/** The saved-state flag the concept editor leaves on the concept window (step C3-খ): "the concept was saved, read it again". */
internal const val CONCEPT_CHANGED_KEY = "concept_changed"

/** Called by the concept editor after a successful save: tells the window under it to read again, then goes back to it. */
internal fun finishConceptEditor(navController: NavHostController) {
    navController.previousBackStackEntry?.savedStateHandle?.set(CONCEPT_CHANGED_KEY, true)
    navController.popBackStack()
}

/**
 * Put next to a concept window: when the editor above it saved, the window reads the concept again WITHOUT a spinner
 * (so its scroll place stays) and clears the flag.
 */
@Composable
internal fun ConceptWindowRefreshOnSave(entry: NavBackStackEntry, viewModel: ConceptWindowViewModel) {
    val changed by entry.savedStateHandle.getStateFlow(CONCEPT_CHANGED_KEY, false).collectAsState()
    LaunchedEffect(changed) {
        if (changed) {
            viewModel.refresh()
            entry.savedStateHandle[CONCEPT_CHANGED_KEY] = false
        }
    }
}
