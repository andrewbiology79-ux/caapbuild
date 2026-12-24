package com.questionbank.app.ui.question

import com.questionbank.app.data.repository.CardClipboard

/** Builds the clipboard options of one card; the list pages and the Filter tab use the same rules. */
internal fun cardClipMenu(
    clipboard: CardClipboard,
    content: CardClipboard.Content?,
    entry: CardClipboard.Entry,
    canCopy: Boolean,
    canCut: Boolean,
    canPaste: Boolean,
    onMessage: (String) -> Unit,
    onPaste: (CardClipboard.Content, Boolean) -> Unit,
): CardClipMenu {
    val isCut = content != null && content.cut && entry in content.entries
    val blocked = when {
        !canPaste -> "এই পাতায় ব্যবহার করা যায় না"
        content == null -> "আগে কার্ড কপি বা কাট করুন"
        !content.isExclusiveTo(entry.scope) -> "অন্য ধরনের কার্ড এখানে পেস্ট হবে না"
        isCut -> "কাট করা কার্ডের পাশে পেস্ট হয় না"
        else -> null
    }
    return CardClipMenu(
        isCut = isCut,
        copy = if (!canCopy) null else {
            {
                clipboard.put(listOf(entry), cut = false)
                onMessage("কার্ডটি কপি হয়েছে। যেখানে বসাতে চান সেখানে পেস্ট করুন।")
            }
        },
        cut = if (!canCut) null else {
            {
                clipboard.put(listOf(entry), cut = true)
                onMessage("কার্ডটি কাট হয়েছে। যেখানে বসাতে চান সেখানে পেস্ট করুন।")
            }
        },
        cancelCut = { clipboard.removeGroups(entry.scope, entry.containerId, setOf(entry.groupKey)) },
        paste = if (blocked != null || content == null) null else {
            { after -> onPaste(content, after) }
        },
        pasteBlocked = blocked.orEmpty(),
    )
}
