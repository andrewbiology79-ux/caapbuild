package com.questionbank.app.domain.question

/**
 * Names one card (group) in a navigation route: "s-<stimulusId>" for a group with a stimulus, "q-<questionId>" for a single
 * question without one. Ids are UUIDs, so the key needs no escaping.
 */
object QuestionGroupKey {
    sealed interface Parsed {
        data class Stimulus(val id: String) : Parsed
        data class Single(val id: String) : Parsed

        /** Not a card: the one concept of a Type CQ topic ("t-<topicId>"). */
        data class Topic(val id: String) : Parsed

        /** Not a card: the one concept of a Chapter CQ chapter ("c-<chapterId>"). */
        data class Chapter(val id: String) : Parsed

        /** A ক or খ card ("k-<cardId>"); it has no question group, only a concept. */
        data class ShortCard(val id: String) : Parsed
    }

    fun ofShortCard(cardId: String): String = "k-$cardId"

    fun of(group: SavedGroup): String? =
        group.stimulusId?.let { "s-$it" } ?: group.subQuestions.firstOrNull()?.let { "q-${it.id}" }

    /** Keys of the concept that belongs to a whole topic / chapter (not to a card). */
    fun ofTopic(topicId: String): String = "t-$topicId"

    fun ofChapter(chapterId: String): String = "c-$chapterId"

    fun isContainer(key: String): Boolean = parse(key).let { it is Parsed.Topic || it is Parsed.Chapter }

    fun parse(key: String): Parsed? {
        if (key.length <= 2) return null
        val id = key.substring(2)
        if (id.isBlank()) return null
        return when {
            key.startsWith("s-") -> Parsed.Stimulus(id)
            key.startsWith("q-") -> Parsed.Single(id)
            key.startsWith("t-") -> Parsed.Topic(id)
            key.startsWith("c-") -> Parsed.Chapter(id)
            key.startsWith("k-") -> Parsed.ShortCard(id)
            else -> null
        }
    }
}
