# Question Browse & Saved Library — Detailed Change Report v1

**Source:** `McqQb_v0_2_232_TestFix.zip`  
**Output:** `McqQb_v0_2_233_Browse_Saved_Design_Rechecked.zip`  
**App version:** `0.2.233-browse-saved` / `versionCode 238`  
**Database target:** Room schema v8

## 1. User request translated into implementation

- The supplied v0.2.232 source had five Bottom Navigation tabs and no Saved destination. Those original five tabs remain in the same order; this release adds `Saved` as a new sixth/rightmost tab. The bar uses fixed-width items in a horizontal-scroll row.
- MCQ content can be browsed in two modes: Type-wise and Chapter-wise.
- CQ and MCQ Saved content is combined in one Saved library. CQ ক and খ are saved independently; an MCQ is saved as a whole item.
- Saved Library can also be browsed Type-wise or Chapter-wise.
- The supplied educational UI screenshots informed the segmented choice, subject/chapter cards/list hierarchy, clean selection rows and test setup visual direction. Branded artwork and logos were not copied.

## 2. Navigation and screen changes

### `app/src/main/java/com/questionbank/app/ui/navigation/AppNavHost.kt`

- Preserves the original `TABS` ordering and fixed-width, horizontal-scroll Bottom Bar.
- Preserves per-tab `saveState` / `restoreState` behaviour.
- Adds a new Saved destination as the sixth tab and provides the unified Saved screen.
- Connects the newly added `SavedCqPartStore` flow and new MCQ saved repository flow to that screen.
- Connects MCQ home to saved-ID state and whole-question save/unsave actions.

### `app/src/main/java/com/questionbank/app/ui/mcq/McqScreens.kt`

- Adds/retains the two-option segmented browse selector: `টাইপ অনুযায়ী` / `অধ্যায় অনুযায়ী`.
- Type-wise groups questions by the MCQ `questionType` value; blank values appear under an explicit unclassified group.
- Chapter-wise groups by Subject + Chapter.
- Search includes question, subject, chapter, Type/Topic and options.
- Adds a visible optional Type/Topic input to the MCQ editor and shows Type as a card chip when set.
- Adds whole-MCQ Saved/Unsave affordance tied to the saved bookmark IDs supplied by navigation.

### `app/src/main/java/com/questionbank/app/ui/saved/SavedQuestionsScreen.kt`

- Adds a new Saved library containing newly implemented CQ ক/খ bookmarks and full MCQ snapshots.
- Includes Type-wise and Chapter-wise grouped views, quick filters for All/ক/খ/MCQ, and search.
- Shows the saved MCQ options, correct option and explanation from its snapshot.
- Shows the saved CQ part and its stimulus and provides a route back to the original CQ card.
- Supports removing individual items and clearing Saved content.

### CQ save integration

- `QuestionListScreen.kt` exposes new separate save actions for CQ ক and খ; the new CQ Save state is backed by `SavedCqPartStore` and the `saved_cq_parts:v1` metadata key.
- The CQ Saved record now also captures its chapter breadcrumb for Chapter-wise Saved grouping.
- `SavedCqPart.kt` retains compatibility with old 12-field encoded records and can encode/decode the new 13-field form. Old records load with an empty chapterName and use the old container name as a fallback label.
- `SavedCqPartStore.kt` remains a separate persistence mechanism; the Create/Paper `SelectedQuestionStore` is not reused.

## 3. MCQ type data and persistence

- The supplied v0.2.232 baseline had Room schema v6 and no MCQ `question_type` column. This release introduces `question_type` and the v6→v7 migration; it does not add a second duplicate Type/Topic field.
- `McqQuestionEntity.kt`, `McqModels.kt` and `McqRepositoryImpl.kt` preserve the `questionType` value in entity ↔ domain mapping.
- The MCQ editor can set this value as optional Type/Topic text. Existing MCQs get the historical default empty string and remain available in Chapter-wise browsing.

## 4. New Saved MCQ persistence

New source files:

- `data/local/entity/SavedQuestionEntity.kt`
- `data/local/dao/SavedQuestionDao.kt`
- `data/repository/SavedQuestionRepositoryImpl.kt`
- `domain/saved/SavedQuestion.kt`
- `ui/saved/SavedQuestionsScreen.kt`

A full MCQ bookmark snapshot stores:

- bookmark ID and source MCQ ID;
- source Subject and Chapter, plus Type/Topic;
- question text;
- options A–D;
- correct option index;
- explanation and saved timestamp.

There is deliberately no foreign key from the snapshot to the original MCQ row, so a saved snapshot remains readable even if its source question is later removed. Repository validation only accepts `sourceScope = "mcq"`; CQ part bookmarks stay in the original CQ metadata store.

## 5. Room migrations and SQL parity

- Room schema advances from supplied baseline v6 to v8.
- New `MIGRATION_6_7` adds `mcq_questions.question_type` and its Subject/Type index.
- New `MIGRATION_7_8` adds `saved_questions` and three supporting indexes. It does not modify existing CQ tables or unrelated `app_metadata` rows.
- SQL reference files:
  - `database/migrations/6_to_7_mcq_type.sql` — new Type migration for this release.
  - `database/migrations/7_to_8_saved_mcq.sql` — new Saved MCQ migration.
- `database/QuestionBank_SQLite_Schema_v1_6.sql` is updated with the v8 Saved table definition while retaining the existing `question_type` statements.
- The migration instrumentation test covers the v5→v6→v7→v8 chain, checks old CQ data, MCQ type persistence, Saved MCQ options/answer/explanation, SQLite integrity and foreign-key checks.

## 6. Backup / restore and test source updates

- `BackupService.kt`: schema v8 is current; legacy versions v1–v7 are migrated in a candidate copy through all registered migrations.
- `BackupInspector.kt`: v8+ requires `saved_questions`; older supported versions remain inspectable without that table.
- `BackupFutureAndCorruptRejectedTest.kt`: future schema v9 rejection and current v8 acceptance paths are aligned.
- Room migration Android tests register the full 1→…→8 chain.
- `RoomSchemaParityTest.kt` expects schema v8 and the new entity count.
- `.github/workflows/android-build.yml` checks the KSP-generated `8.json` after the build.

## 7. Gate / changelog updates

- `scripts/check_mcq_module.py` now checks v8 registration, old/new CQ Saved persistence, MCQ Type/Chapter UI, Saved screen wiring, backup version handling, Kotlin/SQL parity for 5→6, 6→7 and 7→8, and executes a real SQLite v5→v8 migration using the checked-in v5 Room export.
- `scripts/check_chapter_cq_data_integrity.py` checks the v8 schema migration chain.
- `scripts/check_container_concept.py` checks v8 backup restore compatibility.
- `CHANGELOG.md` begins with v0.2.233 / versionCode 238 and records the newly added CQ bookmark system, MCQ Type column, and sixth Saved tab.
- `AppSourceInfo.kt` points to the delivered ZIP and plan filenames.

## 8. Files changed (high-level)

- Build/CI/release identity: `.github/workflows/android-build.yml`, `app/build.gradle.kts`, `AppSourceInfo.kt`, `CHANGELOG.md`.
- Room/entities/DAO/repository: `QuestionBankDatabase.kt`, MCQ entity/model/repository mapping, SavedQuestion entity/DAO/repository, `AppContainer.kt`.
- UI/navigation: `AppNavHost.kt`, `McqScreens.kt`, `QuestionListScreen.kt`, new `ui/saved/SavedQuestionsScreen.kt`.
- CQ Saved: new `SavedCqPart.kt` and `SavedCqPartStore.kt` implementation.
- Backup/restore: `BackupService.kt`, `BackupInspector.kt`.
- Tests/gates: Room migration tests, `RoomSchemaParityTest.kt`, `check_mcq_module.py`, `check_chapter_cq_data_integrity.py`, `check_container_concept.py`.
- SQL: canonical SQLite schema and migrations 6→7 / 7→8.

## 9. Recheck findings and corrections

- `McqStatsCard` was re-opened directly after an apparent duplicate in a combined terminal excerpt. The actual source contains exactly three metrics (total MCQ, subjects, recent attempts); no duplicate exists and no change was made there.
- Renamed the Android migration instrumentation test from `McqMigration5To6Test` to `McqMigration5To8Test` and its test database name to match the v5→v8 chain it actually exercises.
- Corrected `SavedCqPart` documentation: the current store prunes a CQ bookmark when its source sub-question is removed; the CQ snapshot is not retained after that prune.
- Corrected inaccurate baseline statements in README, Plan, Changelog, report and gate: the supplied v0.2.232 source did not contain a Saved tab, CQ k/kh Saved store, or MCQ `question_type` field.

## 10. Verification status and limits

**Completed in this workspace:** all 9 repository static gate scripts passed (`check_chapter_cq_data_integrity.py`, `check_chapter_cq_draft_owner_guard.py`, `check_chapter_cq_part3a.py`, `check_concept_editor_wiring.py`, `check_import_scope_folders.py`, `check_container_concept.py`, `check_filter_tab.py`, `check_card_menu.py`, `check_mcq_module.py`); Python `py_compile` passed for the gate scripts. The MCQ gate executed the real SQL migration chain against the checked-in Room v5 schema and reported pass for v5→v6→v7→v8, unrelated app-metadata sentinel preservation, MCQ Type persistence, Saved MCQ option/answer/explanation snapshot, SQLite integrity and foreign-key checks.

The source-level gates and standalone SQLite migration gate were run in this workspace. This report does **not** claim that Kotlin compilation, KSP, Gradle unit tests, Android instrumentation execution, APK installation, emulator testing, or physical-device UI testing succeeded; those were not run here.

The GitHub Actions workflow is configured to run static gates, JVM tests, assemble the Debug APK, compile Android test sources, assemble Release, and verify generated schema `8.json`. GitHub CI and real-device checks remain required for final build/runtime confirmation.

## 11. Known behavior / migration note

The supplied v0.2.232 baseline has Room schema v6, five Bottom Navigation tabs, no MCQ `question_type` column, and no CQ ক/খ Saved store. This release adds the new sixth `Saved` tab, CQ bookmark metadata store, MCQ Type column (v6→v7), and Saved MCQ table (v7→v8). Old MCQ rows receive an empty Type and remain visible in Chapter-wise mode and the explicit unclassified Type-wise group until edited. The decoder accepts a 12-field legacy CQ payload shape, but that compatibility is not evidence that the supplied baseline already had CQ bookmarks. CQ Saved records are currently pruned when the source sub-question is deleted; MCQ snapshots have no source foreign key and remain readable after source MCQ deletion.
