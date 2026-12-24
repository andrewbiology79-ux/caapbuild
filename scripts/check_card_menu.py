#!/usr/bin/env python3
"""Static gate: card paste before / after, and the icons of the two three-dot menus (v0.2.225)."""
import re, sqlite3, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java/com/questionbank/app"
read = lambda name: (MAIN / name).read_text(encoding="utf-8")
failed = []

db = sqlite3.connect(":memory:")
db.executescript((ROOT / "database/QuestionBank_SQLite_Schema_v1_4.sql").read_text(encoding="utf-8"))
for name in ("data/local/dao/TypeCqQuestionDao.kt", "data/local/dao/ChapterCqDataDao.kt"):
    source = read(name)
    queries = re.findall(r'@Query\("([^"]*)"\)\s*abstract suspend fun (?:cardOrderRows|setQuestionSortOrder)\b', source)
    if len(queries) != 2 or "fun placeCards(" not in source:
        failed.append(f"{name}: card order queries are missing")
    for query in queries:
        try:
            db.execute("EXPLAIN " + query, {p: "x" for p in re.findall(r":(\w+)", query)})
        except sqlite3.Error as error:
            failed.append(f"{name}: SQL does not compile: {error}")

# The port's default returns false, so every real store must override it.
for name in (
    "data/repository/TypeCqQuestionRepositoryImpl.kt",
    "data/repository/cq/ChapterCqQuestionStoreImpl.kt",
    "data/repository/cq/TypeCqQuestionStoreAdapter.kt",
    "data/repository/cq/ChapterCqQuestionRepositoryAdapter.kt",
):
    if "override suspend fun placeCards(" not in read(name):
        failed.append(f"{name} must override placeCards")

card = read("ui/question/QuestionCard.kt")
if "pasteAt(group, after)" not in card or "LocalPasteAtCard provides" not in read("ui/question/QuestionListScreen.kt"):
    failed.append("paste before / after is not connected")
if "DropdownMenuItem(text = { Text(\"প্রশ্ন সম্পাদনা\")" in card:
    failed.append("a card menu option has no icon")

if "cutCard(group)" not in card or "LocalCutCard provides" not in read("ui/question/QuestionListScreen.kt"):
    failed.append("the card menu cut is not connected")

icons = set(re.findall(r"val (\w+): ImageVector", read("ui/components/MenuIcons.kt")))
header = read("ui/question/TypeCqHeaderMenu.kt")
for source in (card, header):
    unknown = set(re.findall(r"MenuIcons\.(\w+)", source)) - icons
    if unknown:
        failed.append(f"unknown menu icons: {sorted(unknown)}")
labels = header.split("return listOf(", 1)[1].split("\n    )", 1)[0].strip().splitlines()
chosen = header.split("fun typeCqHeaderMenuIcons", 1)[1].split("= listOf(", 1)[1].split("\n)", 1)[0].strip().splitlines()
if len(labels) != len(chosen):
    failed.append(f"header menu has {len(labels)} options but {len(chosen)} icons")

if failed:
    print("\n".join("FAIL: " + m for m in failed))
    sys.exit(1)
print("PASS: card paste before/after is wired and both menus have icons")
