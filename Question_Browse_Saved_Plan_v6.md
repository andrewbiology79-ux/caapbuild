# Question Browse + Saved Library — Plan v6

**Release:** `0.2.238-filter-tab` / `versionCode 243`  
**Source ZIP:** `McqQb_v0_2_238_Filter_Tab.zip`  
**Baseline:** `McqQb_v0_2_232_TestFix.zip`  
**Room:** v8 (no schema change in this hardening release)

## 1. Navigation and browsing

- Keep the original five bottom destinations in their original order: Create, MCQ, Type CQ, Chapter CQ, Profile.
- Append Saved as the additional rightmost destination. The bottom bar remains horizontally scrollable and uses a fixed 72 dp item width rather than compressing the original destinations.
- When navigation changes programmatically, scroll the active destination into view so the selected tab is not left outside the visible viewport.
- MCQ Home supports Type-wise grouping (`question_type`) and Chapter-wise grouping (Subject + Chapter). Older MCQ rows remain unclassified until the user enters a type; the app must not invent classifications.
- Saved Library combines independently saved CQ ক/খ sub-questions and whole-MCQ snapshots. It supports Type-wise / Chapter-wise grouping, ক / খ / MCQ filters, and search.

## 2. Persistence and safety

- CQ sub-question bookmarks remain in `app_metadata` key `saved_cq_parts:v1`, separate from Create/Paper's `SelectedQuestionStore`.
- MCQ bookmarks remain whole-question snapshots in Room `saved_questions`; no foreign key is used so the saved snapshot remains readable if its source MCQ is later removed.
- Keep the v6→v7 MCQ Type and v7→v8 Saved MCQ migrations additive. This release makes no database schema change.
- Serialize Saved MCQ save/remove/toggle/clear operations in the repository to protect the exists→write toggle sequence from concurrent taps.
- Use one DAO `DELETE FROM saved_questions` for MCQ clear-all.
- Confirm before clearing all CQ and MCQ bookmarks.
- CQ prune must only remove bookmarks included in the database existence snapshot. Bookmarks added while those DAO lookups are in flight remain unverified and must be retained.
- Show a visible MCQ save error through the existing MCQ screen error surface rather than silently swallowing a failed write.

## 3. Regression gates and tests

- Keep the existing nine project static gates and add checks for Saved repository serialization, atomic DAO clear-all, clear confirmation, CQ prune race handling, MCQ write error feedback and selected-tab auto-scroll.
- Add a repository test that launches concurrent toggles and verifies deterministic final state and clear-all behavior.
- Add pure rule tests proving that prune preserves newly added items and items in a scope whose DAO lookup failed, while removing a checked item that no longer exists.
- Keep Room v5→v8 executable SQLite migration verification and SQL/Kotlin statement parity checks from v0.2.233.
- CI must generate Room schema `8.json`, run JVM tests, compile Android tests, assemble debug and release variants, and upload diagnostic output.

## 4. Acceptance criteria

1. The first five bottom tabs retain their order; Saved is the sixth/rightmost horizontally scrollable destination.
2. Programmatic tab changes reveal the selected tab.
3. Type-wise and Chapter-wise MCQ grouping both show all existing MCQs, including an explicit unclassified group for blank types.
4. CQ ক/খ and complete MCQ saves remain separate from Create/Paper question selection.
5. Concurrent MCQ bookmark toggles do not race, and clearing the MCQ Saved table is a single DAO operation.
6. CQ prune never removes a bookmark that arrived after the checked snapshot.
7. Clearing all Saved items requires explicit confirmation.
8. All available static gates pass. Full Android compile and runtime claims are made only after GitHub Actions/device verification.

## 5. Known limitations not in this release

- MCQ Type/Topic is a free-text optional label, not yet a centrally managed category catalog. Different spellings can form different groups.
- MCQ Practice setup currently selects a question count and samples from the full active MCQ pool; it does not yet constrain a test to the selected Type or Chapter, nor include the full subject/time/difficulty builder from the supplied reference screenshots.
- CQ bookmarks are pruned when the source sub-question is deleted; MCQ snapshots survive source deletion. This policy difference is intentional and documented for now.
- CQ bookmark metadata persistence failures still need a dedicated visible error state. MCQ save failures are surfaced on the MCQ screen.

## 6. Verification boundary

Static source gates, Python syntax checks, targeted pure Kotlin compilation and SQLite migration checks are available in the workspace. Full Gradle/KSP build, JVM JUnit execution, Android instrumentation, emulator and physical-device UI verification must be completed by GitHub Actions / a device before release approval.

## 7. v0.2.235 additions

- A successful cut-and-paste moves CQ ক/খ bookmarks to the pasted copy.
- Removing one Saved MCQ reports a failed write instead of crashing.
- Deleting subjects/chapters with contents prunes CQ bookmarks at once.
- Verification: static gates only; Gradle build, JUnit and device tests are pending.

## 8. v0.2.238 navigation (replaces the tab order in sections 1 and 4)

- Bottom tabs: Create, MCQ, Type CQ, Chapter CQ, Filter, Profile, Saved.
