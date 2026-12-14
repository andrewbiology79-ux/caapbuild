package com.questionbank.app.ui.concept

import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptRules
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

    /**
     * True when the box count grew AND the new box is the last one (it was added by the bottom row): only then the screen
     * scrolls to the end. A box added in the middle appears under the tapped button, already on screen.
     */
    fun addedAtEnd(previousCount: Int, nowCount: Int, previousEndKey: String?, nowEndKey: String?): Boolean =
        grew(previousCount, nowCount) && nowEndKey != previousEndKey

    /**
     * The name of one button row, used in test tags: "top" (above the first box), "bottom" (under the last box), otherwise
     * "at_<n>" (above box n, counted from 0).
     */
    fun slotName(rowIndex: Int, boxCount: Int, atEnd: Boolean): String = when {
        atEnd -> "bottom"
        rowIndex == 0 -> "top"
        else -> "at_$rowIndex"
    }

    /** The eye of one box (it shows only that box's preview, under the box); the ribbon keeps the old "concept_ed_eye" for everything. */
    fun boxEyeTag(index: Int): String = "concept_ed_eye_box_$index"

    /** What the eye of ONE box shows: this box as a save would store it (a blank box shows nothing, a heading is one clean line). */
    fun previewOfPart(part: ConceptEditorPart): List<ConceptPart> {
        val isImage = part.kind == ConceptPartKind.IMAGE
        return ConceptRules.normalizeParts(
            listOf(
                ConceptPart(
                    kind = part.kind,
                    text = if (isImage) null else part.text,
                    imageId = if (isImage) part.imageId else null,
                    id = part.savedId,
                ),
            ),
        )
    }

    /** Only the last row keeps the old "add_text" tag. */
    fun addTextTag(slot: String): String = if (slot == "bottom") "concept_ed_add_text" else "concept_ed_add_text_$slot"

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
