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
