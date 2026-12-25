package com.questionbank.app.ui.question

import com.questionbank.app.data.repository.SavedCqMove
import com.questionbank.app.data.repository.SavedCqPartStore
import com.questionbank.app.domain.question.SavedCqPart
import kotlin.coroutines.cancellation.CancellationException
import com.questionbank.app.data.repository.CardClipboard
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.question.PasteAnchor
import com.questionbank.app.domain.question.SaveResult
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import com.questionbank.app.ui.format.toBengali

/** What a paste did: the text to show, and whether the clipboard should be cleared. */
internal data class PasteReport(val message: String, val clearClipboard: Boolean)

/**
 * The one paste rule of the list pages and the Filter tab: a full copy of every clipboard card is saved in [containerId]; for a
 * cut the originals are then deleted. With an [anchor] the cards are put beside that card, and cards cut from this same
 * container ([liveKeys] = its card keys) are only moved.
 */
internal suspend fun pasteCardsInto(
    repository: TypeCqQuestionRepository,
    content: CardClipboard.Content,
    scopeId: String,
    containerId: String,
    anchor: PasteAnchor?,
    liveKeys: Set<String>,
    containerLocative: String,
    cutSourceKept: String,
    sortedNote: String,
    bookmarks: SavedCqPartStore? = null,
): PasteReport {
    var message = ""
    if (!content.isExclusiveTo(scopeId)) {
        val containsTypeCards = content.entries.any { it.scope == scopeId }
        message = if (containsTypeCards) {
            "একাধিক CQ scope-এর কার্ড একসঙ্গে পেস্ট করা যাবে না।"
        } else {
            "এই ক্লিপবোর্ডে ${if (scopeId == CqScopeSpec.TYPE_CQ) "Type CQ" else "Chapter CQ"}-র কার্ড নেই।"
        }
        // Wrong-scope or mixed content must remain available to its owner.
        return PasteReport(message, false)
    }
    val entries = if (content.cut) content.entries.filter { it.containerId != containerId } else content.entries
    val movedHere = if (content.cut && anchor != null) {
        content.entries.filter { it.containerId == containerId && it.groupKey in liveKeys }
    } else {
        emptyList()
    }
    if (anchor != null && movedHere.any { it.groupKey == anchor.groupKey }) {
        message = "কাট করা কার্ডের আগে বা পরে সেটিকেই পেস্ট করা যায় না। অন্য কার্ড বেছে নিন।"
        return PasteReport(message, false)
    }
    if (entries.isEmpty() && movedHere.isEmpty()) {
        message = "কাট করা কার্ড এই ${containerLocative}ই আছে, তাই সরানোর কিছু নেই।"
        return PasteReport(message, content.cut)
    }
    var copied = 0
    val done = ArrayList<CardClipboard.Entry>()
    val newKeys = HashMap<CardClipboard.Entry, String>()
    val bookmarkMoves = HashMap<CardClipboard.Entry, List<SavedCqMove>>()
    val savedScope = if (scopeId == CqScopeSpec.TYPE_CQ) SavedCqPart.TYPE_CQ else SavedCqPart.CHAPTER_CQ
    for (entry in entries) {
        val result = repository.copyGroupToTopic(entry.containerId, entry.groupKey, containerId)
        if (result is SaveResult.Saved) {
            copied++
            done += entry
            val key = result.stimulusId?.let { "s-$it" } ?: result.questionIds.firstOrNull()?.let { "q-$it" }
            if (key != null) newKeys[entry] = key
            if (content.cut && bookmarks != null && key != null) {
                bookmarkMoves[entry] = bookmarkMovesFor(repository, bookmarks, savedScope, entry, containerId, key)
            }
        }
    }
    val failed = if (anchor == null) entries.size - copied else content.entries.size - copied - movedHere.size
    // Clipboard order is kept: moved cards keep their own key, copied cards have a new one.
    val pasted = content.entries.mapNotNull { if (it in movedHere) it.groupKey else newKeys[it] }
    val placed = anchor != null && pasted.isNotEmpty() &&
        repository.placeCards(containerId, pasted, anchor.groupKey, anchor.after)
    if (!content.cut && anchor == null) {
        message = if (failed == 0) "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে।" else
            "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, ${failed.toBengali()} টি পাওয়া যায়নি।"
        return PasteReport(message, false)
    }
    var removed = true
    for ((sourceTopic, list) in done.groupBy { it.containerId }) {
        if (repository.deleteGroups(sourceTopic, list.map { it.groupKey })) {
            // Only after the originals are gone; if they remain, their bookmarks stay on them.
            bookmarks?.relocate(list.flatMap { bookmarkMoves[it].orEmpty() }, containerId)
        } else {
            removed = false
        }
    }
    if (anchor != null) {
        val missing = if (failed > 0) " ${failed.toBengali()} টি কার্ড পেস্ট করা যায়নি।" else ""
        val side = if (anchor.after) "পরে" else "আগে"
        message = when {
            !removed -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু আগের জায়গা থেকে মুছতে পারেনি ${cutSourceKept}"
            !placed && copied > 0 -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু বেছে নেওয়া জায়গায় বসানো যায়নি; তালিকার শেষে আছে।$missing"
            !placed -> "কার্ড পেস্ট করা যায়নি। আবার চেষ্টা করুন।"
            else -> "${pasted.size.toBengali()} টি কার্ড বেছে নেওয়া কার্ডের $side পেস্ট হয়েছে।$missing$sortedNote"
        }
        return PasteReport(message, content.cut && removed && failed == 0 && (placed || movedHere.isEmpty()))
    }
    message = when {
        failed == 0 && removed -> "${copied.toBengali()} টি কার্ড সরানো হয়েছে।"
        !removed -> "${copied.toBengali()} টি কার্ড পেস্ট হয়েছে, কিন্তু আগের জায়গা থেকে মুছতে পারেনি ${cutSourceKept}"
        else -> "${copied.toBengali()} টি কার্ড সরানো হয়েছে, ${failed.toBengali()} টি পাওয়া যায়নি।"
    }
    return PasteReport(message, removed && failed == 0)
}

/** Matches saved sub-questions of a cut card to the pasted copy by label (ক/খ), which is unique within a card. */
private suspend fun bookmarkMovesFor(
    repository: TypeCqQuestionRepository,
    bookmarks: SavedCqPartStore,
    savedScope: String,
    source: CardClipboard.Entry,
    containerId: String,
    newKey: String,
): List<SavedCqMove> = try {
    val originals = repository.loadGroup(source.containerId, source.groupKey)?.subQuestions.orEmpty()
    val saved = bookmarks.partsFor(savedScope, originals.map { it.id }.toSet())
    if (saved.isEmpty()) {
        emptyList()
    } else {
        val copies = repository.loadGroup(containerId, newKey)?.subQuestions.orEmpty()
        saved.mapNotNull { part ->
            val copy = copies.firstOrNull { it.label?.letter == part.label } ?: return@mapNotNull null
            SavedCqMove(part, copy.id, newKey)
        }
    }
} catch (cancelled: CancellationException) {
    throw cancelled
} catch (_: Exception) {
    // A bookmark lookup must never stop the paste itself.
    emptyList()
}
