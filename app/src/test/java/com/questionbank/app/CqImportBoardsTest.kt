package com.questionbank.app

import com.questionbank.app.data.local.SeedData
import com.questionbank.app.domain.cqimport.BoardDecision
import com.questionbank.app.domain.cqimport.BoardMatch
import com.questionbank.app.domain.cqimport.BoardResolution
import com.questionbank.app.domain.cqimport.CqImportBoards
import com.questionbank.app.domain.cqimport.CqImportDraftAdapter
import com.questionbank.app.domain.cqimport.CqImportParser
import com.questionbank.app.domain.cqimport.ImportBoardRef
import com.questionbank.app.domain.cqimport.ImportParseResult
import com.questionbank.app.domain.cqimport.ImportQuestion
import com.questionbank.app.domain.cqimport.ImportStimulus
import com.questionbank.app.domain.cqimport.ImportSub
import com.questionbank.app.domain.question.BoardItem
import com.questionbank.app.domain.question.BoardRules
import com.questionbank.app.domain.question.BoardTag
import com.questionbank.app.domain.question.CqLabel
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Step 4ক of the plan 2026-11-29 (part 13.2): board matching, the "new boards" list and the decisions. Pure JVM. */
class CqImportBoardsTest {
    private fun board(code: String, name: String, custom: Boolean = false, archived: Boolean = false) = BoardItem(code, name, custom, archived)

    private val builtin = SeedData.builtinBoards.map { board(it.code, it.name) }
    private val catalog = builtin + board("NDC", "নটর ডেম কলেজ", custom = true)

    private fun q(index: Int, stimulusBoards: List<String> = emptyList(), subBoards: List<String> = emptyList()): ImportQuestion {
        val st = if (stimulusBoards.isEmpty()) null else ImportStimulus("উদ্দীপক", null, stimulusBoards.map { ImportBoardRef(it, listOf(2022)) }, emptyList())
        val sub = ImportSub(CqLabel.GA, "প্রশ্ন", "", null, subBoards.map { ImportBoardRef(it, listOf(2022)) }, emptyList())
        return ImportQuestion(index, "q$index", st, listOf(sub), emptyList())
    }

    // ------------------------------------------------------------------ the match key

    @Test fun theKeyIgnoresCaseSpacesTheWordBoardAndALastBoAbbreviation() {
        val same = listOf("ঢাকা", "ঢাকা বোর্ড", "ঢাকা বো.", "  ঢাকা    বোর্ড ", "বোর্ড ঢাকা")
        assertEquals(1, same.map { BoardRules.boardMatchKey(it) }.toSet().size)
        assertEquals(BoardRules.boardMatchKey("DHA"), BoardRules.boardMatchKey("dha"))
        assertEquals("বোর্ড", BoardRules.boardMatchKey("বোর্ড")) // nothing else left: the text itself
    }

    // ------------------------------------------------------------------ matching

    @Test fun aWrittenBoardMatchesByCodeOrByNameInAnySpelling() {
        for (written in listOf("DHA", "dha", "ঢাকা", "ঢাকা বোর্ড", "ঢাকা বো.", " ঢাকা  বোর্ড ")) {
            assertEquals(written, BoardMatch.Found("DHA"), CqImportBoards.match(written, catalog))
        }
    }

    @Test fun everyBuiltInBoardStillMatchesItselfByCodeAndByName() {
        for (b in builtin) {
            assertEquals(BoardMatch.Found(b.code), CqImportBoards.match(b.code, builtin))
            assertEquals(BoardMatch.Found(b.code), CqImportBoards.match(b.displayName, builtin))
            assertEquals(BoardMatch.Found(b.code), CqImportBoards.match(b.displayName + " বোর্ড", builtin))
        }
    }

    @Test fun aBoardMadeBeforeTheNewRuleIsFoundByItsFullNameAndKeepsItsShortCode() {
        assertEquals(BoardMatch.Found("NDC"), CqImportBoards.match("নটর ডেম কলেজ", catalog))
        assertEquals(BoardMatch.Found("NDC"), CqImportBoards.match("NDC", catalog))
    }

    @Test fun anUnknownBoardIsNotFound() {
        assertEquals(BoardMatch.NotFound, CqImportBoards.match("হলিক্রস কলেজ", catalog))
        assertEquals(BoardMatch.NotFound, CqImportBoards.match("   ", catalog))
    }

    @Test fun twoBoardsThatFitAreAmbiguousAndAnActiveOneBeatsAnArchivedOne() {
        val two = builtin + board("কারিগরি বোর্ড", "কারিগরি বোর্ড", custom = true)
        val m = CqImportBoards.match("কারিগরি", two)
        assertTrue(m is BoardMatch.Ambiguous)
        assertEquals(setOf("TEC", "কারিগরি বোর্ড"), (m as BoardMatch.Ambiguous).codes.toSet())

        val archived = builtin + board("OLD", "ঢাকা", custom = true, archived = true)
        assertEquals(BoardMatch.Found("DHA"), CqImportBoards.match("ঢাকা", archived))
        val onlyArchived = listOf(board("OLD", "ঢাকা", custom = true, archived = true))
        // Findings 2026-11-29, issue 5: an archived board is never picked silently.
        assertEquals(BoardMatch.ArchivedOnly(listOf("OLD")), CqImportBoards.match("ঢাকা", onlyArchived))
    }

    // ------------------------------------------------------------------ the "new boards" list

    @Test fun theNewBoardListJoinsSpellingsAndCountsEachQuestionOnce() {
        val questions = listOf(
            q(1, stimulusBoards = listOf("হলিক্রস কলেজ", "DHA"), subBoards = listOf("হলিক্রস কলেজ")),
            q(2, subBoards = listOf("হলিক্রস  কলেজ বোর্ড", "ভিকারুননিসা নূন স্কুল")),
            q(3, stimulusBoards = listOf("ঢাকা")),
        )
        val list = CqImportBoards.newBoards(questions, catalog)
        assertEquals(listOf("হলিক্রস কলেজ", "ভিকারুননিসা নূন স্কুল"), list.map { it.name })
        assertEquals(listOf(2, 1), list.map { it.questionCount }) // question 1 writes it twice but counts once
        assertTrue(list.all { it.ambiguousCodes.isEmpty() })
    }

    @Test fun anAmbiguousBoardIsListedWithItsCandidates() {
        val two = builtin + board("কারিগরি বোর্ড", "কারিগরি বোর্ড", custom = true)
        val list = CqImportBoards.newBoards(listOf(q(1, stimulusBoards = listOf("কারিগরি"))), two)
        assertEquals(1, list.size)
        assertEquals(setOf("TEC", "কারিগরি বোর্ড"), list.single().ambiguousCodes.toSet())
    }

    @Test fun nothingIsListedWhenEveryBoardIsKnown() {
        assertTrue(CqImportBoards.newBoards(listOf(q(1, stimulusBoards = listOf("DHA", "নটর ডেম কলেজ"))), catalog).isEmpty())
    }

    @Test fun suggestionsOfferNearNamesButNotTheBoardsThatAlreadyMatch() {
        assertEquals(listOf("DHA"), CqImportBoards.suggestions("ঢাকা শহর", catalog).map { it.code })
        assertTrue(CqImportBoards.suggestions("ঢাকা", catalog).none { it.code == "DHA" })
        assertTrue(CqImportBoards.suggestions("", catalog).isEmpty())
        assertTrue(CqImportBoards.suggestions("কলেজ কলেজ কলেজ কলেজ কলেজ", catalog).size <= 3)
    }

    // ------------------------------------------------------------------ decisions

    @Test fun theResolverUsesAMatchFirstThenTheDecisionThenStaysUnresolved() {
        val key = BoardRules.boardMatchKey("হলিক্রস কলেজ")
        val resolve = CqImportBoards.resolver(catalog, mapOf(key to BoardDecision.MapTo("DHA"), BoardRules.boardMatchKey("ভুল") to BoardDecision.Drop))
        assertEquals(BoardResolution.Code("DHA"), resolve("ঢাকা বোর্ড")) // a match: no decision needed
        assertEquals(BoardResolution.Code("DHA"), resolve(" হলিক্রস  কলেজ ")) // "মেলান", any spelling of the same key
        assertEquals(BoardResolution.Dropped, resolve("ভুল"))
        assertEquals(BoardResolution.Unresolved, resolve("অন্য কলেজ"))
        // A decision never overrides a real match.
        val odd = CqImportBoards.resolver(catalog, mapOf(BoardRules.boardMatchKey("ঢাকা") to BoardDecision.Drop))
        assertEquals(BoardResolution.Code("DHA"), odd("ঢাকা"))
    }

    @Test fun aDecisionCanSettleAnAmbiguousBoard() {
        val two = builtin + board("কারিগরি বোর্ড", "কারিগরি বোর্ড", custom = true)
        val key = BoardRules.boardMatchKey("কারিগরি")
        assertEquals(BoardResolution.Unresolved, CqImportBoards.resolver(two, emptyMap())("কারিগরি"))
        assertEquals(BoardResolution.Code("TEC"), CqImportBoards.resolver(two, mapOf(key to BoardDecision.MapTo("TEC")))("কারিগরি"))
    }

    @Test fun droppingABoardLeavesItsTagOutAndDoesNotBlockTheQuestion() {
        val question = q(1, stimulusBoards = listOf("হলিক্রস কলেজ", "DHA"))
        val key = BoardRules.boardMatchKey("হলিক্রস কলেজ")

        val waiting = CqImportDraftAdapter.toDraftWith(question, CqImportBoards.resolver(catalog, emptyMap()))
        assertEquals(listOf("হলিক্রস কলেজ"), waiting.unresolvedBoards)
        assertFalse(waiting.canAdd)

        val dropped = CqImportDraftAdapter.toDraftWith(question, CqImportBoards.resolver(catalog, mapOf(key to BoardDecision.Drop)))
        assertEquals(listOf(BoardTag("DHA", 2022)), dropped.draft.stimulusBoards)
        assertTrue(dropped.unresolvedBoards.isEmpty())
        assertTrue(dropped.canAdd)

        val mapped = CqImportDraftAdapter.toDraftWith(question, CqImportBoards.resolver(catalog, mapOf(key to BoardDecision.MapTo("RAJ"))))
        assertEquals(listOf(BoardTag("RAJ", 2022), BoardTag("DHA", 2022)), mapped.draft.stimulusBoards)
        assertTrue(mapped.canAdd)
    }

    @Test fun aBoardAddedUnderItsOwnNameMatchesWithoutAnyDecision() {
        // "যোগ করুন" creates the board with code = name; after that the same written name simply matches.
        val code = BoardRules.customBoardCode("হলিক্রস কলেজ")!!
        val after = catalog + board(code, "হলিক্রস কলেজ", custom = true)
        assertEquals(BoardMatch.Found("হলিক্রস কলেজ"), CqImportBoards.match("হলিক্রস কলেজ", after))
        assertTrue(CqImportBoards.newBoards(listOf(q(1, stimulusBoards = listOf("হলিক্রস কলেজ"))), after).isEmpty())
    }

    // ------------------------------------------------------------------ the shipped AI sample

    @Test fun theAiSampleSecondQuestionNeedsTheNewBoardPanelUntilTheBoardExists() {
        val text = javaClass.classLoader!!.getResourceAsStream("AI_Instruction_Sample.json")!!.readBytes().toString(Charsets.UTF_8)
        val doc = (CqImportParser.parse(text) as ImportParseResult.Success).document

        val withoutIt = CqImportBoards.newBoards(doc.questions, builtin)
        assertEquals(listOf("নটর ডেম কলেজ"), withoutIt.map { it.name })
        assertEquals(listOf(1), withoutIt.map { it.questionCount })

        // With the old short-code board in the catalog the name is matched: no new board, the chip keeps its short code NDC.
        assertTrue(CqImportBoards.newBoards(doc.questions, catalog).isEmpty())
        val draft = CqImportDraftAdapter.toDraftWith(doc.questions[1], CqImportBoards.resolver(catalog, emptyMap()))
        assertEquals(listOf(BoardTag("NDC", 2022)), draft.draft.stimulusBoards)
        assertTrue(draft.canAdd)
        assertNull(CqImportBoards.writtenBoards(doc.questions[1]).firstOrNull { it.isBlank() })
    }

    // --- Findings 2026-11-29, issue 5: archived boards ---
    @Test fun onlyArchivedMatchIsNotAutoFoundAndIsListedAsANewBoardWithItsCandidate() {
        val cat = builtin + board("OLD", "পুরোনো কলেজ", custom = true, archived = true)
        assertEquals(BoardMatch.ArchivedOnly(listOf("OLD")), CqImportBoards.match("পুরোনো কলেজ", cat))
        val list = CqImportBoards.newBoards(listOf(q(1, stimulusBoards = listOf("পুরোনো কলেজ"))), cat)
        assertEquals(listOf("OLD"), list.single().archivedCodes)
        assertTrue(list.single().ambiguousCodes.isEmpty())
    }

    @Test fun anArchivedOnlyBoardStaysUnresolvedUntilThePersonDecides() {
        val cat = builtin + board("OLD", "পুরোনো কলেজ", custom = true, archived = true)
        assertEquals(BoardResolution.Unresolved, CqImportBoards.resolver(cat, emptyMap())("পুরোনো কলেজ"))
        val key = com.questionbank.app.domain.question.BoardRules.boardMatchKey("পুরোনো কলেজ")
        assertEquals(BoardResolution.Code("OLD"), CqImportBoards.resolver(cat, mapOf(key to BoardDecision.MapTo("OLD")))("পুরোনো কলেজ"))
    }

    @Test fun anActiveBoardBeatsAnArchivedOneAndSuggestionsSkipArchived() {
        val cat = builtin + board("OLD", "ঢাকা শহর কলেজ", custom = true, archived = true)
        assertEquals(BoardMatch.Found("DHA"), CqImportBoards.match("ঢাকা", builtin + board("OLD", "ঢাকা", custom = true, archived = true)))
        assertTrue(CqImportBoards.suggestions("ঢাকা শহর", cat).none { it.code == "OLD" })
    }

    // ------------------------------------------------------------------ "যোগ করুন" with picked years (Board_Management_Plan, ধাপ গ)

    @Test fun theYearsPickedForAnAddedBoardReplaceTheFilesYearsOnlyForThatBoard() {
        val question = q(1, stimulusBoards = listOf("হলিক্রস কলেজ", "DHA"))
        val key = BoardRules.boardMatchKey("হলিক্রস কলেজ")
        val added = mapOf(key to BoardDecision.Added("HCC", listOf(2023, 2024)))
        val after = catalog + board("HCC", "হলিক্রস কলেজ", custom = true)

        val draft = CqImportDraftAdapter.toDraftWith(question, CqImportBoards.resolver(after, added))

        assertEquals(listOf(BoardTag("HCC", 2023), BoardTag("HCC", 2024), BoardTag("DHA", 2022)), draft.draft.stimulusBoards)
    }

    @Test fun anAddedBoardThatIsNotInTheCatalogStaysUnresolved() {
        val key = BoardRules.boardMatchKey("হলিক্রস কলেজ")
        val resolve = CqImportBoards.resolver(catalog, mapOf(key to BoardDecision.Added("HCC", listOf(2024))))
        assertEquals(BoardResolution.Unresolved, resolve("হলিক্রস কলেজ"))
    }

    @Test fun aNewBoardRowCarriesTheYearsTheFileWrites() {
        val rows = CqImportBoards.newBoards(listOf(q(1, stimulusBoards = listOf("হলিক্রস কলেজ"))), catalog)
        assertEquals(listOf(2022), rows.single().years)
    }

    @Test fun aBoardAddedFromThePageKeepsItsRow() {
        val after = catalog + board("HCC", "হলিক্রস কলেজ", custom = true)
        val questions = listOf(q(1, stimulusBoards = listOf("হলিক্রস কলেজ", "DHA")))
        val key = BoardRules.boardMatchKey("হলিক্রস কলেজ")
        val rows = CqImportBoards.newBoards(questions, after, mapOf(key to BoardDecision.Added("HCC", listOf(2024))))
        assertEquals(listOf(key), rows.map { it.key })
        assertTrue(CqImportBoards.newBoards(questions, after).isEmpty())
    }
}
