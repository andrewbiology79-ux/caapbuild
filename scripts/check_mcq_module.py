#!/usr/bin/env python3
"""Blocking pre-CI gates for MCQ source wiring, safety rules, and a real SQLite 5->6 migration.

This is deliberately not a substitute for Kotlin compilation, Room KSP validation,
JUnit execution, or Android instrumentation tests.
"""
from __future__ import annotations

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


# Required sources and key architecture boundaries.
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
migration_test = read("app/src/androidTest/java/com/questionbank/app/McqMigration5To6Test.kt")
unit_test = read("app/src/test/java/com/questionbank/app/McqQuestionRulesTest.kt")
repository_test = read("app/src/test/java/com/questionbank/app/McqRepositoryValidationTest.kt")
backup = read("app/src/main/java/com/questionbank/app/data/backup/BackupService.kt")
inspector = read("app/src/main/java/com/questionbank/app/data/backup/BackupInspector.kt")
counts = read("app/src/main/java/com/questionbank/app/data/backup/DatabaseSnapshot.kt")
backup_models = read("app/src/main/java/com/questionbank/app/data/backup/BackupModels.kt")

# 1. Room v6 database registration and the additive migration chain.
require(re.search(r"version\s*=\s*6\b", db) is not None, "Room database version must be 6")
for token in (
    "McqQuestionEntity::class", "McqAttemptEntity::class", "abstract fun mcqDao()",
    "val MIGRATION_5_6", "MIGRATION_5_6)",
):
    require(token in db, f"Room database wiring missing: {token}")
require("version = 6" in db and "exportSchema = true" in db, "Room schema export must stay enabled")

# 2. MCQ persistence, repository mapping, defensive validation, and randomized limits.
for token in ("mcq_questions", "mcq_attempts", "allRandomQuestions()", "ORDER BY RANDOM()"):
    require(token in dao, f"MCQ DAO missing: {token}")
require("if (limit <= 0) dao.allRandomQuestions() else dao.randomQuestions(limit)" in repo,
        "non-positive practice limit must query all MCQs, not clamp to one")
require("dao.randomQuestions(limit.coerceAtLeast(1))" not in repo,
        "repository still turns the all-questions sentinel into one question")
require("suspend fun randomQuestions(limit: Int)" in repository_api and "non-positive limit means all" in repository_api,
        "repository contract must document the all-questions sentinel")
for token in (
    "require(attempt.id.isNotBlank())", "attempt.percentage.isFinite()", "attempt.percentage in 0.0..100.0",
    "val expectedPercentage = (attempt.correctAnswers * 100.0 / attempt.totalQuestions).roundToInt().toDouble()",
    "require(attempt.percentage == expectedPercentage)", "attempt.elapsedSeconds >= 0L", "attempt.completedAt >= 0L",
):
    require(token in repo, f"attempt persistence is missing defensive validation: {token}")

# Entity fields, SQL names, and indexes must match the manual migration source.
for token in (
    'tableName = "mcq_questions"', 'Index(value = ["subject", "chapter"], name = "index_mcq_questions_subject_chapter")',
    'Index(value = ["updated_at"], name = "index_mcq_questions_updated_at")',
    'ColumnInfo(name = "correct_option")', 'ColumnInfo(name = "is_archived", defaultValue = "0")',
):
    require(token in question_entity, f"MCQ question entity missing: {token}")
for token in ('tableName = "mcq_attempts"', 'Index(value = ["completed_at"], name = "index_mcq_attempts_completed_at")'):
    require(token in attempt_entity, f"MCQ attempt entity missing: {token}")

# 3. Practice and editor logic: explicitly choose answer, save lock, score validation, finishing lock.
require("correctOption !in 0 until OPTION_COUNT" in rules, "correct answer bounds are not validated")
require("mutableIntStateOf(-1)" in editor, "new MCQ must not preselect option ক as its answer key")
require("var saving by remember { mutableStateOf(false) }" in editor and "enabled = !saving" in editor,
        "editor save action needs a UI lock against repeated taps")
for token in ("private val questionSaveMutex = Mutex()", "questionSaveMutex.tryLock()", "questionSaveMutex.unlock()"):
    require(token in view_model, f"ViewModel save operation lock missing: {token}")
require("var starting by remember { mutableStateOf(false) }" in editor, "transient setup progress must not persist a stuck loading flag across process death")
require("viewModel.startPractice(selectedLimit)" in editor, "practice UI must pass -1 sentinel unchanged for all questions")
require("repository.randomQuestions(limit)" in view_model, "ViewModel must not clamp all-questions sentinel")
for token in ("fun checkAnswer()", "fun skipQuestion()", "fun nextQuestion()", "current.isFinishing", "McqScore.calculate", "repository.saveAttempt"):
    require(token in view_model, f"practice/score flow missing: {token}")
require("LaunchedEffect(state.latestResult, quiz)" in editor and "onFinished()" in editor,
        "completed quiz must navigate to results after persistence state changes")
require("অসমাপ্ত অনুশীলনটি এই সেশনে পুনরুদ্ধার করা যায়নি" in editor and "MCQ হোমে ফিরুন" in editor,
        "process-restored practice route must not remain on an endless loading state")
require("পরীক্ষাটি হয়তো সম্পন্ন হওয়ার আগে অ্যাপ বন্ধ হয়েছে" in editor,
        "missing result route must explain lost in-memory result")

# 4. Flow imports, lifecycle-aware Compose collection, and navigation are present.
require("import kotlinx.coroutines.flow.collect" in view_model, "Flow.collect extension import missing")
require("import kotlinx.coroutines.sync.Mutex" in view_model, "save mutex import missing")
require("import androidx.lifecycle.compose.collectAsStateWithLifecycle" in editor,
        "MCQ Compose screens must import the lifecycle-aware Flow collection API")
require("progress = {" in editor, "MCQ practice progress must use the Material3 lambda progress overload")
for token in (
    "McqRepositoryImpl(database.mcqDao())", "McqViewModel.factory(container.mcqRepository)",
):
    source = container if token.startswith("McqRepository") else nav
    require(token in source, f"DI/navigation wiring missing: {token}")
for token in ("navigation(startDestination = Routes.MCQ_HOME, route = Routes.TAB_MCQ)", "McqPracticeScreen(", "McqHistoryScreen("):
    require(token in nav, f"MCQ route missing: {token}")
require('Tab(Routes.TAB_MCQ, "MCQ"' in nav, "MCQ tab missing from primary bottom navigation")
require("onOpenFilter" in profile and "প্রশ্ন ফিল্টার" in profile, "existing Filter destination must remain reachable from Profile")
require("tab.route == Routes.TAB_PROFILE && currentDestination?.hierarchy?.any { it.route == Routes.TAB_FILTER }" in nav,
        "Profile tab selection should remain active while Filter sub-route is open")

# 5. Backup/restore: inspect old schema without MCQ table, migrate copies v1..v5 to v6, count active MCQs.
for token in ("sourceVersion == 6 -> Unit", "sourceVersion in 1..5", "MIGRATION_5_6"):
    require(token in backup, f"backup restore migration chain missing: {token}")
require('hasTable("mcq_questions")' in inspector, "legacy backup inspection must handle missing MCQ table")
require('databaseVersion >= 6 && (!connection.hasTable("mcq_questions") || !connection.hasTable("mcq_attempts"))' in inspector,
        "schema v6 backup inspection must reject missing MCQ questions or attempts table")
require('mcqQuestions = scalar("SELECT COUNT(*) FROM mcq_questions WHERE is_archived = 0")' in counts,
        "live backup counts must include active MCQs")
require("mcqQuestions" in backup_models and "mcqQuestions" in inspector, "backup summaries do not include MCQ question counts")

# 6. Migration test coverage includes two legacy rows, insert/read, all-question query and SQLite helper functions.
for token in (
    "private fun androidx.sqlite.SQLiteConnection.scalarLong", "private fun androidx.sqlite.SQLiteConnection.scalarText",
    'PRAGMA user_version', 'PRAGMA integrity_check', 'foreign_key_check',
    'dao.allRandomQuestions().size', 'assertEquals(2, dao.observeQuestions().first().size)',
    'assertEquals(2, dao.observeQuestionCount().first())', 'assertEquals(2, dao.observeSubjectCount().first())',
    'DROP TABLE mcq_attempts', 'DROP TABLE mcq_questions',
):
    require(token in migration_test, f"Room migration instrumentation test missing: {token}")
require("correctOptionMustBeExplicitlySelectedWithinFourChoices" in unit_test,
        "unit test must cover unanswered answer-key validation")
require("scoreRejectsMismatchedQuestionAndResponseStateLengths" in unit_test,
        "unit test must reject malformed response/checked-state list lengths")
require("attemptPercentageMustMatchRoundedCorrectAnswerRatio" in repository_test,
        "repository unit test must reject inconsistent persisted score percentages")
require("assertEquals(2, dao.observeQuestionCount().first())" in migration_test,
        "migration test must expect two active MCQ questions after inserting two")
require("assertEquals(2, dao.observeSubjectCount().first())" in migration_test,
        "migration test must expect two distinct subjects after inserting Physics and Chemistry")

# 7. Compare the Kotlin migration and the standalone SQL migration structurally and execute real SQL on v5 schema.
sql_migration = read("database/migrations/5_to_6_mcq.sql")
# Do not merely check that both migration copies mention the same table/column names:
# compare every executable statement after whitespace normalization as well.
kotlin_migration_block = db.split("val MIGRATION_5_6", 1)[1].split("val CANONICAL_OBJECTS_CALLBACK", 1)[0]
kotlin_migration_statements = [
    triple if triple else single
    for triple, single in re.findall(
        r'connection\.execSQL\(\s*(?:"""(.*?)"""\.trimIndent\(\)|"([^"]+)")\s*\)',
        kotlin_migration_block,
        re.DOTALL,
    )
]
canonical_sql_statements = [
    statement.strip()
    for statement in re.sub(r"(?m)^\s*--.*$", "", sql_migration).split(";")
    if statement.strip()
]
require(
    [normalize_sql(statement) for statement in kotlin_migration_statements]
    == [normalize_sql(statement) for statement in canonical_sql_statements],
    "Kotlin Room migration statements differ from database/migrations/5_to_6_mcq.sql",
)
expected_tables = {"mcq_questions", "mcq_attempts"}
expected_indexes = {
    "index_mcq_questions_subject_chapter", "index_mcq_questions_updated_at", "index_mcq_attempts_completed_at"
}
for name in expected_tables | expected_indexes:
    require(name in sql_migration and name in db, f"migration definition diverged or is missing {name}")
for col in (
    "question_id", "subject", "chapter", "question_text", "option_a", "option_b", "option_c", "option_d",
    "correct_option", "explanation", "is_archived", "created_at", "updated_at",
    "attempt_id", "total_questions", "correct_answers", "wrong_answers", "skipped_questions", "percentage",
    "elapsed_seconds", "completed_at",
):
    require(col in sql_migration, f"migration SQL is missing column {col}")
    require(col in db, f"Kotlin MIGRATION_5_6 is missing column {col}")

schema5_path = ROOT / "app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/5.json"
require(schema5_path.is_file(), "Room schema v5 export required to exercise the real 5->6 migration")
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
    for query in schema5.get("setupQueries", []):
        conn.execute(query)
    conn.execute(
        "INSERT INTO type_cq_subjects(subject_id, name, sort_order, created_at, updated_at) VALUES(?,?,?,?,?)",
        ("kept-subject", "Existing Subject", 0, 1, 1),
    )
    conn.execute("PRAGMA user_version = 5")
    conn.executescript(sql_migration)
    require(conn.execute("PRAGMA user_version").fetchone()[0] == 5,
            "manual 5->6 SQL must not itself set Room PRAGMA user_version; Room owns that transition")
    conn.execute(
        "INSERT INTO mcq_questions(question_id, subject, chapter, question_text, option_a, option_b, option_c, option_d, correct_option, explanation, created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
        ("m1", "Physics", "Motion", "Speed unit?", "m", "m/s", "s", "N", 1, "", 1, 1),
    )
    conn.execute(
        "INSERT INTO mcq_questions(question_id, subject, chapter, question_text, option_a, option_b, option_c, option_d, correct_option, explanation, created_at, updated_at) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)",
        ("m2", "Chemistry", "Atom", "Proton charge?", "+", "-", "0", "Varies", 0, "", 1, 1),
    )
    conn.execute(
        "INSERT INTO mcq_attempts(attempt_id, total_questions, correct_answers, wrong_answers, skipped_questions, percentage, elapsed_seconds, completed_at) VALUES(?,?,?,?,?,?,?,?)",
        ("a1", 2, 1, 1, 0, 50.0, 15, 2),
    )
    require(conn.execute("SELECT COUNT(*) FROM mcq_questions").fetchone()[0] == 2, "MCQ question insert/read failed")
    require(conn.execute("SELECT COUNT(*) FROM mcq_attempts").fetchone()[0] == 1, "MCQ attempt insert/read failed")
    require(conn.execute("SELECT name FROM type_cq_subjects WHERE subject_id='kept-subject'").fetchone()[0] == "Existing Subject",
            "existing CQ data changed during MCQ migration")
    require(conn.execute("PRAGMA integrity_check").fetchone()[0].lower() == "ok", "SQLite integrity_check failed after migration")
    require(conn.execute("PRAGMA foreign_key_check").fetchall() == [], "SQLite foreign_key_check failed after migration")
    actual_tables = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='table'")}
    actual_indexes = {r[0] for r in conn.execute("SELECT name FROM sqlite_master WHERE type='index'")}
    require(expected_tables <= actual_tables, "migration did not create both MCQ tables")
    require(expected_indexes <= actual_indexes, "migration did not create all three MCQ indexes")
finally:
    conn.close()

# 8. Internal imports in all MCQ-bearing main/test sources must resolve to declarations in project sources.
source_files = list(MAIN.rglob("*.kt")) + list(TEST.rglob("*.kt")) + list(ANDROID_TEST.rglob("*.kt"))
package_contents: dict[str, str] = {}
for path in source_files:
    text = path.read_text(encoding="utf-8")
    match = re.search(r"^\s*package\s+([\w.]+)", text, re.MULTILINE)
    if match:
        package_contents[match.group(1)] = package_contents.get(match.group(1), "") + "\n" + text
mcq_sources = [
    ROOT / "app/src/main/java/com/questionbank/app/AppContainer.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/local/QuestionBankDatabase.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/local/dao/McqDao.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/local/entity/McqQuestionEntity.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/local/entity/McqAttemptEntity.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/repository/McqRepositoryImpl.kt",
    ROOT / "app/src/main/java/com/questionbank/app/domain/mcq/McqModels.kt",
    ROOT / "app/src/main/java/com/questionbank/app/domain/mcq/McqRepository.kt",
    ROOT / "app/src/main/java/com/questionbank/app/ui/mcq/McqViewModel.kt",
    ROOT / "app/src/main/java/com/questionbank/app/ui/mcq/McqScreens.kt",
    ROOT / "app/src/main/java/com/questionbank/app/ui/navigation/AppNavHost.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/backup/BackupService.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/backup/BackupInspector.kt",
    ROOT / "app/src/main/java/com/questionbank/app/data/backup/DatabaseSnapshot.kt",
]
for path in mcq_sources:
    source = path.read_text(encoding="utf-8")
    for raw_import in re.findall(r"^\s*import\s+(com\.questionbank\.app\.[\w.]+)(?:\s+as\s+\w+)?\s*$", source, re.MULTILINE):
        package, symbol = raw_import.rsplit(".", 1)
        content = package_contents.get(package)
        require(content is not None, f"internal import package not found: {raw_import} ({path.relative_to(ROOT)})")
        declaration = re.compile(
            r"\b(?:class|object|interface|typealias|enum\s+class|data\s+class|sealed\s+interface)\s+`?" + re.escape(symbol) + r"`?\b"
            r"|\b(?:fun|val|var)\s+(?:[\w.]+\.)?`?" + re.escape(symbol) + r"`?\b"
        )
        require(declaration.search(content) is not None,
                f"internal import declaration not found: {raw_import} ({path.relative_to(ROOT)})")

# Dependency/import checks that are easy to miss when source is reviewed without Gradle.
gradle = read("app/build.gradle.kts")
require('arg("room.schemaLocation", "$projectDir/schemas")' in gradle,
        "Room KSP must export versioned schemas into app/schemas")
require('implementation("androidx.lifecycle:lifecycle-runtime-compose:2.10.0")' in gradle,
        "lifecycle-runtime-compose dependency missing for collectAsStateWithLifecycle")
require('implementation("androidx.lifecycle:lifecycle-viewmodel-compose:2.10.0")' in gradle,
        "lifecycle-viewmodel-compose dependency missing for ViewModel factory/Compose integration")

# 9. The CI workflow must actually run this gate and the required compile/build steps.
require("= runBlocking<Unit> {" in migration_test, "MCQ migration @Test must return Unit, or JUnit cannot start the class")

workflow = read(".github/workflows/android-build.yml")
for token in (
    "python3 scripts/check_mcq_module.py",
    "testDebugUnitTest assembleDebug",
    "compileDebugAndroidTestKotlin",
    "assembleRelease",
    "test -s app/schemas/com.questionbank.app.data.local.QuestionBankDatabase/6.json",
):
    require(token in workflow, f"Android CI workflow is missing required validation step: {token}")
for token in ("platforms;android-36", "build-tools;36.0.0"):
    require(token in workflow, f"Android CI must explicitly install the SDK package: {token}")

# 10. Packaging identity must stay synchronized across Gradle, AppSourceInfo, plan and changelog.
version_name = re.search(r'versionName\s*=\s*"([^"]+)"', gradle)
version_code = re.search(r"versionCode\s*=\s*(\d+)", gradle)
zip_name = re.search(r'SOURCE_ZIP\s*=\s*"([^"]+)"', app_info)
plan_name = re.search(r'PLAN_TEXT\s*=\s*"([^"]+)"', app_info)
require(all((version_name, version_code, zip_name, plan_name)), "delivery identity fields missing")
version_numbers = re.match(r"(\d+)\.(\d+)\.(\d+)", version_name.group(1))
require(version_numbers is not None, "Gradle versionName must start with semantic version")
require("v" + "_".join(version_numbers.groups()) + "_" in zip_name.group(1),
        "AppSourceInfo ZIP name and Gradle versionName disagree")
require((ROOT / plan_name.group(1)).is_file(), "AppSourceInfo plan filename does not exist")
require(zip_name.group(1).endswith(".zip"), "AppSourceInfo source ZIP filename malformed")
require(re.search(r"^## v" + re.escape(".".join(version_numbers.groups())) + r" \(versionCode " + re.escape(version_code.group(1)) + r"\)", changelog, re.MULTILINE) is not None,
        "CHANGELOG top release entry must match Gradle version and versionCode")
require(plan_name.group(1) in changelog, "CHANGELOG must mention the active plan filename")

print("PASS: Room v6 tables, migration registration, and backup version chain")
print("PASS: repository all-question semantics, random practice queries, answer-key validation, save deduplication")
print("PASS: ViewModel/Compose imports, lifecycle collection, navigation, and process-restoration fallbacks")
print("PASS: migration test expects the correct two-question/two-subject counts and rejects either missing MCQ table")
print("PASS: repository score-percentage and malformed score-state regression tests are present")
print("PASS: Room Kotlin migration statements exactly match the canonical SQL migration")
print("PASS: actual SQLite v5-export -> MCQ DDL -> insert/read -> integrity/foreign-key checks")
print("PASS: internal imports/declarations, lifecycle dependencies, and Room KSP schema-export configuration")
print("PASS: blocking MCQ gate, JVM tests, Android test-source compile, and release build are wired in CI")
print(f"PASS: build identity {version_name.group(1)} / versionCode {version_code.group(1)}, active plan, and matching changelog")
print("LIMIT: this static gate does not compile Kotlin, run KSP, JUnit, or Android instrumentation tests")
