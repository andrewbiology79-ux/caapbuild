# Question Bank (Android)

Offline question bank (Bengali) built with Kotlin, Jetpack Compose and Room.

## ফোল্ডার থেকে প্রশ্ন তৈরি কর (Type CQ)

Topic list > three-dot menu > "ফোল্ডার থেকে প্রশ্ন তৈরি কর". Reads one JSON file and its pictures from

    /storage/emulated/0/Download/00. QB Collection SQL/00. Create QA

(needs the all-files permission; the path lives in `CqImportFolder.DEFAULT_PATH`). Flow: read + check -> preview (the normal question
cards, nothing written) -> decide new boards -> edit / remove cards -> "যুক্ত করুন" (each question saved in its own transaction with its pictures).

* The JSON is the only source of picture order and placement; picture file names are matched ignoring case (Bengali names in Unicode NFC).
* `AI_Instruction_Sample.json` (shipped in `app/src/main/assets`, also written into the folder by the "এআই নির্দেশ" button) holds the rules for
  another AI and a sample; it is itself valid input (keys starting with `_` are notes).
* Sample folder with matching pictures for a first phone test: `Sample_Create_QA_Folder.zip` (delivered next to the source ZIP).

Code: `domain/cqimport/*` (pure Kotlin: parser, folder reader, picture matcher, boards, draft adapter, preview, saver),
`ui/question/CqImport*` (screen, view model), tests `CqImport*Test`, `AiInstructionFileTest`, `CqImportEndToEndTest` (JVM) and
`CqImportSaveTest`, `AiInstructionAssetTest` (instrumented).

## Create window (plan 2026-11-30)

Steps A (foundation), B (paper list), C (paper selection / copy / cut / paste / delete), D (global Type CQ + Chapter CQ selection), and E (new-paper form) have code-complete status. CI and phone verification are still pending. The Room schema remains unchanged.

* The Create list shows papers across categories with search, category chips, question counts and dates. Paper selection / move / copy / cut / paste / delete are functional; PDF remains disabled until step H, and only the folder-category sync menu item remains grey.
* The global CQ selection is stored in `app_metadata` (`create:selected_questions:v1`) without a schema migration. Type CQ and Chapter CQ are scoped separately, and the chosen CQ order is retained.
* The live six-field Bengali new-paper form contains title, category (including create-new-category), subject line, note, duration and total marks. Its default duration and total marks come from Settings (২ ঘণ্টা ৩০ মিনিট and ৫০ by default).
* Save creates the paper, one `সাধারণ অংশ` section, and all selected CQ snapshots in one Room transaction. Selected question snapshots retain their order. CQ stimulus / solution pictures are copied into paper-owned media before the transaction; failures clean up copied files and do not leave a partial paper.
* On success, consumed global CQ selections are cleared and the created paper opens in the existing `PaperBuilderScreen`, which remains temporary until step F (the dedicated editor).
* Tests added: `CreatePaperFormRulesTest`, instrumented create / no-partial-save cases in `PaperListMoveCopyTest`, plus default-paper-settings coverage in `AppSettingsTest`.

Code: `ui/paper/CreateScreen.kt`, `NewPaperFormDialog.kt`, `CreateViewModel.kt`, `data/repository/PaperRepositoryImpl.kt`, `domain/paper/*`, and `data/settings/AppSettings.kt`. The selected CQ store remains in `data/repository/SelectedQuestionStore.kt`.

## Build / test

    ./gradlew testDebugUnitTest          # JVM tests
    ./gradlew connectedDebugAndroidTest  # emulator tests (CI: .github/workflows)
