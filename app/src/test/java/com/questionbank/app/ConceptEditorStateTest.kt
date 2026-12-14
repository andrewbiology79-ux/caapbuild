package com.questionbank.app

import com.questionbank.app.domain.concept.Concept
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.domain.editor.EditorMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step C3-ক: the pure state of the concept editor (no Android, no database). */
class ConceptEditorStateTest {
    private var counter = 0
    private fun key() = "k${++counter}"

    private fun stored() = Concept(
        id = "c1",
        groupKey = "s-st",
        categoryId = "cat",
        parts = listOf(
            ConceptPart(ConceptPartKind.HEADING, "শিরোনাম", id = "p1"),
            ConceptPart(ConceptPartKind.TEXT, "লেখা \$x^2\$", id = "p2"),
            ConceptPart(ConceptPartKind.IMAGE, imageId = "img", id = "p3"),
        ),
        createdAt = 1,
        updatedAt = 2,
    )

    @Test
    fun cardWithoutConceptOpensWithOneEmptyBoxAndIsNotDirty() {
        val state = ConceptEditorState.open("s-st", null, ::key)
        assertEquals(1, state.parts.size)
        assertEquals(ConceptPartKind.TEXT, state.parts[0].kind)
        assertFalse(state.isDirty)
        assertEquals(EditorMode.MINIMUM, state.mode)
    }

    @Test
    fun emptyBoxesAddedAndLeftBlankAreNotAChange() {
        val state = ConceptEditorState.open("s-st", null, ::key).addHeading(key()).addText(key())
        assertEquals(3, state.parts.size)
        assertFalse(state.isDirty)
        assertTrue(state.savableParts().isEmpty())
    }

    @Test
    fun typingMakesItDirtyAndTypingItBackMakesItCleanAgain() {
        val opened = ConceptEditorState.open("s-st", stored(), ::key)
        assertFalse(opened.isDirty)
        val box = opened.parts[1].key
        val typed = opened.editText(box, "অন্য লেখা")
        assertTrue(typed.isDirty)
        assertFalse(typed.editText(box, "লেখা \$x^2\$").isDirty)
    }

    @Test
    fun openedBoxesKeepStoredIdsAndSaveHandsThemBack() {
        val state = ConceptEditorState.open("s-st", stored(), ::key)
        assertEquals(listOf("p1", "p2", "p3"), state.savableParts().map { it.id })
        assertEquals(listOf("শিরোনাম", "লেখা \$x^2\$", null), state.savableParts().map { it.text })
        assertEquals(setOf("img"), state.imageIds())
    }

    @Test
    fun newBoxesComeAtTheEndWithoutAStoredId() {
        val state = ConceptEditorState.open("s-st", stored(), ::key).addHeading(key()).addText(key())
        val last = state.parts.takeLast(2)
        assertEquals(listOf(ConceptPartKind.HEADING, ConceptPartKind.TEXT), last.map { it.kind })
        assertEquals(listOf("", ""), last.map { it.savedId })
    }

    @Test
    fun removingTheOnlyBoxLeavesOneEmptyBodyBox() {
        val state = ConceptEditorState.open("s-st", null, ::key)
        val removed = state.remove(state.parts[0].key, "fresh")
        assertEquals(listOf("fresh"), removed.parts.map { it.key })
        assertEquals(ConceptPartKind.TEXT, removed.parts[0].kind)
    }

    @Test
    fun removingABoxOfStoredConceptIsAChange() {
        val opened = ConceptEditorState.open("s-st", stored(), ::key)
        val removed = opened.remove(opened.parts[2].key, "unused")
        assertEquals(2, removed.parts.size)
        assertTrue(removed.isDirty)
        assertEquals(opened, opened.remove("no-such-key", "unused"))
    }

    @Test
    fun changingTheCategoryIsAChangeAndBackIsNot() {
        val opened = ConceptEditorState.open("s-st", stored(), ::key)
        assertTrue(opened.setCategory(null).isDirty)
        assertTrue(opened.setCategory("other").isDirty)
        assertFalse(opened.setCategory("other").setCategory("cat").isDirty)
    }

    @Test
    fun headingIsSavedAsOneCleanLineAndPictureBoxIgnoresTyping() {
        val opened = ConceptEditorState.open("s-st", null, ::key).addHeading("h").addImage("i", "img")
        val typed = opened.editText("h", "  এক \n দুই ").editText("i", "ছবির লেখা")
        assertEquals(listOf("এক দুই", null), typed.savableParts().map { it.text })
        assertEquals(listOf(null, "img"), typed.savableParts().map { it.imageId })
    }

    @Test
    fun modeIsKeptButIsNotAChange() {
        val full = ConceptEditorState.open("s-st", null, ::key).setMode(EditorMode.FULL)
        assertEquals(EditorMode.FULL, full.mode)
        assertFalse(full.isDirty)
    }

    // ---- step C3-গ-খ: replacing a picture ----

    @Test
    fun replacingAPictureKeepsItsPlaceAndMakesItANewPart() {
        val opened = ConceptEditorState.open("s-st", stored(), ::key)
        val box = opened.parts.last { it.kind == ConceptPartKind.IMAGE }
        val replaced = opened.replaceImage(box.key, "img2")
        assertEquals(opened.parts.map { it.key }, replaced.parts.map { it.key })
        val now = replaced.parts.last()
        assertEquals("img2", now.imageId)
        assertEquals("", now.savedId)
        assertEquals(setOf("img2"), replaced.imageIds())
        assertTrue(replaced.isDirty)
    }

    @Test
    fun replacingWithTheSamePictureOrOnAnotherKindOfBoxChangesNothing() {
        val opened = ConceptEditorState.open("s-st", stored(), ::key)
        val picture = opened.parts.last { it.kind == ConceptPartKind.IMAGE }
        val text = opened.parts.first { it.kind == ConceptPartKind.TEXT }
        assertEquals(opened, opened.replaceImage(picture.key, "img"))
        assertEquals(opened, opened.replaceImage(text.key, "img2"))
        assertEquals(opened, opened.replaceImage("no-such-key", "img2"))
        assertFalse(opened.isDirty)
    }

    @Test
    fun addingAPictureThenRemovingItIsNoChange() {
        val opened = ConceptEditorState.open("s-st", null, ::key)
        val added = opened.addImage("pic", "img")
        assertTrue(added.isDirty)
        assertEquals(setOf("img"), added.imageIds())
        val removed = added.remove("pic", key())
        assertFalse(removed.isDirty)
        assertTrue(removed.imageIds().isEmpty())
    }

    @Test
    fun aBoxAddedBeforeAnotherLandsRightThereNotAtTheEnd() {
        val base = ConceptEditorState.open("s-st", null, ::key).addHeading("h1").addText("t2")
        val firstKey = base.parts[0].key
        val withText = base.addText("new-text", beforeKey = "h1")
        assertEquals(listOf(firstKey, "new-text", "h1", "t2"), withText.parts.map { it.key })
        val withHeading = base.addHeading("new-heading", beforeKey = firstKey)
        assertEquals(listOf("new-heading", firstKey, "h1", "t2"), withHeading.parts.map { it.key })
        val withImage = base.addImage("pic", "img", beforeKey = "t2")
        assertEquals(listOf(firstKey, "h1", "pic", "t2"), withImage.parts.map { it.key })
    }

    @Test
    fun noKeyOrAnUnknownKeyAddsAtTheEnd() {
        val base = ConceptEditorState.open("s-st", null, ::key).addHeading("h1")
        assertEquals("a", base.addText("a").parts.last().key)
        assertEquals("b", base.addText("b", beforeKey = "gone").parts.last().key)
        assertEquals("c", base.addImage("c", "img", beforeKey = null).parts.last().key)
    }
}
