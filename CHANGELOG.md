# Changelog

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
