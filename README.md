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

Steps A (foundation), B (paper list), C (selection mode, copy / cut / paste, move, delete), D (global question selection: `SelectedQuestionStore`, `domain/paper/SelectedQuestionRules.kt`) E (new-paper form: `domain/paper/NewPaperFormRules.kt`, `PaperRepository.createPaperWithQuestions`; one picked CQ card = one paper item) F (paper editor: logic `domain/paper/PaperEditorRules.kt` + `PaperEditorDraft.kt`, screen `ui/paper/PaperEditorScreen.kt` / `PaperEditorViewModel.kt`) and G (A4 preview: `domain/paper/PaperPreviewRules.kt`, `ui/paper/PaperPreviewLoader.kt` / `PaperPreviewViewModel.kt` / `PaperPreviewScreen.kt`; a paper in the list opens the preview, its ⋮ menu opens the editor) are done. Step I (tidy up: the old paper builder and its PDF exporter removed; plus the "খুলুন" button that opens a saved PDF in another app: `ui/paper/PdfOpener.kt`, FileProvider) is done. Step H (PDF) is done in code (H-1a, H-1b, H-2): H-1a (risk check `ui/paper/PdfFormulaRenderer.kt`, page-break rule `domain/paper/PdfPagination.kt`, `PdfLayoutRules.kt`; tests `PdfPaginationTest`, `PdfLayoutRulesTest`, `PdfFormulaBanglaRiskTest`) is done, H-1b (the whole paper drawn as a PDF in three copies and saved: `domain/paper/PdfPaperContent.kt`, `PdfLineBreaker.kt`, `ui/paper/PdfPaperLoader.kt`, `PaperPdfWriter.kt`, `PaperPdfSaver.kt`; tests `PdfPaperContentTest`, `PdfLineBreakerTest`, `PaperPdfSaverTest`) is code-complete, and H-2 (the PDF buttons: `ui/paper/PdfDialogs.kt`, `domain/paper/PdfBatchRules.kt`, `CreateViewModel.savePdfs`, `PaperPreviewViewModel.savePdf`; tests `PdfBatchRulesTest`, `PaperPdfBatchTest`) puts them on the preview and on the Create list's selection bar.
Grey parts of the screen have no function yet. Code: `ui/paper/CreateScreen.kt`, `CreateViewModel.kt`, `domain/paper/*` (pure Kotlin rules),
tests `CreateListRulesTest`, `PaperSelectionRulesTest`, `SelectedQuestionRulesTest`, `NewPaperFormRulesTest`, `PaperLabelRulesTest`, `PaperClipboardRulesTest`, `PdfExportFolderTest`, `PaperEditorRulesTest`, `PaperEditorDraftTest`, `PaperPreviewRulesTest`, `PdfPaperContentTest`, `PdfLineBreakerTest`, `PdfBatchRulesTest` (JVM) and `PaperCreateFromSelectionTest`, `PaperEditorSaveTest`, `PaperAddCardsTest`, `PaperPreviewLoadTest`, `PaperPdfSaverTest`, `PaperPdfBatchTest` (emulator).

## Build / test

    ./gradlew testDebugUnitTest          # JVM tests
    ./gradlew connectedDebugAndroidTest  # emulator tests (CI: .github/workflows)
