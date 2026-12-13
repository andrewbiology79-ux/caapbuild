package com.questionbank.app

import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.domain.editor.EditorSessionDraftCodec
import com.questionbank.app.domain.editor.TypeCqDraftAdapter
import com.questionbank.app.domain.question.DraftText
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import org.junit.runner.RunWith

/**
 * T8-1 (plan v3.45, step P5). The draft codec uses org.json, which is only real on the device/emulator (the JVM unit-test classpath
 * has the Android stub), so this test lives in androidTest. An old, wrong or broken draft must be dropped safely (decode = null)
 * and never crash the editor.
 */
@RunWith(AndroidJUnit4::class)
class ChapterCqDraftCodecSafetyTest {
    @Test fun oldOrBrokenDraftJsonDecodesToNullAndNeverThrows() {
        val broken = listOf(
            "",
            "   ",
            "not json at all",
            "{",
            "[]",
            "{}",
            // old snapshot format: no schemaVersion
            """{"scope":"CHAPTER_CQ","ownerId":"new:chapter-7"}""",
            // old schema number
            """{"schemaVersion":1,"scope":"CHAPTER_CQ","ownerId":"new:chapter-7"}""",
            // unknown scope name
            """{"schemaVersion":2,"scope":"NOT_A_SCOPE","ownerId":"new:chapter-7"}""",
            // no owner
            """{"schemaVersion":2,"scope":"CHAPTER_CQ"}""",
            // blank owner: the draft's own require() must not escape as a crash
            """{"schemaVersion":2,"scope":"CHAPTER_CQ","ownerId":""}""",
            // a block without a blockId
            """{"schemaVersion":2,"scope":"CHAPTER_CQ","ownerId":"new:chapter-7","questionBlocks":[{"label":"ক"}]}""",
            // duplicate block ids: the draft's own require() must not escape as a crash
            """{"schemaVersion":2,"scope":"CHAPTER_CQ","ownerId":"new:chapter-7","questionBlocks":[{"blockId":"a"},{"blockId":"a"}]}""",
        )
        broken.forEach { raw -> assertNull("must decode to null: $raw", EditorSessionDraftCodec.decode(raw)) }
    }

    @Test fun aQuestionBlocksFieldOfTheWrongTypeNeverThrows() {
        // Not required to be null: the codec may read it as "no blocks". It must simply not crash.
        EditorSessionDraftCodec.decode("""{"schemaVersion":2,"scope":"CHAPTER_CQ","ownerId":"new:chapter-7","questionBlocks":"x"}""")
    }

    @Test fun chapterDraftRoundTripsThroughTheCodecWithItsScopeAndOwner() {
        val draft = TypeCqDraftAdapter.fromLegacy(
            ownerId = "new:chapter-7",
            draft = DraftText(texts = listOf("ক প্রশ্ন", "", "", "")),
            scope = CqScopeSpec.CHAPTER.editorScope,
            parentId = "chapter-7",
            hierarchyIds = listOf("subject-2", "chapter-7"),
        )
        val back = EditorSessionDraftCodec.decode(EditorSessionDraftCodec.encode(draft))
        assertNotNull(back)
        assertEquals(CqScopeSpec.CHAPTER.editorScope, back!!.scope)
        assertEquals("new:chapter-7", back.ownerId)
        assertEquals("chapter-7", back.parentId)
        assertEquals(listOf("subject-2", "chapter-7"), back.hierarchyIds)
    }
}
