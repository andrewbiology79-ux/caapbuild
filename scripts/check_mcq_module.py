#!/usr/bin/env python3
"""Blocking static and SQLite gates for MCQ Type/Chapter browsing and the unified Saved library.

This gate checks source wiring and exercises the real v5 -> v6 -> v7 -> v8 SQL chain
against the exported v5 Room schema. It is not a substitute for Kotlin compilation,
KSP schema generation, Gradle/JUnit execution, or Android instrumentation tests.
"""
from __future__ import annotations

import base64
import json
import re
import sqlite3
import sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java"
TEST = ROOT / "app/src/test/java"
ANDROID_TEST = ROOT / "app/src/androidTest/java"


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    raise SystemExit(1)


def read(relative: str) -> str:
    path = ROOT / relative
    if not path.is_file():
        fail(f"required file missing: {relative}")
    try:
        return path.read_text(encoding="utf-8")
    except UnicodeDecodeError as exc:
        fail(f"file is not valid UTF-8: {relative}: {exc}")


def require(condition: bool, message: str) -> None:
    if not condition:
        fail(message)


def normalize_sql(sql: str) -> str:
    return re.sub(r"\s+", " ", sql.strip().rstrip(";")).lower()


def kotlin_exec_statements(source: str, migration_name: str, next_marker: str) -> list[str]:
    body = source.split(f"val {migration_name}", 1)[1].split(next_marker, 1)[0]
    found = re.findall(
        r'connection\.execSQL\(\s*(?:"""(.*?)"""\.trimIndent\(\)|"([^"]+)")\s*\)',
        body,
        re.DOTALL,
    )
    return [triple if triple else single for triple, single in found]


def sql_file_statements(sql: str) -> list[str]:
    without_comments = re.sub(r"(?m)^\s*--.*$", "", sql)
    return [statement.strip() for statement in without_comments.split(";") if statement.strip()]


# Required source files.
db = read("app/src/main/java/com/questionbank/app/data/local/QuestionBankDatabase.kt")
nav = read("app/src/main/java/com/questionbank/app/ui/navigation/AppNavHost.kt")
profile = read("app/src/main/java/com/questionbank/app/ui/profile/ProfileScreen.kt")
container = read("app/src/main/java/com/questionbank/app/AppContainer.kt")
app_info = read("app/src/main/java/com/questionbank/app/AppSourceInfo.kt")
changelog = read("CHANGELOG.md")
repo = read("app/src/main/java/com/questionbank/app/data/repository/McqRepositoryImpl.kt")
dao = read("app/src/main/java/com/questionbank/app/data/local/dao/McqDao.kt")
question_entity = read("app/src/main/java/com/questionbank/app/data/local/entity/McqQuestionEntity.kt")
attempt_entity = read("app/src/main/java/com/questionbank/app/data/local/entity/McqAttemptEntity.kt")
editor = read("app/src/main/java/com/questionbank/app/ui/mcq/McqScreens.kt")
rules = read("app/src/main/java/com/questionbank/app/domain/mcq/McqModels.kt")
view_model = read("app/src/main/java/com/questionbank/app/ui/mcq/McqViewModel.kt")
repository_api = read("app/src/main/java/com/questionbank/app/domain/mcq/McqRepository.kt")
backup = read("app/src/main/java/com/questionbank/app/data/backup/BackupService.kt")
inspector = read("app/src/main/java/com/questionbank/app/data/backup/BackupInspector.kt")
saved_screen = read("app/src/main/java/com/questionbank/app/ui/saved/SavedQuestionsScreen.kt")
saved_cq_model = read("app/src/main/java/com/questionbank/app/domain/question/SavedCqPart.kt")
saved_cq_store = read("app/src/main/java/com/questionbank/app/data/repository/SavedCqPartStore.kt")
saved_mcq_entity = read("app/src/main/java/com/questionbank/app/data/local/entity/SavedQuestionEntity.kt")
saved_mcq_repo = read("app/src/main/java/com/questionbank/app/data/repository/SavedQuestionRepositoryImpl.kt")
saved_mcq_dao = read("app/src/main/java/com/questionbank/app/data/local/dao/SavedQuestionDao.kt")
saved_repo_api = read("app/src/main/java/com/questionbank/app/domain/saved/SavedQuestion.kt")
saved_cq_store_test = read("app/src/test/java/com/questionbank/app/SavedCqPartStoreRulesTest.kt")
saved_mcq_repo_test = read("app/src/test/java/com/questionbank/app/SavedQuestionRepositoryImplTest.kt")
question_list = read("app/src/main/java/com/questionbank/app/ui/question/QuestionListScreen.kt")
mcq_migration_test = read("app/src/androidTest/java/com/questionbank/app/McqMigration5To8Test.kt")
backup_future_test = read("app/src/androidTest/java/com/questionbank/app/BackupFutureAndCorruptRejectedTest.kt")
saved_cq_test = read("app/src/test/java/com/questionbank/app/SavedCqPartTest.kt")
unit_test = read("app/src/test/java/com/questionbank/app/McqQuestionRulesTest.kt")
repository_test = read("app/src/test/java/com/questionbank/app/McqRepositoryValidationTest.kt")

gradle = read("app/build.gradle.kts")
workflow = read(".github/workflows/android-build.yml")
plan_name = "Question_Browse_Saved_Plan_v6.md"
report_name = "Question_Browse_Saved_Changes_v2.md"
audit_name = "Question_Browse_Saved_Audit_v2.md"
read(plan_name)
read(report_name)
read(audit_name)

# 1. Current Room v8 chain. The supplied baseline is Room v6; this release adds
# v6->v7 for MCQ question_type and v7->v8 for Saved MCQ snapshots.
require(re.search(r"version\s*=\s*8\b", db) is not None, "Room database version must be 8")
for token in (
    "McqQuestionEntity::class", "McqAttemptEntity::class", "SavedQuestionEntity::class",
    "abstract fun mcqDao()", "abstract fun savedQuestionDao()",
    "val MIGRATION_5_6", "val MIGRATION_6_7", "val MIGRATION_7_8",
    "MIGRATION_5_6, MIGRATION_6_7, MIGRATION_7_8",
    'ColumnInfo(name = "question_type", defaultValue = "\'\'")',
):
    require(token in db or token in question_entity, f"Room v8 registration/migration missing: {token}")
require("version = 8" in db and "exportSchema = true" in db, "Room schema export must remain enabled")

# 2. Existing MCQ persistence and correctness checks remain wired.
for token in ("mcq_questions", "mcq_attempts", "allRandomQuestions()", "ORDER BY RANDOM()"):
    require(token in dao, f"MCQ DAO missing: {token}")
require("if (limit <= 0) dao.allRandomQuestions() else dao.randomQuestions(limit)" in repo,
        "non-positive practice limit must query all MCQs, not clamp to one")
require("dao.randomQuestions(limit.coerceAtLeast(1))" not in repo,
        "repository still turns all-questions sentinel into one question")
require("suspend fun randomQuestions(limit: Int)" in repository_api and "non-positive limit means all" in repository_api,
        "repository contract must document all-questions sentinel")
for token in (
    "require(attempt.id.isNotBlank())", "attempt.percentage.isFinite()", "attempt.percentage in 0.0..100.0",
    "val expectedPercentage = (attempt.correctAnswers * 100.0 / attempt.totalQuestions).roundToInt().toDouble()",
    "require(attempt.percentage == expectedPercentage)", "attempt.elapsedSeconds >= 0L", "attempt.completedAt >= 0L",
):
    require(token in repo, f"attempt persistence validation missing: {token}")
for token in (
    'tableName = "mcq_questions"', 'Index(value = ["subject", "chapter"], name = "index_mcq_questions_subject_chapter")',
    'Index(value = ["updated_at"], name = "index_mcq_questions_updated_at")',
    'ColumnInfo(name = "correct_option")', 'ColumnInfo(name = "is_archived", defaultValue = "0")',
    'ColumnInfo(name = "question_type", defaultValue = "\'\'")',
):
    require(token in question_entity, f"MCQ question entity missing: {token}")
require('tableName = "mcq_attempts"' in attempt_entity and 'Index(value = ["completed_at"]' in attempt_entity,
        "MCQ attempt entity/index missing")
require("correctOption !in 0 until OPTION_COUNT" in rules, "correct answer bounds are not validated")
require("mutableIntStateOf(-1)" in editor, "new MCQ must not preselect option ক as its answer")
require("var saving by remember { mutableStateOf(false) }" in editor and "enabled = !saving" in editor,
        "editor save needs a repeated-tap UI lock")
for token in ("private val questionSaveMutex = Mutex()", "questionSaveMutex.tryLock()", "questionSaveMutex.unlock()"):
    require(token in view_model, f"ViewModel save lock missing: {token}")
require("viewModel.startPractice(selectedLimit)" in editor and "repository.randomQuestions(limit)" in view_model,
        "practice limit must be passed without clamping")
for token in ("fun checkAnswer()", "fun skipQuestion()", "fun nextQuestion()", "current.isFinishing", "McqScore.calculate", "repository.saveAttempt"):
    require(token in view_model, f"practice/score flow missing: {token}")
require("LaunchedEffect(state.latestResult, quiz)" in editor and "onFinished()" in editor,
        "quiz completion must navigate after saved result")

# 3. Navigation: tabs keep their order (Filter before Profile), Saved is on the right,
# and the bar scrolls horizontally rather than compressing tabs into five equal slots.
expected_tabs = [
    'Tab(Routes.TAB_CREATE, "Create"', 'Tab(Routes.TAB_MCQ, "MCQ"',
    'Tab(Routes.TAB_TYPE_CQ, "Type CQ"', 'Tab(Routes.TAB_CHAPTER_CQ, "Chapter CQ"',
    'Tab(Routes.TAB_FILTER, "Filter"',
    'Tab(Routes.TAB_PROFILE, "Profile"', 'Tab(Routes.TAB_SAVED, "Saved"',
]
positions = [nav.find(token) for token in expected_tabs]
require(all(pos >= 0 for pos in positions) and positions == sorted(positions),
        "bottom tabs must keep their order, with Filter before Profile and Saved on the right")
require('horizontalScroll(scrollState)' in nav and 'val scrollState = rememberScrollState()' in nav and 'Modifier.width(72.dp)' in nav,
        "bottom bar must horizontally scroll with a stable tab width and reusable state")
require("import androidx.compose.foundation.horizontalScroll" in nav, "horizontalScroll import missing")
require("saveState = true" in nav and "restoreState = true" in nav,
        "each primary tab must preserve its own navigation state")
require('navigation(startDestination = Routes.SAVED_HOME, route = Routes.TAB_SAVED)' in nav,
        "Saved tab navigation graph missing")

# 4. Type-wise + Chapter-wise views: use the single question_type column introduced in v6->v7.
for token in ('টাইপ অনুযায়ী', 'অধ্যায় অনুযায়ী', 'questionType', 'question_type'):
    require(token in editor + question_entity + rules, f"MCQ dual browse mode/type support missing: {token}")
require("questionType = questionType," in repo and "questionType = questionType.trim()" in repo,
        "MCQ type must survive database/domain mapping in both directions")
require("questionType =" in editor and "questionType" in editor,
        "MCQ editor must allow an optional Type/Topic label")
stats_start = editor.split("private fun McqStatsCard", 1)[1].split("@Composable", 1)[0]
stat_pairs = re.findall(r'McqStat\("([^"]+)",\s*(totalQuestions|subjects|attempts)\.toBengali\(\)\)', stats_start)
require(stat_pairs == [("মোট MCQ", "totalQuestions"), ("বিষয়", "subjects"), ("সাম্প্রতিক", "attempts")],
        "MCQ statistics card must render exactly three non-duplicated metrics")

# 5. This release adds CQ ক/খ bookmarks and integrates them with whole-MCQ Saved snapshots.
for token in ("SavedCqPartStore", "container.savedCqParts", "onToggleSavedPart", "SavedCqPart.TYPE_CQ", "SavedCqPart.CHAPTER_CQ"):
    require(token in nav or token in container or token in question_list, f"new CQ Saved wiring is missing: {token}")
for token in ("SavedCqPart.encode", "SavedCqPart.decode", "saved_cq_parts:v1", "fun toggle("):
    require(token in saved_cq_model + saved_cq_store, f"CQ persistent bookmark logic missing: {token}")
require("chapterName: String = \"\"" in saved_cq_model and "fields.size !in 12..13" in saved_cq_model,
        "Saved CQ decoder must accept the legacy 12-field and current 13-field payload shapes")
require("chapterName = chapterCrumb" in question_list, "new CQ bookmarks must retain chapter breadcrumb for chapter-wise Saved view")
require("legacyTwelveFieldBookmarkStillLoads" in saved_cq_test and "newBookmarkRoundTripsChapterAndMultilineContent" in saved_cq_test,
        "CQ Saved legacy-format and chapterName round-trip unit tests are required")
for token in ("cqParts: List<SavedCqPart>", "mcqQuestions: List<SavedQuestion>", '"টাইপ অনুযায়ী"', '"অধ্যায় অনুযায়ী"', '"ক"', '"খ"', '"MCQ"'):
    require(token in saved_screen, f"unified Saved library UI missing: {token}")
require("SavedQuestionEntity" in saved_mcq_entity and "optionA" in saved_mcq_entity and "correctOption" in saved_mcq_entity,
        "whole-MCQ bookmark snapshot must preserve all options and answer")
require('sourceScope != "mcq"' not in saved_mcq_repo and '"mcq"' in saved_mcq_repo,
        "MCQ Saved repository should validate MCQ source only")
require("SavedQuestionsScreen(" in nav and "savedQuestionRepository.observeAll()" in nav,
        "unified Saved screen must receive CQ bookmarks and MCQ snapshots")
# Hardening from the independent recheck: bookmark toggles must serialize, clear-all must be one DAO delete,
# destructive UI action must ask before clearing, and the CQ prune snapshot must preserve unverified new items.
for token in ("private val writeMutex = Mutex()", "override suspend fun toggle(question: SavedQuestion): Boolean = writeMutex.withLock",
              "override suspend fun clearAll(): Int = writeMutex.withLock"):
    require(token in saved_mcq_repo, f"Saved MCQ repository concurrency/clear behavior missing: {token}")
require("@Query(\"DELETE FROM saved_questions\")" in saved_mcq_dao and "suspend fun deleteAll(): Int" in saved_mcq_dao,
        "Saved MCQ clear-all must use one DAO delete statement")
require("suspend fun clearAll(): Int" in saved_repo_api,
        "Saved repository API must expose clearAll")
require("showClearConfirmation" in saved_screen and "AlertDialog(" in saved_screen and "এই কাজটি ফিরিয়ে আনা যাবে না" in saved_screen,
        "Saved library clear-all must require a destructive-action confirmation")
require("item.key !in checkedKeys" in saved_cq_store,
        "CQ pruning must preserve bookmarks added after the DB existence snapshot")
require("bookmarkAddedAfterPruneSnapshotIsKept" in saved_cq_store_test and "checkedDeletedBookmarkIsPrunedButFailedScopeLookupIsSafe" in saved_cq_store_test,
        "CQ prune race and failed-scope fail-safe regression tests are required")
require("concurrentToggleCallsAreSerializedAndClearAllIsAtomic" in saved_mcq_repo_test,
        "Saved MCQ concurrent toggle regression test is required")
require("LaunchedEffect(selectedTabIndex, scrollState.maxValue)" in nav and "scrollState.animateScrollTo(target)" in nav,
        "horizontal bottom tabs must automatically reveal a programmatically selected tab")
require("vm.reportError(\"প্রশ্নটি Saved-এ রাখা যায়নি" in nav and "fun reportError(message: String)" in view_model,
        "MCQ bookmark persistence failures must be visible to the user")

# 6. Backup/restore must recognize schema v8 and migrate v1..v7 via registered chain.
for token in ("sourceVersion == 8 -> Unit", "sourceVersion in 1..7", "QuestionBankDatabase.MIGRATION_7_8"):
    require(token in backup, f"backup restore v8 migration handling missing: {token}")
require('databaseVersion >= 8 && !connection.hasTable("saved_questions")' in inspector,
        "BackupInspector must require saved_questions only for schema v8+")
require("SavedQuestionEntity::class" in db, "saved MCQ entity must be registered with Room")

# 7. SQL/Kotlin parity and actual SQLite migration chain test against exported Room schema v5.
for migration_name, sql_path, next_marker in (
    ("MIGRATION_5_6", "database/migrations/5_to_6_mcq.sql", "val MIGRATION_6_7"),
    ("MIGRATION_6_7", "database/migrations/6_to_7_mcq_type.sql", "val MIGRATION_7_8"),
    ("MIGRATION_7_8", "database/migrations/7_to_8_saved_mcq.sql", "val CANONICAL_OBJECTS_CALLBACK"),
):
    sql_source = read(sql_path)
    kotlin_statements = kotlin_exec_statements(db, migration_name, next_marker)
    sql_statements = sql_file_statements(sql_source)
    require([normalize_sql(x) for x in kotlin_statements] == [normalize_sql(x) for x in sql_statements],
            f"Kotlin {migration_name} statements differ from {sql_path}")

schema5_path = ROOT / "app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/5.json"
require(schema5_path.is_file(), "Room v5 schema export required for executable SQLite migration gate")
schema5 = json.loads(schema5_path.read_text(encoding="utf-8"))["database"]
require(schema5.get("version") == 5, "exported source schema must be Room v5")
conn = sqlite3.connect(":memory:")
conn.execute("PRAGMA foreign_keys = ON")
try:
    for entity in schema5["entities"]:
        table = entity["tableName"]
        conn.execute(entity["createSql"].replace("${TABLE_NAME}", table))
        for index in entity.get("indices", []):
            conn.execute(index["createSql"].replace("${TABLE_NAME}", table))
    for statement in schema5.get("setupQueries", []):
        conn.execute(statement)
    conn.execute("INSERT INTO type_cq_subjects(subject_id,name,sort_order,created_at,updated_at) VALUES(?,?,?,?,?)",
                 ("old-cq-subject", "পুরোনো CQ বিষয়", 0, 1, 1))
    conn.execute("INSERT INTO app_metadata(key,value_json,updated_at) VALUES(?,?,?)",
                 ("migration_test_sentinel", "unrelated-metadata-payload", 1))
    conn.execute("PRAGMA user_version = 5")
    migration_5_6 = read("database/migrations/5_to_6_mcq.sql")
    migration_6_7 = read("database/migrations/6_to_7_mcq_type.sql")
    migration_7_8 = read("database/migrations/7_to_8_saved_mcq.sql")
    conn.executescript(migration_5_6)
    conn.execute("INSERT INTO mcq_questions(question_id,subject,chapter,question_text,option_a,option_b,option_c,option_d,correct_option,explanation,is_archived,created_at,updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?)",
                 ("mcq-1", "পদার্থবিজ্ঞান", "গতি", "বেগের SI একক?", "মিটার", "মিটার/সেকেন্ড", "সেকেন্ড", "নিউটন", 1, "ব্যাখ্যা", 0, 2, 2))
    conn.executescript(migration_6_7)
    require(conn.execute("SELECT question_type FROM mcq_questions WHERE question_id='mcq-1'").fetchone()[0] == "",
            "old MCQ row must migrate with empty question_type default")
    conn.execute("UPDATE mcq_questions SET question_type=? WHERE question_id=?", ("একক", "mcq-1"))
    conn.executescript(migration_7_8)
    conn.execute(
        "INSERT INTO saved_questions(bookmark_id,source_scope,source_question_id,source_container_id,source_subject_id,group_key,part_label,question_text,subject_name,chapter_name,type_name,option_a,option_b,option_c,option_d,correct_option,explanation,saved_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?,?)",
        ("mcq:mcq-1:MCQ", "mcq", "mcq-1", "গতি", "পদার্থবিজ্ঞান", "mcq-1", "MCQ", "বেগের SI একক?", "পদার্থবিজ্ঞান", "গতি", "একক", "মিটার", "মিটার/সেকেন্ড", "সেকেন্ড", "নিউটন", 1, "ব্যাখ্যা", 3),
    )
    require(conn.execute("SELECT question_type FROM mcq_questions WHERE question_id='mcq-1'").fetchone()[0] == "একক",
            "MCQ Type/Topic did not persist")
    saved = conn.execute("SELECT option_b,correct_option,explanation FROM saved_questions WHERE bookmark_id='mcq:mcq-1:MCQ'").fetchone()
    require(saved == ("মিটার/সেকেন্ড", 1, "ব্যাখ্যা"), "Saved MCQ snapshot lost option/answer/explanation")
    require(conn.execute("SELECT value_json FROM app_metadata WHERE key='migration_test_sentinel'").fetchone()[0] == "unrelated-metadata-payload",
            "unrelated existing app_metadata rows must survive the additive v7->v8 migration")
    require(conn.execute("SELECT name FROM type_cq_subjects WHERE subject_id='old-cq-subject'").fetchone()[0] == "পুরোনো CQ বিষয়",
            "pre-existing CQ question-bank data changed during MCQ migrations")
    require(conn.execute("PRAGMA integrity_check").fetchone()[0].lower() == "ok", "SQLite integrity_check failed after v5->v8")
    require(conn.execute("PRAGMA foreign_key_check").fetchall() == [], "SQLite foreign_key_check failed after v5->v8")
    tables = {row[0] for row in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    indexes = {row[0] for row in conn.execute("SELECT name FROM sqlite_master WHERE type='index'")}
    require({"mcq_questions", "mcq_attempts", "saved_questions", "app_metadata"} <= tables,
            "expected MCQ and Saved tables are missing after migration")
    require({"index_mcq_questions_subject_type", "index_saved_questions_source_scope_type_name",
             "index_saved_questions_scope_subject_chapter", "index_saved_questions_saved_at"} <= indexes,
            "MCQ Type/Saved indexes are incomplete")
finally:
    conn.close()

# 8. Source identity, changelog, plans, tests and GitHub Actions.
require('SOURCE_ZIP = "McqQb_v0_2_238_Filter_Tab.zip"' in app_info,
        "AppSourceInfo ZIP name is not synchronized")
require(f'PLAN_TEXT = "{plan_name}"' in app_info, "AppSourceInfo plan filename is not synchronized")
require("## v0.2.238" in changelog and "Room schema v8" in changelog,
        "CHANGELOG must start with v0.2.234 / Room v8 update")
require("নতুনভাবে যোগ" in changelog and "MIGRATION_6_7" in db,
        "CHANGELOG must describe the newly added CQ Saved flow and MCQ Type migration accurately")
require("0.2.234" in read("README.md") and "Question_Browse_Saved_Audit_v2.md" in read("README.md"),
        "README must identify the hardened ZIP and audit report")
require("= runBlocking<Unit> {" in mcq_migration_test, "MCQ migration instrumented test must return Unit")
require("MIGRATION_7_8" in mcq_migration_test and "SavedQuestionEntity" in mcq_migration_test,
        "instrumented migration test must cover v7->v8 Saved MCQ")
require("aSchemaVersion9Backup" in backup_future_test or "future-backup-v9.db" in backup_future_test,
        "future backup rejection test must exercise version 9+")
for token in (
    "python3 scripts/check_mcq_module.py", "testDebugUnitTest assembleDebug", "compileDebugAndroidTestKotlin",
    "assembleRelease", "test -s app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/8.json",
):
    require(token in workflow, f"Android CI workflow missing validation step: {token}")
for token in ("platforms;android-36", "build-tools;36.0.0"):
    require(token in workflow, f"Android CI must install SDK package: {token}")
require('arg("room.schemaLocation", "$projectDir/schemas")' in gradle,
        "Room KSP schema export configuration missing")
require('implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")' in gradle,
        "lifecycle-runtime-compose dependency missing")

# 9. Internal imports in key MCQ/Saved/backup Kotlin sources must resolve to project declarations.
source_files = list(MAIN.rglob("*.kt")) + list(TEST.rglob("*.kt")) + list(ANDROID_TEST.rglob("*.kt"))
package_contents: dict[str, str] = {}
for path in source_files:
    source = path.read_text(encoding="utf-8")
    package_match = re.search(r"^\s*package\s+([\w.]+)", source, re.MULTILINE)
    if package_match:
        package_contents[package_match.group(1)] = package_contents.get(package_match.group(1), "") + "\n" + source
key_sources = [
    "app/src/main/java/com/questionbank/app/AppContainer.kt",
    "app/src/main/java/com/questionbank/app/data/local/QuestionBankDatabase.kt",
    "app/src/main/java/com/questionbank/app/data/local/dao/McqDao.kt",
    "app/src/main/java/com/questionbank/app/data/local/entity/McqQuestionEntity.kt",
    "app/src/main/java/com/questionbank/app/data/local/entity/SavedQuestionEntity.kt",
    "app/src/main/java/com/questionbank/app/data/local/dao/SavedQuestionDao.kt",
    "app/src/main/java/com/questionbank/app/data/repository/SavedQuestionRepositoryImpl.kt",
    "app/src/main/java/com/questionbank/app/domain/saved/SavedQuestion.kt",
    "app/src/main/java/com/questionbank/app/ui/saved/SavedQuestionsScreen.kt",
    "app/src/main/java/com/questionbank/app/data/repository/SavedCqPartStore.kt",
    "app/src/main/java/com/questionbank/app/domain/question/SavedCqPart.kt",
    "app/src/main/java/com/questionbank/app/ui/question/QuestionListScreen.kt",
    "app/src/main/java/com/questionbank/app/data/repository/McqRepositoryImpl.kt",
    "app/src/main/java/com/questionbank/app/domain/mcq/McqModels.kt",
    "app/src/main/java/com/questionbank/app/ui/mcq/McqViewModel.kt",
    "app/src/main/java/com/questionbank/app/ui/mcq/McqScreens.kt",
    "app/src/main/java/com/questionbank/app/ui/navigation/AppNavHost.kt",
    "app/src/main/java/com/questionbank/app/data/backup/BackupService.kt",
    "app/src/main/java/com/questionbank/app/data/backup/BackupInspector.kt",
]
for relative in key_sources:
    source = read(relative)
    for imported in re.findall(r"^\s*import\s+(com\.questionbank\.app\.[\w.]+)(?:\s+as\s+\w+)?\s*$", source, re.MULTILINE):
        package, symbol = imported.rsplit(".", 1)
        contents = package_contents.get(package)
        require(contents is not None, f"internal import package missing: {imported} ({relative})")
        declaration = re.compile(
            r"\b(?:class|object|interface|typealias|enum\s+class|data\s+class|sealed\s+interface)\s+`?" + re.escape(symbol) + r"`?\b"
            r"|\b(?:fun|val|var)\s+(?:[\w.]+\.)?`?" + re.escape(symbol) + r"`?\b"
        )
        require(declaration.search(contents) is not None, f"internal import declaration missing: {imported} ({relative})")

print("PASS: Room v5→v8 SQLite migration, metadata preservation, Type/Chapter browsing, CQ/MCQ Saved, serialized toggles, prune-race guard, clear confirmation, auto-revealing horizontal tabs, backup gates and source imports")
