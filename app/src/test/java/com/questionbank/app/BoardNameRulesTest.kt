package com.questionbank.app

import com.questionbank.app.data.local.SeedData
import com.questionbank.app.domain.question.BoardRules
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Plan 2026-11-29 part 13.2: a board made from now on has its name as its code. The older short-code rule must stay as it was. */
class BoardNameRulesTest {
    @Test fun theNameOfANewBoardIsItsCodeAndTheCaseIsKept() {
        assertEquals("নটর ডেম কলেজ", BoardRules.customBoardName("  নটর    ডেম  কলেজ "))
        assertEquals("নটর ডেম কলেজ", BoardRules.customBoardCode("নটর ডেম কলেজ"))
        assertEquals("Notre Dame College", BoardRules.customBoardCode("Notre Dame College"))
    }

    @Test fun lettersDigitsSpacesAndFewSignsAreAllowedInBothScripts() {
        assertEquals("ঢাকা ক্যান্টনমেন্ট কলেজ (২০২২)", BoardRules.customBoardName("ঢাকা ক্যান্টনমেন্ট কলেজ (২০২২)"))
        assertEquals("St. Joseph-School_1", BoardRules.customBoardName("St. Joseph-School_1"))
        assertEquals("র\u200Dযাব", BoardRules.customBoardName("র\u200Dযাব")) // zero-width joiner inside a Bengali word
        assertEquals("সরকারি হোসেন শহীদ সোহরাওয়ার্দী কলেজ, মাগুরা", BoardRules.customBoardName("সরকারি হোসেন শহীদ সোহরাওয়ার্দী কলেজ, মাগুরা")) // comma: college, place
    }

    @Test fun anyCharacterAndAnyLengthAreAccepted() {
        listOf("ঢাকা/১", "ঢাকা;১", "ঢাকা 😀", "ক".repeat(500)).forEach {
            assertEquals(it, BoardRules.customBoardName(it))
            assertEquals(it, BoardRules.customBoardCode(it))
        }
    }

    @Test fun anEmptyCodeOrNameIsRefused() {
        listOf("", "   ").forEach {
            assertNull(BoardRules.cleanCode(it))
            assertNull(BoardRules.cleanName(it))
            assertNull(BoardRules.customBoardName(it))
        }
    }

    @Test fun theCodeMayBeBengaliOrLongAndMayEqualTheName() {
        assertEquals("ঢাকা", BoardRules.cleanCode(" ঢাকা "))
        assertEquals("a".repeat(200), BoardRules.cleanCode("a".repeat(200)))
        assertEquals(BoardRules.cleanName("নটর ডেম কলেজ"), BoardRules.cleanCode("নটর ডেম কলেজ"))
        assertTrue(SeedData.builtinBoards.all { BoardRules.cleanCode(it.code) == it.code })
        assertEquals(11, SeedData.builtinBoards.size)
    }

    @Test fun theBuiltInBoardsHaveDistinctMatchKeys() {
        val keys = SeedData.builtinBoards.flatMap { listOf(BoardRules.boardMatchKey(it.code), BoardRules.boardMatchKey(it.name)) }
        assertEquals(keys.size, keys.toSet().size)
    }
}
