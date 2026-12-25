-- Room schema 7 -> 8: add independent whole-MCQ bookmarks.
-- Existing CQ ক/খ bookmarks continue to use the pre-existing app_metadata store.
CREATE TABLE IF NOT EXISTS saved_questions (
    bookmark_id TEXT NOT NULL,
    source_scope TEXT NOT NULL,
    source_question_id TEXT NOT NULL,
    source_container_id TEXT NOT NULL DEFAULT '',
    source_subject_id TEXT NOT NULL DEFAULT '',
    group_key TEXT NOT NULL DEFAULT '',
    part_label TEXT NOT NULL DEFAULT '',
    question_text TEXT NOT NULL,
    stimulus_text TEXT NOT NULL DEFAULT '',
    subject_name TEXT NOT NULL DEFAULT '',
    chapter_name TEXT NOT NULL DEFAULT '',
    type_name TEXT NOT NULL DEFAULT '',
    option_a TEXT NOT NULL DEFAULT '',
    option_b TEXT NOT NULL DEFAULT '',
    option_c TEXT NOT NULL DEFAULT '',
    option_d TEXT NOT NULL DEFAULT '',
    correct_option INTEGER NOT NULL DEFAULT -1,
    explanation TEXT NOT NULL DEFAULT '',
    saved_at INTEGER NOT NULL,
    PRIMARY KEY(bookmark_id)
);
CREATE INDEX IF NOT EXISTS index_saved_questions_source_scope_type_name ON saved_questions(source_scope, type_name);
CREATE INDEX IF NOT EXISTS index_saved_questions_scope_subject_chapter ON saved_questions(source_scope, subject_name, chapter_name);
CREATE INDEX IF NOT EXISTS index_saved_questions_saved_at ON saved_questions(saved_at);
