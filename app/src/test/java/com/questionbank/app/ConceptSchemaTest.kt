package com.questionbank.app

import com.questionbank.app.data.local.CanonicalDatabaseObjects
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.sql.Connection
import java.sql.DriverManager

/**
 * Concept data model (plan v4, step C1-ক), checked on plain JDBC SQLite against the canonical SQL (v1_4) and the
 * 3 -> 4 migration file: the migration only adds the six concept tables, the rules (one concept per card, part kinds,
 * cascade / set-null / restrict) hold in Type CQ and Chapter CQ alike, the CHECK-emulation triggers replace the
 * CHECK clauses Room cannot create, and concept categories never touch the question categories (plan §1.8).
 */
class ConceptSchemaTest {

    private val prefixes = listOf("type_cq", "chapter_cq")

    // ---------------------------------------------------------------- migration 3 -> 4

    @Test
    fun migrationFromV3KeepsOldRowsAndAddsSixConceptTables() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.run("PRAGMA foreign_keys = ON")
            splitSql(resource("QuestionBank_SQLite_Schema_v1_3.sql")).forEach { c.run(it) }
            seed(c, "type_cq")
            c.run("INSERT INTO type_cq_question_categories(category_id,name,created_at,updated_at) VALUES('qc','কঠিন',1,1)")
            c.run("INSERT INTO type_cq_stimulus_category_links(stimulus_id,category_id,assigned_at) VALUES('st','qc',5)")
            assertEquals(0, c.count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%concept%'"))

            splitSql(resource("migrations/3_to_4_concepts.sql")).forEach { c.run(it) }

            assertEquals(6, c.count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%concept%'"))
            assertEquals(1, c.count("SELECT COUNT(*) FROM type_cq_question_categories WHERE category_id='qc' AND name='কঠিন'"))
            assertEquals(1, c.count("SELECT COUNT(*) FROM type_cq_stimulus_category_links WHERE stimulus_id='st' AND category_id='qc' AND assigned_at=5"))
            assertEquals(1, c.count("SELECT COUNT(*) FROM type_cq_questions WHERE question_id='q'"))
            assertEquals(
                setOf("type_cq_stimuli", "type_cq_questions", "type_cq_concept_categories"),
                c.foreignParents("type_cq_concepts"),
            )
            assertEquals(
                setOf("chapter_cq_stimuli", "chapter_cq_questions", "chapter_cq_concept_categories"),
                c.foreignParents("chapter_cq_concepts"),
            )
            assertEquals(setOf("type_cq_concepts", "type_cq_images"), c.foreignParents("type_cq_concept_parts"))
            assertEquals(setOf("chapter_cq_concepts", "chapter_cq_images"), c.foreignParents("chapter_cq_concept_parts"))
            assertEquals(0, c.count("SELECT COUNT(*) FROM pragma_foreign_key_check"))
        }
    }

    @Test
    fun migrationFileIsSafeToRunTwice() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.run("PRAGMA foreign_keys = ON")
            splitSql(resource("QuestionBank_SQLite_Schema_v1_3.sql")).forEach { c.run(it) }
            repeat(2) { splitSql(resource("migrations/3_to_4_concepts.sql")).forEach { s -> c.run(s) } }
            assertEquals(6, c.count("SELECT COUNT(*) FROM sqlite_master WHERE type='table' AND name LIKE '%concept%'"))
        }
    }

    // ---------------------------------------------------------------- relations in both scopes

    @Test
    fun cascadeSetNullAndRestrictRulesHoldInTypeAndChapterScope() {
        for (prefix in prefixes) {
            DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
                c.run("PRAGMA foreign_keys = ON")
                splitSql(resource("QuestionBank_SQLite_Schema_v1_5.sql")).forEach { c.run(it) }
                seed(c, prefix)
                c.run("INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('cc','কঠিন','#C62828',0,0,1,1)")
                c.run("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('k1','st',NULL,'cc',1,1)")
                c.run("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('k2',NULL,'q',NULL,1,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('p1','k1',0,'HEADING','শিরোনাম',NULL,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('p2','k1',1,'TEXT','লেখা',NULL,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('p3','k1',2,'IMAGE',NULL,'img',1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('p4','k2',0,'TEXT','অন্য',NULL,1)")

                // one concept per card, and a card is identified by exactly one of stimulus / question
                assertNotNull("$prefix: second concept for one stimulus", c.failure("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('k3','st',NULL,NULL,1,1)"))
                assertNotNull("$prefix: second concept for one question", c.failure("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('k3',NULL,'q',NULL,1,1)"))
                assertNotNull("$prefix: neither stimulus nor question", c.failure("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('k3',NULL,NULL,NULL,1,1)"))
                assertNotNull("$prefix: duplicate part position", c.failure("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('p9','k1',1,'TEXT','x',NULL,1)"))

                // a used image cannot be deleted
                assertNotNull("$prefix: image in use must be RESTRICTed", c.failure("DELETE FROM ${prefix}_images WHERE image_id='img'"))

                // deleting the category keeps the concept and clears its category
                c.run("DELETE FROM ${prefix}_concept_categories WHERE category_id='cc'")
                assertEquals(1, c.count("SELECT COUNT(*) FROM ${prefix}_concepts WHERE concept_id='k1' AND category_id IS NULL"))

                // deleting the stimulus card deletes its concept and parts, not the other concept
                c.run("DELETE FROM ${prefix}_stimuli WHERE stimulus_id='st'")
                assertEquals(0, c.count("SELECT COUNT(*) FROM ${prefix}_concepts WHERE concept_id='k1'"))
                assertEquals(0, c.count("SELECT COUNT(*) FROM ${prefix}_concept_parts WHERE concept_id='k1'"))
                assertEquals(1, c.count("SELECT COUNT(*) FROM ${prefix}_concepts WHERE concept_id='k2'"))

                // the image is free again (its only part is gone)
                c.run("DELETE FROM ${prefix}_images WHERE image_id='img'")

                // deleting the stand-alone question deletes its concept and parts
                c.run("DELETE FROM ${prefix}_questions WHERE question_id='q'")
                assertEquals(0, c.count("SELECT COUNT(*) FROM ${prefix}_concepts"))
                assertEquals(0, c.count("SELECT COUNT(*) FROM ${prefix}_concept_parts"))
                assertEquals(0, c.count("SELECT COUNT(*) FROM pragma_foreign_key_check"))
            }
        }
    }

    // ---------------------------------------------------------------- CHECK emulation

    @Test
    fun checkEmulationTriggersEnforceConceptRulesWithoutInlineChecks() {
        // Room creates tables WITHOUT CHECK clauses: strip them and rely on the emulation triggers only.
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            splitSql(stripChecks(resource("QuestionBank_SQLite_Schema_v1_5.sql")))
                .filterNot {
                    it.startsWith("CREATE VIRTUAL TABLE", ignoreCase = true) ||
                        it.startsWith("CREATE TRIGGER", ignoreCase = true) ||
                        it.startsWith("INSERT OR IGNORE INTO paper_categories", ignoreCase = true)
                }
                .forEach { c.run(it) }
            CanonicalDatabaseObjects.statements.forEach { c.run(it) }
            // This test only checks the CHECK emulation; its sample rows have no parent cards, so foreign keys must be off.
            // It has to come AFTER the schema script: that script starts with "PRAGMA foreign_keys = ON" (line 2) and would
            // switch them on again (the first fix put this line before it, and CI failed the same way).
            c.run("PRAGMA foreign_keys = OFF")

            for (prefix in prefixes) {
                val badRows = listOf(
                    "INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('x','a','',0,2,1,1)",
                    "INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('x',NULL,NULL,NULL,1,1)",
                    "INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('x','s','q',NULL,1,1)",
                    "INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('x','k',0,'VIDEO','t',NULL,1)",
                    "INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('x','k',0,'HEADING',NULL,NULL,1)",
                    "INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('x','k',0,'TEXT','t','img',1)",
                    "INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('x','k',0,'IMAGE',NULL,NULL,1)",
                    "INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('x','k',0,'IMAGE','t','img',1)",
                )
                badRows.forEach { sql ->
                    val message = c.failure(sql).orEmpty()
                    assertTrue("Expected CHECK emulation failure for: $sql (got: $message)", message.contains("CHECK failed"))
                }
                // valid rows pass (foreign keys are not enforced on this connection)
                c.run("INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('ok','নাম','#2E7D32',0,0,1,1)")
                c.run("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('ok-s','s',NULL,NULL,1,1)")
                c.run("INSERT INTO ${prefix}_concepts(concept_id,stimulus_id,question_id,category_id,created_at,updated_at) VALUES('ok-q',NULL,'q',NULL,1,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('h','ok-s',0,'HEADING','শিরোনাম',NULL,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('t','ok-s',1,'TEXT','লেখা',NULL,1)")
                c.run("INSERT INTO ${prefix}_concept_parts(part_id,concept_id,position,part_type,text_content,image_id,created_at) VALUES('i','ok-s',2,'IMAGE',NULL,'img',1)")
                // an update that breaks a rule is rejected too
                val update = c.failure("UPDATE ${prefix}_concept_parts SET part_type='AUDIO' WHERE part_id='t'").orEmpty()
                assertTrue(update, update.contains("CHECK failed"))
            }
            // 16 triggers: (categories, concepts, parts, container parts, ক/খ concept parts) x (insert, update) x (Type, Chapter)
            assertEquals(20, c.count("SELECT COUNT(*) FROM sqlite_master WHERE type='trigger' AND name LIKE 'trg_chk_%concept%'"))
        }
    }

    // ---------------------------------------------------------------- concept categories stay separate

    @Test
    fun conceptCategoriesAreIndependentFromQuestionCategories() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            c.run("PRAGMA foreign_keys = ON")
            splitSql(resource("QuestionBank_SQLite_Schema_v1_5.sql")).forEach { c.run(it) }
            for (prefix in prefixes) {
                // the same name is allowed once per kind (they are different rows in different tables)
                c.run("INSERT INTO ${prefix}_question_categories(category_id,name,created_at,updated_at) VALUES('qc','কঠিন',1,1)")
                c.run("INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('cc','কঠিন','#C62828',0,0,1,1)")
                assertNotNull("$prefix: duplicate concept category name", c.failure("INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('cc2','কঠিন','',1,0,1,1)"))
                c.run("DELETE FROM ${prefix}_concept_categories WHERE category_id='cc'")
                assertEquals(1, c.count("SELECT COUNT(*) FROM ${prefix}_question_categories WHERE category_id='qc'"))
                c.run("INSERT INTO ${prefix}_concept_categories(category_id,name,color,sort_order,is_archived,created_at,updated_at) VALUES('cc','কঠিন','#C62828',0,0,1,1)")
                c.run("DELETE FROM ${prefix}_question_categories WHERE category_id='qc'")
                assertEquals(1, c.count("SELECT COUNT(*) FROM ${prefix}_concept_categories WHERE category_id='cc'"))
            }
            // No foreign key ties the two kinds together, in either direction.
            val conceptTables = prefixes.flatMap { listOf("${it}_concept_categories", "${it}_concepts", "${it}_concept_parts") }
            val questionCategoryTables = prefixes.flatMap {
                listOf("${it}_question_categories", "${it}_question_category_links", "${it}_stimulus_category_links")
            }
            for (table in conceptTables) {
                val parents = c.foreignParents(table)
                assertFalse("$table must not reference a question-category table: $parents", parents.any { it in questionCategoryTables })
            }
            for (table in questionCategoryTables) {
                val parents = c.foreignParents(table)
                assertFalse("$table must not reference a concept table: $parents", parents.any { it in conceptTables })
            }
        }
    }

    @Test
    fun noSeedCategoriesExistOnAFreshDatabase() {
        DriverManager.getConnection("jdbc:sqlite::memory:").use { c ->
            splitSql(stripChecks(resource("QuestionBank_SQLite_Schema_v1_5.sql")))
                .filterNot { it.startsWith("CREATE VIRTUAL TABLE", ignoreCase = true) || it.startsWith("CREATE TRIGGER", ignoreCase = true) || it.startsWith("INSERT OR IGNORE INTO paper_categories", ignoreCase = true) }
                .forEach { c.run(it) }
            CanonicalDatabaseObjects.statements.forEach { c.run(it) }
            for (prefix in prefixes) {
                assertEquals("$prefix: concept categories start empty (plan v4 decision)", 0, c.count("SELECT COUNT(*) FROM ${prefix}_concept_categories"))
                assertEquals(0, c.count("SELECT COUNT(*) FROM ${prefix}_concepts"))
            }
        }
    }

    // ---------------------------------------------------------------- helpers

    private fun resource(name: String): String = javaClass.classLoader!!.getResource(name)!!.readText()

    private fun Connection.run(sql: String) {
        createStatement().use { it.execute(sql) }
    }

    private fun Connection.count(sql: String): Int =
        createStatement().use { st -> st.executeQuery(sql).use { rs -> assertTrue(rs.next()); rs.getInt(1) } }

    /** null when the statement succeeded, otherwise the error message. */
    private fun Connection.failure(sql: String): String? =
        try {
            run(sql)
            null
        } catch (e: Exception) {
            e.message ?: "failed"
        }

    private fun Connection.foreignParents(table: String): Set<String> =
        createStatement().use { st ->
            st.executeQuery("PRAGMA foreign_key_list('$table')").use { rs ->
                val parents = mutableSetOf<String>()
                while (rs.next()) parents += rs.getString("table")
                parents
            }
        }

    /** Parent rows for one scope: one stimulus card ('st'), one stand-alone question ('q') and one image ('img'). */
    private fun seed(c: Connection, prefix: String) {
        val sha = "a".repeat(64)
        if (prefix == "type_cq") {
            c.run("INSERT INTO type_cq_subjects(subject_id,name,sort_order,created_at,updated_at) VALUES('s','বিষয়',0,1,1)")
            c.run("INSERT INTO type_cq_chapters(chapter_id,subject_id,name,sort_order,created_at,updated_at) VALUES('c','s','অধ্যায়',0,1,1)")
            c.run("INSERT INTO type_cq_topics(topic_id,chapter_id,name,sort_order,created_at,updated_at) VALUES('t','c','টপিক',0,1,1)")
            c.run("INSERT INTO type_cq_question_types(question_type_id,code,label,sort_order,is_active) VALUES('qt','QT','ধরন',0,1)")
            c.run("INSERT INTO type_cq_stimuli(stimulus_id,topic_id,stimulus_text,rating,reference_text,created_at,updated_at) VALUES('st','t','উদ্দীপক',NULL,'',1,1)")
            c.run("INSERT INTO type_cq_questions(question_id,fts_id,stimulus_id,topic_id,question_type_id,subquestion_label,marks,question_text,short_answer,rating,sort_order,created_at,updated_at) VALUES('q',1,NULL,'t','qt','ক',1,'প্রশ্ন','',NULL,1,1,1)")
        } else {
            c.run("INSERT INTO chapter_cq_subjects(subject_id,name,sort_order,created_at,updated_at) VALUES('s','বিষয়',0,1,1)")
            c.run("INSERT INTO chapter_cq_chapters(chapter_id,subject_id,name,sort_order,created_at,updated_at) VALUES('c','s','অধ্যায়',0,1,1)")
            c.run("INSERT INTO chapter_cq_stimuli(stimulus_id,chapter_id,stimulus_text,rating,reference_text,created_at,updated_at) VALUES('st','c','উদ্দীপক',NULL,'',1,1)")
            c.run("INSERT INTO chapter_cq_questions(question_id,fts_id,stimulus_id,chapter_id,subquestion_label,marks,question_text,short_answer,rating,sort_order,created_at,updated_at) VALUES('q',1,NULL,'c','ক',1,'প্রশ্ন','',NULL,1,1,1)")
        }
        c.run("INSERT INTO ${prefix}_images(image_id,relative_path,original_name,stored_name,mime_type,width,height,byte_size,sha256,processing_status,created_at,updated_at) VALUES('img','media/$prefix/img.jpg','a.jpg','img.jpg','image/jpeg',10,10,100,'$sha','READY',1,1)")
    }

    private fun stripChecks(source: String): String {
        var s = source
        val start = Regex("(,\\s*)?\\bCHECK\\s*\\(", RegexOption.IGNORE_CASE)
        while (true) {
            val m = start.find(s) ?: return s
            var j = m.range.last + 1
            var depth = 1
            while (depth > 0) {
                val ch = s[j]
                if (ch == '\'') {
                    j++
                    while (s[j] != '\'') j++
                } else if (ch == '(') {
                    depth++
                } else if (ch == ')') {
                    depth--
                }
                j++
            }
            s = s.removeRange(m.range.first, j)
        }
    }

    private fun splitSql(source: String): List<String> {
        val result = mutableListOf<String>()
        val buffer = StringBuilder()
        var inTrigger = false
        for (line in source.lines()) {
            val trimmed = line.trim()
            if (trimmed.isEmpty() || trimmed.startsWith("--")) continue
            if (buffer.isEmpty() && trimmed.startsWith("CREATE TRIGGER", ignoreCase = true)) inTrigger = true
            buffer.append(line).append('\n')
            if (inTrigger) {
                if (Regex("\\bEND\\s*;\\s*$", RegexOption.IGNORE_CASE).containsMatchIn(trimmed)) {
                    result += buffer.toString().trim().removeSuffix(";")
                    buffer.clear()
                    inTrigger = false
                }
            } else if (trimmed.endsWith(";")) {
                result += buffer.toString().trim().removeSuffix(";")
                buffer.clear()
            }
        }
        if (buffer.isNotBlank()) error("Unterminated SQL statement: $buffer")
        return result
    }
}
