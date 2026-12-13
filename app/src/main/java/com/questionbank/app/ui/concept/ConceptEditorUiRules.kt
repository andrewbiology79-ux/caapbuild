package com.questionbank.app.ui.concept

import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.editor.EditorMode as DomainMode
import com.questionbank.app.ui.question.EditorMode as UiMode

/**
 * Small pure decisions of the concept editor screen (step C3-খ), kept out of the composables so a JVM test can check them.
 * No Android here.
 */
object ConceptEditorUiRules {
    /** The editor state uses domain.editor.EditorMode; the shared Minimum / Full tabs use ui.question.EditorMode. */
    fun toUiMode(mode: DomainMode): UiMode = when (mode) {
        DomainMode.MINIMUM -> UiMode.MINIMUM
        DomainMode.FULL -> UiMode.FULL
    }

    fun toDomainMode(mode: UiMode): DomainMode = when (mode) {
        UiMode.MINIMUM -> DomainMode.MINIMUM
        UiMode.FULL -> DomainMode.FULL
    }

    /** The round save button works only for a loaded editor with a real change, and never twice at once. */
    fun canSave(loaded: Boolean, dirty: Boolean, saving: Boolean): Boolean = loaded && dirty && !saving

    /**
     * A corner "x" is shown only when there is more than one box (plan §1.4). A picture box can always be removed, so a
     * concept that holds only a picture is never stuck with it.
     */
    fun canRemove(boxCount: Int, kind: ConceptPartKind): Boolean = boxCount > 1 || kind == ConceptPartKind.IMAGE

    /** The Σ formula bar is a Full-mode extra and only for body text (a heading is one plain line). */
    fun showMathBar(mode: DomainMode, kind: ConceptPartKind): Boolean = mode == DomainMode.FULL && kind == ConceptPartKind.TEXT

    /** Box heights follow the solution boxes: 88 dp in Minimum, 112 dp in Full; a heading is one short line. */
    fun minHeightDp(mode: DomainMode, kind: ConceptPartKind): Int = when {
        kind == ConceptPartKind.HEADING -> 56
        mode == DomainMode.FULL -> 112
        else -> 88
    }

    /** What the eye shows: exactly what a save would store (blank boxes dropped, headings as one clean line). */
    fun previewParts(state: ConceptEditorState): List<ConceptPart> = state.savableParts()

    /** The box's label number among boxes of its own kind, counted from 1 ("হেডিং 2", "লেখা 3"). */
    fun numberAmongKind(parts: List<ConceptEditorPart>, index: Int): Int {
        require(index in parts.indices) { "index out of range" }
        val kind = parts[index].kind
        return parts.take(index + 1).count { it.kind == kind }
    }

    /** True when a box was added by a button: the box count grew, so the screen scrolls to the end. */
    fun grew(previousCount: Int, nowCount: Int): Boolean = nowCount > previousCount

    /**
     * Which notice the screen shows for a brought-back draft. "Changed elsewhere" stays visible while the person keeps typing
     * (the ViewModel keeps draftIsStale); "restored" disappears with the first new change (the ViewModel clears restoredFromDraft).
     */
    fun draftNotice(restoredFromDraft: Boolean, draftIsStale: Boolean): DraftNotice = when {
        draftIsStale -> DraftNotice.CONCEPT_CHANGED_ELSEWHERE
        restoredFromDraft -> DraftNotice.RESTORED
        else -> DraftNotice.NONE
    }

    enum class DraftNotice { NONE, RESTORED, CONCEPT_CHANGED_ELSEWHERE }
}
