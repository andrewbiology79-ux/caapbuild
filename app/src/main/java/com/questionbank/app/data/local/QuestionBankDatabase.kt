package com.questionbank.app.data.local

import android.content.Context
import androidx.room.Database
import androidx.room.Room
import androidx.room.RoomDatabase
import androidx.room.migration.Migration
import androidx.sqlite.SQLiteConnection
import androidx.sqlite.execSQL
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import com.questionbank.app.data.local.dao.ChapterCqConceptDao
import com.questionbank.app.data.local.dao.TypeCqChapterDao
import com.questionbank.app.data.local.dao.TypeCqConceptDao
import com.questionbank.app.data.local.dao.TypeCqQuestionDao
import com.questionbank.app.data.local.dao.TypeCqSubjectDao
import com.questionbank.app.data.local.dao.TypeCqTopicDao
import com.questionbank.app.data.local.entity.TypeCqTopicConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptPartsEntity
import com.questionbank.app.data.local.entity.AppMetadataEntity
import com.questionbank.app.data.local.entity.McqAttemptEntity
import com.questionbank.app.data.local.entity.McqQuestionEntity
import com.questionbank.app.data.local.entity.SavedQuestionEntity
import com.questionbank.app.data.local.dao.SavedQuestionDao
import com.questionbank.app.data.local.entity.BoardCatalogEntity
import com.questionbank.app.data.local.entity.ChapterCqChaptersEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionCategoriesEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionCategoryLinksEntity
import com.questionbank.app.data.local.entity.ChapterCqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqSolutionPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimuliEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusCategoryLinksEntity
import com.questionbank.app.data.local.entity.ChapterCqStimulusImagesEntity
import com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity
import com.questionbank.app.data.local.entity.OperationJournalEntity
import com.questionbank.app.data.local.entity.PaperCategoriesEntity
import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.local.entity.PaperItemImagesEntity
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import com.questionbank.app.data.local.entity.PaperQuestionItemsEntity
import com.questionbank.app.data.local.entity.PaperSectionsEntity
import com.questionbank.app.data.local.entity.PapersEntity
import com.questionbank.app.data.local.entity.SchemaMigrationsEntity
import com.questionbank.app.data.local.entity.TypeCqChaptersEntity
import com.questionbank.app.data.local.entity.TypeCqConceptCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqImagesEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionCategoriesEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionTypesEntity
import com.questionbank.app.data.local.entity.TypeCqQuestionsEntity
import com.questionbank.app.data.local.entity.TypeCqSolutionPartsEntity
import com.questionbank.app.data.local.entity.TypeCqStimuliEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqStimulusImagesEntity
import com.questionbank.app.data.local.entity.TypeCqSubjectsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicsEntity

@Database(
    entities = [
        AppMetadataEntity::class,
        BoardCatalogEntity::class,
        ChapterCqChaptersEntity::class,
        TypeCqTopicConceptsEntity::class,
        TypeCqTopicConceptPartsEntity::class,
        ChapterCqChapterConceptsEntity::class,
        ChapterCqChapterConceptPartsEntity::class,
        ChapterCqConceptCategoriesEntity::class,
        ChapterCqConceptPartsEntity::class,
        ChapterCqConceptsEntity::class,
        ChapterCqImagesEntity::class,
        ChapterCqQuestionBoardsEntity::class,
        ChapterCqQuestionCategoriesEntity::class,
        ChapterCqQuestionCategoryLinksEntity::class,
        ChapterCqQuestionsEntity::class,
        ChapterCqSolutionPartsEntity::class,
        ChapterCqStimuliEntity::class,
        ChapterCqStimulusBoardsEntity::class,
        ChapterCqStimulusCategoryLinksEntity::class,
        ChapterCqStimulusImagesEntity::class,
        ChapterCqSubjectsEntity::class,
        OperationJournalEntity::class,
        PaperCategoriesEntity::class,
        PaperImagesEntity::class,
        PaperItemImagesEntity::class,
        PaperItemOverridesEntity::class,
        PaperQuestionItemsEntity::class,
        PaperSectionsEntity::class,
        PapersEntity::class,
        SchemaMigrationsEntity::class,
        TypeCqChaptersEntity::class,
        TypeCqConceptCategoriesEntity::class,
        TypeCqConceptPartsEntity::class,
        TypeCqConceptsEntity::class,
        TypeCqImagesEntity::class,
        TypeCqQuestionBoardsEntity::class,
        TypeCqQuestionCategoriesEntity::class,
        TypeCqQuestionCategoryLinksEntity::class,
        TypeCqQuestionTypesEntity::class,
        TypeCqQuestionsEntity::class,
        TypeCqSolutionPartsEntity::class,
        TypeCqStimuliEntity::class,
        TypeCqStimulusBoardsEntity::class,
        TypeCqStimulusCategoryLinksEntity::class,
        TypeCqStimulusImagesEntity::class,
        TypeCqSubjectsEntity::class,
        TypeCqTopicsEntity::class,
        McqQuestionEntity::class,
        McqAttemptEntity::class,
        SavedQuestionEntity::class
    ],
    version = 8,
    exportSchema = true
)
abstract class QuestionBankDatabase : RoomDatabase() {
    abstract fun smokeDao(): RoomSmokeDao
    abstract fun typeCqSubjectDao(): TypeCqSubjectDao
    abstract fun typeCqChapterDao(): TypeCqChapterDao
    abstract fun typeCqTopicDao(): TypeCqTopicDao
    abstract fun typeCqQuestionDao(): TypeCqQuestionDao
    abstract fun typeCqReferenceDao(): com.questionbank.app.data.local.dao.TypeCqReferenceDao
    abstract fun chapterCqDataDao(): com.questionbank.app.data.local.dao.ChapterCqDataDao
    abstract fun sharedDataDao(): com.questionbank.app.data.local.dao.SharedDataDao
    abstract fun categoryDataDao(): com.questionbank.app.data.local.dao.CategoryDataDao
    abstract fun mediaDataDao(): com.questionbank.app.data.local.dao.MediaDataDao
    abstract fun typeCqConceptDao(): TypeCqConceptDao
    abstract fun chapterCqConceptDao(): ChapterCqConceptDao
    abstract fun mcqDao(): com.questionbank.app.data.local.dao.McqDao
    abstract fun savedQuestionDao(): SavedQuestionDao

    companion object {
        /** Adds the separate stimulus-to-category relation without changing the existing question-category links. */
        val MIGRATION_1_2 = object : Migration(1, 2) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """CREATE TABLE IF NOT EXISTS type_cq_stimulus_category_links (
                        stimulus_id TEXT NOT NULL,
                        category_id TEXT NOT NULL,
                        assigned_at INTEGER NOT NULL,
                        PRIMARY KEY(stimulus_id, category_id),
                        FOREIGN KEY(stimulus_id) REFERENCES type_cq_stimuli(stimulus_id) ON UPDATE CASCADE ON DELETE CASCADE,
                        FOREIGN KEY(category_id) REFERENCES type_cq_question_categories(category_id) ON UPDATE CASCADE ON DELETE RESTRICT
                    )""".trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_type_cq_stimulus_category_links_category_id_stimulus_id " +
                        "ON type_cq_stimulus_category_links(category_id, stimulus_id)"
                )
            }
        }

        /** Adds Chapter CQ's independent stimulus-category relation; existing rows are untouched. */
        val MIGRATION_2_3 = object : Migration(2, 3) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """CREATE TABLE IF NOT EXISTS chapter_cq_stimulus_category_links (
                        stimulus_id TEXT NOT NULL,
                        category_id TEXT NOT NULL,
                        assigned_at INTEGER NOT NULL,
                        PRIMARY KEY(stimulus_id, category_id),
                        FOREIGN KEY(stimulus_id) REFERENCES chapter_cq_stimuli(stimulus_id) ON UPDATE CASCADE ON DELETE CASCADE,
                        FOREIGN KEY(category_id) REFERENCES chapter_cq_question_categories(category_id) ON UPDATE CASCADE ON DELETE RESTRICT
                    )""".trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_chapter_cq_stimulus_category_links_category_id_stimulus_id " +
                        "ON chapter_cq_stimulus_category_links(category_id, stimulus_id)"
                )
            }
        }

        /**
         * Adds the concept feature: three tables per scope (Type CQ, Chapter CQ). Only CREATE TABLE / INDEX, so every
         * existing row is untouched. The DDL must stay identical to what Room generates for the six concept entities
         * (Room validates tables, foreign keys and index names after migrating). CHECK rules are installed by the
         * canonical-objects callback (CheckEmulationTriggers) on open, like every other table.
         */
        val MIGRATION_3_4 = object : Migration(3, 4) {
            override fun migrate(connection: SQLiteConnection) {
                ConceptSchema.migrationStatements.forEach { connection.execSQL(it) }
            }
        }

        val MIGRATION_4_5 = object : Migration(4, 5) {
            override fun migrate(connection: SQLiteConnection) {
                ConceptSchema.containerStatements.forEach { connection.execSQL(it) }
            }
        }

        /** Adds standalone MCQ questions and completed practice summaries; all existing CQ tables stay untouched. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """CREATE TABLE IF NOT EXISTS mcq_questions (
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
                    )""".trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mcq_questions_subject_chapter ON mcq_questions(subject, chapter)"
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mcq_questions_updated_at ON mcq_questions(updated_at)"
                )
                connection.execSQL(
                    """CREATE TABLE IF NOT EXISTS mcq_attempts (
                        attempt_id TEXT NOT NULL,
                        total_questions INTEGER NOT NULL,
                        correct_answers INTEGER NOT NULL,
                        wrong_answers INTEGER NOT NULL,
                        skipped_questions INTEGER NOT NULL,
                        percentage REAL NOT NULL,
                        elapsed_seconds INTEGER NOT NULL,
                        completed_at INTEGER NOT NULL,
                        PRIMARY KEY(attempt_id)
                    )""".trimIndent()
                )
                connection.execSQL(
                    "CREATE INDEX IF NOT EXISTS index_mcq_attempts_completed_at ON mcq_attempts(completed_at)"
                )
            }
        }

        /** Adds the optional MCQ type/topic label; this is the already-released schema v7 migration. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL("ALTER TABLE mcq_questions ADD COLUMN question_type TEXT NOT NULL DEFAULT ''")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_mcq_questions_subject_type ON mcq_questions(subject, question_type)")
            }
        }

        /** Adds persistent whole-MCQ bookmarks. Existing CQ ক/খ bookmarks remain in their original metadata store. */
        val MIGRATION_7_8 = object : Migration(7, 8) {
            override fun migrate(connection: SQLiteConnection) {
                connection.execSQL(
                    """CREATE TABLE IF NOT EXISTS saved_questions (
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
                    )""".trimIndent()
                )
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_saved_questions_source_scope_type_name ON saved_questions(source_scope, type_name)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_saved_questions_scope_subject_chapter ON saved_questions(source_scope, subject_name, chapter_name)")
                connection.execSQL("CREATE INDEX IF NOT EXISTS index_saved_questions_saved_at ON saved_questions(saved_at)")
            }
        }

        /**
         * Room owns the 50 ordinary application tables. FTS virtual tables and
         * canonical triggers are installed separately because FTS shadow tables
         * are SQLite-managed objects and must not be Room @Entity declarations.
         */
        val CANONICAL_OBJECTS_CALLBACK = object : RoomDatabase.Callback() {
            override fun onCreate(connection: SQLiteConnection) = installCanonicalObjects(connection)
            override fun onOpen(connection: SQLiteConnection) = installCanonicalObjects(connection)
        }

        private fun installCanonicalObjects(connection: SQLiteConnection) {
            CanonicalDatabaseObjects.statements.forEach { statement -> connection.execSQL(statement) }
            SeedData.statements.forEach { statement -> connection.execSQL(statement) }
            SeedData.boardStatements.forEach { statement -> connection.execSQL(statement) }
        }

        fun create(context: Context): QuestionBankDatabase =
            Room.databaseBuilder(context, QuestionBankDatabase::class.java, "QuestionBank.db")
                .setDriver(BundledSQLiteDriver())
                .setJournalMode(RoomDatabase.JournalMode.WRITE_AHEAD_LOGGING)
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8)
                .addCallback(CANONICAL_OBJECTS_CALLBACK)
                .build()
    }
}
