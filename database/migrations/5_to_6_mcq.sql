-- Room migration 5 -> 6: standalone MCQ question bank and completed practice history.
-- CREATE-only migration: all existing QuestionBank rows remain untouched.
CREATE TABLE IF NOT EXISTS mcq_questions (
    question_id TEXT NOT NULL,
    subject TEXT NOT NULL,
    chapter TEXT NOT NULL DEFAULT '',
    question_text TEXT NOT NULL,
    option_a TEXT NOT NULL,
    option_b TEXT NOT NULL,
    option_c TEXT NOT NULL,
    option_d TEXT NOT NULL,
    correct_option INTEGER NOT NULL,
    explanation TEXT NOT NULL DEFAULT '',
    is_archived INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    PRIMARY KEY(question_id)
);
CREATE INDEX IF NOT EXISTS index_mcq_questions_subject_chapter ON mcq_questions(subject, chapter);
CREATE INDEX IF NOT EXISTS index_mcq_questions_updated_at ON mcq_questions(updated_at);

CREATE TABLE IF NOT EXISTS mcq_attempts (
    attempt_id TEXT NOT NULL,
    total_questions INTEGER NOT NULL,
    correct_answers INTEGER NOT NULL,
    wrong_answers INTEGER NOT NULL,
    skipped_questions INTEGER NOT NULL,
    percentage REAL NOT NULL,
    elapsed_seconds INTEGER NOT NULL,
    completed_at INTEGER NOT NULL,
    PRIMARY KEY(attempt_id)
);
CREATE INDEX IF NOT EXISTS index_mcq_attempts_completed_at ON mcq_attempts(completed_at);
