package com.questionbank.app.domain.paper

/** The two independent CQ stores can reuse the same raw UUID, so the scope is part of every selection key. */
enum class SelectedQuestionScope { TYPE_CQ, CHAPTER_CQ }

data class SelectedQuestionRef(
    val scope: SelectedQuestionScope,
    val id: String,
)

/** Pure rules for the global CQ selection (Create window plan, step D). */
object SelectedQuestionRules {
    private val safeId = Regex("[A-Za-z0-9_-]+")

    fun isValid(ref: SelectedQuestionRef): Boolean =
        ref.id.isNotBlank() && safeId.matches(ref.id)

    fun toggle(selected: List<SelectedQuestionRef>, ref: SelectedQuestionRef): List<SelectedQuestionRef> {
        if (!isValid(ref)) return selected
        return if (ref in selected) selected.filterNot { it == ref } else selected + ref
    }

    fun setSelected(
        selected: List<SelectedQuestionRef>,
        refs: List<SelectedQuestionRef>,
        wanted: Boolean,
    ): List<SelectedQuestionRef> {
        val result = selected.toMutableList()
        refs.filter(::isValid).distinct().forEach { ref ->
            if (wanted && ref !in result) result += ref
            if (!wanted) result.removeAll { it == ref }
        }
        return result
    }

    fun remove(selected: List<SelectedQuestionRef>, ref: SelectedQuestionRef): List<SelectedQuestionRef> =
        selected.filterNot { it == ref }

    /** Serializes to a valid JSON array of compact strings; safe IDs need no additional escaping. */
    fun encode(selected: List<SelectedQuestionRef>): String = selected
        .filter(::isValid)
        .distinct()
        .joinToString(separator = ",", prefix = "[", postfix = "]") { ref ->
            "\"${ref.scope.name}:${ref.id}\""
        }

    /** Reads only the known compact-string shape and ignores malformed / unknown entries. */
    fun decode(raw: String?): List<SelectedQuestionRef> {
        if (raw.isNullOrBlank()) return emptyList()
        val pattern = Regex("\"(TYPE_CQ|CHAPTER_CQ):([A-Za-z0-9_-]+)\"")
        return pattern.findAll(raw).mapNotNull { match ->
            val scope = runCatching { SelectedQuestionScope.valueOf(match.groupValues[1]) }.getOrNull()
                ?: return@mapNotNull null
            SelectedQuestionRef(scope, match.groupValues[2]).takeIf(::isValid)
        }.distinct().toList()
    }
}
