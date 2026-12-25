#!/usr/bin/env python3
"""Static gate: type/chapter concept tables and their v5 migration remain intact after DB v8. Reads source only."""
import re, sys
from pathlib import Path

ROOT = Path(__file__).resolve().parents[1]
LOCAL = "app/src/main/java/com/questionbank/app/data/local/"
read = lambda p: (ROOT / p).read_text(encoding="utf-8")
failed = []

def require(ok, message):
    if not ok:
        failed.append(message)

db = read(LOCAL + "QuestionBankDatabase.kt")
schema = read(LOCAL + "ConceptSchema.kt")
triggers = read(LOCAL + "CheckEmulationTriggers.kt")
media = read(LOCAL + "dao/MediaDataDao.kt")
canonical = read("database/QuestionBank_SQLite_Schema_v1_4.sql")
migration = read("database/migrations/4_to_5_container_concepts.sql")

require(re.search(r"version\s*=\s*8\b", db), "database version is not 8")
require(re.search(r"\.addMigrations\([^)]*MIGRATION_4_5", db), "MIGRATION_4_5 is not registered")
require("ConceptSchema.containerStatements" in db, "MIGRATION_4_5 does not run containerStatements")
for base, entity in (("type_cq_topic", "TypeCqTopicConcept"), ("chapter_cq_chapter", "ChapterCqChapterConcept")):
    for table in (base + "_concepts", base + "_concept_parts"):
        for name, text in (("ConceptSchema", schema), ("canonical SQL", canonical), ("migration SQL", migration)):
            require(re.search(rf"CREATE TABLE IF NOT EXISTS `?{table}\b", text), f"{table} missing in {name}")
    for suffix in ("sEntity", "PartsEntity"):
        require(f"{entity}{suffix}::class" in db, f"{entity}{suffix} not listed in the database")
    for kind in ("insert", "update"):
        require(f"trg_chk_{base}_concept_parts_{kind}" in triggers, f"{base} parts {kind} CHECK trigger missing")
    require(f"FROM {base}_concept_parts WHERE image_id" in media, f"{base} parts not counted as image references")

backup = read("app/src/main/java/com/questionbank/app/data/backup/BackupService.kt")
require("sourceVersion == 8 -> Unit" in backup and "sourceVersion in 1..7" in backup, "restore does not treat v8 as current and migrate v1..v7")
require("QuestionBankDatabase.MIGRATION_4_5" in backup, "restore migration lacks MIGRATION_4_5")
require("QuestionBankDatabase.MIGRATION_5_6" in backup, "restore migration lacks MIGRATION_5_6")
require("QuestionBankDatabase.MIGRATION_6_7" in backup, "restore migration lacks MIGRATION_6_7")
require("QuestionBankDatabase.MIGRATION_7_8" in backup, "restore migration lacks MIGRATION_7_8")

if failed:
    print("\n".join("FAIL: " + m for m in failed))
    sys.exit(1)
print("PASS: container concept tables/migration 4->5 remain wired through database v8 backup migration chain")
