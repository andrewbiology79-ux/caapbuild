package com.questionbank.app.domain.concept

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Remembers the last choice of the Profile concept window (plan C5: "ফিল্টার শেষ বাছাই মনে রাখবে"). One instance lives as long as
 * the app process, so leaving the window and coming back (or turning the phone) finds the same choice; after the app is closed
 * the window starts from the default, which the plan allows. Nothing is written to the database or to a file.
 *
 * What it remembers can be out of date (a topic deleted meanwhile); the window reconciles it with [ConceptFilterRules.reconcile]
 * before using it and stores the cleaned value back.
 */
class ConceptFilterMemory(initial: ConceptFilter = ConceptFilter()) {
    private val flow = MutableStateFlow(initial)

    val state: StateFlow<ConceptFilter> get() = flow

    fun current(): ConceptFilter = flow.value

    /** Applies [transform] to the remembered filter in one atomic step and returns the new value. */
    fun update(transform: (ConceptFilter) -> ConceptFilter): ConceptFilter {
        while (true) {
            val before = flow.value
            val after = transform(before)
            if (flow.compareAndSet(before, after)) return after
        }
    }

    /** Goes back to the default (Chapter CQ, nothing chosen, all categories). */
    fun reset() {
        flow.value = ConceptFilter()
    }
}
