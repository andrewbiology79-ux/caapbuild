package com.questionbank.app.ui.question

import android.util.LruCache

/**
 * Process-wide cache of the work that turns a card's text into drawing instructions (formula/text split and the word pieces of a line
 * that holds a formula). LazyColumn drops a card that leaves the screen and composes it again when it comes back; without this cache
 * the text was split again every time, which is what made fast scrolling feel like shaking. The cached lists are never changed.
 */
internal object LatexTextCache {
    private val runs = object : LruCache<String, List<LatexRenderRun>>(1_500) {}
    private val prose = object : LruCache<String, List<ProsePiece>>(3_000) {}

    fun runsOf(text: String): List<LatexRenderRun> =
        runs.get(text) ?: buildRenderRuns(tokenizeLatexText(text)).also { runs.put(text, it) }

    fun proseOf(text: String): List<ProsePiece> =
        prose.get(text) ?: splitProseForFlow(text).also { prose.put(text, it) }
}
