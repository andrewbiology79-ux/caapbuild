package com.questionbank.app.domain.question

/** One stored question row, in list order: enough to know which card it belongs to. */
data class CardOrderRow(val questionId: String, val stimulusId: String?)

/** Where "এর আগে / পরে পেস্ট" puts the pasted cards: beside the card [groupKey]. */
data class PasteAnchor(val groupKey: String, val after: Boolean)

/** Pure ordering rule of "এর আগে / পরে পেস্ট" (no Android classes, so it runs in plain JVM unit tests). */
object CardOrderRules {
    /**
     * The question ids of one topic / chapter in their new order: the cards [movedKeys] (in that order) are taken out and put
     * right before or after the card [anchorKey]. The questions of one card stay together. Null (change nothing) when a key is
     * unknown or repeated, nothing is moved, or the anchor is itself one of the moved cards.
     */
    fun place(rows: List<CardOrderRow>, movedKeys: List<String>, anchorKey: String, after: Boolean): List<String>? {
        val cards = LinkedHashMap<String, MutableList<String>>()
        rows.forEach { row ->
            val key = row.stimulusId?.let { "s-$it" } ?: "q-${row.questionId}"
            cards.getOrPut(key) { ArrayList() }.add(row.questionId)
        }
        if (movedKeys.isEmpty() || movedKeys.distinct().size != movedKeys.size) return null
        if (anchorKey !in cards || anchorKey in movedKeys || movedKeys.any { it !in cards }) return null
        val order = cards.keys.filterNot { it in movedKeys }.toMutableList()
        order.addAll(order.indexOf(anchorKey) + if (after) 1 else 0, movedKeys)
        return order.flatMap { cards.getValue(it) }
    }
}
