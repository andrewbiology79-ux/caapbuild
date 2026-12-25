# Latest source delivery - 0.2.235 (Saved bookmark fix; not built yet)

ZIP: `McqQb_v0_2_235_Saved_Bookmark_Fix.zip`  
Plan: `Question_Browse_Saved_Plan_v3.md`  
Changes: see `CHANGELOG.md`

---

# Latest source delivery - 0.2.234 (Question Browse + Saved Library hardening)

- Keeps the original five Bottom Navigation destinations (Create, MCQ, Type CQ, Chapter CQ, Profile) in order and appends Saved as the sixth/rightmost destination. The bar remains horizontally scrollable and now reveals the selected tab after programmatic navigation.
- MCQ supports Type-wise and Chapter-wise browse modes. MCQ Type/Topic remains optional free text; older questions remain unclassified until a type is assigned.
- CQ ক/খ parts and whole MCQ questions are stored in the unified Saved Library, independently from Create/Paper selection. Saved items can be grouped Type-wise or Chapter-wise and searched/filtered.
- Room v8 uses the additive v6 -> v7 MCQ `question_type` and v7 -> v8 `saved_questions` migrations. This hardening release does not change the Room schema.
- Saved MCQ save/remove/toggle/clear operations are serialized with a Mutex; CQ pruning preserves items added after its existence snapshot; clear-all requires confirmation; MCQ save failures are surfaced.
- Clear-all uses separate CQ metadata and MCQ table persistence paths; it is confirmed but not one atomic cross-store transaction, so partial completion is possible if one path fails.
- Added regression tests for Saved MCQ concurrent toggles and CQ prune snapshot handling. Gate scripts check the new code paths and Room v5 -> v8 SQLite migration parity.
- Static gates, Python syntax, and SQLite migration checks are run in this workspace. Gradle/Compose/KSP/JUnit/androidTest and device UI tests are not run here; successful GitHub CI and device testing are still required.

ZIP: `McqQb_v0_2_234_Browse_Saved_Hardening.zip`  
Plan: `Question_Browse_Saved_Plan_v2.md`  
Detailed changes: `Question_Browse_Saved_Changes_v2.md`  
Audit: `Question_Browse_Saved_Audit_v2.md`  
Gate results: `Question_Browse_Saved_Gate_Results_v3.txt`

---

## Latest source delivery - 0.2.181 (test compile fix for 0.2.180; not run yet)

Plan: `Concept_Feature_Plan_v36.txt`.

## Previous source delivery - 0.2.180 (ZIP export menu)

Plan: `Concept_Feature_Plan_v35.txt` (replaced by v36).

## Previous source delivery - 0.2.179 (export core, no menu yet; not run yet)

Plan: `Concept_Feature_Plan_v34.txt`.

## Previous source delivery - 0.2.178 (board chips wrap under the solution button; not run yet)

Plan: `Concept_Feature_Plan_v33.txt`.

## Previous source delivery - 0.2.177 (smaller paste dialog title; not run yet)

Plan: `Concept_Feature_Plan_v32.txt`.

## Previous source delivery - 0.2.176 (copy button instead of the example box; not run yet)

The paste dialog no longer shows the example JSON; a button copies it. Plan: `Concept_Feature_Plan_v31.txt`.

## Previous source delivery - 0.2.175 (paste screen test fix; not run yet)

Four instrumented tests of 0.2.174 failed because the category choices were below the visible part of the paste dialog. Only the test scrolls now; the app behaves as before. Plan: `Concept_Feature_Plan_v30.txt`.

## Previous source delivery - 0.2.174 (step C6-খ: concept JSON paste screen; not run yet)

The JSON button of the concept window is on in both scopes: paste dialog with example, live preview, category question (create or go without) and a confirmation before an existing concept is replaced. Built on C6-ক (0.2.173), whose CI result was still missing when this was written. Plan: `Concept_Feature_Plan_v29.txt`.

## Previous source delivery - 0.2.173 (step C6-ক: concept JSON paste logic; not run yet)

Parser for the concept JSON, category matching (a missing category is never created by itself), and the apply step through the editor's own save door, with JVM tests. No screen change yet. Plan: `Concept_Feature_Plan_v28.txt`.

## Latest source delivery - 0.2.172 (step ফ৬: Chapter CQ second-import fix; not run yet)

Chapter CQ folder import no longer fails when the same file (or another file with a solution at the same position) is imported again: solution part ids that are blank or taken are replaced by fresh ones, like in Type CQ. One new instrumented test. Plan: `Concept_Folder_Import_Plan_v16.txt`.

## Latest source delivery - 0.2.167 (step ফ৪-খ: Chapter CQ folder import stores the concept; not run yet)

## Latest source delivery - 0.2.166 (step ফ৪-ক-২: concept report wording and tests; not run yet)

## Latest source delivery - 0.2.165 (fix of one instrumented test of step ফ৪-ক-১; app behaviour unchanged; not run yet)

## Latest source delivery - 0.2.164 (step ফ৪-ক-১: Type CQ folder import stores the concept with the question)

The question and its concept are written by ONE database transaction; any concept problem leaves the concept out whole and the question is still added. Chapter CQ is unchanged (it reports the concept as left out until ফ৪-খ). Plan: `Concept_Folder_Import_Plan_v10.txt`. CI and instrumented not run for this version yet.

## Previous source delivery - 0.2.163 (fix of the androidTest compile error of step ফ৩)

One test call fixed; app behaviour unchanged. Plan: `Concept_Folder_Import_Plan_v9.txt`.

## Previous source delivery - 0.2.162 (step ফ৩: concept shown in the import preview)

Concepts are shown but not yet saved (ফ৪). Plan then: v8. Not compiled or run here.

## Previous source delivery - 0.2.161 (step ফ২: "concept" in the import JSON)

The importer reads and checks `concept` but does not yet show (ফ৩) or save (ফ৪) it. Plan then: v7. Not compiled or run here.

## Previous source delivery - 0.2.160 (fix of the one failed JVM test of step ফ১-খ)

Version 0.2.159 passed the instrumented run; its CI run failed on one wrong assertion in `LegacyImportNoticeTest` (the folder name "00. Create QA" has ASCII digits). Only that test changed, plus the version. Plan then: v6. CI not run for this version yet.

## Previous source delivery - 0.2.159 (folder import, step ফ১-খ: message about old files in "00. Create QA")

If an old version of the app left `.json` files, pictures or the old "Multi Create" folder directly in `00. Create QA`, the import windows (Type CQ, Chapter CQ and Multi Create) now show a slim message asking you to move them into `Type CQ` or `Chapter CQ`. The app only looks: it moves and deletes nothing, and the message goes away after you move the files and refresh. Plan then: v5 (the concept part of the import starts at step ফ২). Not compiled or run here (no Gradle or Kotlin compiler); the five static gates pass.

## Earlier delivery - 0.2.158

"ফোল্ডার থেকে প্রশ্ন তৈরি" now reads `00. Create QA/Type CQ` (single import) and `00. Create QA/Chapter CQ` (Chapter import); "Multi Create" is inside `Type CQ`. Files still sitting directly in `00. Create QA` are no longer read: move them by hand (the app moves and deletes nothing; a message about this comes in part ফ১-খ). Plan: `Concept_Folder_Import_Plan_v4.txt` (the concept part of the import starts at step ফ২). Not compiled or run here (no Gradle or Kotlin compiler); the five static gates pass.

## Latest source delivery - 0.2.150 (concept feature, step C5-খ revised: the Profile concept window shows a whole level)

The filter is now one horizontally scrolling line, and nothing has to be chosen first: the window lists every concept of the chosen side (Chapter CQ or Type CQ) and each choice of subject, chapter, topic or category narrows it. Not compiled or run here (no Gradle); CI is the check.

## Latest source delivery - 0.2.149 (concept feature, step C5-খ: the Profile concept window)

C5-ক is reported green by the owner. This ZIP adds the window: Profile > "কনসেপ্ট দেখুন" opens dropdowns for the side (Chapter CQ / Type CQ), category, subject, chapter and (Type CQ) topic, and below them the same rows as the all-concepts page. The last choice is remembered while the app runs. Not compiled or run here (no Gradle); CI is the check.

## Latest source delivery - 0.2.148 (concept feature, step C5-ক: rules of the Profile concept filter)

C4-খ is reported fine by the owner. C5 (the Profile concept window with its filter) is split in two; this ZIP is part ক only: the pure rules of the filter (side, subject, chapter, topic, category choice; trimming of a remembered choice that no longer exists) and a small in-memory holder of the last choice. No screen, no Profile row, nothing new to see on the phone. No schema or backup change. Not compiled here; CI and instrumented tests decide. See CHANGELOG.md and Concept_Feature_Plan_v25.txt (§০ন).

## Latest source delivery - 0.2.147 (concept feature, step C4-খ: the all-concepts page)

C4-ক is reported fine by the owner. This ZIP adds the page itself: "সব কনসেপ্ট দেখুন" (last option of the ⋮ menu of the topic / chapter question list) opens a page with one closed row per card that has a concept (colour, "প্রশ্ন N", headings); a row opens to its heading index and parts; "সব খুলুন / সব বন্ধ করুন"; a heading scrolls to its part; "প্রশ্ন N" opens the full card. No schema or backup change. Not compiled here; CI and instrumented tests decide. See CHANGELOG.md and Concept_Feature_Plan_v24.txt (§০ধ).

## Latest source delivery - 0.2.146 (concept feature, step C4-ক: data of the all-concepts page)

C3-ঘ১ and C3-ঘ২ are green (owner report). The all-concepts page (C4) is split in two; this is the first part and changes no screen: the repository can now read every concept of a topic or chapter with card number, category colour, headings and parts in two queries, plus the rules for the page (numbering, which rows are open). The page itself and the menu item follow in part খ. Gradle compile, JVM and Android tests were NOT RUN here (no Gradle). ZIP: `QuestionBank_v0_2_146_Concept_C4a_All_Concepts_Data.zip` · Plan: `Concept_Feature_Plan_v23.txt` · versionCode 151.

## Latest source delivery - 0.2.145 (concept feature, step C3-ঘ২: concept category management)

Not compiled here; CI and instrumented tests decide. See CHANGELOG.md.

## Latest source delivery - 0.2.144 (concept feature, step C3-ঘ১: category picker in the concept editor)

Not compiled here; CI and instrumented tests decide. See CHANGELOG.md.

## Latest source delivery - 0.2.143 (concept feature, step C3-গ-খ২: picture screen of the concept editor)

Not compiled here; CI and instrumented tests decide. See CHANGELOG.md.

## Latest source delivery - 0.2.142 (concept feature, step C3-গ-খ১: picture logic of the concept editor)

C3-গ-ক is green (owner report). The picture work of the editor screen is split in two; this is the first part and changes no screen: the editor ViewModel can store a picked picture, add or replace a picture box, and cleans up the pictures it no longer holds (never one still used by a saved concept or a draft). Each editor route is wired to its own scope's image import. The picture buttons stay grey until the next part. Gradle compile, JVM and Android tests were NOT RUN here (no Gradle). ZIP: `QuestionBank_v0_2_142_Concept_C3g_B1_Picture_Logic.zip` · Plan: `Concept_Feature_Plan_v19.txt` · versionCode 147.

## Latest source delivery - 0.2.141 (concept feature, step C3-গ-ক: picture safety of concept drafts)

C3-খ is green (owner report). C3-গ (pictures) is split in two; this is the first part and changes no screen: a picture held only by an unsaved concept draft now counts as used and is not deleted, pictures a draft lets go of are handed back for cleanup, and a Type CQ card delete removes the card's concept draft. Gradle compile, JVM and Android tests were NOT RUN here (no Gradle). ZIP: `QuestionBank_v0_2_141_Concept_C3g_A_Draft_Picture_Safety.zip` · Plan: `Concept_Feature_Plan_v18.txt` · versionCode 146.

## Latest source delivery - 0.2.140 (test fix: 3 flaky instrumented tests of the concept editor screen)

CI is green; 3 of 423 instrumented tests failed on a timeout. The test ViewModel now runs on the Main dispatcher like in the app and reports its state on a timeout. Main code unchanged. NOT RUN here. ZIP: `QuestionBank_v0_2_140_Concept_C3b_Editor_Screen_Test_Fix.zip` · Plan: `Concept_Feature_Plan_v17.txt` · versionCode 145.

## Latest source delivery - 0.2.139 (fix: androidTest compile error of 0.2.138)

One wrong import in `ConceptEditorScreenTest` (`onAllNodes` is not a top-level function) failed both CI workflows; removed, and the static gate now catches it. Main code unchanged. NOT RUN here. ZIP: `QuestionBank_v0_2_139_Concept_C3b_Editor_Screen_Fix.zip` · Plan: `Concept_Feature_Plan_v16.txt` · versionCode 144.

## Latest source delivery - 0.2.138 (concept feature, step C3-খ reviewed; CI gate and test counts)

The C3-খ ZIP (0.2.137) was checked against the plan and found correct by reading; the app code is unchanged. CI got a new static gate for the concept editor wiring (the two scopes must never mix), a test-count summary in both workflows, and a 60-minute timeout on the build job. Gradle compile, JVM tests and Android tests were NOT RUN here (no Gradle or Kotlin compiler). ZIP: `QuestionBank_v0_2_138_Concept_C3b_Editor_Screen_Reviewed.zip` · Plan: `Concept_Feature_Plan_v15.txt` · versionCode 143.

## Latest source delivery - 0.2.137 (concept feature, step C3-খ: the concept editor screen)

The concept window's "যোগ করুন" / "এডিট" buttons now open the concept editor (Type CQ and Chapter CQ): Minimum / Full tabs, heading and body boxes, the Σ formula bar (Full, body text only), the eye (preview of what a save stores), add-box buttons (heading and body, top right and bottom row), a corner "x" on each box when there is more than one, save, and cancel with a confirmation when there are unsaved changes (the draft survives closing the app). After a save the window reads the concept again without a spinner. Picture buttons are shown grey (step C3-গ) and the category is shown but not changed here (step C3-ঘ). No schema change (Room stays 4). Gradle compile, JVM tests and Android tests were NOT RUN here (no Gradle or Kotlin compiler). ZIP: `QuestionBank_v0_2_137_Concept_C3b_Editor_Screen.zip` · Plan: `Concept_Feature_Plan_v14.txt` · versionCode 142.

## Latest source delivery - 0.2.136 (concept feature, step C3-ক: concept editor core, no screen yet)

Logic only, nothing new is visible: the concept editor state, the per-scope concept drafts (app_metadata, `draft:<scope>:concept:<groupKey>`) and `ConceptEditorViewModel` (open / type / draft / save / discard). The screen, pictures and category tools follow in C3-খ, C3-গ, C3-ঘ. No schema change. Gradle compile, JVM tests and Android tests were NOT RUN here (no Gradle or Kotlin compiler). ZIP: `QuestionBank_v0_2_136_Concept_C3a_Editor_Core.zip` · Plan: `Concept_Feature_Plan_v13.txt` · versionCode 141.

## Latest source delivery - 0.2.134 (concept feature, step C1-গ: copy / cut carry the concept, backup test)

A copied or cut card now takes its concept with it, written by the same database transaction as the card (Type CQ and Chapter CQ). New instrumented tests `ConceptCopyTest` and `BackupRestoreConceptTest`. No screen changes and no schema change. Gradle compile, JVM tests and Android tests were NOT RUN here (no Gradle or Kotlin compiler). ZIP: `QuestionBank_v0_2_134_Concept_C1c_Copy_Backup.zip` · Plan: `Concept_Feature_Plan_v11.txt` · versionCode 139.

---

## Latest source delivery - 0.2.133 (concept feature, step C1-খ: repository and delete rules)

Concept repository for Type CQ and Chapter CQ, concept pictures in the usage count, and concept cleanup in the delete paths. No screen changes and no schema change. Gradle compile, JVM tests and Android tests were NOT RUN here (no Gradle or Kotlin compiler). ZIP: `QuestionBank_v0_2_133_Concept_C1b_Repository.zip` · Plan: `Concept_Feature_Plan_v10.txt` · versionCode 138.

---

## Latest Chapter CQ source delivery — 0.2.125 (verification pending)

The full plan/source crosswalk found a fail-open Chapter CQ editor draft-owner guard. Canonical and legacy Chapter CQ owner formats now resolve through `ChapterCqDraftOwnerGuard`; malformed edit keys and unknown Chapter CQ owner formats fail closed. The regression test now calls the resolver directly for missing, malformed and unknown owner IDs.

The audit also corrected stale historical status: shared Chapter New/Edit/Detail routes, canonical draft wiring and Global Search detail navigation are present in source, but have not been runtime-verified. The Chapter list/ViewModel remains separate; database PagingSource, atomic multi-card clipboard, full archive restore, media/cascade failure tests, performance/visual/device checks and legacy route retirement remain open.

Gradle did not start because JAVA_HOME is unset and Java is not available on PATH. Build, JVM tests, Android test compilation, APK and phone checks are NOT RUN/NOT BUILT. No PASS is claimed; not release-ready.

ZIP: `QuestionBank_RenderingPerformance_v0_2_125_ChapterCQ_Part2_Draft_Owner_Audit_Fix.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_26.txt` · versionCode 130.

---

## Chapter CQ — Part 1 audit fixes 0.2.119 (source delivery; CI/instrumented re-run pending)

Part 1 (foundation / read model) was re-audited. Fixed: Chapter card fallback rating now rounds exact halves up (rule U-1; was round-half-even), and the missing `TypeCqQuestionStoreAdapter` direct contract test was added (`TypeCqQuestionStoreAdapterContractTest`). No behavior outside that rounding, no schema change (Room v3).

ZIP: `QuestionBank_RenderingPerformance_v0_2_119_ChapterCQ_Part1_Audit_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_20.txt` · versionCode 124. **Not compiled locally; push and re-run CI + instrumented.**

## Chapter CQ — editor/backup compile fixes 0.2.118 (source delivery; CI/instrumented re-run pending)

CI run #14 (commit 333cb6a, the 0.2.117 source) and the instrumented run failed in `:app:compileDebugKotlin` with 6 Kotlin errors. 0.2.118 fixes them: stray Bengali letter in `$containerLabelটি` (now `${containerLabel}টি`), missing `imageScope` parameter on `QuestionBlockCard` (added and passed from `QuestionEditorScreen`), and `Transactor.prepare` in `BackupService.migrateLegacyDatabaseCopy` (now `connection.usePrepared(...)`). No behavior or schema change (Room v3).

ZIP: `QuestionBank_RenderingPerformance_v0_2_118_ChapterCQ_Editor_Backup_Compile_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_19.txt` · versionCode 123. **Not compiled locally; push and re-run CI + instrumented.**

## Chapter CQ — CI and instrumented tests green, Room schema 3.json committed 0.2.116

GitHub Actions run #13 (commit 8cfa821): Gradle exit 0, 781 JVM unit tests (0 failures), debug APK built and signed, release assemble OK. Instrumented run (emulator API 34 / Android 14): 259 of 259 tests passed. The generated Room schema `app/schemas/.../3.json` (Room schema version 3, 37 tables) from that CI artifact is now committed in this ZIP. No production code change versus 0.2.115.

Still open (not covered by these tests): the Chapter shared full-screen editor/detail routes, database paging, atomic clipboard move/paste, device screenshot/performance parity for Chapter, Type CQ regression on a phone, v1/v2 backup compatibility — see plan §২১.৪ / §২৫.

ZIP: `QuestionBank_RenderingPerformance_v0_2_116_ChapterCQ_CI_Green_Schema3.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_17.txt` · versionCode 121.

## Chapter CQ — instrumented test assertion fixes 0.2.115 (source delivery; instrumented re-run pending)

CI is green. The instrumented run now compiles and runs: 257 of 259 tests passed, 2 failed, both because the test expectations were wrong (no production bug found): `RoomRuntimeTest.installedObjectsMatchInstaller` still expected 36 ordinary tables, but schema v3 has 37 (`chapter_cq_stimulus_category_links` was added); `ChapterCqQuestionStoreTest.stimulusAndSingleQuestionCategoriesArePersistedInTheirOwnChapterLinks` asserted the stimulus group still matches the stimulus-category filter after that test had cleared its stimulus categories. Both tests fixed; no production code change.

ZIP: `QuestionBank_RenderingPerformance_v0_2_115_ChapterCQ_AndroidTest_Assertion_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_16.txt` · versionCode 120.

## Chapter CQ — androidTest compile fix 0.2.114 (source delivery; CI/instrumented re-run pending)

CI run #11 (commit a3deb8e) now compiles the main source and builds a signed debug APK (0.2.113 fixes worked). The instrumented run still failed: `:app:compileDebugAndroidTestKotlin` could not resolve `chapterCqFtsMatch` in `ChapterCqQuestionStoreTest` (missing import of the extension function `com.questionbank.app.data.local.chapterCqFtsMatch`). 0.2.114 adds that import. No production code change; Room schema stays v3.

ZIP: `QuestionBank_RenderingPerformance_v0_2_114_ChapterCQ_AndroidTest_Compile_Fix.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_15.txt` · versionCode 119. **Not compiled locally; push and re-run the instrumented workflow.**

## Chapter CQ — compile fixes 0.2.113 (source delivery; CI/instrumented re-run pending)

GitHub Actions run #10 (commit 70dba89) and the instrumented run both failed in `:app:compileDebugKotlin` with 42 Kotlin errors, all introduced by the 0.2.112 source-only delivery (which had never been compiled). 0.2.113 fixes them: `setOf(...)[x]` -> `mapOf(...)[x]` in `ChapterCqDataDao`, `!it.isArchived` -> `it.isArchived == 0L` (Long) in `ChapterCqQuestionStoreImpl`, missing `SubQuestionInput` import, and positional lambda arguments for the function-typed `withImageCleanup` / `withCascadeMediaJournal` properties (named arguments are not allowed on function types). No behavior or schema change (Room schema stays v3).

ZIP: `QuestionBank_RenderingPerformance_v0_2_113_ChapterCQ_Compile_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_14.txt` · versionCode 118. **Not yet compiled or run locally; push and re-run CI to verify.**

## Chapter CQ — audit fixes 0.2.112 (source delivery; not release-ready)

This update re-audits the v0.2.111 Chapter CQ code and fixes the shared card image-scope bug, paper-snapshot delete wording, clipboard cut fail-closed behavior, concurrent group-save ID/order allocation, partial stale-subject cascade deletion, and the Chapter JSON topic-loss preview warning. It adds regression test source for the concurrent save, stale cascade selection and JSON preview warning.

The Chapter shared full-screen editor/detail routes, database paging, complete atomic clipboard move, generated Room schema/CI verification, Type CQ regression, device rendering/performance and v1/v2 backup compatibility remain open. **Gradle compile, JVM tests, Room/KSP generation and Android tests were not run** because Gradle distribution DNS and Android SDK/emulator are unavailable in this environment. See `Chapter_CQ_Like_Type_CQ_Plan_v3_13.txt` and the v0.2.112 test report.

ZIP: `QuestionBank_RenderingPerformance_v0_2_112_ChapterCQ_Audit_Fixes.zip` · Plan: `Chapter_CQ_Like_Type_CQ_Plan_v3_13.txt` · versionCode 117.

# Question Bank (Android)

## Chapter CQ like Type CQ — Part 1 double-audit fixes (0.2.109)

This ZIP contains the Part 1 foundation plus fixes found by a second source audit: the Chapter store is wired with a named `beforeWrite` argument; the Chapter DAO has the missing stimulus-board insert; stimulus-group list/load/delete validates parent ownership and every question referencing the selected stimulus; group delete is an all-or-nothing Room transaction; malformed/blank group IDs are rejected. BundledSQLiteDriver test trigger manipulation uses Room useWriterConnection rather than SupportSQLite openHelper. A defensive corruption test deliberately drops the Chapter chapter-match insert trigger in its isolated test DB; the normal database trigger remains unchanged and continues to reject cross-chapter writes. No Room entity/schema/migration, user data, seed database, or production sample asset was changed.

Files: `QuestionBank_RenderingPerformance_v0_2_109_ChapterCQ_Part1_Fixes.zip` and `Chapter_CQ_Like_Type_CQ_Plan_v3_10.txt`. Build version: `0.2.109-chapter-cq-part1-fixes` (versionCode 114). Build, unit tests, Android test compilation and emulator tests are **NOT RUN** in this environment because the Gradle 8.14.3 distribution could not be downloaded (DNS failure); CI execution remains required. Dependency freeze was also reviewed on 10 December 2026: KSP 2.3.15 is now available, but the project remains pinned to KSP 2.3.12 pending a successful coordinated CI build; Compose UI 1.13.1 / Material 3 1.5.0 were not adopted because this project remains on compileSdk 36 / AGP 8.13.2.

## ফোল্ডার থেকে প্রশ্ন তৈরি কর (Type CQ)

Topic list > three-dot menu > "ফোল্ডার থেকে প্রশ্ন তৈরি কর". Reads one JSON file and its pictures from

    /storage/emulated/0/Download/00. QB Collection SQL/00. Create QA

(needs the all-files permission; the path lives in `CqImportFolder.DEFAULT_PATH`). Flow: read + check -> preview (the normal question
cards, nothing written) -> decide new boards -> edit / remove cards -> "যুক্ত করুন" (each question saved in its own transaction with its pictures).

* The JSON is the only source of picture order and placement; picture file names are matched ignoring case (Bengali names in Unicode NFC).
* The page header has a ⋮ menu with **AI Instruction** (`QuestionBank_AI_Instruction.txt`, the step-by-step text for another AI) and **Sample Json**
  (`QuestionBank_Sample.json`, the JSON structure the AI must produce). A tap saves the file into the Download folder (not the import folder).
  Both are shipped in `app/src/main/assets`; the sample is valid importer input (keys starting with `_` are notes). The old
  `AI_Instruction_Sample.json` is still in `app/src/main/assets` only because tests use it (no button offers it).
* Sample folder with matching pictures for a first phone test: `Sample_Create_QA_Folder.zip` (delivered next to the source ZIP).

Code: `domain/cqimport/*` (pure Kotlin: parser, folder reader, picture matcher, boards, draft adapter, preview, saver),
`ui/question/CqImport*` (screen, view model), tests `CqImport*Test`, `AiInstructionFileTest`, `ImportGuideFilesTest`, `CqImportEndToEndTest` (JVM) and
`CqImportSaveTest`, `AiInstructionAssetTest`, `ImportGuideAssetTest` (instrumented).

## Create window (plan 2026-11-30)

Steps A (foundation), B (paper list), C (selection mode, copy / cut / paste, move, delete), D (global question selection: `SelectedQuestionStore`, `domain/paper/SelectedQuestionRules.kt`) E (new-paper form: `domain/paper/NewPaperFormRules.kt`, `PaperRepository.createPaperWithQuestions`; one picked CQ card = one paper item) F (paper editor: logic `domain/paper/PaperEditorRules.kt` + `PaperEditorDraft.kt`, screen `ui/paper/PaperEditorScreen.kt` / `PaperEditorViewModel.kt`) and G (A4 preview: `domain/paper/PaperPreviewRules.kt`, `ui/paper/PaperPreviewLoader.kt` / `PaperPreviewViewModel.kt` / `PaperPreviewScreen.kt`; a paper in the list opens the preview, its ⋮ menu opens the editor) are done. Step I (tidy up: the old paper builder and its PDF exporter removed; plus the "খুলুন" button that opens a saved PDF in another app: `ui/paper/PdfOpener.kt`, FileProvider) is done. Step H (PDF) is done in code (H-1a, H-1b, H-2): H-1a (risk check `ui/paper/PdfFormulaRenderer.kt`, page-break rule `domain/paper/PdfPagination.kt`, `PdfLayoutRules.kt`; tests `PdfPaginationTest`, `PdfLayoutRulesTest`, `PdfFormulaBanglaRiskTest`) is done, H-1b (the whole paper drawn as a PDF in three copies and saved: `domain/paper/PdfPaperContent.kt`, `PdfLineBreaker.kt`, `ui/paper/PdfPaperLoader.kt`, `PaperPdfWriter.kt`, `PaperPdfSaver.kt`; tests `PdfPaperContentTest`, `PdfLineBreakerTest`, `PaperPdfSaverTest`) is code-complete, and H-2 (the PDF buttons: `ui/paper/PdfDialogs.kt`, `domain/paper/PdfBatchRules.kt`, `CreateViewModel.savePdfs`, `PaperPreviewViewModel.savePdf`; tests `PdfBatchRulesTest`, `PaperPdfBatchTest`) puts them on the preview and on the Create list's selection bar.
Grey parts of the screen have no function yet. Code: `ui/paper/CreateScreen.kt`, `CreateViewModel.kt`, `domain/paper/*` (pure Kotlin rules),
tests `CreateListRulesTest`, `PaperSelectionRulesTest`, `SelectedQuestionRulesTest`, `NewPaperFormRulesTest`, `PaperLabelRulesTest`, `PaperClipboardRulesTest`, `PdfExportFolderTest`, `PaperEditorRulesTest`, `PaperEditorDraftTest`, `PaperPreviewRulesTest`, `PdfPaperContentTest`, `PdfLineBreakerTest`, `PdfBatchRulesTest` (JVM) and `PaperCreateFromSelectionTest`, `PaperEditorSaveTest`, `PaperAddCardsTest`, `PaperPreviewLoadTest`, `PaperPdfSaverTest`, `PaperPdfBatchTest` (emulator).

## Multi-topic import (0.2.106)

The ⋮ menu in the header of the Type CQ topic list has "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" (`TopicHeaderMenu`, `CqMultiImportScreen`, `CqMultiImportViewModel`; logic in `CqMultiImportFolder` and `CqMultiImportPreview`). Folders: `00. Create QA/Multi Create/<অধ্যায়>/<টপিক>/`, one JSON and its pictures per topic; the window's buttons "ফোল্ডার তৈরি করুন" and "রিফ্রেশ". The single-topic "ফোল্ডার থেকে প্রশ্ন তৈরি কর" is unchanged. New JVM tests `CqMultiImportFolderTest` and `CqMultiImportPreviewTest`. No schema change; not compiled here. File: `QuestionBank_RenderingPerformance_v0_2_106.zip`.

## AI Instruction and Sample Json (0.2.105)

The page "ফোল্ডার থেকে প্রশ্ন" has a ⋮ menu with **AI Instruction** and **Sample Json**; each saves its shipped file into the Download folder (`ImportGuide`, `ImportGuideFiles`, `AiInstructionAccess.saveGuideToDownloads`). New JVM test `ImportGuideFilesTest`, new instrumented `ImportGuideAssetTest`; `RaTeXCompatibilityTest` now checks that every command the instruction asks for can be drawn. No schema change; not compiled here. Files: `QuestionBank_RenderingPerformance_v0_2_105.zip` and `Rendering_Performance_Plan_v14.txt`.

## Formula size index and image frame ratio (0.2.104)

Fixes the layout jump while formulas and images load: a formula that was drawn once keeps its real size (`FormulaSizeIndex`), so its place in the layout is exact even after its bitmap left the cache; an undrawn inline formula reserves an estimated width as well as height; a finished stimulus image uses the stored width/height for its frame like the loading placeholder. New log event `formula_shift` in `QB_PERF`. New JVM test `FormulaPlaceholderTest`. No schema change; not compiled here. Files: `QuestionBank_RenderingPerformance_v0_2_104.zip` and `Rendering_Performance_Plan_v13.txt`.

## Instrumented test fixes (0.2.103)

Emulator run of 0.2.102: 237 of 239 tests passed; the two failures were test mistakes (two matching formula nodes; a missing question type row). Fixed in test sources only. Files: `QuestionBank_RenderingPerformance_v0_2_103.zip` and `Rendering_Performance_Plan_v12.txt`.

## androidTest compile fix (0.2.102)

CI run 173 passed unit tests and APK builds; only androidTest compilation failed (a wrong import and a variable used outside its scope). Fixed in test sources only. Files: `QuestionBank_RenderingPerformance_v0_2_102.zip` and `Rendering_Performance_Plan_v11.txt`.

## Review-fix update (0.2.101)

Fixes from the independent review of 0.2.100: journey-test void/scroll errors, `flowOn(Dispatchers.Default)` for list enrichment, three formula render permits, lazy `QB_PERF` strings, no Chapter CQ first-frame jump. The matching files are `QuestionBank_RenderingPerformance_v0_2_101.zip` and `Rendering_Performance_Plan_v10.txt`; Profile > অ্যাপ তথ্য reads these values from `AppSourceInfo`. Runtime verification (GitHub Actions, emulator, phone) is still pending.

## Rendering / performance audit update (0.2.100)

The v9 audit targets Chapter CQ bulk-delete performance when many selected questions each have a different stimulus. The matching files are `QuestionBank_RenderingPerformance_v0.2.100.zip` and `Rendering_Performance_Plan_v9.txt`; Profile > অ্যাপ তথ্য reads these values from `AppSourceInfo`.

* Chapter CQ selected-question deletion remains all-or-nothing and runs in a Room transaction. After question deletion, unused candidate stimuli are now removed with one correlated `DELETE ... NOT EXISTS` per 400 candidate IDs, rather than issuing a separate `COUNT` and possible `DELETE` for each stimulus.
* The 1,200-question repository regression now creates 1,199 selected-only stimuli and one stimulus also referenced by a retained, unselected question. It verifies that the unused stimuli are removed while the shared stimulus, retained question and FTS row survive.
* The formula bitmap memory ceiling, bounded image layout ratio, import downsampling and Room v2 schema remain unchanged. No dependency bump or database migration was added.

The Android/Room test source has been expanded, but this environment cannot run the complete Gradle/KSP/JVM/Instrumented suite. The SQLite simulation and source checks described in Plan v9 are not substitutes for GitHub Actions or a real device run.

## Rendering / performance audit update (0.2.99 — historical)

The v8 audit added another correctness pass on the v0.2.98 rendering/performance work. The matching historical files were `QuestionBank_RenderingPerformance_v0.2.99.zip` and `Rendering_Performance_Plan_v8.txt`.

* Chapter CQ bulk deletion remains chunked into 400-ID statements inside one Room transaction. The 1,200-question repository regression now covers both sides of stimulus cleanup: an unselected question keeps its shared stimulus, while a stimulus used only by the selected questions is removed. A missing selected ID must leave the complete selection and all its solution rows untouched.
* Formula bitmap allocation remains bounded to 1.5 million pixels per bitmap (about 6 MB for ARGB_8888), with a live horizontally-scrollable RaTeX fallback for larger formulas.
* Full-width stimulus images use the same bounded ratio logic for placeholder and decoded image. The import pipeline already limits stored image edges to 2,048px, so a second decode cap was not added without a trace showing it is needed.
* A second test-source review found and fixed the missing imports for the two new formula/image helper assertions in `FormulaCacheKeyTest`; full JVM test compilation is still a CI gate.
* The Room v2 schema and all 51 exported indices remain unchanged. Query-plan evidence still points to optional composite ordering indices; these are deferred until a v2→v3 migration and physical-device benchmark can prove a net benefit.

The v8 checks include all 36 Room entities and 51 exported indices, a 1,200-question / 1,200-solution SQLite simulation with FTS and foreign-key checks, and a standalone Kotlin smoke test for formula/image sizing helpers. These checks do not replace Room/KSP compilation, JVM/Instrumented tests or a device run. Gradle build and runtime verification remain mandatory acceptance gates; no speed-up percentage is claimed.

## Earlier rendering / performance update (0.2.98 — historical)

The implementation and independent source/static review are tracked in `Rendering_Performance_Plan_v7.txt`.
Profile > অ্যাপ তথ্য reported the matching delivery files `QuestionBank_RenderingPerformance_v0.2.98.zip` and `Rendering_Performance_Plan_v7.txt`.

* Chapter CQ bulk question deletion used 400-ID SQL chunks inside a Room transaction, with complete-selection preflight, read-back verification, and removal only of unused stimuli.
* Formula bitmap rendering added a 1.5-million-pixel memory limit and a live RaTeX fallback; formula images gained an accessible Bengali content description.
* Placeholder and decoded stimulus images used bounded aspect-ratio layout with `ContentScale.Fit`.
* The dependency freeze and query-plan follow-up were documented; no Room migration was made.

The previous v0.2.98 source and SQLite checks were static; Android build, emulator and physical-device results were pending.

## Earlier rendering / performance update (0.2.97 — historical)

The implementation and three rounds of source/static re-check are tracked in `Rendering_Performance_Plan_v6.txt`.
The Profile > অ্যাপ তথ্য section reports the matching delivery files through `AppSourceInfo`: `QuestionBank_RenderingPerformance_v0.2.97.zip` and `Rendering_Performance_Plan_v6.txt`.

* Type CQ uses topic-scoped solution, stimulus-image and paper-usage queries rather than expanding a whole topic into large SQLite `IN (...)` parameter lists. Editor/Copy read-back and bulk mutation helpers split Type CQ question-ID lists into 400-ID chunks. Search reuses the enriched topic snapshot. Repeated Room emissions with unchanged solution/image rows are filtered before enrichment.
* Chapter CQ loads card metadata through six bounded chapter-scoped batch queries. Global Search was reviewed and left unchanged because its current repository path already uses a single combined SQL query.
* Formula sizing accounts for system font scale; cache keys include display scale/density; same-key renders are coalesced; native rendering is bounded; estimated placeholder height reserves space while a bitmap is generated.
* Full-width stimulus-image placeholders reserve stored intrinsic aspect ratio where available.
* Import preview checks formulas through the RaTeX bitmap renderer and reports formulas that return a render failure.
* `QB_PERF` diagnostics are opt-in (`log.tag.QB_PERF=INFO`) and separate from `QB_BENCH`; the instrumented workflow enables the tag and saves `qb-perf-logcat.txt`.
* Instrumented coverage includes a 45-question UI journey that waits for the actual stimulus-image composable, and a 1,200-question Type CQ regression that exercises topic rendering, Editor source load, repository group deletion and chunked read-back. Chapter CQ batch metadata/image-dimension and selected formula/import probes are also included.

The Room schema is unchanged; no database migration is added. The source and archive have been statically re-checked, and SQL was executed against the exported Room schema in SQLite. This environment could not download Gradle 8.14.3 and has no Android SDK, so no successful Kotlin/Room compilation, Gradle test, emulator test or real-phone result is claimed. Run both GitHub Actions workflows and perform the phone checks in the v6 plan before treating the result as runtime-verified.

## Build / test

    ./gradlew testDebugUnitTest          # JVM tests
    ./gradlew connectedDebugAndroidTest  # emulator tests (CI: .github/workflows)

## Chapter CQ source audit — 0.2.111 (partial)

This snapshot contains source-level corrections from a second review of the 0.2.110 Chapter CQ partial archive. It is **not release-ready**: Chapter's full-screen New/Edit/Detail Editor and canonical Draft lifecycle are not wired, database paging is not implemented, clipboard cut/paste is kept disabled, and performance/visual parity plus Android CI evidence are pending.

The 1,200-card Chapter core instrumented test and stimulus-category filter logic already exist in source; do not report them as missing. They have not been executed here. Room schema v3 is in source, but `schemas/3.json` must be generated by the configured Room KSP build; never create its identity hash by hand.

Delivery identity: `QuestionBank_RenderingPerformance_v0_2_111_ChapterCQ_Source_Audit_Fixes.zip`, version `0.2.111-chapter-cq-source-audit-fixes` (versionCode 116), plan `Chapter_CQ_Like_Type_CQ_Plan_v3_12.txt`. Build/test status: **NOT RUN** because the Gradle 8.14.3 distribution could not be resolved from `services.gradle.org`; no Android SDK/emulator is present.


## Chapter CQ v0.2.117 partial source patch (2026-12-10)

This delivery adds Chapter-scoped shared New/Edit/Detail route wiring, canonical draft ownership, Chapter image-scope plumbing, Global Search detail navigation, and a source implementation for migrating v1/v2 backup database copies through Room migrations. It is a **partial, unverified source patch**, not a release build. The last verified green baseline remains v0.2.116 (CI run #13: 781 JVM tests and 259/259 instrumented tests). See `Chapter_CQ_Like_Type_CQ_Plan_v3_18.txt` and `Chapter_CQ_v0_2_117_Test_Report.txt` for exact status and remaining gates.
