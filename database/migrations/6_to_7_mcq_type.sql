-- Question browsing v0.2.233: add an optional user-defined type/topic to MCQ rows.
ALTER TABLE mcq_questions ADD COLUMN question_type TEXT NOT NULL DEFAULT '';
CREATE INDEX IF NOT EXISTS index_mcq_questions_subject_type ON mcq_questions(subject, question_type);
