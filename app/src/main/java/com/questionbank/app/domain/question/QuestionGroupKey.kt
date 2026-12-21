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
    }

    fun of(group: SavedGroup): String? =
        group.stimulusId?.let { "s-$it" } ?: group.subQuestions.firstOrNull()?.let { "q-${it.id}" }

    fun parse(key: String): Parsed? {
        if (key.length <= 2) return null
        val id = key.substring(2)
        if (id.isBlank()) return null
        return when {
            key.startsWith("s-") -> Parsed.Stimulus(id)
            key.startsWith("q-") -> Parsed.Single(id)
            key.startsWith("t-") -> Parsed.Topic(id)
            key.startsWith("c-") -> Parsed.Chapter(id)
            else -> null
        }
    }
}
