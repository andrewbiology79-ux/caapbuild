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

    @Test fun otherCharactersEmptyAndTooLongNamesAreRefused() {
        assertNull(BoardRules.customBoardName("ঢাকা/১"))
        assertNull(BoardRules.customBoardName("ঢাকা;১"))
        assertNull(BoardRules.customBoardName("ঢাকা 😀"))
        assertNull(BoardRules.customBoardName("   "))
        assertNull(BoardRules.customBoardName(""))
        assertNull(BoardRules.customBoardName("ক".repeat(BoardRules.MAX_NAME_LENGTH + 1)))
        assertEquals("ক".repeat(BoardRules.MAX_NAME_LENGTH), BoardRules.customBoardName("ক".repeat(BoardRules.MAX_NAME_LENGTH)))
    }

    @Test fun theOlderShortCodeRuleIsUnchangedAndTheBuiltInCodesStillPassIt() {
        assertEquals("DHA", BoardRules.cleanCode(" dha "))
        assertNull(BoardRules.cleanCode("ঢাকা"))
        assertNull(BoardRules.cleanCode(""))
        assertTrue(SeedData.builtinBoards.all { BoardRules.cleanCode(it.code) == it.code })
        assertEquals(11, SeedData.builtinBoards.size)
    }

    @Test fun theBuiltInBoardsHaveDistinctMatchKeys() {
        val keys = SeedData.builtinBoards.flatMap { listOf(BoardRules.boardMatchKey(it.code), BoardRules.boardMatchKey(it.name)) }
        assertEquals(keys.size, keys.toSet().size)
    }
}
