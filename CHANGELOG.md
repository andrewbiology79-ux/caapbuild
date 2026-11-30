## 0.2.68 - Create window, step E (new question-paper form)
* Replaced the grey sample form with the live six-field Bengali form: title, category, subject line, note, duration, and total marks.
* Added category selection and in-form category creation; successful category creation selects the new category.
* Added Settings values for default paper duration (২ ঘণ্টা ৩০ মিনিট) and total marks (৫০ / default stored as `50`).
* Added `PaperRepository.createPaperWithSelectedQuestions`: paper metadata, the single `সাধারণ অংশ` section, and ordered Type CQ / Chapter CQ snapshots are inserted by one Room transaction.
* CQ stimulus and solution images are copied to paper-owned media before the DB transaction; on preparation or transaction failure, newly copied files are removed. A failed save leaves no partial paper rows.
* Successful creation clears the consumed global CQ selection and opens the created paper in the current `PaperBuilderScreen` (temporary until step F).
* Added `CreatePaperFormRulesTest`, instrumented create/rollback cases in `PaperListMoveCopyTest`, and default-duration / total-marks coverage in `AppSettingsTest`.
* CI fix: removed the obsolete sample-form test (`createFormSampleIsConsistent`) from `DesignOnlyScreensTest`; it referenced the deleted `createDesignFormFields`.
* Room schema unchanged. Local pure-Kotlin form rules compilation passed. Gradle tests/build were not run because the Gradle 8.14.3 distribution download failed with DNS (`services.gradle.org`); CI and phone verification remain pending.

## 0.2.67 - Create window, step D (global CQ selection)
* `SelectedQuestionRules` (pure Kotlin): source-scoped IDs (`TYPE_CQ` / `CHAPTER_CQ`), ordered toggle / set / remove, and compact JSON persistence encoding. An identical raw ID in the two source tables remains two separate selections.
* `SelectedQuestionStore`: one app-wide state shared by Create, Type CQ and Chapter CQ; stores the selected references in the existing `app_metadata` row (`create:selected_questions:v1`). No Room schema or migration change.
* Type CQ question cards and Chapter CQ stimulus/question group cards now read and write the shared store. Successful deletion removes the corresponding selected card.
* Create banner now shows the real selected-CQ total. With no selection, “নির্বাচন করো” opens the Type CQ collection; “+ তৈরি করো” remains disabled until step E supplies the selected-question form.
* `SelectedQuestionRulesTest` added (JVM). Local Kotlin compilation of the pure rules passed. Gradle JVM tests could not start: wrapper download was blocked by unavailable network (`UnknownHostException: services.gradle.org`); CI and phone verification remain pending. No Room schema change.

# Changelog

## 0.2.66 - Create window, step C (selection, copy / cut / paste, delete)
* `PaperSelectionRules` + `CreateActionTexts` (pure Kotlin): toggle / select all / prune, papers that really change category, Bengali messages.
* `CreateViewModel`: selection mode, copy / cut / paste (cut moves, copy makes independent papers), move to a category, delete. The clipboard lives in `AppContainer.paperClipboard`, so it survives a tab change.
* `CreateScreen`: ⋮ "প্রশ্নপত্র নির্বাচন করুন" and "পেস্ট করুন" work (only the folder-sync option is still grey); long press on a card starts selection; header "N টি নির্বাচিত" + "সব নির্বাচন"; bottom bar ক্যাটাগরি / কপি / কাট / ডিলিট (delete asks first); PDF stays grey until step H; real paste banner with ✕; Back leaves selection mode first. With "সব" chosen, paste asks for the category.
* Tests: `PaperSelectionRulesTest` (JVM); `DesignOnlyScreensTest` updated. No Room schema change.

## 0.2.65 - Create window, step B (the paper list works)
* `CreateListRules` (pure Kotlin): category chips with counts ("সব" first; empty system category hidden), selection fallback, card texts (marks, question count, Bengali date).
* `CreateViewModel`: all papers newest first, search by title / short name, category chip; reads only.
* `CreateScreen` replaces `CreateDesignScreen`: real cards in normal colours, working search box and chips, empty texts. The sample cards and chips are gone.
  Still grey (no function): the ⋮ options, selected-questions banner, "+ নতুন প্রশ্নপত্র", and the sample paste banner / bottom bar / form (steps C, D, E).
* A card tap opens that paper in the current builder (`create/paper/{categoryId}/{paperId}`; temporary until step G). The builder got a back arrow and no longer drops an opened paper before the list has loaded.
* Tests: `CreateListRulesTest` (JVM); `DesignOnlyScreensTest` updated. No Room schema change.

## 0.2.64 - Create window, step A (foundation, the screens do not change)
* (fix) `PaperListMoveCopyTest`: missing `forceFullSync` import.
* `PaperLabelRules`: short name = category name + "-" + Bengali running number (highest + 1); `createPaper` sets it; renaming a category keeps the numbers.
* `PaperRepository`: `observeAllPaperSummaries(query, categoryId)` (all categories, title / short name search, newest first), `movePapers`, `duplicatePapers` (items, paper-only edits, shared picture rows; all or nothing).
* `PaperClipboardRules` (copy / cut / paste state), `PdfExportFolder` (PDF folder `.../01. Pdfs/<category>`, file names, " (২)" rule), `AppSettings` default paper title and note.
* Tests: `PaperLabelRulesTest`, `PaperClipboardRulesTest`, `PdfExportFolderTest` (JVM); `PaperListMoveCopyTest`, `AppSettingsTest` (emulator). No Room schema change.

## 0.2.63 - step 8 fix 2
* CqImportEndToEndTest: a saved CQ always carries the four parts; q02 has text only in গ. App code unchanged.

## 0.2.62 - step 8 fix
* CqImportEndToEndTest: board tags are one per board-year pair (DHA 2022, DHA 2023, RAJ 2021); the test expected one per board. App code unchanged.

## 0.2.61 - step 8 (create from folder, finishing)
* End-to-end JVM test on the shipped sample (folder -> check -> board decisions -> preview -> saver): picture order, placements, solution order,
  missing / unused / upper-case picture names, board drop and map.
* README, CHANGELOG, sample picture folder (`Sample_Create_QA_Folder.zip`).

## 0.2.60 - step 7ক
* AI instruction + sample JSON shipped in the app (assets); header button "এআই নির্দেশ": save into the import folder, copy, share.

## 0.2.59 - step 7-2
* "যুক্ত করুন": real save with picture import (same sha256 stored once), progress, result message, duplicate warnings.

## 0.2.58 - step 7-1
* Save orchestration (`CqImportSaver`), duplicate search, result texts.

## 0.2.5x and earlier (steps 1-6)
* Menu entry, JSON parser, folder reader + picture matcher, draft adapter, board rules, preview page, new-board panel, remove and edit from preview.
