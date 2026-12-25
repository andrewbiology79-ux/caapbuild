#!/usr/bin/env python3
"""Pre-CI static checks for the Chapter CQ data-integrity fixes.

This script checks source wiring and expected regression-test presence. It is not
Kotlin compilation, Room annotation processing, an instrumented test, or runtime proof.
Run from any directory: python scripts/check_chapter_cq_data_integrity.py
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
APP_SRC = ROOT / "app/src"
PLAN_LIST = ROOT / "scripts/chapter_cq_audit_inventory.txt"


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    raise SystemExit(1)


def require(condition: bool, message: str) -> None:
    if not condition:
        fail(message)


def read(relative: str) -> str:
    path = ROOT / relative
    require(path.is_file(), f"required file missing: {relative}")
    return path.read_text(encoding="utf-8")


dao_path = "app/src/main/java/com/questionbank/app/data/local/dao/ChapterCqDataDao.kt"
store_path = "app/src/main/java/com/questionbank/app/data/repository/cq/ChapterCqQuestionStoreImpl.kt"
repo_path = "app/src/main/java/com/questionbank/app/data/repository/ChapterCqRepositoryImpl.kt"
model_path = "app/src/main/java/com/questionbank/app/domain/question/QuestionModels.kt"
test_path = "app/src/androidTest/java/com/questionbank/app/ChapterCqQuestionStoreTest.kt"
owner_script = ROOT / "scripts/check_chapter_cq_draft_owner_guard.py"

dao = read(dao_path)
store = read(store_path)
repo = read(repo_path)
models = read(model_path)
test = read(test_path)

# Copy/clone integrity: preserve all stimulus-owned relations on both explicit
# duplicate and shared-stimulus detachment paths.
copy_helper = re.search(r"private suspend fun copyStimulusRelations\(.*?\n    }", dao, re.S)
require(copy_helper is not None, "copyStimulusRelations helper missing")
for token in ("stimulusImages(sourceStimulusId)", "stimulusBoards(sourceStimulusId)", "stimulusCategoryLinksForIds(listOf(sourceStimulusId))"):
    require(token in copy_helper.group(0), f"stimulus clone helper does not preserve {token}")
require(dao.count("copyStimulusRelations(") >= 3, "stimulus relation clone helper is not called in both clone branches")
require("sourceStimulusIdForClone = originalStimulus?.stimulusId" in repo, "legacy duplicate does not identify the source stimulus")
require("allowArchivedQuestionCategoryIds = categories.map { it.categoryId }.toSet()" in repo, "legacy duplicate does not preserve existing archived question category IDs")
print("PASS: duplicate/detach paths clone stimulus image, board and category relations")

# Archived category handling: preserve existing links while blocking new archived assignments.
for name in ("allowArchivedQuestionCategoryIds", "allowArchivedStimulusCategoryIds"):
    require(name not in models, f"{name} must not be caller-controlled in shared QuestionGroupInput")
    require(name in store, f"store does not validate/pass {name}")
    require(name in dao, f"DAO does not enforce {name}")
require("private suspend fun saveGroupInternal(" in store, "private saveGroupInternal trusted-copy boundary missing")
require("saveGroupInternal(containerId, input, emptySet(), emptySet())" in re.sub(r"\s+", " ", store), "ordinary editor save can still opt into archived category preservation")
require("stimulusCategoryAlreadyLinked(stimulusId, it) == 0" in dao, "archived stimulus category can be assigned without an existing link")
require("categoryAlreadyLinked(questionId, it) == 0" in dao, "archived question category can be assigned without an existing link")
require("stimulusCategoryAlreadyLinked(currentStimulusId, it) == 0" in dao, "group edit may add an archived stimulus category")
require("categoryAlreadyLinked(q.questionId, it.categoryId) == 0" in dao, "group edit may add an archived question category")
require("allowArchivedQuestionCategoryIds = group.subQuestions.flatMap { it.categoryIds }.toSet()" in store, "copy operation does not derive question archived allowlist from source card")
require("allowArchivedStimulusCategoryIds = group.stimulusCategoryIds.toSet()" in store, "copy operation does not derive stimulus archived allowlist from source card")
category_test = re.search(
    r"@Test\s+fun\s+categoryPickerCanRetainExistingArchivedLinksButCannotAddNewArchivedLinks\s*\(\)\s*=\s*runBlocking\s*\{(?P<body>.*?)\n    }",
    test,
    re.S,
)
require(category_test is not None, "archived-category regression test body missing")
for token in (
    "store.saveGroup(",
    "cat-question-not-linked",
    "cat-stimulus-not-linked",
    "newQuestionWithArchivedCategory is com.questionbank.app.domain.question.SaveResult.Failed",
    "newStimulusWithArchivedCategory is com.questionbank.app.domain.question.SaveResult.Failed",
):
    require(token in category_test.group("body"), f"public editor save spoof test missing {token}")
print("PASS: archived category links are preserved only through trusted copy/pre-existing links; public editor spoof is rejected")

# Required instrumented regression tests.
required_tests = (
    "legacyDuplicatePreservesStimulusBoardsAndCategories",
    "detachingSharedStimulusOnLegacyEditClonesAllStimulusMetadata",
    "copyingCardPreservesArchivedQuestionAndStimulusCategories",
    "editingStimulusCanKeepItsPreviouslyAssignedArchivedCategory",
    "categoryPickerCanRetainExistingArchivedLinksButCannotAddNewArchivedLinks",
    "editingQuestionPreservesItsExistingArchivedCategoryLink",
)
for name in required_tests:
    require(f"fun {name}()" in test, f"required regression test missing: {name}")
print(f"PASS: {len(required_tests)} new Chapter CQ regression test sources are present")

# Ensure the clone remains atomic and scope-bound, and database migrations remain additive.
require("@Transaction\n    open suspend fun saveQuestionWithStimulusBundle" in dao, "legacy question+stimulus write is no longer transactional")
require("stimulusInChapter(sourceStimulusIdForClone, question.chapterId) != 1" in dao, "stimulus clone source is not Chapter-scoped")
require("check(targetBoards == sourceBoards)" in dao and "cloned stimulus category read-back mismatch" in dao, "stimulus relation read-back checks missing")
database = read("app/src/main/java/com/questionbank/app/data/local/QuestionBankDatabase.kt")
require(re.search(r"version\s*=\s*8\b", database), "Room schema version must be v8 after Saved MCQ additions")
require("val MIGRATION_5_6" in database and "val MIGRATION_6_7" in database and "val MIGRATION_7_8" in database, "MCQ schema migration chain 5 -> 8 is incomplete")
print("PASS: transactional and Chapter-scoped checks remain present; MCQ Type v7 and Saved MCQ v8 remain separate additive migrations")

# Verify every path in the Chapter-related source inventory still exists and report scope.
if PLAN_LIST.is_file():
    entries = [line.strip() for line in PLAN_LIST.read_text(encoding="utf-8").splitlines() if line.strip()]
    absent = [entry for entry in entries if not (ROOT / entry).is_file()]
    require(not absent, "Chapter audit inventory paths missing: " + ", ".join(absent[:10]))
    total_lines = sum(len((ROOT / entry).read_text(encoding="utf-8", errors="replace").splitlines()) for entry in entries)
    print(f"PASS: all {len(entries)} Chapter-related inventory paths exist ({total_lines} lines across those paths)")
else:
    print("WARN: Chapter audit inventory list is unavailable; inventory completeness not checked")

# Lexical scan all Kotlin sources for mismatched braces outside comments/literals.
def mask(source: str) -> str:
    out = list(source)
    i = 0
    state = "code"
    depth = 0
    while i < len(source):
        if state == "code":
            if source.startswith("//", i):
                out[i:i+2] = [" ", " "]; i += 2; state = "line"; continue
            if source.startswith("/*", i):
                out[i:i+2] = [" ", " "]; i += 2; state = "block"; depth = 1; continue
            if source.startswith('"""', i):
                out[i:i+3] = [" ", " ", " "]; i += 3; state = "triple"; continue
            if source[i] == '"': out[i] = " "; i += 1; state = "string"; continue
            if source[i] == "'": out[i] = " "; i += 1; state = "char"; continue
            i += 1; continue
        if state == "line":
            if source[i] == "\n": state = "code"
            else: out[i] = " "
            i += 1; continue
        if state == "block":
            if source.startswith("/*", i): out[i:i+2] = [" ", " "]; i += 2; depth += 1; continue
            if source.startswith("*/", i): out[i:i+2] = [" ", " "]; i += 2; depth -= 1; state = "code" if depth == 0 else "block"; continue
            if source[i] != "\n": out[i] = " "
            i += 1; continue
        if state == "triple":
            if source.startswith('"""', i): out[i:i+3] = [" ", " ", " "]; i += 3; state = "code"; continue
            if source[i] != "\n": out[i] = " "
            i += 1; continue
        end = '"' if state == "string" else "'"
        if source[i] == "\\":
            out[i] = " "
            if i + 1 < len(source):
                if source[i+1] != "\n": out[i+1] = " "
                i += 2
            else: i += 1
        elif source[i] == end: out[i] = " "; i += 1; state = "code"
        else:
            if source[i] != "\n": out[i] = " "
            i += 1
    return "".join(out)

kotlin_files = list(APP_SRC.rglob("*.kt"))
brace_errors = []
for path in kotlin_files:
    code = mask(path.read_text(encoding="utf-8", errors="replace"))
    stack = []
    for n, ch in enumerate(code):
        if ch == "{": stack.append(n)
        elif ch == "}":
            if stack: stack.pop()
            else: brace_errors.append(f"{path.relative_to(ROOT)}:extra-close-line-{code.count(chr(10), 0, n)+1}")
    if stack:
        brace_errors.append(f"{path.relative_to(ROOT)}:unclosed-open-line-{code.count(chr(10), 0, stack[-1])+1}")
require(not brace_errors, "Kotlin brace scan found possible mismatches: " + ", ".join(brace_errors[:20]))
print(f"PASS: Kotlin brace scan across {len(kotlin_files)} source/test files")

# Identity belongs to the packaging step; check it here so stale references are caught.
build = read("app/build.gradle.kts")
source_info = read("app/src/main/java/com/questionbank/app/AppSourceInfo.kt")
m_code = re.search(r'versionCode\s*=\s*(\d+)', build)
m_name = re.search(r'versionName\s*=\s*"([^"]+)"', build)
require(m_code is not None, "versionCode not found in app/build.gradle.kts")
require(m_name is not None, "versionName not found in app/build.gradle.kts")
m_ver = re.match(r'(\d+)\.(\d+)\.(\d+)', m_name.group(1))
require(m_ver is not None, "versionName must start with major.minor.patch")
ver_tag = "v" + "_".join(m_ver.groups())
m_zip = re.search(r'SOURCE_ZIP\s*=\s*"([^"]+)"', source_info)
m_plan = re.search(r'PLAN_TEXT\s*=\s*"([^"]+)"', source_info)
require(m_zip is not None and m_plan is not None, "AppSourceInfo SOURCE_ZIP/PLAN_TEXT not found")
require(ver_tag + "_" in m_zip.group(1), f"AppSourceInfo.SOURCE_ZIP '{m_zip.group(1)}' does not contain {ver_tag} from versionName {m_name.group(1)}")
require(re.fullmatch(r"(Chapter_CQ_Like_Type_CQ_Plan_v3_\d+|Concept_Feature_Plan_v\d+|Concept_Folder_Import_Plan_v\d+|MCQ_Module_Plan_v\d+|Question_Browse_Saved_Plan_v\d+)\.(txt|md)", m_plan.group(1)) is not None, "AppSourceInfo.PLAN_TEXT has an unexpected name")
require((ROOT / m_plan.group(1)).is_file(), f"plan file {m_plan.group(1)} named in AppSourceInfo is missing from the repository root")
print(f"PASS: versionCode {m_code.group(1)} / versionName {m_name.group(1)} match AppSourceInfo ({m_zip.group(1)}, {m_plan.group(1)}); plan file exists")
print(f"RESULT: Chapter CQ data-integrity static gate passed ({len(kotlin_files)} Kotlin files; no compile/test claim)")
