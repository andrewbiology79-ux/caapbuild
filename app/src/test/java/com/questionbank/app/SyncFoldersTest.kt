package com.questionbank.app

import com.questionbank.app.domain.cqsync.SyncFolders
import com.questionbank.app.domain.cqsync.SyncNode
import java.io.File
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class SyncFoldersTest {
    @get:Rule val temp = TemporaryFolder()

    private val type = listOf(SyncNode("বিষয়", listOf(SyncNode("অধ্যায়", listOf(SyncNode("টপিক"))))))
    private val chapter = listOf(SyncNode("বিষয়", listOf(SyncNode("অধ্যায়"))))

    @Test fun createsOnceThenNothingIsPending() {
        val plan = SyncFolders.plan(type, chapter, temp.root)
        assertEquals(5, SyncFolders.pending(plan))
        assertEquals(5, SyncFolders.create(plan).created)
        assertTrue(File(temp.root, "Type Wise/বিষয়/অধ্যায়/টপিক/ক-খ").isDirectory)
        assertTrue(File(temp.root, "Chapter Wise/বিষয়/অধ্যায়/MCQ").isDirectory)
        assertEquals(0, SyncFolders.pending(plan))
        assertEquals(0, SyncFolders.create(plan).created)
    }
}
