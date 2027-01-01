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
import com.questionbank.app.data.local.entity.TypeCqMcqCardsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqStimulusPartsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqQuestionsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqQuestionPartsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqOptionsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqMcqConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqMcqConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqCardsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqStimulusPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqQuestionPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqOptionsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqQuestionBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqCategoryLinksEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqMcqConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqTopicConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqChapterConceptPartsEntity
import com.questionbank.app.data.local.entity.TypeCqShortCardsEntity
import com.questionbank.app.data.local.entity.TypeCqShortQuestionsEntity
import com.questionbank.app.data.local.entity.TypeCqShortAnswerPartsEntity
import com.questionbank.app.data.local.entity.TypeCqShortQuestionBoardsEntity
import com.questionbank.app.data.local.entity.TypeCqShortCategoryLinksEntity
import com.questionbank.app.data.local.entity.TypeCqShortConceptsEntity
import com.questionbank.app.data.local.entity.TypeCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortCardsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortQuestionsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortAnswerPartsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortQuestionBoardsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortCategoryLinksEntity
import com.questionbank.app.data.local.entity.ChapterCqShortConceptsEntity
import com.questionbank.app.data.local.entity.ChapterCqShortConceptPartsEntity
import com.questionbank.app.data.local.entity.AppMetadataEntity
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
        TypeCqShortCardsEntity::class,
        TypeCqShortQuestionsEntity::class,
        TypeCqShortAnswerPartsEntity::class,
        TypeCqShortQuestionBoardsEntity::class,
        TypeCqShortCategoryLinksEntity::class,
        TypeCqShortConceptsEntity::class,
        TypeCqShortConceptPartsEntity::class,
        ChapterCqShortCardsEntity::class,
        ChapterCqShortQuestionsEntity::class,
        ChapterCqShortAnswerPartsEntity::class,
        ChapterCqShortQuestionBoardsEntity::class,
        ChapterCqShortCategoryLinksEntity::class,
        ChapterCqShortConceptsEntity::class,
        ChapterCqShortConceptPartsEntity::class,
        TypeCqMcqCardsEntity::class,
        TypeCqMcqStimulusPartsEntity::class,
        TypeCqMcqQuestionsEntity::class,
        TypeCqMcqQuestionPartsEntity::class,
        TypeCqMcqOptionsEntity::class,
        TypeCqMcqQuestionBoardsEntity::class,
        TypeCqMcqCategoryLinksEntity::class,
        TypeCqMcqConceptsEntity::class,
        TypeCqMcqConceptPartsEntity::class,
        ChapterCqMcqCardsEntity::class,
        ChapterCqMcqStimulusPartsEntity::class,
        ChapterCqMcqQuestionsEntity::class,
        ChapterCqMcqQuestionPartsEntity::class,
        ChapterCqMcqOptionsEntity::class,
        ChapterCqMcqQuestionBoardsEntity::class,
        ChapterCqMcqCategoryLinksEntity::class,
        ChapterCqMcqConceptsEntity::class,
        ChapterCqMcqConceptPartsEntity::class
    ],
    version = 7,
    exportSchema = true
)
abstract class QuestionBankDatabase : RoomDatabase() {
    abstract fun smokeDao(): RoomSmokeDao
    abstract fun shortCardDao(): com.questionbank.app.data.local.dao.ShortCardDao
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

        /** Adds the ক and খ tables for both scopes. Only CREATE TABLE / INDEX. */
        val MIGRATION_5_6 = object : Migration(5, 6) {
            override fun migrate(connection: SQLiteConnection) {
                ShortQuestionSchema.migrationStatements.forEach { connection.execSQL(it) }
            }
        }

        /** Adds the MCQ tables for both scopes. Only CREATE TABLE / INDEX. */
        val MIGRATION_6_7 = object : Migration(6, 7) {
            override fun migrate(connection: SQLiteConnection) {
                McqSchema.migrationStatements.forEach { connection.execSQL(it) }
            }
        }

        /**
         * Room owns the 79 ordinary application tables. FTS virtual tables and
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
                .addMigrations(MIGRATION_1_2, MIGRATION_2_3, MIGRATION_3_4, MIGRATION_4_5, MIGRATION_5_6, MIGRATION_6_7)
                .addCallback(CANONICAL_OBJECTS_CALLBACK)
                .build()
    }
}
