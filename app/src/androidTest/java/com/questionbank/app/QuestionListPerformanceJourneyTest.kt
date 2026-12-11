package com.questionbank.app

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Color
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onNodeWithTag
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.room.Transactor
import androidx.room.useWriterConnection
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.ui.question.QuestionListScreen
import com.questionbank.app.ui.question.QuestionListViewModel
import com.questionbank.app.ui.theme.QuestionBankTheme
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.security.MessageDigest

/** End-to-end Compose list journey against the real Room schema: list open, 45 cards, formula/image and load-more. */
@RunWith(AndroidJUnit4::class)
class QuestionListPerformanceJourneyTest {
    @get:Rule val composeRule = createComposeRule()
    private val dbName = "question_list_perf_journey.db"
    private lateinit var context: Context
    private lateinit var db: QuestionBankDatabase
    private lateinit var pipeline: ImagePipeline

    @Before fun setUp() = runBlocking<Unit> {
        context = ApplicationProvider.getApplicationContext()
        db = TestDb.open(context, dbName)
        val imageFile = File(context.filesDir, "media/type_cq/perf-journey.png").apply { parentFile?.mkdirs() }
        Bitmap.createBitmap(48, 24, Bitmap.Config.ARGB_8888).also { bitmap ->
            bitmap.eraseColor(Color.BLUE)
            imageFile.outputStream().use { bitmap.compress(Bitmap.CompressFormat.PNG, 100, it) }
            bitmap.recycle()
        }
        val hash = MessageDigest.getInstance("SHA-256").digest(imageFile.readBytes()).joinToString("") { "%02x".format(it) }
        db.useWriterConnection { tx ->
            tx.withTransaction(Transactor.SQLiteTransactionType.IMMEDIATE) {
                tx.seedHierarchy(topics = 1)
                exec("INSERT INTO type_cq_stimuli(stimulus_id, topic_id, stimulus_text, rating, reference_text, created_at, updated_at) VALUES('st1','t1','উদ্দীপক: \$x^2\$',3,'',1,1)")
                exec("INSERT INTO type_cq_images(image_id, relative_path, original_name, stored_name, mime_type, width, height, byte_size, sha256, processing_status, created_at, updated_at) VALUES('img1','media/type_cq/perf-journey.png','perf-journey.png','perf-journey.png','image/png',48,24,?,?, 'READY',1,1)", imageFile.length(), hash)
                exec("INSERT INTO type_cq_stimulus_images(stimulus_id,image_id,position,placement) VALUES('st1','img1',0,'TOP')")
                for (i in 1..45) {
                    val stimulus = if (i == 1) "st1" else null
                    exec(
                        "INSERT INTO type_cq_questions(question_id,fts_id,stimulus_id,topic_id,question_type_id,subquestion_label,marks,question_text,short_answer,rating,sort_order,created_at,updated_at) VALUES(?,?,?,?, 'qt1','ক',1,?,?,NULL,?,1,1)",
                        "q$i", i, stimulus, "t1", "PerfJourneyQuestion_${i.toString().padStart(3, '0')}_Unique" + if (i == 1) " \$\\frac{a}{b}\$" else "", "Answer $i", i,
                    )
                    if (i % 2 == 0) {
                        exec("INSERT INTO type_cq_solution_parts(part_id,question_id,position,part_type,text_content,image_id,created_at) VALUES(?, ?, 0, 'TEXT', ?, NULL, 1)", "sol$i", "q$i", "Solution $i")
                    }
                }
            }
        }
        pipeline = ImagePipeline(context, db.mediaDataDao(), db.sharedDataDao())
        pipeline.runStartupRecovery()
    }

    @After fun tearDown() {
        if (::db.isInitialized) db.close()
        if (::context.isInitialized) {
            context.deleteDatabase(dbName)
            File(context.filesDir, "media/type_cq/perf-journey.png").delete()
        }
    }

    @Test fun opensScrollsAndLoadsTheNextQuestionPage() {
        // Block body (not "= runBlocking"): JUnit4 requires a void test method; an expression body would return a Compose node.
        runBlocking { runJourney() }
    }

    private suspend fun runJourney() {
        val repository = TypeCqQuestionRepositoryImpl(db.typeCqQuestionDao(), ftsMatch = { topic, match -> db.typeCqFtsMatch(topic, match) })
        val hierarchy = TypeCqHierarchyRepositoryImpl(db.typeCqSubjectDao(), db.typeCqChapterDao(), db.typeCqTopicDao())
        val viewModel = QuestionListViewModel("t1", repository, com.questionbank.app.domain.cq.TypeCqHierarchySource(hierarchy, "t1").observeCrumbs())
        composeRule.setContent {
            QuestionBankTheme(darkTheme = false, textSize = 16) {
                QuestionListScreen(
                    viewModel = viewModel,
                    savedCount = 0,
                    onSavedShown = {},
                    edited = false,
                    onEditedShown = {},
                    onAdd = {},
                    onEdit = {},
                    onDelete = {},
                    onCopy = {},
                    imagePipeline = pipeline,
                    onBack = {},
                    onCrumbClick = {},
                )
            }
        }
        composeRule.waitUntil(20_000) {
            runCatching { composeRule.onNodeWithText("PerfJourneyQuestion_001_Unique", substring = true).assertExists(); true }.getOrDefault(false)
        }
        // Two formulas are on screen (stimulus x^2 and the question fraction), so count all matching nodes: onNode... would throw for 2.
        // The inline fraction must reach the cached bitmap Image composable, not stay as an empty placeholder.
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithContentDescription("গাণিতিক সূত্র", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        // The card image must finish decoding and reach the actual Image composable.
        composeRule.waitUntil(20_000) {
            composeRule.onAllNodesWithContentDescription("উদ্দীপকের ছবি", useUnmergedTree = true).fetchSemanticsNodes().isNotEmpty()
        }
        // Lazy items outside the viewport are not composed, so scroll the list itself to the wanted node.
        val list = composeRule.onNodeWithTag("question_list")
        list.performScrollToNode(hasText("আরও ৫ টি দেখুন"))
        composeRule.onNodeWithText("আরও ৫ টি দেখুন").performClick()
        // Exercise both directions after all 45 questions are present, not just the initial 40-card page.
        list.performScrollToNode(hasText("PerfJourneyQuestion_045_Unique", substring = true))
        composeRule.onNodeWithText("PerfJourneyQuestion_045_Unique", substring = true).assertExists()
        list.performScrollToNode(hasText("PerfJourneyQuestion_001_Unique", substring = true))
        composeRule.onNodeWithText("PerfJourneyQuestion_001_Unique", substring = true).assertExists()
        list.performScrollToNode(hasText("PerfJourneyQuestion_045_Unique", substring = true))
        composeRule.onNodeWithText("PerfJourneyQuestion_045_Unique", substring = true).assertExists()
    }
}
