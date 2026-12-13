package com.questionbank.app

import androidx.room.useWriterConnection
import com.questionbank.app.data.local.QuestionBankDatabase
import kotlinx.coroutines.runBlocking

/**
 * The same small tree in both scopes: subject s, chapter c (Type CQ: topic t), stimulus st with question child,
 * stand-alone question q, and one picture row img.
 */
internal fun seedConceptCards(db: QuestionBankDatabase) = runBlocking {
    db.useWriterConnection { c ->
        for (p in listOf("type_cq", "chapter_cq")) {
            c.exec("INSERT INTO ${p}_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES('s','বিষয়',0,1,1)")
            c.exec("INSERT INTO ${p}_chapters(chapter_id, subject_id, name, sort_order, created_at, updated_at) VALUES('c','s','অধ্যায়',0,1,1)")
            c.exec(
                "INSERT INTO ${p}_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) " +
                    "VALUES('img','media/$p/img.jpg','','img.jpg','image/jpeg',10,10,5,'${"a".repeat(64)}','READY',1,1)"
            )
        }
        c.exec("INSERT INTO type_cq_question_types(question_type_id, code, label, sort_order, is_active) VALUES('qt','QT','ধরন',0,1)")
        c.exec("INSERT INTO type_cq_topics(topic_id, chapter_id, name, sort_order, created_at, updated_at) VALUES('t','c','টপিক',0,1,1)")
        c.exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, reference_text, created_at, updated_at) VALUES('st','t','উদ্দীপক','',1,1)")
        c.exec("INSERT INTO chapter_cq_stimuli(stimulus_id, chapter_id, stimulus_text, reference_text, created_at, updated_at) VALUES('st','c','উদ্দীপক','',1,1)")
        var fts = 0
        for ((id, stimulus) in listOf("child" to "st", "q" to null)) {
            fts++
            c.exec(
                "INSERT INTO type_cq_questions(question_id, fts_id, stimulus_id, topic_id, question_type_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                    "VALUES(?, ?, ?, 't', 'qt', 'ক', 1, ?, '', NULL, ?, 1, 1)",
                id, fts, stimulus, "প্রশ্ন $id", fts,
            )
            c.exec(
                "INSERT INTO chapter_cq_questions(question_id, fts_id, stimulus_id, chapter_id, subquestion_label, marks, question_text, short_answer, rating, sort_order, created_at, updated_at) " +
                    "VALUES(?, ?, ?, 'c', 'ক', 1, ?, '', NULL, ?, 1, 1)",
                id, fts, stimulus, "প্রশ্ন $id", fts,
            )
        }
    }
}
