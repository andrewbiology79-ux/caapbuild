package com.questionbank.app.data.backup

import androidx.sqlite.SQLiteConnection
import androidx.sqlite.driver.bundled.BundledSQLiteDriver
import java.io.File

/**
 * Looks inside a database FILE without Room: header, PRAGMA integrity_check, PRAGMA foreign_key_check, Room identity hash,
 * and the row counts (MCQ-aware from schema v6 and Saved-MCQ-aware from schema v8; absent saved table in legacy backups counts as zero). A backup is trusted only after this passes. Always run on a COPY (opening a file can create -wal/-shm
 * files next to it; they are removed again).
 */
object BackupInspector {
    private const val SQLITE_MAGIC = "SQLite format 3\u0000"

    /** [expectedHash]: when given, the file's Room identity hash must equal it (same schema as the running app). */
    fun inspect(file: File, expectedHash: String? = null): InspectResult {
        if (!file.isFile || file.length() < 512) return InspectResult.bad("ফাইলটি খালি বা খুব ছোট; এটি ব্যাকআপ ফাইল নয়।")
        val head = ByteArray(16)
        val read = try {
            file.inputStream().use { it.read(head) }
        } catch (e: Exception) {
            return InspectResult.bad("ফাইল পড়া যায়নি।")
        }
        if (read != 16 || String(head, Charsets.ISO_8859_1) != SQLITE_MAGIC) {
            return InspectResult.bad("এটি SQLite ডাটাবেস ফাইল নয়।")
        }
        var connection: SQLiteConnection? = null
        try {
            connection = BundledSQLiteDriver().open(file.absolutePath)
            val integrity = connection.firstText("PRAGMA integrity_check")
            if (integrity != "ok") return InspectResult.bad("ডাটাবেসের অখণ্ডতা পরীক্ষায় ত্রুটি পাওয়া গেছে।")
            if (connection.rowCount("PRAGMA foreign_key_check") > 0) {
                return InspectResult.bad("ডাটাবেসের সম্পর্ক (foreign key) পরীক্ষায় ত্রুটি পাওয়া গেছে।")
            }
            val hash = connection.firstText("SELECT identity_hash FROM room_master_table WHERE id = 42")
                ?: return InspectResult.bad("এটি Mcq & Qb-এর ডাটাবেস নয়।")
            if (expectedHash != null && hash != expectedHash) {
                // Review fix (Finding 8): say WHICH schema the file has and what to do (an old v1 backup cannot be restored into the v2 app).
                val backupSchema = connection.firstLong("PRAGMA user_version")
                return InspectResult.bad(
                    "ব্যাকআপটি ডাটাবেস কাঠামো সংস্করণ $backupSchema-এর; এই অ্যাপের কাঠামোর সঙ্গে মেলে না, তাই রিস্টোর করা যাবে না। " +
                        "অ্যাপ আপডেট করার পর নতুন ব্যাকআপ তৈরি করে রাখুন।",
                )
            }
            val databaseVersion = connection.firstLong("PRAGMA user_version").toInt()
            if (databaseVersion <= 0) return InspectResult.bad("ডাটাবেসের সংস্করণ নম্বর পাওয়া যায়নি।")
            // Schema v6 introduced both MCQ tables. A current-version file with either table missing
            // would pass integrity_check but fail Room's schema validation when the app opens it.
            if (databaseVersion >= 6 && (!connection.hasTable("mcq_questions") || !connection.hasTable("mcq_attempts"))) {
                return InspectResult.bad("ডাটাবেসে MCQ প্রশ্ন বা Attempt History টেবিল নেই; এই ব্যাকআপ রিস্টোর করা যাবে না।")
            }
            if (databaseVersion >= 8 && !connection.hasTable("saved_questions")) {
                return InspectResult.bad("ডাটাবেসে Saved Questions টেবিল নেই; এই ব্যাকআপ রিস্টোর করা যাবে না।")
            }
            val counts = DbCounts(
                subjects = connection.firstLong("SELECT COUNT(*) FROM type_cq_subjects"),
                chapters = connection.firstLong("SELECT COUNT(*) FROM type_cq_chapters"),
                topics = connection.firstLong("SELECT COUNT(*) FROM type_cq_topics"),
                stimuli = connection.firstLong("SELECT COUNT(*) FROM type_cq_stimuli"),
                questions = connection.firstLong("SELECT COUNT(*) FROM type_cq_questions"),
                chapterSubjects = connection.firstLong("SELECT COUNT(*) FROM chapter_cq_subjects"),
                chapterChapters = connection.firstLong("SELECT COUNT(*) FROM chapter_cq_chapters"),
                chapterStimuli = connection.firstLong("SELECT COUNT(*) FROM chapter_cq_stimuli"),
                chapterQuestions = connection.firstLong("SELECT COUNT(*) FROM chapter_cq_questions"),
                mcqQuestions = if (connection.hasTable("mcq_questions")) {
                    connection.firstLong("SELECT COUNT(*) FROM mcq_questions WHERE is_archived = 0")
                } else 0L,
            )
            return InspectResult(true, null, hash, counts, databaseVersion)
        } catch (e: Exception) {
            return InspectResult.bad("ফাইলটি খোলা বা পরীক্ষা করা যায়নি।")
        } finally {
            try {
                connection?.close()
            } catch (_: Exception) {
            }
            deleteSidecars(file)
        }
    }

    fun deleteSidecars(file: File) {
        File(file.path + "-wal").delete()
        File(file.path + "-shm").delete()
        File(file.path + "-journal").delete()
    }

    private fun SQLiteConnection.hasTable(table: String): Boolean {
        val st = prepare("SELECT 1 FROM sqlite_master WHERE type='table' AND name=? LIMIT 1")
        try {
            st.bindText(1, table)
            return st.step()
        } finally {
            st.close()
        }
    }

    private fun SQLiteConnection.firstText(sql: String): String? {
        val st = prepare(sql)
        try {
            return if (st.step() && !st.isNull(0)) st.getText(0) else null
        } finally {
            st.close()
        }
    }

    private fun SQLiteConnection.firstLong(sql: String): Long {
        val st = prepare(sql)
        try {
            return if (st.step()) st.getLong(0) else 0L
        } finally {
            st.close()
        }
    }

    private fun SQLiteConnection.rowCount(sql: String): Int {
        val st = prepare(sql)
        try {
            var n = 0
            while (st.step()) n++
            return n
        } finally {
            st.close()
        }
    }
}
