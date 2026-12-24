#!/usr/bin/env python3
"""Static gate: Filter tab card query (plan F1-F5). Compiles the SQL constants of CardFilterSearch.kt on the canonical schema."""
import re, sqlite3, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
MAIN = ROOT / "app/src/main/java/com/questionbank/app"
source = (MAIN / "data/local/CardFilterSearch.kt").read_text(encoding="utf-8")
sql = {}
for name, body in re.findall(r'private const val (SQL_\w+) =\s*((?:"[^"]*"\s*\+?\s*)+)', source):
    sql[name] = "".join(re.findall(r'"([^"]*)"', body))

failed = []
db = sqlite3.connect(":memory:")
db.executescript((ROOT / "database/QuestionBank_SQLite_Schema_v1_4.sql").read_text(encoding="utf-8"))

try:
    for prefix, kind in (("type_cq", "TYPE"), ("chapter_cq", "CHAPTER")):
        base = sql[f"SQL_{kind}_SELECT"] + sql["SQL_CARD_COLUMNS"] + sql[f"SQL_{kind}_FROM"] + " GROUP BY group_key"
        conditions = [
            sql["SQL_FTS"], sql["SQL_WORD"], sql["SQL_BOARD_TAGS"] + ")", sql["SQL_QUESTION_CATEGORY"] + "(?))",
            sql["SQL_STIMULUS_CATEGORY"] + "(?))", sql["SQL_PAPER_CATEGORY"] + "(?))", sql["SQL_SOLUTION"],
        ]
        query = base + " HAVING " + " AND ".join(f"MAX({c}) = 1" for c in conditions)
        for order in ("", "RATING_DESC", "RATING_ASC", "MARKS_DESC", "QUESTION_TYPE"):
            prefix_order = sql[f"SQL_ORDER_{order}"] if order else ""
            full = f"SELECT * FROM ({query}) ORDER BY {prefix_order}{sql['SQL_ORDER_DEFAULT']}".replace("__P__", prefix)
            db.execute(full, ["x"] * full.count("?")).fetchall()
    for name in ("SQL_OPTION_CHAPTERS", "SQL_OPTION_TOPICS", "SQL_OPTION_YEARS"):
        db.execute(sql[name]).fetchall()
except (KeyError, sqlite3.Error) as error:
    failed.append(f"card filter SQL does not compile: {error!r}")

repository = MAIN / "data/repository/CardFilterRepositoryImpl.kt"
if not repository.exists() or "searchCards" not in repository.read_text(encoding="utf-8"):
    failed.append("CardFilterRepositoryImpl does not use searchCards")
if "CardFilterRepositoryImpl(database)" not in (MAIN / "AppContainer.kt").read_text(encoding="utf-8"):
    failed.append("AppContainer does not provide the card filter repository")

entities = set()
for path in (MAIN / "data/local").rglob("*.kt"):
    entities.update(re.findall(r'tableName\s*=\s*"(\w+)"', path.read_text(encoding="utf-8")))
watched = re.findall(r'^\s*"(\w+)",$', repository.read_text(encoding="utf-8"), re.M) if repository.exists() else []
if not watched or set(watched) - entities:
    failed.append(f"watched tables must be Room entities, unknown: {sorted(set(watched) - entities)}")
if "CardFilterViewModel(" not in (MAIN / "ui/navigation/AppNavHost.kt").read_text(encoding="utf-8"):
    failed.append("the Filter tab is not connected to CardFilterViewModel")

if "FilterDropdownRow(" not in (MAIN / "ui/question/FilterDesignScreen.kt").read_text(encoding="utf-8"):
    failed.append("the Filter tab does not show the working dropdowns")

# F5: both scopes must really save a rating; the port's default silently returns false.
for name in ("TypeCqQuestionStoreAdapter.kt", "ChapterCqQuestionStoreImpl.kt"):
    if "override suspend fun setCardRating(" not in (MAIN / "data/repository/cq" / name).read_text(encoding="utf-8"):
        failed.append(f"{name} must override setCardRating")
nav = (MAIN / "ui/navigation/AppNavHost.kt").read_text(encoding="utf-8")
if "saveRating =" not in nav or "deleteCards =" not in nav:
    failed.append("the Filter tab rating / delete actions are not connected")
if "clipboard = container.cardClipboard,\n" not in nav.split("FilterDesignScreen(", 1)[-1][:600]:
    failed.append("the Filter tab copy / cut is not connected to the card clipboard")

# toBengali() is an extension in ui.format: a file that calls it needs the import, or the build fails.
for path in sorted((MAIN / "ui/question").glob("CardFilter*.kt")):
    text = path.read_text(encoding="utf-8")
    if ".toBengali()" in text and "import com.questionbank.app.ui.format.toBengali" not in text:
        failed.append(f"{path.name} calls toBengali() without its import")

# QuestionBankTheme has no defaults for darkTheme / textSize: a test that omits them does not compile.
for path in sorted((ROOT / "app/src/androidTest").rglob("*.kt")):
    if re.search(r"QuestionBankTheme\s*\{", path.read_text(encoding="utf-8")):
        failed.append(f"{path.name}: QuestionBankTheme needs darkTheme and textSize")

if failed:
    print("\n".join("FAIL: " + m for m in failed))
    sys.exit(1)
print("PASS: filter tab card query compiles on the canonical schema and is wired")
