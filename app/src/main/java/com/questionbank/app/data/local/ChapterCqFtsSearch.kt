package com.questionbank.app.data.local

import androidx.room.useReaderConnection

/** Chapter-scoped FTS5 lookup. The FTS table is a canonical SQLite object, not a Room @Entity. */
suspend fun QuestionBankDatabase.chapterCqFtsMatch(chapterId: String, match: String): List<String> =
    useReaderConnection { connection ->
        connection.usePrepared(
            "SELECT q.question_id FROM chapter_cq_question_fts f " +
                "JOIN chapter_cq_questions q ON q.fts_id = f.rowid " +
                "WHERE f.chapter_cq_question_fts MATCH ? AND q.chapter_id = ?"
        ) { statement ->
            statement.bindText(1, match)
            statement.bindText(2, chapterId)
            buildList {
                while (statement.step()) add(statement.getText(0))
            }
        }
    }
