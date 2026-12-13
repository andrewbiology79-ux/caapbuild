package com.questionbank.app.domain.repository

/** Unsaved concept-editor drafts of ONE scope, one per card; opaque JSON (see ConceptEditorDraftCodec). */
interface ConceptDraftRepository {
    suspend fun load(groupKey: String): String?

    /** Writes the draft unless the card is gone (then it removes any draft and writes nothing). */
    suspend fun save(groupKey: String, draftJson: String)

    suspend fun discard(groupKey: String)
}
