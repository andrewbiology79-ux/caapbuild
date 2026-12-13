#!/usr/bin/env python3
"""Targeted static gate for the Chapter CQ editor-draft owner guard wiring.

This is intentionally a narrow source check, not a Kotlin compiler or a substitute for CI.
Run from any working directory: python scripts/check_chapter_cq_draft_owner_guard.py
"""
from pathlib import Path
import re
import sys

ROOT = Path(__file__).resolve().parents[1]
APP = ROOT / "app/src/main/java/com/questionbank/app/AppContainer.kt"
GUARD = ROOT / "app/src/main/java/com/questionbank/app/data/repository/cq/ChapterCqDraftOwnerGuard.kt"
DAO = ROOT / "app/src/main/java/com/questionbank/app/data/local/dao/ChapterCqDataDao.kt"
TEST = ROOT / "app/src/androidTest/java/com/questionbank/app/EditorDraftOrphanGuardTest.kt"


def fail(message: str) -> None:
    print(f"FAIL: {message}")
    raise SystemExit(1)

for path in (APP, GUARD, DAO, TEST):
    if not path.is_file():
        fail(f"required source file missing: {path.relative_to(ROOT)}")

app = APP.read_text(encoding="utf-8")
guard = GUARD.read_text(encoding="utf-8")
dao = DAO.read_text(encoding="utf-8")
test = TEST.read_text(encoding="utf-8")

import_line = "import com.questionbank.app.data.repository.cq.ChapterCqDraftOwnerGuard"
if import_line not in app:
    fail("AppContainer.kt is missing ChapterCqDraftOwnerGuard import")
if not (ROOT / "app/src/main/java/com/questionbank/app/data/repository/cq/ChapterCqDraftOwnerGuard.kt").is_file():
    fail("ChapterCqDraftOwnerGuard import target does not exist")
print("PASS: AppContainer guard import resolves to a source file")

match = re.search(r"ownerExists\s*=\s*\{\s*scope\s*,\s*ownerId\s*->(?P<body>.*?)\n\s*\},", app, re.S)
if not match:
    fail("AppContainer editorDrafts ownerExists wiring was not found")
body = match.group("body")
if re.search(r"\belse\s*->", body):
    fail("invalid 'else ->' branch remains inside the ownerExists if/lambda wiring")
expected_call = "ChapterCqDraftOwnerGuard.ownerExistsForScope(database.chapterCqDataDao(), scope, ownerId)"
if expected_call not in body:
    fail("AppContainer ownerExists does not delegate to ownerExistsForScope")
print("PASS: AppContainer ownerExists has valid scope-helper wiring")

if not re.search(
    r"suspend\s+fun\s+ownerExistsForScope\s*\(\s*dao:\s*ChapterCqDataDao,\s*scope:\s*String,\s*ownerId:\s*String\s*\)\s*:\s*Boolean",
    guard,
):
    fail("ownerExistsForScope declaration is missing or its signature changed")
if 'if (scope != "chapter_cq") true else ownerExists(dao, ownerId)' not in re.sub(r"\s+", " ", guard):
    fail("scope helper no longer preserves non-Chapter fail-open / Chapter owner validation behavior")
print("PASS: scope helper preserves Type CQ behavior and validates Chapter CQ owners")

for method in ("chapterExists", "questionRowExists", "stimulusRowExists", "stimulusBelongsToChapter"):
    if not re.search(rf"\bfun\s+{method}\s*\(", dao):
        fail(f"guard DAO method is not declared: {method}")
print("PASS: every DAO method used by the Chapter owner guard is declared")


def mask_comments_and_literals(source: str) -> str:
    """Keep offsets/newlines while masking comments and Kotlin string/char literals."""
    out = list(source)
    i = 0
    state = "code"
    block_depth = 0
    while i < len(source):
        if state == "code":
            if source.startswith("//", i):
                out[i] = out[i + 1] = " "
                i += 2
                state = "line_comment"
                continue
            if source.startswith("/*", i):
                out[i] = out[i + 1] = " "
                i += 2
                state = "block_comment"
                block_depth = 1
                continue
            if source.startswith('"""', i):
                out[i:i + 3] = [" ", " ", " "]
                i += 3
                state = "triple_string"
                continue
            if source[i] == '"':
                out[i] = " "
                i += 1
                state = "string"
                continue
            if source[i] == "'":
                out[i] = " "
                i += 1
                state = "char"
                continue
            i += 1
            continue
        if state == "line_comment":
            if source[i] == "\n":
                state = "code"
            else:
                out[i] = " "
            i += 1
            continue
        if state == "block_comment":
            if source.startswith("/*", i):
                out[i] = out[i + 1] = " "
                i += 2
                block_depth += 1
            elif source.startswith("*/", i):
                out[i] = out[i + 1] = " "
                i += 2
                block_depth -= 1
                if block_depth == 0:
                    state = "code"
            else:
                if source[i] != "\n":
                    out[i] = " "
                i += 1
            continue
        if state == "triple_string":
            if source.startswith('"""', i):
                out[i:i + 3] = [" ", " ", " "]
                i += 3
                state = "code"
            else:
                if source[i] != "\n":
                    out[i] = " "
                i += 1
            continue
        if state in ("string", "char"):
            end = '"' if state == "string" else "'"
            if source[i] == "\\":
                out[i] = " "
                if i + 1 < len(source):
                    if source[i + 1] != "\n":
                        out[i + 1] = " "
                    i += 2
                else:
                    i += 1
            elif source[i] == end:
                out[i] = " "
                i += 1
                state = "code"
            else:
                if source[i] != "\n":
                    out[i] = " "
                i += 1
    return "".join(out)


def find_misplaced_else_arrows(source: str):
    """Flag `else ->` whose nearest enclosing brace is not a `when` body."""
    code = mask_comments_and_literals(source)
    brace_context = []
    scope_start = [0]
    problems = []
    i = 0
    while i < len(code):
        if code.startswith("else", i) and (i == 0 or not (code[i - 1].isalnum() or code[i - 1] == "_")):
            m = re.match(r"else\s*->", code[i:])
            if m and (i + 4 == len(code) or not (code[i + 4].isalnum() or code[i + 4] == "_")):
                if not brace_context or not brace_context[-1]:
                    line_no = code.count("\n", 0, i) + 1
                    problems.append(line_no)
        ch = code[i]
        if ch == "{":
            prefix = code[scope_start[-1]:i]
            is_when_body = bool(re.search(r"\bwhen\s*(?:\([^{}]*\))?\s*$", prefix))
            brace_context.append(is_when_body)
            scope_start.append(i + 1)
        elif ch == "}":
            if brace_context:
                brace_context.pop()
                scope_start.pop()
                scope_start[-1] = i + 1
        elif ch == ";":
            scope_start[-1] = i + 1
        i += 1
    return problems

all_kotlin = list((ROOT / "app/src").rglob("*.kt"))
misplaced = []
for kotlin_file in all_kotlin:
    for line_no in find_misplaced_else_arrows(kotlin_file.read_text(encoding="utf-8")):
        misplaced.append(f"{kotlin_file.relative_to(ROOT)}:{line_no}")
if misplaced:
    fail("misplaced `else ->` found: " + ", ".join(misplaced[:20]))
print(f"PASS: source-wide Kotlin scan found no misplaced `else ->` ({len(all_kotlin)} files)")

# Verify every newly added/imported class in the changed wiring/test files resolves to source.
source_imports = {
    "com.questionbank.app.data.repository.cq.ChapterCqDraftOwnerGuard": GUARD,
    "com.questionbank.app.data.local.entity.ChapterCqChaptersEntity": ROOT / "app/src/main/java/com/questionbank/app/data/local/entity/ChapterCqChaptersEntity.kt",
    "com.questionbank.app.data.local.entity.ChapterCqSubjectsEntity": ROOT / "app/src/main/java/com/questionbank/app/data/local/entity/ChapterCqSubjectsEntity.kt",
}
for fqcn, target in source_imports.items():
    if not target.is_file():
        fail(f"new source import target missing: {fqcn}")
    if fqcn not in app + test:
        fail(f"expected new source import is absent: {fqcn}")
print("PASS: new class imports in changed wiring/test files resolve to source")

required_tests = (
    "scope_guard_keeps_type_cq_fail_open_behavior",
    "scope_guard_rejects_ghost_chapter_owner",
    "scope_guard_keeps_live_chapter_owner",
)
for name in required_tests:
    if f"fun {name}()" not in test:
        fail(f"scope-routing regression test is missing: {name}")
if "insertSubject(ChapterCqSubjectsEntity" not in test or "insertChapter(ChapterCqChaptersEntity" not in test:
    fail("live-owner regression test does not insert a real Chapter hierarchy row")
if "ownerExistsForScope" not in test:
    fail("scope-routing tests do not call ownerExistsForScope")
print("PASS: all three scope-routing regression tests are present")

build_file = (ROOT / "app/build.gradle.kts").read_text(encoding="utf-8")
source_info = (ROOT / "app/src/main/java/com/questionbank/app/AppSourceInfo.kt").read_text(encoding="utf-8")
m_name = re.search(r'versionName\s*=\s*"(\d+)\.(\d+)\.(\d+)[^"]*"', build_file)
if not re.search(r'versionCode\s*=\s*\d+', build_file) or m_name is None:
    fail("versionCode/versionName not found or malformed in app/build.gradle.kts")
ver_tag = "v" + "_".join(m_name.groups())
m_zip = re.search(r'SOURCE_ZIP\s*=\s*"([^"]+)"', source_info)
m_plan = re.search(r'PLAN_TEXT\s*=\s*"([^"]+)"', source_info)
if m_zip is None or m_plan is None:
    fail("AppSourceInfo SOURCE_ZIP/PLAN_TEXT not found")
if ver_tag + "_" not in m_zip.group(1):
    fail(f"AppSourceInfo.SOURCE_ZIP does not contain {ver_tag} from Gradle versionName")
if not (ROOT / m_plan.group(1)).is_file():
    fail(f"AppSourceInfo.PLAN_TEXT names a missing file: {m_plan.group(1)}")
print("PASS: versionCode/versionName and AppSourceInfo delivery identity match")
print("RESULT: Chapter CQ pre-CI static source gate passed (not a Kotlin build/test)")
