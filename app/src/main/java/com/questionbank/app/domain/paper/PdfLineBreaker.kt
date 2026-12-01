package com.questionbank.app.domain.paper

/** One piece of a line: a word, a space, a formula (all measured by the caller) or a forced line end. */
data class PdfAtom(val width: Float, val isSpace: Boolean = false, val isBreak: Boolean = false)

/** A line made of atoms [from] until [to] (exclusive) of the input list. Spaces at the line's ends are not part of it. */
data class PdfLine(val from: Int, val to: Int, val width: Float)

/**
 * Plan 2026-12-01, step H-1b: the line-breaking rule of the PDF. Pure Kotlin. The caller measures every word and formula (the
 * widths come from the Android Paint and from the formula bitmaps) and this rule only decides where the lines break, so a JVM
 * test covers it.
 *
 * Words and formulas are filled into a line while they fit; the first atom that does not fit starts the next line. Spaces at the
 * start and end of a line are dropped. An atom wider than the line stands alone on its own line (the caller shrinks or splits it
 * beforehand when it needs to). A forced break ([PdfAtom.isBreak]) always ends the line; two in a row make a blank line.
 */
object PdfLineBreaker {
    fun breakLines(atoms: List<PdfAtom>, maxWidth: Float): List<PdfLine> {
        require(maxWidth > 0f) { "maxWidth must be positive" }
        val lines = ArrayList<PdfLine>()
        var start = 0
        var index = 0
        var width = 0f
        var lastContent = -1 // the last non-space atom of the current line
        var contentWidth = 0f // the width up to and including lastContent

        fun close(endExclusive: Int) {
            lines += PdfLine(start, endExclusive, contentWidth)
        }

        while (index < atoms.size) {
            val atom = atoms[index]
            if (atom.isBreak) {
                close(if (lastContent >= 0) lastContent + 1 else start)
                index++
                start = index
                width = 0f
                lastContent = -1
                contentWidth = 0f
                continue
            }
            if (atom.isSpace) {
                if (lastContent >= 0) width += atom.width // a space at the start of a line is dropped
                else start = index + 1
                index++
                continue
            }
            if (lastContent >= 0 && width + atom.width > maxWidth + EPS) {
                close(lastContent + 1)
                start = index
                width = 0f
                lastContent = -1
                contentWidth = 0f
                continue
            }
            width += atom.width
            lastContent = index
            contentWidth = width
            index++
        }
        if (lastContent >= 0) close(lastContent + 1)
        return lines
    }

    private const val EPS = 0.001f
}
