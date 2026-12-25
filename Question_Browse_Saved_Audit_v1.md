# Question Browse + Saved Library — Independent Recheck v1

**Date:** 2026-12-24  
**Baseline:** `McqQb_v0_2_232_TestFix.zip`  
**Candidate:** `McqQb_v0_2_233_Browse_Saved_Design_Rechecked.zip`  
**App identity:** `0.2.233-browse-saved` / `versionCode 238`  
**Database version:** Room v8

## Executive result

The second source inspection and all available static gates completed. No unresolved *internal project import* was identified in the checked source paths, and the two pure Kotlin domain groups compiled with `kotlinc`. The Room SQL migration chain passed the executable SQLite gate. The Android/Compose application itself was **not** compiled because no Gradle executable or cached Gradle wrapper distribution is available in this workspace; therefore this is not a claim that all AndroidX/Compose imports or generated Room code compile.

The recheck corrected several inaccurate statements in the first release report/gate and renamed a migration test so its name reflects the actual v5→v8 test path. The first five Bottom Navigation destinations are unchanged; `Saved` is newly added as the sixth/rightmost destination.

## Baseline comparison

Direct comparison with the supplied v0.2.232 source confirms:

- Baseline Bottom Navigation had five destinations: Create, MCQ, Type CQ, Chapter CQ and Profile. It did not include a Saved destination.
- Baseline Room database version was 6.
- Baseline MCQ entity did not have `question_type`; the v6→v7 migration and field are new in this release.
- Baseline did not include `SavedCqPart`, `SavedCqPartStore`, `saved_cq_parts:v1`, CQ ক/খ bookmark actions, or the Saved screen. These are new additions in this release.
- `SelectedQuestionStore` existed for Create/Paper question selection and remains separate from the new Saved data.

The first report incorrectly described Saved navigation, CQ bookmarks and the MCQ Type column as pre-existing baseline features. `README.md`, `CHANGELOG.md`, the Plan, detailed report and MCQ gate have been corrected to reflect the actual baseline.

## Source areas reviewed

### Navigation and tab scrolling

`AppNavHost.kt` keeps the original five tab routes/order and appends `Saved` as the sixth tab. `AppBottomBar` uses a fixed 72 dp width per item inside `horizontalScroll(rememberScrollState())`; `saveState`, `restoreState` and `launchSingleTop` remain in the tab navigation. The Saved nested graph receives both CQ Saved state and the MCQ Saved repository flow.

### MCQ Type-wise / Chapter-wise

`McqQuestionEntity`, `McqQuestion`, repository mapping and the MCQ editor carry the optional `questionType` value. The MCQ home selector groups by `questionType` in Type-wise mode and by Subject + Chapter in Chapter-wise mode. Empty type values have an explicit unclassified group, so old MCQ rows are not silently assigned a guessed type. The search includes question text, subject, chapter, type and options.

### CQ k/kh Saved and unified Saved screen

`QuestionCard`/`QuestionListScreen` expose separate save actions for ক and খ. `SavedCqPartStore` persists these as `app_metadata` key `saved_cq_parts:v1`; it is separate from `SelectedQuestionStore`. `SavedQuestionsScreen` combines CQ parts and MCQ snapshots and offers Type-wise/Chapter-wise grouping, filters and search.

Important behavior detail: CQ Saved records are pruned when their source sub-question is removed. The CQ record contains text/stimulus snapshots, but the current `requestPrune()` path removes the record when the matching CQ part is no longer present. The source comment and report now state this accurately. By contrast, the Room `saved_questions` MCQ snapshot has no foreign key to its source row and can remain readable after an MCQ is deleted.

### Room migration and backup/restore

The supplied Room v6 baseline is upgraded through:

1. v6→v7: new `mcq_questions.question_type` column with empty default and its index.
2. v7→v8: new `saved_questions` table and supporting indexes.

The SQL reference files are compared against the corresponding Kotlin migration statements by `check_mcq_module.py`. The executable SQLite test starts from the checked-in Room v5 export, applies 5→6→7→8, verifies CQ data and an unrelated app-metadata sentinel remain unchanged, checks Type persistence and Saved MCQ snapshot fields, then runs `integrity_check` and `foreign_key_check`.

The Android migration instrumentation test has been renamed from `McqMigration5To6Test` to `McqMigration5To8Test`; its database filename was updated too. It builds a v5 DB fixture and exercises all three migrations to v8.

### Import and source consistency review

The repository gate's internal-import scan passed for the MCQ, Saved, backup, navigation and CQ wiring files checked. The pure Kotlin sources `SavedCqPart.kt`, `SavedQuestion.kt`, `McqModels.kt` and `McqRepository.kt` compiled with the local Kotlin compiler and coroutines classpath. This check does not compile AndroidX, Compose, Room KSP output, or test framework APIs.

## Gate and Changelog status

- `CHANGELOG.md` starts with v0.2.233 / versionCode 238 and describes the newly added sixth Saved tab, new CQ bookmark store, new MCQ Type migration and Saved MCQ table.
- `AppSourceInfo.SOURCE_ZIP` matches the rechecked ZIP name; `PLAN_TEXT` matches the included plan. Gradle versionName/versionCode match AppSourceInfo and gate output.
- `scripts/check_mcq_module.py` now names the v6 baseline correctly, checks the new CQ Saved wiring, uses a generic unrelated-metadata sentinel instead of falsely claiming pre-existing CQ bookmarks, and expects `McqMigration5To8Test`.
- The other Chapter CQ, container, concept editor, Filter and card-menu gate scripts still pass.

All nine repository gate scripts passed, and `python3 -m py_compile scripts/*.py` passed. See `Question_Browse_Saved_Gate_Results_v2.txt` for the individual output.

## Schema export / CI caveat

The source ZIP contains Room schema exports 1.json through 6.json. No `7.json` is required merely because the release adds a v6→v7 and v7→v8 migration; KSP exports the current schema (v8) when the Gradle build runs. `8.json` is not present in this workspace because KSP/Gradle was not run. The GitHub workflow is configured to run the Android build/tests and then require the generated `8.json`.

There is no `gradle` executable and no cached Gradle wrapper distribution in the active environment. Full `./gradlew testDebugUnitTest assembleDebug`, `compileDebugAndroidTestKotlin`, `assembleRelease`, Room KSP generation, JVM test execution, Android instrumentation execution, emulator installation, and physical-device UI testing were not run here.

## Remaining risks / follow-up

1. **CQ Saved deletion policy:** current CQ bookmarks are pruned if their source sub-question is deleted, while MCQ snapshots survive source deletion. Decide whether CQ saved snapshots should also survive source deletion; the present behavior is now documented, not silently assumed.
2. **Saved write failure feedback:** the MCQ bookmark callback currently wraps the repository toggle in `runCatching` without surfacing an error to the user. A database write failure can therefore look like a tap that did nothing. The CQ metadata store also catches persistence failures without a visible UI error state. This is a runtime-feedback weakness, not a compile failure.
3. **Toggle concurrency:** `SavedQuestionRepositoryImpl.toggle()` performs an `exists` check followed by insert/delete; it is not a single database transaction. Rapid concurrent toggles could race. Serialize this operation or provide a DAO transaction if multi-tap concurrency becomes a concern.
4. **Practice setup scope:** the current MCQ practice setup retains question-count selection. The reference screenshot's more complete setup (subject selection, test mode, time and difficulty) is not implemented in this release and should be tracked as a separate feature.
5. **Android compile remains unverified:** static import scans and pure domain compilation are not substitutes for the GitHub CI Android compile. Review CI output before treating the package as release-ready.

## Final status

**Static checks:** passed.  
**Pure Kotlin domain compile:** passed for the listed domain files.  
**Executable SQLite migration gate:** passed (v5→v8).  
**Android Gradle/KSP/JUnit/instrumentation/device testing:** not run here.  
**Release confidence:** improved source-level confidence, but CI build and real-device verification are still required.
