# MCQ Final Re-check — All Changes and Verification

**Final source ZIP:** `QuestionBank_v0_2_230_MCQ_FinalAudit.zip`  
**Gradle version:** `0.2.230-mcq-final-audit`  
**versionCode:** `235`  
**Active plan:** `MCQ_Module_Plan_v3.txt`  
**Baseline compared:** user-uploaded `QuestionBank_v0_2_227_Menu_Clipboard.zip`  
**Prior MCQ source reviewed:** `QuestionBank_v0_2_229_MCQ_Recheck.zip`

## Executive result

The MCQ work has been re-audited against the original v0.2.227 source. The audit found and corrected a test expectation bug: two MCQ rows across two different subjects had been inserted, but the Room instrumentation test still expected both the active question count and distinct subject count to be `1`. The correct expected values are `2` and `2`. The gate now checks these expectations and requires backup rejection tests for either missing MCQ table.

The updated source also retains the earlier robustness fixes: explicit unlimited-question query, no preselected answer key for new questions, duplicate-save locks, defensive repository validation, process-restoration fallbacks, and v6 backup table validation. This final pass also made `McqScore.calculate` reject mismatched question/response/checked list lengths instead of silently truncating the score, and added JVM regression tests for malformed score state and attempt percentage/count consistency.

**Result:** all nine project static gate scripts (including the MCQ gate) pass in this workspace. SQLite migration/data checks pass. Targeted Kotlin compilation/smoke checks were done for MCQ core/domain/repository/ViewModel using test stubs. **A full Android Gradle/KSP build, JUnit suite, Android instrumented execution, APK build, and physical-device UI test were not run.** Those are still required before calling the APK/release verified.

## Findings and changes in this final audit

### 1. MCQ practice query semantics

- Added a dedicated `McqDao.allRandomQuestions()` query with `ORDER BY RANDOM()` and no `LIMIT` clause.
- `McqRepositoryImpl.randomQuestions(limit)` dispatches `limit <= 0` to the unbounded query and positive values to the bounded random query.
- `McqViewModel.startPractice` and the practice setup screen pass the `-1` “all questions” sentinel without clamping it.
- The gate asserts that the all-questions path calls the unbounded DAO method.

### 2. Question editor correctness

- A new question initializes its `correctOption` to `-1`, not option A (`0`).
- `McqQuestionRules.validate` rejects any correct-option index outside `0..3`, so the owner must explicitly select one of the four choices.
- The editor disables its save button while a save is running.
- `McqViewModel` uses a `Mutex` to reject overlapping save requests; the lock is released in `finally`.
- `McqRepositoryImpl` validates the question again before persistence: nonblank ID/subject/question, exactly four nonblank distinct options, and a valid answer-key index. Repository regression test also verifies that a score percentage inconsistent with answer counts is rejected before the DAO is called.

### 3. Attempt scoring and duplicate completion

- Attempt persistence validates a nonblank ID, positive total, nonnegative answer counts, exact count sum, finite percentage in `0..100`, percentage equality with the rounded `correct / total` ratio, and nonnegative elapsed/completion timestamps.
- The last-question action sets `isFinishing` before the database write, preventing rapid repeated final taps from generating duplicate attempt rows.
- Save failure still allows the user to view the score but displays a warning that the attempt was not saved to history.
- The score calculation uses total quiz questions as the percentage denominator and separates correct, wrong, and skipped counts.
- `McqScore.calculate` now requires the questions, responses, and checked-state lists to have equal lengths. A malformed caller can no longer silently produce a partial score.
- Added committed unit tests for the malformed score-state case and for rejecting a persisted percentage that does not equal the rounded correct/total ratio.

### 4. Lifecycle / process restoration

- Compose screens collect ViewModel state through `collectAsStateWithLifecycle`.
- Temporary `saving`/`starting` flags use non-saveable `remember` state so a process-restored screen does not remain disabled forever.
- An unfinished quiz is not persisted. If Android restores the practice route but the in-memory quiz is gone, the screen explains that it cannot restore the unfinished session and offers a return to MCQ Home.
- A result route with no in-memory score similarly shows an explanation and Home action rather than an indefinite spinner.

### 5. Database, migration, and backup

- Room version is `6`; the 5→6 migration creates only `mcq_questions`, `mcq_attempts`, and their three indexes. Existing Type CQ and Chapter CQ rows/tables are not rewritten by this additive migration.
- Question columns: `question_id`, `subject`, `chapter`, `question_text`, `option_a`, `option_b`, `option_c`, `option_d`, `correct_option`, `explanation`, `is_archived`, `created_at`, `updated_at`.
- Attempt columns: `attempt_id`, `total_questions`, `correct_answers`, `wrong_answers`, `skipped_questions`, `percentage`, `elapsed_seconds`, `completed_at`.
- The full database backup includes both MCQ tables. Backup preview reports the active MCQ question count.
- Legacy schema v1–v5 can be inspected before migration even though it does not contain MCQ tables; the restore path migrates a private copy through the registered migration chain.
- Schema v6 backup inspection rejects a file missing either `mcq_questions` or `mcq_attempts`.
- The instrumented migration test now expects `2` active questions and `2` distinct subjects after inserting two rows (Physics and Chemistry). It tests rejection of two damaged v6 copies: one missing `mcq_attempts`, one missing `mcq_questions`.

### 6. Gate script and Changelog

- `scripts/check_mcq_module.py` now checks the migration-test row counts (`2` questions, `2` distinct subjects), and both missing-table backup rejection cases.
- It verifies Room v6 and migration wiring, the separate unbounded query, answer validation, save locks, attempt count/percentage consistency, ViewModel imports, lifecycle Compose collection, DI/navigation, Filter reachability, backup migration/version handling, entity/SQL columns and indexes, internal app imports resolving to declarations, required lifecycle dependencies, Room KSP schema export configuration, and release metadata consistency.
- It checks that the GitHub Actions workflow invokes the MCQ gate, JVM unit tests, Android test-source compilation, and release assembly; the workflow now explicitly installs `platforms;android-36` and `build-tools;36.0.0` for this project's `compileSdk = 36`, rather than relying only on the setup action's default `platform-tools` package. A successful Gradle build must also produce Room's generated v6 schema JSON; CI now checks that file exists.
- It extracts every executable statement from the Kotlin `MIGRATION_5_6` and requires exact normalized statement-by-statement parity with `database/migrations/5_to_6_mcq.sql`.
- It builds an SQLite database from the checked-in Room v5 export, applies `database/migrations/5_to_6_mcq.sql`, inserts two questions and one attempt, checks the prior Type CQ subject row is still present, and validates the tables/indexes, SQLite `integrity_check`, and `foreign_key_check`.
- The gate also requires the Gradle version/versionCode to match the top `CHANGELOG.md` entry and the active plan filename.
- `CHANGELOG.md` has a new v0.2.230 entry. Prior v0.2.228 and v0.2.229 history has been retained.
- `AppSourceInfo.kt` and Gradle identity have been updated to `QuestionBank_v0_2_230_MCQ_FinalAudit.zip`, `MCQ_Module_Plan_v3.txt`, version `0.2.230-mcq-final-audit`, code `235`.

## Source-file inventory compared with v0.2.227

The comparison found **26 modified existing files** and **19 added files**: 599 files in the v0.2.227 baseline, 618 in the audited source tree, and **0 original file paths missing**.

### Modified existing files

- `.github/workflows/android-build.yml`
- `CHANGELOG.md`
- `app/build.gradle.kts`
- `app/src/androidTest/java/com/questionbank/app/BackupFutureAndCorruptRejectedTest.kt`
- `app/src/androidTest/java/com/questionbank/app/BackupLegacyMigrationChapterDataTest.kt`
- `app/src/androidTest/java/com/questionbank/app/BackupLegacyMigrationTest.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomMigration1To2Test.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomMigration1To3Test.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomMigration2To3Test.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomMigration3To4Test.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomMigration4To5Test.kt`
- `app/src/androidTest/java/com/questionbank/app/RoomRuntimeTest.kt`
- `app/src/main/java/com/questionbank/app/AppContainer.kt`
- `app/src/main/java/com/questionbank/app/AppSourceInfo.kt`
- `app/src/main/java/com/questionbank/app/data/backup/BackupInspector.kt`
- `app/src/main/java/com/questionbank/app/data/backup/BackupModels.kt`
- `app/src/main/java/com/questionbank/app/data/backup/BackupService.kt`
- `app/src/main/java/com/questionbank/app/data/backup/DatabaseSnapshot.kt`
- `app/src/main/java/com/questionbank/app/data/local/CheckEmulationTriggers.kt`
- `app/src/main/java/com/questionbank/app/data/local/QuestionBankDatabase.kt`
- `app/src/main/java/com/questionbank/app/ui/backup/BackupText.kt`
- `app/src/main/java/com/questionbank/app/ui/navigation/AppNavHost.kt`
- `app/src/main/java/com/questionbank/app/ui/profile/ProfileScreen.kt`
- `app/src/test/java/com/questionbank/app/RoomSchemaParityTest.kt`
- `scripts/check_chapter_cq_data_integrity.py`
- `scripts/check_container_concept.py`

### Added files

- `MCQ_Module_Plan_v1.txt`
- `MCQ_Module_Plan_v2.txt`
- `MCQ_Module_Plan_v3.txt`
- `MCQ_Recheck_All_Changes_v3.md`
- `MCQ_Recheck_Report_v1.txt`
- `app/src/androidTest/java/com/questionbank/app/McqMigration5To6Test.kt`
- `app/src/main/java/com/questionbank/app/data/local/dao/McqDao.kt`
- `app/src/main/java/com/questionbank/app/data/local/entity/McqAttemptEntity.kt`
- `app/src/main/java/com/questionbank/app/data/local/entity/McqQuestionEntity.kt`
- `app/src/main/java/com/questionbank/app/data/repository/McqRepositoryImpl.kt`
- `app/src/main/java/com/questionbank/app/domain/mcq/McqModels.kt`
- `app/src/main/java/com/questionbank/app/domain/mcq/McqRepository.kt`
- `app/src/main/java/com/questionbank/app/ui/mcq/McqScreens.kt`
- `app/src/main/java/com/questionbank/app/ui/mcq/McqViewModel.kt`
- `app/src/test/java/com/questionbank/app/McqQuestionRulesTest.kt`
- `app/src/test/java/com/questionbank/app/McqRepositoryValidationTest.kt`
- `database/QuestionBank_SQLite_Schema_v1_5.sql`
- `database/migrations/5_to_6_mcq.sql`
- `scripts/check_mcq_module.py`

## CI SDK setup cross-check

The `android-actions/setup-android@v4` action documents that its default package installation is `platform-tools`; the workflow now explicitly requests `platforms;android-36` and `build-tools;36.0.0`. Android's SDK Manager documentation lists those exact package-path forms for installing the Android 36 platform and build tools. This removes reliance on implicit SDK auto-download behavior in CI.

## Official AndroidX version/API cross-check (checked 24 December 2026)

The MCQ code's AndroidX imports and the relevant declarations were compared with current official release/API documentation:

- The project uses Room `2.8.5`; Android's Room release page lists `2.8.5` as released on 9 September 2026: https://developer.android.com/jetpack/androidx/releases/room
- The project uses `sqlite-bundled:2.7.1`; Android's SQLite release page lists `2.7.1` as released on 9 September 2026: https://developer.android.com/jetpack/androidx/releases/sqlite
- The project uses Lifecycle `2.10.0`; the `collectAsStateWithLifecycle` API reference shows that API in `androidx.lifecycle:lifecycle-runtime-compose` and identifies it as added in 2.10.0: https://developer.android.com/reference/kotlin/androidx/lifecycle/compose/collectAsStateWithLifecycle.composable
- The Compose UI dependency `1.11.4` is listed as released on 1 July 2026: https://developer.android.com/jetpack/androidx/releases/compose-ui
- Compose Material 3 `1.4.0` is an official stable release, and the `LinearProgressIndicator(progress = { ... })` overload used by the MCQ screen is listed in the 1.4.0 API reference: https://developer.android.com/reference/kotlin/androidx/compose/material3/LinearProgressIndicator.composable
- The Compose Material 3 release page now lists `1.5.0` as stable (16 December 2026). This audit did not upgrade the project from 1.4.0 because the used API is already available and an unrelated library upgrade would need its own full build/test validation: https://developer.android.com/jetpack/androidx/releases/compose-material3
- The project-wide Kotlin Compose Gradle plugin is `2.4.21`; the Plugin Portal lists that plugin version: https://plugins.gradle.org/plugin/org.jetbrains.kotlin.plugin.compose/2.4.21

These checks validate that the referenced APIs/artifact versions exist and that the Compose import/dependency pair is consistent. They do **not** replace an actual Gradle dependency resolution, KSP compile, or Android build in CI.

## Verification log

| Check | Result | Scope / meaning |
|---|---|---|
| Nine Python project gate scripts (including the MCQ gate) | PASS | Static checks run against the final source tree. |
| MCQ-specific gate | PASS | Architecture, Room wiring, backup rules, tests, imports, identity and SQLite migration. |
| Room v5 export → 5→6 SQLite migration | PASS | Executed the SQL in Python SQLite against the checked-in v5 schema export. |
| Existing Type CQ subject row after migration | PASS | Test row inserted before migration remained unchanged. |
| MCQ question/attempt insert and read | PASS | Two MCQs and one attempt inserted and counted. |
| SQLite integrity / foreign keys | PASS | `integrity_check = ok`; `foreign_key_check` returned no rows. |
| MCQ domain Kotlin compile / smoke | PASS | Compiled domain rules/score source and ran targeted assertions, including malformed-list rejection. |
| MCQ repository/ViewModel targeted Kotlin compile | PASS WITH STUBS | Core sources type-checked with minimal Room/AndroidX lifecycle stubs and Kotlin coroutines; not a real Gradle Android build. |
| Committed MCQ JVM test-source compile/manual invocation | PASS WITH STUBS | MCQ rules and repository-validation test sources compiled and their assertion methods were invoked using local JUnit/Room compatibility stubs; this is not the Gradle JUnit runner. |
| Fake-DAO repository smoke | PASS | Verified unbounded/all and bounded query selection plus attempt count/percentage consistency rejection. |
| ZIP archive test | PASS | `unzip -t` on the final delivery archive. |
| Baseline source-file inventory | PASS | All paths from v0.2.227 remain present. |
| Full Android Gradle build / KSP | NOT RUN | Android SDK/Gradle build environment unavailable in this workspace. Room KSP output `app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/6.json` is therefore not present yet; `room.schemaLocation` is configured so CI KSP should generate it. Do not hand-author this generated file. |
| Full JUnit test suite | NOT RUN | Requires the full Gradle test environment. |
| Android instrumented migration test | SOURCE UPDATED; NOT RUN | Requires emulator/device and Android test runner. |
| APK/AAB assembly / real-device UI test | NOT RUN | No APK is delivered or claimed as verified. |

## Important limitations / release checklist

1. Run the Android GitHub Actions workflow for the final ZIP; require `assembleDebug`/release build, Room KSP schema export/parity (including generated `6.json`), and all JVM tests to pass.
2. Run Android instrumented tests, especially `McqMigration5To6Test`, on an emulator or physical device.
3. Install the APK on a test device and verify add/edit/delete, answer validation, all-question practice, skip/check/next, scoring, history, backup/restore, and Filter access under Profile.
4. Test an actual v5 backup restore into the v6 build before release, preserving the original backup file.
5. Check that app info displays the final ZIP and Plan filenames.

This report distinguishes checks actually executed in this source workspace from Android CI/device checks that remain pending.
