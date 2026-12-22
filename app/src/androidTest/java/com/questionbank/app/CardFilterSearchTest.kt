package com.questionbank.app

import android.content.Context
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.repository.CardFilterRepositoryImpl
import com.questionbank.app.domain.search.CardFilter
import com.questionbank.app.domain.search.FilterRef
import com.questionbank.app.domain.search.FilterScope
import com.questionbank.app.domain.search.FilterSort
import com.questionbank.app.domain.search.Presence
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith

/** Filter_Tab_Plan F1: every filter of the card query, alone and together, in both scopes. */
@RunWith(AndroidJUnit4::class)
class CardFilterSearchTest {
    private val dbName = "card_filter_test.db"
    private lateinit var db: QuestionBankDatabase

    @Before
    fun setUp() {
        db = TestDb.open(ApplicationProvider.getApplicationContext<Context>(), dbName)
        seedConceptCards(db) // per scope: card s-st (one ক question) and card q-q
        runBlocking {
            db.useWriterConnection { c ->
                c.exec(
                    "INSERT OR IGNORE INTO board_catalog(board_id, code, display_name, board_kind, sort_order, created_at, updated_at) " +
                        "VALUES('bx','BX','বোর্ড','CUSTOM',99,1,1)"
                )
                for (p in listOf("type_cq", "chapter_cq")) {
                    c.exec("UPDATE ${p}_questions SET short_answer = '১০০% #সূত্র_ক' WHERE question_id = 'q'")
                    c.exec("UPDATE ${p}_questions SET marks = 3, rating = 5 WHERE question_id = 'q'")
                    c.exec("INSERT INTO ${p}_stimulus_boards(id, stimulus_id, board_code, year, sort_order) VALUES('b1','st','BX',2024,0)")
                    c.exec(
                        "INSERT INTO ${p}_question_categories(category_id, name, created_at, updated_at) VALUES('k','ক্যাটাগরি',1,1)"
                    )
                    c.exec("INSERT INTO ${p}_stimulus_category_links(stimulus_id, category_id, assigned_at) VALUES('st','k',1)")
                }
                c.exec("INSERT INTO paper_categories(paper_category_id, name, created_at, updated_at) VALUES('pc','পরীক্ষা',1,1)")
                c.exec("INSERT INTO papers(paper_id, paper_category_id, title, created_at, updated_at) VALUES('p','pc','প্রশ্নপত্র',1,1)")
                c.exec(
                    "INSERT INTO paper_question_items(item_id, paper_id, type_cq_question_id, snapshot_json, created_at) " +
                        "VALUES('i','p','q','{}',1)"
                )
            }
        }
    }

    @After
    fun tearDown() {
        db.close()
        ApplicationProvider.getApplicationContext<Context>().deleteDatabase(dbName)
    }

    private fun keys(filter: CardFilter): List<String> = runBlocking {
        val page = CardFilterRepositoryImpl(db).search(filter)
        assertEquals(page.cards.size, page.total)
        page.cards.map { "${it.scope.name.first()}:${it.groupKey}" }
    }

    private val all = listOf("T:s-st", "T:q-q", "C:s-st", "C:q-q")
    private val stimulusCards = listOf("T:s-st", "C:s-st")
    private val singles = listOf("T:q-q", "C:q-q")

    @Test
    fun eachFilterInBothScopes() {
        assertEquals(all, keys(CardFilter()))
        assertEquals(all.take(2), keys(CardFilter(source = FilterScope.TYPE_CQ)))
        assertEquals(all.take(2), keys(CardFilter(subjects = setOf(FilterRef(FilterScope.TYPE_CQ, "s")))))
        assertEquals(all.takeLast(2), keys(CardFilter(chapters = setOf(FilterRef(FilterScope.CHAPTER_CQ, "c")))))
        assertEquals(all.take(2), keys(CardFilter(topicIds = setOf("t"))))
        assertEquals(all, keys(CardFilter(labels = setOf("ক"))))
        assertEquals(singles, keys(CardFilter(marks = setOf(3))))
        assertEquals(singles, keys(CardFilter(ratings = setOf(5))))
        assertEquals(stimulusCards, keys(CardFilter(boardCodes = setOf("BX"), years = setOf(2024))))
        assertEquals(emptyList<String>(), keys(CardFilter(boardCodes = setOf("BX"), years = setOf(2023))))
        assertEquals(singles, keys(CardFilter(onBoard = Presence.NO)))
        assertEquals(stimulusCards, keys(CardFilter(stimulus = Presence.YES)))
        assertEquals(singles, keys(CardFilter(solution = Presence.YES)))
        assertEquals(stimulusCards, keys(CardFilter(solution = Presence.NO)))
        assertEquals(listOf("T:s-st"), keys(CardFilter(categories = setOf(FilterRef(FilterScope.TYPE_CQ, "k")))))
        assertEquals(listOf("T:q-q"), keys(CardFilter(paperCategoryIds = setOf("pc"))))
    }

    @Test
    fun textTreatsPercentUnderscoreAndHashAsPlainText() {
        assertEquals(singles, keys(CardFilter(query = "১০০%")))
        assertEquals(singles, keys(CardFilter(query = "#সূত্র_ক")))
        assertEquals(emptyList<String>(), keys(CardFilter(query = "#সূত্রxক")))
        assertEquals(stimulusCards, keys(CardFilter(query = "উদ্দীপক")))
    }

    @Test
    fun filtersCombineAndSortAndPage() {
        assertEquals(listOf("T:q-q"), keys(CardFilter(source = FilterScope.TYPE_CQ, marks = setOf(3), ratings = setOf(5))))
        assertEquals(emptyList<String>(), keys(CardFilter(marks = setOf(3), stimulus = Presence.YES)))
        assertEquals(singles + stimulusCards, keys(CardFilter(sort = FilterSort.MARKS_DESC)))
        val second = runBlocking { CardFilterRepositoryImpl(db).search(CardFilter(), offset = 3, limit = 3) }
        assertEquals(4, second.total)
        assertEquals(listOf("q-q"), second.cards.map { it.groupKey })
    }
}
