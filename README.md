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

Steps A (foundation), B (paper list), C (paper selection / copy / cut / paste / delete) and D (global Type CQ + Chapter CQ selection) have code complete status; CI and phone verification remain pending.
Grey parts of the screen have no function yet. Code: `ui/paper/CreateScreen.kt`, `CreateViewModel.kt`, `domain/paper/*` (pure Kotlin rules),
tests `CreateListRulesTest`, `PaperSelectionRulesTest`, `SelectedQuestionRulesTest`, `PaperLabelRulesTest`, `PaperClipboardRulesTest`, `PdfExportFolderTest`. The global CQ selection is stored in `app_metadata` (`create:selected_questions:v1`) without a schema migration.

## Build / test

    ./gradlew testDebugUnitTest          # JVM tests
    ./gradlew connectedDebugAndroidTest  # emulator tests (CI: .github/workflows)
