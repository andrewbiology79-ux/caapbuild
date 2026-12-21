package com.questionbank.app.data.local

/**
 * DDL of the six concept tables (Type CQ and Chapter CQ: categories, concepts, parts), written exactly as Room
 * generates it for the entities. Used by MIGRATION_3_4. Room validates the migrated tables, foreign keys and
 * index names against the compiled schema, so this text must not drift from the entities
 * (RoomMigration3To4Test and the schema-parity unit test guard it).
 */
internal object ConceptSchema {
    /** 4 -> 5: topic and chapter concepts (four tables). */
    val containerStatements: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `type_cq_topic_concepts` (`concept_id` TEXT NOT NULL, `topic_id` TEXT NOT NULL, `category_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`concept_id`), FOREIGN KEY(`topic_id`) REFERENCES `type_cq_topics`(`topic_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`category_id`) REFERENCES `type_cq_concept_categories`(`category_id`) ON UPDATE CASCADE ON DELETE SET NULL )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_topic_concepts_topic_id` ON `type_cq_topic_concepts` (`topic_id`)",
        "CREATE INDEX IF NOT EXISTS `index_type_cq_topic_concepts_category_id` ON `type_cq_topic_concepts` (`category_id`)",
        "CREATE TABLE IF NOT EXISTS `type_cq_topic_concept_parts` (`part_id` TEXT NOT NULL, `concept_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `part_type` TEXT NOT NULL, `text_content` TEXT, `image_id` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`part_id`), FOREIGN KEY(`concept_id`) REFERENCES `type_cq_topic_concepts`(`concept_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`image_id`) REFERENCES `type_cq_images`(`image_id`) ON UPDATE CASCADE ON DELETE RESTRICT )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_topic_concept_parts_concept_id_position` ON `type_cq_topic_concept_parts` (`concept_id`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_type_cq_topic_concept_parts_image_id` ON `type_cq_topic_concept_parts` (`image_id`)",
        "CREATE TABLE IF NOT EXISTS `chapter_cq_chapter_concepts` (`concept_id` TEXT NOT NULL, `chapter_id` TEXT NOT NULL, `category_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`concept_id`), FOREIGN KEY(`chapter_id`) REFERENCES `chapter_cq_chapters`(`chapter_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`category_id`) REFERENCES `chapter_cq_concept_categories`(`category_id`) ON UPDATE CASCADE ON DELETE SET NULL )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_chapter_concepts_chapter_id` ON `chapter_cq_chapter_concepts` (`chapter_id`)",
        "CREATE INDEX IF NOT EXISTS `index_chapter_cq_chapter_concepts_category_id` ON `chapter_cq_chapter_concepts` (`category_id`)",
        "CREATE TABLE IF NOT EXISTS `chapter_cq_chapter_concept_parts` (`part_id` TEXT NOT NULL, `concept_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `part_type` TEXT NOT NULL, `text_content` TEXT, `image_id` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`part_id`), FOREIGN KEY(`concept_id`) REFERENCES `chapter_cq_chapter_concepts`(`concept_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`image_id`) REFERENCES `chapter_cq_images`(`image_id`) ON UPDATE CASCADE ON DELETE RESTRICT )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_chapter_concept_parts_concept_id_position` ON `chapter_cq_chapter_concept_parts` (`concept_id`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_chapter_cq_chapter_concept_parts_image_id` ON `chapter_cq_chapter_concept_parts` (`image_id`)"
    )

    val migrationStatements: List<String> = listOf(
        "CREATE TABLE IF NOT EXISTS `type_cq_concept_categories` (`category_id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL DEFAULT '', `sort_order` INTEGER NOT NULL DEFAULT 0, `is_archived` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`category_id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_concept_categories_name` ON `type_cq_concept_categories` (`name`)",
        "CREATE TABLE IF NOT EXISTS `type_cq_concepts` (`concept_id` TEXT NOT NULL, `stimulus_id` TEXT, `question_id` TEXT, `category_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`concept_id`), FOREIGN KEY(`stimulus_id`) REFERENCES `type_cq_stimuli`(`stimulus_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`question_id`) REFERENCES `type_cq_questions`(`question_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`category_id`) REFERENCES `type_cq_concept_categories`(`category_id`) ON UPDATE CASCADE ON DELETE SET NULL )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_concepts_stimulus_id` ON `type_cq_concepts` (`stimulus_id`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_concepts_question_id` ON `type_cq_concepts` (`question_id`)",
        "CREATE INDEX IF NOT EXISTS `index_type_cq_concepts_category_id` ON `type_cq_concepts` (`category_id`)",
        "CREATE TABLE IF NOT EXISTS `type_cq_concept_parts` (`part_id` TEXT NOT NULL, `concept_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `part_type` TEXT NOT NULL, `text_content` TEXT, `image_id` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`part_id`), FOREIGN KEY(`concept_id`) REFERENCES `type_cq_concepts`(`concept_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`image_id`) REFERENCES `type_cq_images`(`image_id`) ON UPDATE CASCADE ON DELETE RESTRICT )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_type_cq_concept_parts_concept_id_position` ON `type_cq_concept_parts` (`concept_id`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_type_cq_concept_parts_image_id` ON `type_cq_concept_parts` (`image_id`)",
        "CREATE TABLE IF NOT EXISTS `chapter_cq_concept_categories` (`category_id` TEXT NOT NULL, `name` TEXT NOT NULL, `color` TEXT NOT NULL DEFAULT '', `sort_order` INTEGER NOT NULL DEFAULT 0, `is_archived` INTEGER NOT NULL DEFAULT 0, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`category_id`))",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_concept_categories_name` ON `chapter_cq_concept_categories` (`name`)",
        "CREATE TABLE IF NOT EXISTS `chapter_cq_concepts` (`concept_id` TEXT NOT NULL, `stimulus_id` TEXT, `question_id` TEXT, `category_id` TEXT, `created_at` INTEGER NOT NULL, `updated_at` INTEGER NOT NULL, PRIMARY KEY(`concept_id`), FOREIGN KEY(`stimulus_id`) REFERENCES `chapter_cq_stimuli`(`stimulus_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`question_id`) REFERENCES `chapter_cq_questions`(`question_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`category_id`) REFERENCES `chapter_cq_concept_categories`(`category_id`) ON UPDATE CASCADE ON DELETE SET NULL )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_concepts_stimulus_id` ON `chapter_cq_concepts` (`stimulus_id`)",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_concepts_question_id` ON `chapter_cq_concepts` (`question_id`)",
        "CREATE INDEX IF NOT EXISTS `index_chapter_cq_concepts_category_id` ON `chapter_cq_concepts` (`category_id`)",
        "CREATE TABLE IF NOT EXISTS `chapter_cq_concept_parts` (`part_id` TEXT NOT NULL, `concept_id` TEXT NOT NULL, `position` INTEGER NOT NULL, `part_type` TEXT NOT NULL, `text_content` TEXT, `image_id` TEXT, `created_at` INTEGER NOT NULL, PRIMARY KEY(`part_id`), FOREIGN KEY(`concept_id`) REFERENCES `chapter_cq_concepts`(`concept_id`) ON UPDATE CASCADE ON DELETE CASCADE , FOREIGN KEY(`image_id`) REFERENCES `chapter_cq_images`(`image_id`) ON UPDATE CASCADE ON DELETE RESTRICT )",
        "CREATE UNIQUE INDEX IF NOT EXISTS `index_chapter_cq_concept_parts_concept_id_position` ON `chapter_cq_concept_parts` (`concept_id`, `position`)",
        "CREATE INDEX IF NOT EXISTS `index_chapter_cq_concept_parts_image_id` ON `chapter_cq_concept_parts` (`image_id`)"
    )
}
