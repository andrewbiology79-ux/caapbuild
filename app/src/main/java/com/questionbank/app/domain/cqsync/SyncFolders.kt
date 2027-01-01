package com.questionbank.app.domain.cqsync

import com.questionbank.app.domain.cqimport.MultiImportNames
import com.questionbank.app.domain.cqimport.MultiTopic
import java.io.File

/** A subject, chapter or topic by name; [children] are in the order of the app's list. */
data class SyncNode(val name: String, val children: List<SyncNode> = emptyList())

data class SyncCreateResult(val created: Int, val failed: List<String>)

/** Folders of "ফোল্ডার থেকে সিঙ্ক". It only makes folders; nothing is ever deleted, renamed or overwritten. */
object SyncFolders {
    const val DEFAULT_PATH = "/storage/emulated/0/Download/00. QB Collection SQL/ফোল্ডার থেকে সিঙ্ক করো"
    val KINDS = listOf("CQ", "MCQ", "ক-খ")

    /**
     * One entry per folder of the app's tree (Type Wise: subject/chapter/topic; Chapter Wise: subject/chapter).
     * The entry of a last level (topic, or chapter in Chapter Wise) also holds its three [KINDS] folders.
     */
    fun plan(type: List<SyncNode>, chapter: List<SyncNode>, base: File): List<List<File>> {
        val out = ArrayList<List<File>>()
        fun walk(parent: File, nodes: List<SyncNode>, depth: Int, last: Int) {
            val names = MultiImportNames.folderNames(nodes.map { MultiTopic("", it.name) })
            nodes.zip(names).forEach { (node, name) ->
                val folder = File(parent, name)
                out += if (depth == last) listOf(folder) + KINDS.map { File(folder, it) } else listOf(folder)
                if (depth < last) walk(folder, node.children, depth + 1, last)
            }
        }
        walk(File(base, "Type Wise"), type, 1, 3)
        walk(File(base, "Chapter Wise"), chapter, 1, 2)
        return out
    }

    /** How many entries of [plan] still miss a folder (the number on the button). */
    fun pending(plan: List<List<File>>): Int = plan.count { entry -> entry.any { !it.isDirectory } }

    fun create(plan: List<List<File>>): SyncCreateResult {
        var created = 0
        val failed = ArrayList<String>()
        for (entry in plan) {
            if (entry.all { it.isDirectory }) continue
            val ok = entry.all { folder ->
                folder.isDirectory || try { folder.mkdirs() } catch (_: SecurityException) { false }
            }
            if (ok) created++ else failed += entry.first().path
        }
        return SyncCreateResult(created, failed)
    }
}
