# Question Browse + Saved Library — Detailed Changes v2

**Output ZIP:** `McqQb_v0_2_234_Browse_Saved_Hardening.zip`  
**App version:** `0.2.234-browse-saved-hardening` / `versionCode 239`  
**Base release:** `0.2.233-browse-saved` / `versionCode 238`  
**Database:** Room v8; no schema change in this release.

## A. Changes already present in v0.2.233 and retained

1. The original five bottom destinations (Create, MCQ, Type CQ, Chapter CQ, Profile) remain in their original order. Saved is appended as the sixth/rightmost destination. The row is horizontally scrollable and does not squeeze the original tabs into a smaller equal-weight layout.
2. MCQ Home supports Type-wise and Chapter-wise grouping. The optional `question_type` field is stored in Room, and blank legacy values appear in an explicit unclassified group.
3. CQ ক/খ bookmark controls are independent of Create/Paper question selection. CQ bookmark data uses `app_metadata` key `saved_cq_parts:v1` and stores question/group/source metadata plus the stimulus snapshot.
4. Complete MCQ bookmarks are stored as snapshots in Room `saved_questions`, including four options, correct answer and explanation.
5. Saved Library combines CQ and MCQ entries and offers Type-wise / Chapter-wise grouping, ক / খ / MCQ filters, search, single-item removal, and CQ navigation back to the source question.
6. Room v6→v7 adds optional MCQ `question_type`; v7→v8 adds the Saved MCQ table and indexes. Backup/restore recognizes v8 and migrates supported older backups through the registered Room migration chain.

## B. Additional corrections in v0.2.234 after another independent recheck

### 1. Saved MCQ write serialization

**Files:**
- `SavedQuestionRepositoryImpl.kt`
- `SavedQuestionDao.kt`
- `SavedQuestion.kt`

The previous `toggle()` used `exists()` followed by insert/delete without synchronization. Two rapid/concurrent taps could both observe the same old state and produce an incorrect final bookmark state. A repository `Mutex` now serializes save, remove, toggle and clear-all. The DAO exposes `deleteAll()` as one SQL statement, and the domain repository API exposes `clearAll()`.

### 2. CQ bookmark prune race

**File:** `SavedCqPartStore.kt`

Previously, pruning took a snapshot, queried the database, then filtered the latest in-memory list using only the snapshot's existence results. A bookmark added while the DAO query was running could therefore be incorrectly treated as missing. The prune rule now records which keys were actually checked and preserves every newly added/unverified item. A failed scope query also remains fail-safe and does not clear that scope.

**Regression test:** `SavedCqPartStoreRulesTest.kt` verifies both the concurrent-add case and the failed-scope behavior.

### 3. Confirm before destructive clear-all

**File:** `SavedQuestionsScreen.kt`

The `সব সরান` action previously cleared CQ and MCQ Saved entries immediately. It now opens an `AlertDialog` explaining that both CQ ক/খ and Saved MCQs will be removed and that the operation cannot be undone. Only the explicit confirmation invokes the clear callbacks.

MCQ clear-all now calls `SavedQuestionRepository.clearAll()` instead of issuing one delete per row.

### 4. Visible error when MCQ bookmark persistence fails

**Files:** `AppNavHost.kt`, `McqViewModel.kt`

The MCQ bookmark callback previously used `runCatching` and discarded every failure. It now rethrows cancellation correctly and reports a user-visible Bengali error through the existing MCQ screen error area if the write fails.

### 5. Auto-reveal the selected bottom tab

**File:** `AppNavHost.kt`

The horizontal bar now calculates the selected destination's 72 dp item bounds and scrolls the row when the selected tab is outside the viewport. This handles programmatic navigation as well as direct tab selection; for example, opening a saved CQ item can return to Type CQ / Chapter CQ without leaving the selected tab hidden at the opposite end of the bar.

### 6. Stronger static gate and unit tests

**Files:**
- `scripts/check_mcq_module.py`
- `app/src/test/java/com/questionbank/app/SavedQuestionRepositoryImplTest.kt`
- `app/src/test/java/com/questionbank/app/SavedCqPartStoreRulesTest.kt`

The MCQ gate now checks the repository mutex, DAO clear-all, confirmation dialog, CQ prune race guard, MCQ error feedback and bottom-tab auto-scroll. A concurrent-toggle repository test and CQ prune policy tests were added.

## C. Updated delivery metadata and documentation

- Bumped `versionCode` from 238 to 239 and `versionName` to `0.2.234-browse-saved-hardening`.
- Updated `AppSourceInfo.SOURCE_ZIP` and `PLAN_TEXT` to this ZIP and Plan v2.
- Updated `CHANGELOG.md`, `README.md`, the Plan and Gate identity checks to the same release identity.
- The prior `Question_Browse_Saved_Plan_v1.md`, `Question_Browse_Saved_Changes_v1.md` and `Question_Browse_Saved_Audit_v1.md` remain as historical records. Older gate-result files were removed/replaced so the current delivery has one authoritative `Question_Browse_Saved_Gate_Results_v3.txt`.
- Python `__pycache__` output created during local gate runs is excluded from the delivery ZIP.

## D. Verification performed for this handoff

- All nine repository static gates rerun after the changes.
- Python syntax validation of all gate scripts.
- Targeted Saved MCQ/CQ Kotlin source and regression-test files type-checked with local `kotlinc` using minimal Room/JUnit stubs; the three regression test methods were invoked successfully in that harness. This is not a substitute for the official Gradle/JUnit runner.
- SQLite migration chain v5→v8 and Kotlin/SQL migration statement parity retained and rerun.
- ZIP structure and release identity checked after packaging.

## E. Not claimed as completed

No Android Gradle build, Compose compilation, KSP Room schema export, actual Gradle JUnit suite, Android instrumentation, emulator install or physical-device UI test has run in this environment. The repository's GitHub Actions workflow remains the authoritative Android build/test step. The `8.json` schema is generated by Room KSP during that build; it is not hand-authored here.

## F. Remaining product work

- MCQ Type/Topic remains optional free text; consider a shared category picker to prevent spelling variants.
- MCQ Practice setup still samples from the complete active MCQ pool after selecting question count; Type/Chapter-constrained practice, subject selector, time and difficulty controls from the reference screenshots are still future scope.
- CQ Saved metadata write failures currently do not yet have a visible in-app error state.
- Clear-all invokes CQ metadata clear and MCQ table clear through separate persistence paths; it is not one cross-store transaction. If the MCQ clear fails after CQ clear starts, the result can be partial; an MCQ failure Toast is shown.
