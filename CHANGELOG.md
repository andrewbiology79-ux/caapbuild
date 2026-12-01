# Changelog

## 0.2.75 - Create window, step H-1b (the whole paper drawn as a PDF and saved)
* No screen changes: the PDF buttons stay grey until step H-2. Second half of step H-1: drawing a whole question paper into an A4 PDF in three copies, and saving it. H-1a's risk check passed (formulas and Bengali come out right), so the drawing uses the canvas path with formula bitmaps.
* New `PdfPaperContent` (`domain/paper/PdfPaperContent.kt`, pure Kotlin): WHAT each copy prints, reusing the preview's rules (numbering "১।", part marks only when the parts add up to the card's marks, else "মোট নম্বর: N", header lines, footer total). `QUESTIONS_ONLY` = the preview's paper; `SHORT_ANSWERS` = under each part "উত্তর: ..." only where there is one (a paper-only short answer replaces the part answers and is printed once); `FULL_SOLUTIONS` = under each question the word "সমাধান", the solution texts with their part label, and the solution pictures. A teacher copy prints "উত্তরমালা" / "সমাধান" under the title (the plan's assumption: yes).
* New `PdfLineBreaker` (`domain/paper/PdfLineBreaker.kt`, pure Kotlin): the word-wrap rule (fill while it fits; spaces at line ends dropped; a too-wide atom stands alone; forced breaks and blank lines). The caller measures the widths.
* New `PaperPdfWriter` (`ui/paper/PaperPdfWriter.kt`): measures and draws. Text is wrapped line by line with its own layout, so a formula can stand INSIDE a line of text (words, spaces and 288 dpi formula bitmaps are the atoms); a display formula ($$...$$) is centred on its own line; a formula RaTeX cannot read prints its source text; `<br>` and new lines break lines like on the screens. The stimulus is drawn on a light grey box; answers and solutions are indented; the title is centred. Pictures are read the old exporter's safe way (path inside the paper's folder, sha256, bounded decoding) and drawn at most half a page high; a missing or damaged picture stops the PDF with a message instead of printing a paper with a hole. Pages come from `PdfPagination` (a question is never cut in the middle). No page numbers in this step.
* New `PdfPaperLoader` (`ui/paper/PdfPaperLoader.kt`): reads the saved paper like the preview does (a saved paper-only edit wins) plus short answers, solution texts and the pictures of stimulus and solution. New `PaperSnapshotCodec.solutionTexts` (the TEXT solutions with their part label; the older functions are unchanged).
* New `PaperPdfSaver` (`ui/paper/PaperPdfSaver.kt`): one paper + mode + text size -> `PdfSaveResult.Saved(file)` or `Failed(Bengali reason)`. Checks the all-files permission first (nothing is written without it), makes `01. Pdfs/<category>` when missing, names the file `<short name> - <title>[ - উত্তরমালা|সমাধান].pdf` with " (২)", " (৩)" ... for an existing name (never replaces), writes into a temporary `.part` file and renames it when complete (removed again on any failure). H-2 will call it once for the preview's button and once per paper for the list's [PDF] button.
* Tests: `PdfPaperContentTest`, `PdfLineBreakerTest` (JVM); `PaperPdfSaverTest` (emulator, real database and real PDF opened again with PdfRenderer: file place and name, "(২)/(৩)", no permission writes nothing, missing paper fails, no `.part` left, empty paper = one page with its title, 60 questions = several pages with ink on each, the three copies differ in ink and in file name, a larger text size needs more pages). No Room schema change.
* Not compiled here (no Gradle / Android SDK in this environment): CI will show it.

## 0.2.74 - Create window, step H-1a FIX 2 (formula view measured like on the screens)
* CI of 0.2.73: JVM clean; instrumented 200 tests, 194 clean, the same 6 formula tests failed, now WITH the reason: "the view stayed 0x0 px after 600 ms" - the RaTeX view, created on the main thread and measured with "unspecified" sizes, gave no size at all, also after waiting.
* Fix 2: `PdfFormulaRenderer` now puts the view into a `HorizontalScrollView` with wrap-content, exactly as `RichLatexText` does on the screens, and measures with "at most" sizes (and, if that gives nothing, the bare view with "at most" sizes). If it still fails, the reason now also says what each way measured, whether the view is attached to a window, and lists the RaTeX view class's own methods and fields, so the library's way of working can be read from the CI report.

## 0.2.73 - Create window, step H-1a FIX 1 (formula bitmap on the main thread)
* CI of 0.2.72: JVM clean; instrumented 200 tests, 194 clean, 6 failed - all six were the formula tests of `PdfFormulaBanglaRiskTest`: `PdfFormulaRenderer.render` returned null (no bitmap). The Bengali glyph check, the broken-formula check and every older test passed.
* Cause (not proven, the report has no message): the RaTeX view was created and measured on the calling (background) thread and measured once. A view is made on the main thread on the screen. Fix: `PdfFormulaRenderer` now creates and measures the view on the MAIN thread and, when its size is still 0, waits up to 0.6 s in 50 ms steps and measures again. `render` is therefore a `suspend` function; new `renderDetailed` returns the reason when no bitmap can be drawn (`PdfFormulaOutcome`).
* The test now fails WITH the reason ("no bitmap for [...]: ..."), so if it still fails, the report says why. No other change.

## 0.2.72 - Create window, step H-1a (PDF: the risk check and the page-break rule)
* No screen changes. First half of step H-1 (PDF drawing and saving): the plan's first job, the risk check "do formulas and Bengali text come out right in a PDF drawn on a canvas?", and the pure page-break rule. The drawing of the whole paper and the saving come next (H-1b); the PDF buttons stay grey until H-2.
* New `PdfFormulaRenderer` (`ui/paper/PdfFormulaRenderer.kt`): draws a formula with the same RaTeX renderer the screens use, off screen into a bitmap (288 dpi, font scale 1, the formula's font size = the body text size in points), ready to be placed on a PDF page; a formula wider than the page is made smaller to fit; a formula RaTeX cannot read gives null (the PDF will print its source text instead). It does not depend on how the RaTeX view draws itself, only on the view drawing into an ordinary Canvas.
* New `PdfPagination` (`domain/paper/PdfPagination.kt`, pure Kotlin): a question never breaks in the middle; when it does not fit in the rest of the page the whole question goes to the next page; only a question taller than a page is cut, and only between two pieces (text line, formula, picture).
* New `PdfLayoutRules` (`domain/paper/PdfLayoutRules.kt`, pure Kotlin): A4 in points (595 x 842, margin 42), body text size 12 pt at 100 % following the preview's zoom steps, line height, gaps.
* Tests: `PdfPaginationTest`, `PdfLayoutRulesTest` (JVM); `PdfFormulaBanglaRiskTest` (emulator: the formula bitmap has ink and a sensible size, the size follows the font size, display vs inline, a too wide formula fits, a broken formula never crashes, the device has the Bengali glyphs, and a real PDF with Bengali text + a formula is written, opened again with `PdfRenderer` and its pixels checked: ink in the text and the formula area, nothing below or in the right margin). The test PDF is also copied to `Android/data/<app>/files/pdf-risk-check/risk.pdf` so it can be looked at. No Room schema change.

## 0.2.71 - Create window, step G (the A4 preview of a paper)
* Tapping a paper in the Create list now opens the new `PaperPreviewScreen`: a white A4-style sheet on a grey desk (always white paper with dark ink, also in the dark theme). It prints the title, subject line, time ("সময়"), full marks ("পূর্ণমান", only when declared), the note ("দ্রষ্টব্য"), then every question: Bengali number ("১।"), the stimulus once in a box, its pictures, and ক/খ/গ/ঘ with their marks, drawn with `RichLatexText` so formulas look as they will in the PDF. The footer shows the total of the question marks.
* Header: "A−" / "A+" change the text size in steps (80, 90, 100, 115, 130, 150, 175 %); it always starts at 100 % (not remembered). ⋮ menu: "সম্পাদনা" (opens the editor) and "মুছুন" (asks first; the bank's questions are never deleted). The PDF button is grey and without function until step H.
* The preview only READS the paper. It reads it again every time it comes back to the front (the screen gets its navigation entry as lifecycle owner), so a paper saved in the editor shows its new state at once; the old page stays on screen while it reloads.
* What is printed is what the paper holds now: a saved paper-only edit wins over the snapshot, and the card marks are the editor's own marks, else the paper-only marks, else the snapshot's sum (the editor's order). Part marks are printed only while the parts add up to the card's marks; after a marks change, or for a paper-only question text, a "মোট নম্বর: N" line is printed instead, so a wrong part mark is never shown. This follows the editor, which also prints a paper-only question text as one block.
* Navigation: `Routes.CREATE_PAPER` is now the preview; the editor has its own route `Routes.CREATE_PAPER_EDIT` (`Routes.createPaperEdit`). The new-paper form still opens the editor at once (questions are added there); the editor's Back goes to whatever opened it.
* New: `PaperPreviewRules` + `PaperPreviewTexts` (pure Kotlin, `domain/paper/PaperPreviewRules.kt`: text-size steps, numbering, part labels, when part marks are printed, header lines, footer), `PaperPreviewLoader` (reads a paper for the preview), `PaperPreviewViewModel`, `PaperPreviewScreen`.
* Page breaks are NOT in this step: the sheet is one continuous scroll. Real A4 page breaks come with the PDF (step H), because the preview and the PDF must use the same page size.
* Tests: `PaperPreviewRulesTest` (JVM); `PaperPreviewLoadTest` (emulator: details, one card per CQ with the parts in ক-খ-গ-ঘ order, paper order, a single question, editor marks, a saved paper-only edit, edited details, a missing paper, a deleted paper while the bank stays, and that loading changes nothing). No Room schema change.

## 0.2.70 - Create window, step F part 2 (the paper editor screen)
* The paper editor is a real screen now: tapping a paper in the Create list, or saving the new-paper form, opens `PaperEditorScreen` (the old builder stays reachable only through the ⋮ menu's "বর্তমান প্রশ্নপত্র নির্মাতা" until step I).
* It edits a DRAFT (`PaperEditorDraft`, pure Kotlin, `domain/paper/PaperEditorDraft.kt`) and writes it with ONE `savePaperEdits` ("সংরক্ষণ" in the header), so leaving with unsaved changes can be asked: Back, or the header arrow, shows "সংরক্ষণ করে বের হও / সংরক্ষণ ছাড়া বের হও / থাকো" when `isDirty()`; an open dialog takes Back first.
* One card per CQ (stimulus once, then ক/খ/গ/ঘ with their marks, pictures of the stimulus, "আগে ব্যবহৃত" warning). Per card: a marks box (Bengali or Latin digits), ↑ / ↓ (never into another section), "সম্পাদনা" (paper-only edit of question / stimulus / short answer / solution JSON; the bank's question never changes; an unchanged dialog makes no edit), "সমাধান দেখো" (solution text and pictures), "বাদ দাও" (asks first; the card is deleted at the save).
* Header strip: card count, sum of marks, and the marks-mismatch warning (a WARNING only, it never stops the save). A blank title, a declared total that is not a number, or a bad marks box blocks the save and shows its text.
* ⋮ menu "প্রশ্নপত্রের তথ্য": title*, subject line, time, note, full marks (empty = no total declared); "ঠিক আছে" puts them into the draft.
* Adding questions: the end of the list has "+ N টি নির্বাচিত প্রশ্ন যোগ করো" for the cards picked in the Type CQ / Chapter CQ tabs (the global selection of step D), or - with nothing picked - a "নির্বাচন করো" button that opens the collection. Added cards are one full CQ each (like step E), go to the end in the picked order, and the selection is emptied afterwards. This replaces the old "one part = one item" source list for the new editor.
* `PaperRepository.addCardsToPaper(paperId, cards)` -> `SharedDataDao.addCardItemsWithAssets`: all cards in ONE transaction (items + picture rows); a card deleted meanwhile throws `MissingQuestionException` and writes nothing; copied picture files are removed again on any failure. The row building of step E moved into one shared helper (`buildCardRows`, behaviour unchanged). The write is its own all-or-nothing step: the added cards count as saved in the draft, so adding alone is not an "unsaved change".
* `PaperSnapshotCodec`: `parts(json)` (ক/খ/গ/ঘ for the screen), `stimulusText(json)`. `PaperEditor.bn` is internal now (one number format for the editor).
* Tests: `PaperEditorDraftTest` (JVM: draft changes, dirty, blocking errors, move limits, remove, paper-only edits, request, added cards, texts); `PaperAddCardsTest` (emulator: order and sort order, one section, several cards, same card twice, deleted card, missing paper, and a draft that saves a paper together with the added cards). No Room schema change.

## 0.2.69 - Create window, step F part 1 (the editor's logic; the screen follows in part 2)
* Step F is split in two: part 1 (this version) is all logic with tests and changes no screen; part 2 builds the editor screen on it.
* `PaperEditor` (pure Kotlin, `domain/paper/PaperEditorRules.kt`): the editor works on a DRAFT and saves once, so "leave with unsaved changes?" can be asked and nothing is half-saved. Card marks (Bengali / Latin digits, decimal ok), the total of the cards that stay, move up / down (never into another section), remove, `isDirty` (order, removed cards, marks, paper-only edits, info boxes; spaces are not a change), blocking errors (blank title, declared total not a number), paper-only edit checks, the repository request, and the Bengali texts of the marks warning and the "আগে ব্যবহৃত" warning. **A marks mismatch is only a warning, never a blocker** (old app behaviour; before, `validatePaper` treated it as invalid).
* `PaperRepository.savePaperEdits(paperId, request)` -> `SharedDataDao.applyPaperEdits`: ONE transaction for title and details, removed cards, changed marks, paper-only edits and the new order (section by section). Returns false and writes nothing when the paper's cards are no longer exactly the editor's (changed elsewhere), or a value is bad (blank title, negative / NaN marks, a negative total, an unknown card). A write problem throws and rolls everything back. Pictures of removed cards are cleaned up after the save.
* `PaperRepository.loadPaperUsesOfQuestions(ids)` -> `SharedDataDao.papersUsingQuestion`: finds the papers that hold a question by the anchor columns OR by the parts listed in a card's snapshot (exact `instr` search, no wildcards). This closes the step E note: a card is now found by ANY of its parts, not only the first. `PaperSnapshotCodec.questionIds(json)` lists every part id of an item.
* Tests: `PaperEditorRulesTest` (JVM); `PaperEditorSaveTest` (emulator: one save changes order / marks / paper-only edit / details; the bank question is never changed; removed cards; empty paper; a paper changed elsewhere writes nothing; bad values write nothing; empty total; marks mismatch does not stop the save; a card is found by any part; two papers; a removed card no longer counts as used).
* No Room schema change (two queries and one transaction only). The screens are unchanged.
* (fix) `PaperEditorSaveTest`: duplicate helper functions (`items`, `create`, ...) made the emulator test source fail to compile (CI run: JVM 466/466 passed).

## 0.2.68 - Create window, step E (the new-paper form)
* Decision made before E (open point of plan v5): **one selected CQ card = one paper item**. The item holds a version 2 snapshot (`kind` `CQ_CARD`): the stimulus once, every part (ক, খ, গ, ঘ in that order, whatever the database order), marks = the sum of the parts. The top-level snapshot fields keep their version 1 meaning (`question` = all parts as text, `solutions` = all solution parts, now with the part label), so the editor, the preview and the PDF export keep working. The item's `type_cq_question_id` / `chapter_cq_question_id` is the first part (an anchor); the other parts are listed in the snapshot (`parts`). **No Room schema change.**
* `NewPaperFormRules` (pure Kotlin): the six boxes (title*, category*, subject line, note, time, full marks), defaults (title and note from the settings, time ২ ঘণ্টা ৩০ মিনিট, marks ৫০), marks in Bengali or Latin digits, an empty marks box = no total, checks and cleaned request.
* `PaperRepository.createPaperWithQuestions(request, cards)`: reads every selected card first (a card deleted meanwhile -> `MissingQuestionException`, nothing written), copies the picture files, then ONE transaction (`SharedDataDao.createPaperWithItems`) writes the paper, its default section, all items and picture rows. Any failure rolls back and removes the copied files. The picked order is kept; the same card twice is added once.
* `PaperSnapshotCodec`: `encodeCard`, `partCount`; schema version 2 (version 1 snapshots still read).
* `CreateScreen`: the sample form is gone. "+ নতুন প্রশ্নপত্র" (list title and bottom button) opens the real form as a dialog (empty paper); the banner's "+ তৈরি করো" opens it with the picked cards ("N টি নির্বাচিত প্রশ্ন এই প্রশ্নপত্রে যুক্ত হবে"). Category box with "+ নতুন ক্যাটাগরি"; errors show after the first save try; the chip's category is preselected. On success the selection is emptied and the paper opens in the editor (temporary builder until step F).
* `CreateViewModel`: `createPaper`, `addCategory`, `creating` (double-tap guard).
* Tests: `NewPaperFormRulesTest` (JVM); `PaperCreateFromSelectionTest` (emulator: one item per card, part order, marks sum, validation, picked order, metadata and short name, deleted card = nothing created, bad category / blank title, duplicate card); `DesignOnlyScreensTest` updated.
* Known, for step F: "আগে ব্যবহৃত" lookups use the anchor column only, so they find a card by its first part; step F must also search `parts` in the snapshot. The current builder's "add from source list" still adds one part per item.

## 0.2.67 - Create window, step D (global question selection)
* `SelectedQuestionRules` (pure Kotlin): `SelectedQuestionRef` = scope (TYPE_CQ / CHAPTER_CQ) + card key (`s-<stimulusId>` / `q-<questionId>`); toggle, add / remove many, prune, save / read as text, banner texts. One card = one CQ (ক/খ/গ/ঘ together).
* `SelectedQuestionStore` (`AppContainer.selectedQuestions`): the picked cards in picking order, saved in `app_metadata` (key `create:selected_questions`, no Room schema change); survives a tab change and an app restart; cards whose questions were deleted are dropped (`pruneMissing`).
* Type CQ list and Chapter CQ workspace: the card checkboxes now write to this global selection (before: local, lost when leaving the screen). The Type CQ counter / menu show the total over all lists. In Chapter CQ the bulk-delete button works only on the selected cards of the open chapter ("এই অধ্যায়ের নির্বাচিত মুছুন (N)").
* `CreateScreen`: the selected-questions banner is real (normal colours): "N টি প্রশ্ন নির্বাচিত আছে"; with nothing picked "নির্বাচন করো" opens the Type CQ tab. "+ তৈরি করো" stays grey until step E.
* `SharedDataDao`: four read-only existence queries. Tests: `SelectedQuestionRulesTest` (JVM), `SelectedQuestionStoreTest` (emulator). No Room schema change.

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
