-- v6 -> v7: MCQ. Only new tables and indexes; existing rows are untouched.
CREATE TABLE IF NOT EXISTS type_cq_mcq_cards (
    card_id TEXT PRIMARY KEY NOT NULL,
    topic_id TEXT NOT NULL,
    rating INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    FOREIGN KEY(topic_id) REFERENCES type_cq_topics(topic_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_cards_topic_id_sort_order ON type_cq_mcq_cards(topic_id, sort_order);
CREATE TABLE IF NOT EXISTS type_cq_mcq_stimulus_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (part_type IN ('TEXT','IMAGE')),
    CHECK ((part_type = 'TEXT' AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(card_id) REFERENCES type_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES type_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_stimulus_parts_card_id_position ON type_cq_mcq_stimulus_parts(card_id, position);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_stimulus_parts_image_id ON type_cq_mcq_stimulus_parts(image_id);
CREATE TABLE IF NOT EXISTS type_cq_mcq_questions (
    question_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    question_text TEXT NOT NULL DEFAULT '',
    correct_option INTEGER,
    no_correct_answer INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (correct_option IS NULL OR correct_option BETWEEN 0 AND 3),
    CHECK (no_correct_answer IN (0,1)),
    CHECK ((no_correct_answer = 1 AND correct_option IS NULL) OR (no_correct_answer = 0 AND correct_option IS NOT NULL)),
    FOREIGN KEY(card_id) REFERENCES type_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_questions_card_id_position ON type_cq_mcq_questions(card_id, position);
CREATE TABLE IF NOT EXISTS type_cq_mcq_question_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    question_id TEXT NOT NULL,
    section TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (section IN ('BODY','EXPLANATION')),
    CHECK (part_type IN ('TEXT','IMAGE')),
    CHECK ((part_type = 'TEXT' AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(question_id) REFERENCES type_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES type_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_question_parts_question_id_section_position ON type_cq_mcq_question_parts(question_id, section, position);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_question_parts_image_id ON type_cq_mcq_question_parts(image_id);
CREATE TABLE IF NOT EXISTS type_cq_mcq_options (
    question_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    option_text TEXT,
    image_id TEXT,
    CHECK (position BETWEEN 0 AND 3),
    CHECK (option_text IS NOT NULL OR image_id IS NOT NULL),
    PRIMARY KEY(question_id, position),
    FOREIGN KEY(question_id) REFERENCES type_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES type_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_options_image_id ON type_cq_mcq_options(image_id);
CREATE TABLE IF NOT EXISTS type_cq_mcq_question_boards (
    id TEXT PRIMARY KEY NOT NULL,
    question_id TEXT NOT NULL,
    board_code TEXT NOT NULL,
    year INTEGER NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CHECK (year BETWEEN 1900 AND 2200),
    FOREIGN KEY(question_id) REFERENCES type_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(board_code) REFERENCES board_catalog(code) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_question_boards_question_id_board_code_year ON type_cq_mcq_question_boards(question_id, board_code, year);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_question_boards_board_code_year ON type_cq_mcq_question_boards(board_code, year);
CREATE TABLE IF NOT EXISTS type_cq_mcq_category_links (
    card_id TEXT NOT NULL,
    category_id TEXT NOT NULL,
    assigned_at INTEGER NOT NULL,
    PRIMARY KEY(card_id, category_id),
    FOREIGN KEY(card_id) REFERENCES type_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(category_id) REFERENCES type_cq_question_categories(category_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_category_links_category_id_card_id ON type_cq_mcq_category_links(category_id, card_id);
CREATE TABLE IF NOT EXISTS type_cq_mcq_concepts (
    concept_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    category_id TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY(card_id) REFERENCES type_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(category_id) REFERENCES type_cq_concept_categories(category_id) ON UPDATE CASCADE ON DELETE SET NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_concepts_card_id ON type_cq_mcq_concepts(card_id);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_concepts_category_id ON type_cq_mcq_concepts(category_id);
CREATE TABLE IF NOT EXISTS type_cq_mcq_concept_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    concept_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (part_type IN ('TEXT','IMAGE','HEADING')),
    CHECK ((part_type IN ('TEXT','HEADING') AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(concept_id) REFERENCES type_cq_mcq_concepts(concept_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES type_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_type_cq_mcq_concept_parts_concept_id_position ON type_cq_mcq_concept_parts(concept_id, position);
CREATE INDEX IF NOT EXISTS index_type_cq_mcq_concept_parts_image_id ON type_cq_mcq_concept_parts(image_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_cards (
    card_id TEXT PRIMARY KEY NOT NULL,
    chapter_id TEXT NOT NULL,
    rating INTEGER,
    sort_order INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (rating IS NULL OR rating BETWEEN 1 AND 5),
    FOREIGN KEY(chapter_id) REFERENCES chapter_cq_chapters(chapter_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_cards_chapter_id_sort_order ON chapter_cq_mcq_cards(chapter_id, sort_order);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_stimulus_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (part_type IN ('TEXT','IMAGE')),
    CHECK ((part_type = 'TEXT' AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(card_id) REFERENCES chapter_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES chapter_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_stimulus_parts_card_id_position ON chapter_cq_mcq_stimulus_parts(card_id, position);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_stimulus_parts_image_id ON chapter_cq_mcq_stimulus_parts(image_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_questions (
    question_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    question_text TEXT NOT NULL DEFAULT '',
    correct_option INTEGER,
    no_correct_answer INTEGER NOT NULL DEFAULT 0,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    CHECK (correct_option IS NULL OR correct_option BETWEEN 0 AND 3),
    CHECK (no_correct_answer IN (0,1)),
    CHECK ((no_correct_answer = 1 AND correct_option IS NULL) OR (no_correct_answer = 0 AND correct_option IS NOT NULL)),
    FOREIGN KEY(card_id) REFERENCES chapter_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_questions_card_id_position ON chapter_cq_mcq_questions(card_id, position);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_question_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    question_id TEXT NOT NULL,
    section TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (section IN ('BODY','EXPLANATION')),
    CHECK (part_type IN ('TEXT','IMAGE')),
    CHECK ((part_type = 'TEXT' AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(question_id) REFERENCES chapter_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES chapter_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_question_parts_question_id_section_position ON chapter_cq_mcq_question_parts(question_id, section, position);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_question_parts_image_id ON chapter_cq_mcq_question_parts(image_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_options (
    question_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    option_text TEXT,
    image_id TEXT,
    CHECK (position BETWEEN 0 AND 3),
    CHECK (option_text IS NOT NULL OR image_id IS NOT NULL),
    PRIMARY KEY(question_id, position),
    FOREIGN KEY(question_id) REFERENCES chapter_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES chapter_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_options_image_id ON chapter_cq_mcq_options(image_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_question_boards (
    id TEXT PRIMARY KEY NOT NULL,
    question_id TEXT NOT NULL,
    board_code TEXT NOT NULL,
    year INTEGER NOT NULL,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CHECK (year BETWEEN 1900 AND 2200),
    FOREIGN KEY(question_id) REFERENCES chapter_cq_mcq_questions(question_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(board_code) REFERENCES board_catalog(code) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_question_boards_question_id_board_code_year ON chapter_cq_mcq_question_boards(question_id, board_code, year);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_question_boards_board_code_year ON chapter_cq_mcq_question_boards(board_code, year);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_category_links (
    card_id TEXT NOT NULL,
    category_id TEXT NOT NULL,
    assigned_at INTEGER NOT NULL,
    PRIMARY KEY(card_id, category_id),
    FOREIGN KEY(card_id) REFERENCES chapter_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(category_id) REFERENCES chapter_cq_question_categories(category_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_category_links_category_id_card_id ON chapter_cq_mcq_category_links(category_id, card_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_concepts (
    concept_id TEXT PRIMARY KEY NOT NULL,
    card_id TEXT NOT NULL,
    category_id TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL,
    FOREIGN KEY(card_id) REFERENCES chapter_cq_mcq_cards(card_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(category_id) REFERENCES chapter_cq_concept_categories(category_id) ON UPDATE CASCADE ON DELETE SET NULL
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_concepts_card_id ON chapter_cq_mcq_concepts(card_id);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_concepts_category_id ON chapter_cq_mcq_concepts(category_id);
CREATE TABLE IF NOT EXISTS chapter_cq_mcq_concept_parts (
    part_id TEXT PRIMARY KEY NOT NULL,
    concept_id TEXT NOT NULL,
    position INTEGER NOT NULL,
    part_type TEXT NOT NULL,
    text_content TEXT,
    image_id TEXT,
    created_at INTEGER NOT NULL,
    CHECK (part_type IN ('TEXT','IMAGE','HEADING')),
    CHECK ((part_type IN ('TEXT','HEADING') AND text_content IS NOT NULL AND image_id IS NULL) OR (part_type = 'IMAGE' AND image_id IS NOT NULL AND text_content IS NULL)),
    FOREIGN KEY(concept_id) REFERENCES chapter_cq_mcq_concepts(concept_id) ON UPDATE CASCADE ON DELETE CASCADE,
    FOREIGN KEY(image_id) REFERENCES chapter_cq_images(image_id) ON UPDATE CASCADE ON DELETE RESTRICT
);
CREATE UNIQUE INDEX IF NOT EXISTS index_chapter_cq_mcq_concept_parts_concept_id_position ON chapter_cq_mcq_concept_parts(concept_id, position);
CREATE INDEX IF NOT EXISTS index_chapter_cq_mcq_concept_parts_image_id ON chapter_cq_mcq_concept_parts(image_id);
