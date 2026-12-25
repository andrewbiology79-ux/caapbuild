package com.questionbank.app.ui.navigation

import com.questionbank.app.domain.cq.TypeCqHierarchySource
import com.questionbank.app.domain.cq.CqLegacyEntityBridge
import android.app.Activity
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation.NavDestination
import androidx.navigation.NavDestination.Companion.hierarchy
import androidx.navigation.NavGraph.Companion.findStartDestination
import androidx.navigation.NavHostController
import androidx.navigation.NavType
import androidx.navigation.compose.NavHost
import androidx.navigation.compose.composable
import androidx.navigation.compose.currentBackStackEntryAsState
import androidx.navigation.compose.navigation
import androidx.navigation.compose.rememberNavController
import androidx.navigation.navArgument
import com.questionbank.app.QuestionBankApp
import com.questionbank.app.ui.backup.BackupScreen
import com.questionbank.app.ui.backup.BackupViewModel
import com.questionbank.app.ui.backup.backupStatusLine
import com.questionbank.app.ui.mcq.McqViewModel
import com.questionbank.app.ui.mcq.McqHomeScreen
import com.questionbank.app.ui.mcq.McqEditorScreen
import com.questionbank.app.ui.mcq.McqPracticeSetupScreen
import com.questionbank.app.ui.mcq.McqPracticeScreen
import com.questionbank.app.ui.mcq.McqResultScreen
import com.questionbank.app.ui.mcq.McqHistoryScreen
import com.questionbank.app.ui.saved.SavedQuestionsScreen
import com.questionbank.app.domain.saved.SavedQuestion
import com.questionbank.app.domain.saved.SavedQuestionScope
import com.questionbank.app.ui.components.PlaceholderScreen
import com.questionbank.app.ui.hierarchy.HierarchyLabels
import com.questionbank.app.ui.hierarchy.HierarchyListScreen
import com.questionbank.app.ui.hierarchy.HierarchyListViewModel
import com.questionbank.app.ui.hierarchy.ReferenceHomeScreen
import com.questionbank.app.ui.hierarchy.ReferenceCatalogScreen
import com.questionbank.app.ui.hierarchy.ReferenceRow
import com.questionbank.app.domain.repository.BoardEditResult
import com.questionbank.app.ui.profile.ProfileScreen
import com.questionbank.app.ui.profile.PaperCategoryManagementScreen
import com.questionbank.app.ui.settings.SettingsScreen
import com.questionbank.app.ui.paper.CreateScreen
import com.questionbank.app.ui.paper.CreateViewModel
import com.questionbank.app.ui.paper.PaperEditorScreen
import com.questionbank.app.ui.paper.PaperEditorViewModel
import com.questionbank.app.ui.paper.PaperPdfSaver
import com.questionbank.app.ui.paper.PaperPreviewScreen
import com.questionbank.app.ui.paper.PaperPreviewViewModel
import com.questionbank.app.ui.media.ImageLibraryScreen
import com.questionbank.app.domain.question.SavedCqPart
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.ui.concept.ConceptCategoryManageScreen
import com.questionbank.app.ui.concept.ConceptFilterScreen
import com.questionbank.app.ui.concept.ConceptFilterViewModel
import com.questionbank.app.ui.concept.ConceptCategoryManageViewModel
import com.questionbank.app.ui.concept.ConceptEditorScreen
import com.questionbank.app.ui.concept.ConceptEditorViewModel
import com.questionbank.app.ui.concept.ConceptPageScreen
import com.questionbank.app.ui.concept.ConceptPageViewModel
import com.questionbank.app.ui.concept.ConceptWindowScreen
import com.questionbank.app.ui.concept.ConceptWindowViewModel
import com.questionbank.app.ui.question.FilterDesignScreen
import com.questionbank.app.ui.question.QuestionEditScreen
import com.questionbank.app.ui.question.CqListProfile
import com.questionbank.app.domain.cq.ChapterCqHierarchySource
import com.questionbank.app.data.repository.cq.ChapterCqQuestionRepositoryAdapter
import com.questionbank.app.domain.cq.CqScopeSpec
import com.questionbank.app.ui.question.QuestionEditViewModel
import com.questionbank.app.ui.question.CqImportPreviewScreen
import com.questionbank.app.ui.question.CqImportViewModel
import com.questionbank.app.ui.question.CqMultiImportScreen
import com.questionbank.app.ui.question.CqMultiImportViewModel
import com.questionbank.app.ui.question.MultiPageState
import com.questionbank.app.domain.cqimport.CqImportFolder
import com.questionbank.app.domain.cqimport.MultiChapter
import com.questionbank.app.domain.cqimport.MultiTopic
import com.questionbank.app.ui.question.ImportEditSession
import com.questionbank.app.ui.question.ImportPageState
import com.questionbank.app.ui.question.LocalImportImageFiles
import com.questionbank.app.ui.question.ImportStorageAccess
import com.questionbank.app.ui.question.QuestionEditorScreen
import com.questionbank.app.ui.question.QuestionEditorViewModel
import com.questionbank.app.ui.question.QuestionListScreen
import com.questionbank.app.ui.question.QuestionListViewModel
import com.questionbank.app.ui.question.QuestionDetailScreen
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch

/** Route names. Add one constant per destination; keep them stable (they appear in saved state). */
object Routes {
    // Each primary tab is its own navigation graph, so it keeps its position when the owner switches tabs.
    const val TAB_CREATE = "tab/create"
    const val TAB_TYPE_CQ = "tab/type_cq"
    const val TAB_MCQ = "tab/mcq"
    const val TAB_CHAPTER_CQ = "tab/chapter_cq"
    const val TAB_FILTER = "tab/filter"
    const val TAB_PROFILE = "tab/profile"
    const val TAB_SAVED = "tab/saved"

    const val CREATE_HOME = "create/home"
    /** A paper opened from the Create list: the A4 preview (step G). */
    const val CREATE_PAPER = "create/paper/{categoryId}/{paperId}"
    /** The paper editor (step F), reached from the preview's "সম্পাদনা" and right after the new-paper form. */
    const val CREATE_PAPER_EDIT = "create/paper_edit/{categoryId}/{paperId}"
    const val CHAPTER_CQ_HOME = "chapter_cq/home"
    const val CHAPTER_CQ_SUBJECTS = "chapter_cq/subjects"
    const val CHAPTER_CQ_CHAPTERS = "chapter_cq/subjects/{subjectId}/chapters"
    const val CHAPTER_CQ_QUESTIONS = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions"
    const val CHAPTER_CQ_EDITOR = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/new"
    const val CHAPTER_CQ_EDIT = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/edit/{groupKey}"
    const val CHAPTER_CQ_DETAIL = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/detail/{groupKey}"
    const val CHAPTER_CQ_CONCEPT = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concept/{groupKey}"
    /** The concept editor of one card (step C3-খ), opened from the concept window. */
    const val CHAPTER_CQ_CONCEPT_EDIT = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concept/{groupKey}/edit"
    /** The all-concepts page of one chapter (step C4-খ), opened from the ⋮ menu of the chapter's question list. */
    const val CHAPTER_CQ_CONCEPTS = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/concepts"
    const val CHAPTER_CQ_IMPORT = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/import"
    const val CHAPTER_CQ_IMPORT_EDIT = "chapter_cq/subjects/{subjectId}/chapters/{chapterId}/questions/import/edit/{index}"
    const val FILTER_HOME = "filter/home"
    const val MCQ_HOME = "mcq/home"
    const val SAVED_HOME = "saved/home"
    const val MCQ_EDITOR = "mcq/editor/{questionId}"
    const val MCQ_PRACTICE_SETUP = "mcq/practice_setup"
    const val MCQ_PRACTICE = "mcq/practice"
    const val MCQ_RESULT = "mcq/result"
    const val MCQ_HISTORY = "mcq/history"
    fun mcqEditor(questionId: String) = "mcq/editor/$questionId"
    const val PROFILE_HOME = "profile/home"
    const val PROFILE_CATEGORIES = "profile/categories"
    /** The Profile concept window (step C5-খ): filter by side, subject, chapter, topic and category. */
    const val PROFILE_CONCEPTS = "profile/concepts"
    const val TYPE_CONCEPT_CATEGORIES = "concept_categories/type_cq"
    const val CHAPTER_CONCEPT_CATEGORIES = "concept_categories/chapter_cq"
    const val BACKUP = "profile/backup"
    const val MEDIA_LIBRARY = "profile/media"
    const val SETTINGS = "profile/settings"

    const val SUBJECTS = "type_cq/subjects"
    const val CHAPTERS = "type_cq/subjects/{subjectId}/chapters"
    const val TOPICS = "type_cq/chapters/{chapterId}/topics"
    const val QUESTIONS = "type_cq/topics/{topicId}/questions"
    const val QUESTION_EDITOR = "type_cq/topics/{topicId}/questions/new"
    const val QUESTION_EDIT = "type_cq/topics/{topicId}/questions/edit/{groupKey}"
    const val QUESTION_DETAIL = "type_cq/topics/{topicId}/questions/detail/{groupKey}"
    /** The concept window of one card (step C2); full screen, read only for now. */
    const val QUESTION_CONCEPT = "type_cq/topics/{topicId}/questions/concept/{groupKey}"
    /** The concept editor of one card (step C3-খ), opened from the concept window. */
    const val QUESTION_CONCEPT_EDIT = "type_cq/topics/{topicId}/questions/concept/{groupKey}/edit"
    /** The all-concepts page of one topic (step C4-খ), opened from the ⋮ menu of the topic's question list. */
    const val QUESTION_CONCEPTS = "type_cq/topics/{topicId}/questions/concepts"
    const val QUESTION_IMPORT = "type_cq/topics/{topicId}/questions/import"
    const val QUESTION_IMPORT_EDIT = "type_cq/topics/{topicId}/questions/import/edit/{index}"
    /** "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর": opened from the ⋮ menu of the topic list; adds questions to many topics of one chapter. */
    const val MULTI_IMPORT = "type_cq/chapters/{chapterId}/topics/multi_import"
    const val MULTI_IMPORT_EDIT = "type_cq/chapters/{chapterId}/topics/multi_import/edit/{topicId}/{index}"
    const val REFERENCE_HOME = "type_cq/references"
    const val QUESTION_TYPES = "type_cq/references/question_types"
    const val BOARDS = "type_cq/references/boards"
    const val TYPE_CATEGORIES = "type_cq/references/categories/type"
    const val CHAPTER_CATEGORIES = "type_cq/references/categories/chapter"
    const val SAVED_COUNT_KEY = "savedCount"
    const val EDITED_KEY = "questionEdited"

    fun createPaper(categoryId: String, paperId: String) = "create/paper/$categoryId/$paperId"
    fun createPaperEdit(categoryId: String, paperId: String) = "create/paper_edit/$categoryId/$paperId"
    fun chapters(subjectId: String) = "type_cq/subjects/$subjectId/chapters"
    fun topics(chapterId: String) = "type_cq/chapters/$chapterId/topics"
    fun questions(topicId: String) = "type_cq/topics/$topicId/questions"
    fun questionEditor(topicId: String) = "type_cq/topics/$topicId/questions/new"
    fun questionEdit(topicId: String, groupKey: String) = "type_cq/topics/$topicId/questions/edit/$groupKey"
    fun questionImport(topicId: String) = "type_cq/topics/$topicId/questions/import"
    fun questionImportEdit(topicId: String, index: Int) = "type_cq/topics/$topicId/questions/import/edit/$index"
    fun multiImport(chapterId: String) = "type_cq/chapters/$chapterId/topics/multi_import"
    fun multiImportEdit(chapterId: String, topicId: String, index: Int) = "type_cq/chapters/$chapterId/topics/multi_import/edit/$topicId/$index"
    fun questionDetail(topicId: String, groupKey: String) = "type_cq/topics/$topicId/questions/detail/$groupKey"
    fun questionConcept(topicId: String, groupKey: String) = "type_cq/topics/$topicId/questions/concept/$groupKey"
    fun questionConcepts(topicId: String) = "type_cq/topics/$topicId/questions/concepts"
    fun questionConceptEdit(topicId: String, groupKey: String) = "type_cq/topics/$topicId/questions/concept/$groupKey/edit"
    fun chapterCqChapters(subjectId: String) = "chapter_cq/subjects/$subjectId/chapters"
    fun chapterCqQuestions(subjectId: String, chapterId: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions"
    fun chapterCqEditor(subjectId: String, chapterId: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/new"
    fun chapterCqEdit(subjectId: String, chapterId: String, groupKey: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/edit/$groupKey"
    fun chapterCqDetail(subjectId: String, chapterId: String, groupKey: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/detail/$groupKey"
    fun chapterCqConcept(subjectId: String, chapterId: String, groupKey: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/concept/$groupKey"
    fun chapterCqConcepts(subjectId: String, chapterId: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/concepts"
    fun chapterCqConceptEdit(subjectId: String, chapterId: String, groupKey: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/concept/$groupKey/edit"
    fun chapterCqImport(subjectId: String, chapterId: String) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/import"
    fun chapterCqImportEdit(subjectId: String, chapterId: String, index: Int) = "chapter_cq/subjects/$subjectId/chapters/$chapterId/questions/import/edit/$index"
}

private val SUBJECT_LABELS = HierarchyLabels(
    title = "বিষয়", addButton = "+ বিষয়", dialogTitle = "নতুন বিষয়",
    renameTitle = "বিষয়ের নাম পরিবর্তন", totalLabel = "মোট বিষয়", childUnit = "অধ্যায়",
)
private val CHAPTER_LABELS = HierarchyLabels(
    title = "অধ্যায়", addButton = "+ অধ্যায়", dialogTitle = "নতুন অধ্যায়",
    renameTitle = "অধ্যায়ের নাম পরিবর্তন", totalLabel = "মোট অধ্যায়", childUnit = "টপিক",
)
private val TOPIC_LABELS = HierarchyLabels(
    title = "টপিক", addButton = "+ টপিক", dialogTitle = "নতুন টপিক",
    renameTitle = "টপিকের নাম পরিবর্তন", totalLabel = "মোট টপিক", childUnit = null,
)

/** One bottom-bar tab. The glyph is plain text for now (no icon library is added in this package). */
private class Tab(val route: String, val label: String, val glyph: String)

/** Create, MCQ, Type CQ, Chapter CQ, Filter, Profile, Saved; the bar scrolls horizontally instead of squeezing them. */
private val TABS = listOf(
    Tab(Routes.TAB_CREATE, "Create", "✚"),
    Tab(Routes.TAB_MCQ, "MCQ", "✓"),
    Tab(Routes.TAB_TYPE_CQ, "Type CQ", "▤"),
    Tab(Routes.TAB_CHAPTER_CQ, "Chapter CQ", "▦"),
    Tab(Routes.TAB_FILTER, "Filter", "⧩"),
    Tab(Routes.TAB_PROFILE, "Profile", "☺"),
    Tab(Routes.TAB_SAVED, "Saved", "☆"),
)

@Composable
fun AppNavHost() {
    val navController = rememberNavController()
    val listFocus = remember { ListFocus() }
    val navScope = rememberCoroutineScope()
    // Diagnostic: every screen change (and its arguments) goes to the activity log.
    DisposableEffect(navController) {
        val listener = object : androidx.navigation.NavController.OnDestinationChangedListener {
            override fun onDestinationChanged(
                controller: androidx.navigation.NavController,
                destination: androidx.navigation.NavDestination,
                arguments: android.os.Bundle?,
            ) {
                @Suppress("DEPRECATION")
                val args = arguments?.keySet()?.joinToString(", ") { key -> "$key=${arguments.get(key)}" }.orEmpty()
                com.questionbank.app.ActivityLog.screen(destination.route, args)
            }
        }
        navController.addOnDestinationChangedListener(listener)
        onDispose { navController.removeOnDestinationChangedListener(listener) }
    }
    val context = LocalContext.current
    val container = (context.applicationContext as QuestionBankApp).container
    val repo = container.typeCqHierarchy
    val questionRepo = container.typeCqQuestions

    val backStackEntry by navController.currentBackStackEntryAsState()
    val currentDestination = backStackEntry?.destination
    val currentRoute = currentDestination?.route
    // The editor is full screen: more room for typing, and no tab switch in the middle of a question.
    val showBottomBar = currentRoute != Routes.QUESTION_EDITOR && currentRoute != Routes.QUESTION_EDIT && currentRoute != Routes.QUESTION_IMPORT && currentRoute != Routes.QUESTION_IMPORT_EDIT && currentRoute != Routes.CHAPTER_CQ_EDITOR && currentRoute != Routes.CHAPTER_CQ_EDIT && currentRoute != Routes.CHAPTER_CQ_DETAIL && currentRoute != Routes.CHAPTER_CQ_IMPORT && currentRoute != Routes.CHAPTER_CQ_IMPORT_EDIT && currentRoute != Routes.QUESTION_CONCEPT && currentRoute != Routes.CHAPTER_CQ_CONCEPT && currentRoute != Routes.QUESTION_CONCEPT_EDIT && currentRoute != Routes.CHAPTER_CQ_CONCEPT_EDIT && currentRoute != Routes.QUESTION_CONCEPTS && currentRoute != Routes.CHAPTER_CQ_CONCEPTS && currentRoute != Routes.TYPE_CONCEPT_CATEGORIES && currentRoute != Routes.CHAPTER_CONCEPT_CATEGORIES && currentRoute != Routes.PROFILE_CONCEPTS && currentRoute != Routes.MCQ_EDITOR && currentRoute != Routes.MCQ_PRACTICE_SETUP && currentRoute != Routes.MCQ_PRACTICE && currentRoute != Routes.MCQ_RESULT && currentRoute != Routes.MCQ_HISTORY

    // Back at the very first screen asks before leaving (design 39.3).
    var showExitDialog by rememberSaveable { mutableStateOf(false) }
    BackHandler(enabled = currentRoute == Routes.SUBJECTS) { showExitDialog = true }
    if (showExitDialog) {
        AlertDialog(
            onDismissRequest = { showExitDialog = false },
            title = { Text("অ্যাপ থেকে বের হবেন?") },
            text = { Text("আপনার সংরক্ষিত প্রশ্ন ও ড্রাফট ফোনে থাকবে।") },
            confirmButton = {
                TextButton(onClick = {
                    showExitDialog = false
                    (context as? Activity)?.finish()
                }) { Text("বের হই") }
            },
            dismissButton = { TextButton(onClick = { showExitDialog = false }) { Text("থাকি") } },
        )
    }

    Scaffold(
        // Every screen has its own header and handles the status bar itself; the bottom bar handles the navigation bar.
        contentWindowInsets = WindowInsets(0, 0, 0, 0),
        bottomBar = { if (showBottomBar) AppBottomBar(navController, currentDestination) },
    ) { innerPadding ->
        NavHost(
            navController = navController,
            startDestination = Routes.TAB_TYPE_CQ,
            modifier = Modifier.padding(innerPadding).consumeWindowInsets(innerPadding),
        ) {
            navigation(startDestination = Routes.CREATE_HOME, route = Routes.TAB_CREATE) {
                composable(Routes.CREATE_HOME) {
                    // Step H-2: the selection bar's [PDF] saves each selected paper through PaperPdfSaver (the all-files permission is checked once first).
                    val vm: CreateViewModel = viewModel(
                        factory = CreateViewModel.factory(
                            repository = container.papers,
                            clipboard = container.paperClipboard,
                            selectedQuestions = container.selectedQuestions,
                            pdfSaver = { id, mode, zoom -> PaperPdfSaver.save(context.applicationContext, container.papers, id, mode, zoom) },
                            hasAllFilesAccess = { ImportStorageAccess.hasAllFilesAccess() },
                        ),
                    )
                    CreateScreen(
                        viewModel = vm,
                        onOpenPaper = { paper -> navController.navigate(Routes.createPaper(paper.categoryId, paper.paperId)) },
                        // Step E: a paper made from the new-paper form opens in the editor at once (questions are added there).
                        onPaperCreated = { categoryId, paperId -> navController.navigate(Routes.createPaperEdit(categoryId, paperId)) },
                        defaultTitle = container.appSettings.effectiveDefaultPaperTitle,
                        defaultNote = container.appSettings.defaultPaperNote,
                        formHistory = container.appSettings.paperFormHistory,
                        onRememberForm = { input -> container.appSettings.rememberPaperForm(input) },
                        onRemoveHistory = { field, text -> container.appSettings.removePaperFormHistory(field, text) },
                        onGoToCollection = {
                            // The collection is the Type CQ tab; same tab switch as the bottom bar (the tab keeps where the owner was).
                            navController.navigate(Routes.TAB_TYPE_CQ) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
                composable(
                    route = Routes.CREATE_PAPER,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.StringType },
                        navArgument("paperId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    // Step G: a paper opened from the Create list shows its A4 preview; "সম্পাদনা" opens the editor.
                    val paperId = entry.arguments?.getString("paperId").orEmpty()
                    val categoryId = entry.arguments?.getString("categoryId").orEmpty()
                    val previewVm: PaperPreviewViewModel = viewModel(
                        key = "paper_preview_$paperId",
                        factory = PaperPreviewViewModel.factory(
                            repository = container.papers,
                            paperId = paperId,
                            // Step H-2: the preview's PDF button.
                            pdfSaver = { mode, zoom -> PaperPdfSaver.save(context.applicationContext, container.papers, paperId, mode, zoom) },
                        ),
                    )
                    PaperPreviewScreen(
                        viewModel = previewVm,
                        lifecycleOwner = entry,
                        onBack = { navController.popBackStack() },
                        onEdit = { navController.navigate(Routes.createPaperEdit(categoryId, paperId)) },
                    )
                }
                composable(
                    route = Routes.CREATE_PAPER_EDIT,
                    arguments = listOf(
                        navArgument("categoryId") { type = NavType.StringType },
                        navArgument("paperId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    // Step F part 2: the editor. Back returns to whatever opened it (the preview re-reads the paper when it comes back).
                    val paperId = entry.arguments?.getString("paperId").orEmpty()
                    val editorVm: PaperEditorViewModel = viewModel(
                        key = "paper_editor_$paperId",
                        factory = PaperEditorViewModel.factory(container.papers, paperId, container.selectedQuestions),
                    )
                    PaperEditorScreen(
                        viewModel = editorVm,
                        onBack = { navController.popBackStack() },
                        onGoToCollection = {
                            // Same tab switch as the Create window's "নির্বাচন করো" (the tab keeps where the owner was).
                            navController.navigate(Routes.TAB_TYPE_CQ) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                    )
                }
            }

            navigation(startDestination = Routes.SUBJECTS, route = Routes.TAB_TYPE_CQ) {
                composable(Routes.SUBJECTS) {
                    val vm: HierarchyListViewModel = viewModel(
                        factory = HierarchyListViewModel.factory {
                            HierarchyListViewModel(
                                rowsFlow = repo.observeSubjectRows(),
                                ancestorsFlow = flowOf(emptyList()),
                                addItem = { name -> repo.addSubject(name) },
                                renameItem = { id, name -> repo.renameSubject(id, name) },
                                deleteItem = { id -> repo.deleteSubject(id) },
                                reorderItems = { ids -> repo.reorderSubjects(ids) },
                                importItems = { subjects -> repo.addFromJson(subjects) },
                                countContents = { ids -> repo.countSubjectContents(ids) },
                                deleteContents = { ids -> repo.deleteSubjectsWithContents(ids) },
                            )
                        }
                    )
                    HierarchyListScreen(
                        viewModel = vm,
                        labels = SUBJECT_LABELS,
                        onItemClick = { navController.navigate(Routes.chapters(it.id)) },
                        onBack = null,
                        // Plan v3 step 1: no "বিষয় তালিকা" crumb row here, and the ⋮ menu holds "ক্রম পরিবর্তন".
                        rootCrumb = null,
                        showHeaderMenu = true,
                    )
                }

                composable(
                    route = Routes.REFERENCE_HOME,
                ) {
                    ReferenceHomeScreen(
                        onQuestionTypes = { navController.navigate(Routes.QUESTION_TYPES) },
                        onBoards = { navController.navigate(Routes.BOARDS) },
                        onCategories = { navController.navigate(Routes.TYPE_CATEGORIES) },
                        onChapterCategories = { navController.navigate(Routes.CHAPTER_CATEGORIES) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.QUESTION_TYPES) {
                    val flow = remember { container.typeCqData.observeAllQuestionTypes().map { list -> list.map { ReferenceRow(it.questionTypeId, it.label, it.code, it.isActive == 0L) } } }
                    ReferenceCatalogScreen("Question Type", flow, true, allowAdd = false, allowArchive = false,
                        onAdd = { code, label -> container.typeCqData.addQuestionType(code, label) },
                        onRename = { id, label -> container.typeCqData.renameQuestionType(id, label) },
                        onArchive = { id, archived -> container.typeCqData.setQuestionTypeActive(id, !archived) },
                        onBack = { navController.popBackStack() })
                }

                composable(Routes.BOARDS) {
                    val flow = remember { container.typeCqData.observeBoards().map { list -> list.map { ReferenceRow(it.boardId, it.displayName, it.code, it.isArchived != 0L, builtIn = it.boardKind == "BUILTIN") } } }
                    ReferenceCatalogScreen("Board ও Year", flow, true,
                        onAdd = { code, label -> container.typeCqData.addBoard(code, label) },
                        onRename = { id, label -> container.typeCqData.renameBoard(id, label) },
                        onArchive = { id, archived -> container.typeCqData.setBoardArchived(id, archived) },
                        onEditCodeAndName = { id, code, name ->
                            when (container.typeCqData.updateBoard(id, code, name)) {
                                BoardEditResult.SAVED -> null
                                BoardEditResult.EMPTY -> "কোড ও নাম দুটোই লিখুন।"
                                BoardEditResult.CODE_EXISTS -> "এই কোডের বোর্ড আগে থেকেই আছে।"
                                BoardEditResult.NAME_EXISTS -> "এই নামে বোর্ড আগে থেকেই আছে।"
                                BoardEditResult.FAILED -> "সম্পাদনা করা যায়নি; আবার চেষ্টা করুন।"
                            }
                        },
                        onDelete = { id -> container.typeCqData.deleteBoard(id) },
                        onBack = { navController.popBackStack() })
                }

                composable(Routes.TYPE_CATEGORIES) {
                    val flow = remember { container.typeCqData.observeCategories().map { list -> list.map { ReferenceRow(it.categoryId, it.name, archived = it.isArchived != 0L, color = it.color) } } }
                    ReferenceCatalogScreen("Type_CQ Category", flow, false,
                        onAdd = { _, label -> container.typeCqData.addCategory(label) },
                        onAddColored = { label, color -> container.typeCqData.addCategory(label, color) },
                        onSetColor = { id, color -> container.categories.setTypeCategoryColor(id, color, System.currentTimeMillis()) },
                        onRename = { id, label -> container.typeCqData.renameCategory(id, label) },
                        onArchive = { id, archived -> container.typeCqData.setCategoryArchived(id, archived) },
                        onReassign = { source, target -> container.categories.reassignAndArchiveTypeCategory(source, target, System.currentTimeMillis()) },
                        onBack = { navController.popBackStack() })
                }

                composable(Routes.CHAPTER_CATEGORIES) {
                    val flow = remember { container.chapterCq.observeCategories().map { list -> list.map { ReferenceRow(it.categoryId, it.name, archived = it.isArchived != 0L, color = it.color) } } }
                    ReferenceCatalogScreen("Chapter_CQ Category", flow, false,
                        onAdd = { _, label -> container.categories.addChapterCategory(label) },
                        onAddColored = { label, color -> container.categories.addChapterCategory(label, color) },
                        onSetColor = { id, color -> container.categories.setChapterCategoryColor(id, color, System.currentTimeMillis()) },
                        onRename = { id, label -> container.categories.renameChapterCategory(id, label, System.currentTimeMillis()) },
                        onArchive = { id, archived -> container.categories.setChapterCategoryArchived(id, archived, System.currentTimeMillis()) },
                        onReassign = { source, target -> container.categories.reassignAndArchiveChapterCategory(source, target, System.currentTimeMillis()) },
                        onBack = { navController.popBackStack() })
                }

                composable(
                    route = Routes.CHAPTERS,
                    arguments = listOf(navArgument("subjectId") { type = NavType.StringType }),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val vm: HierarchyListViewModel = viewModel(
                        factory = HierarchyListViewModel.factory {
                            HierarchyListViewModel(
                                rowsFlow = repo.observeChapterRows(subjectId),
                                ancestorsFlow = repo.observeSubject(subjectId).map { listOfNotNull(it?.name) },
                                addItem = { name -> repo.addChapter(subjectId, name) },
                                renameItem = { id, name -> repo.renameChapter(id, name) },
                                deleteItem = { id -> repo.deleteChapter(id) },
                                reorderItems = { ids -> repo.reorderChapters(subjectId, ids) },
                            )
                        }
                    )
                    HierarchyListScreen(
                        viewModel = vm,
                        labels = CHAPTER_LABELS,
                        onItemClick = { navController.navigate(Routes.topics(it.id)) },
                        onBack = { navController.popBackStack() },
                        // crumbs: 0 = subject list (current list is the chapters of the last crumb)
                        onCrumbClick = { index -> if (index == 0) navController.popBackStack(Routes.SUBJECTS, false) },
                    )
                }

                composable(
                    route = Routes.TOPICS,
                    arguments = listOf(
                        navArgument("chapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val vm: HierarchyListViewModel = viewModel(
                        factory = HierarchyListViewModel.factory {
                            HierarchyListViewModel(
                                rowsFlow = repo.observeTopicRows(chapterId),
                                ancestorsFlow = repo.observeChapterPath(chapterId).map { path ->
                                    if (path == null) emptyList() else listOf(path.subject.name, path.chapter.name)
                                },
                                addItem = { name -> repo.addTopic(chapterId, name) },
                                renameItem = { id, name -> repo.renameTopic(id, name) },
                                deleteItem = { id -> repo.deleteTopic(id) },
                                itemHasConcept = { id -> repo.topicHasConcept(id) },
                                reorderItems = { ids -> repo.reorderTopics(chapterId, ids) },
                            )
                        }
                    )
                    HierarchyListScreen(
                        viewModel = vm,
                        labels = TOPIC_LABELS,
                        onItemClick = { navController.navigate(Routes.questions(it.id)) },
                        onBack = { navController.popBackStack() },
                        onMultiCreate = { navController.navigate(Routes.multiImport(chapterId)) },
                        // crumbs: 0 = subject list, 1 = chapter list of that subject, 2 = this list (not tappable)
                        onCrumbClick = { index ->
                            when (index) {
                                0 -> navController.popBackStack(Routes.SUBJECTS, false)
                                1 -> navController.popBackStack(Routes.CHAPTERS, false)
                            }
                        },
                    )
                }

                composable(
                    route = Routes.QUESTIONS,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val vm: QuestionListViewModel = viewModel(
                        factory = QuestionListViewModel.factory {
                            QuestionListViewModel(
                                topicId = topicId,
                                repository = questionRepo,
                                crumbsFlow = TypeCqHierarchySource(repo, topicId).observeCrumbs(),
                                categoriesFlow = container.typeCqData.observeCategories(),
                                questionTypesFlow = container.typeCqData.observeQuestionTypes(),
                                concepts = container.typeCqConcepts,
                                addCategoryAction = { name, color -> container.typeCqData.addCategory(name, color) },
                                // Type lists paste too, so they need the bookmarks as well.
                                savedCqParts = container.savedCqParts,
                            )
                        }
                    )
                    val savedCount by entry.savedStateHandle.getStateFlow(Routes.SAVED_COUNT_KEY, 0).collectAsState()
                    val edited by entry.savedStateHandle.getStateFlow(Routes.EDITED_KEY, false).collectAsState()
                    val pickedQuestions by container.selectedQuestions.items.collectAsState()
                    val pickedKeys = remember(pickedQuestions) { SelectedQuestions.keysOf(pickedQuestions, SelectedQuestions.SCOPE_TYPE_CQ) }
                    val savedParts by container.savedCqParts.items.collectAsState()
                    val savedPartIds = remember(savedParts) { savedParts.filter { it.scope == SavedCqPart.TYPE_CQ }.map { it.questionId }.toSet() }
                    QuestionListScreen(
                        viewModel = vm,
                        savedCount = savedCount,
                        onSavedShown = { entry.savedStateHandle[Routes.SAVED_COUNT_KEY] = 0 },
                        edited = edited,
                        onEditedShown = { entry.savedStateHandle[Routes.EDITED_KEY] = false },
                        onAdd = { navController.navigate(Routes.questionEditor(topicId)) },
                        onEdit = { group ->
                            QuestionGroupKey.of(group)?.let { navController.navigate(Routes.questionEdit(topicId, it)) }
                        },
                        onDelete = vm::deleteGroup,
                        onCopy = vm::duplicateGroup,
                        imagePipeline = container.imagePipeline,
                        onBack = { navController.popBackStack() },
                        onCrumbClick = { index ->
                            when (index) {
                                0 -> navController.popBackStack(Routes.SUBJECTS, false)
                                1 -> navController.popBackStack(Routes.CHAPTERS, false)
                            }
                        },
                        onCreateFromFolder = { navController.navigate(Routes.questionImport(topicId)) },
                        selectedKeys = pickedKeys,
                        selectedTotal = pickedQuestions.size,
                        onToggleSelected = { key -> container.selectedQuestions.toggle(SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, key)) },
                        onSelectionChange = { keys, on ->
                            container.selectedQuestions.setAll(keys.map { SelectedQuestionRef(SelectedQuestions.SCOPE_TYPE_CQ, it) }, on)
                        },
                        onGroupsChanged = {
                            container.selectedQuestions.requestPrune()
                            container.savedCqParts.requestPrune()
                        },
                        clipboard = container.cardClipboard,
                        savedPartQuestionIds = savedPartIds,
                        onToggleSavedPart = container.savedCqParts::toggle,
                        savedScopeName = SavedCqPart.TYPE_CQ,
                        savedContainerId = topicId,
                        onConcept = { group ->
                            QuestionGroupKey.of(group)?.let { navController.navigate(Routes.questionConcept(topicId, it)) }
                        },
                        onAllConcepts = { navController.navigate(Routes.questionConcepts(topicId)) },
                        onContainerConcept = { navController.navigate(Routes.questionConcept(topicId, QuestionGroupKey.ofTopic(topicId))) },
                        focusKey = listFocus.keyFor(topicId),
                        onFocusHandled = { listFocus.clear(topicId) },
                    )
                }

                composable(
                    route = Routes.QUESTION_IMPORT,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val vm: CqImportViewModel = viewModel(
                        factory = CqImportViewModel.factory {
                            CqImportViewModel(
                                repository = questionRepo,
                                conceptSaver = container.typeCqImportConceptSaver,
                                topicId = topicId,
                                folder = CqImportFolder.folderFor(CqScopeSpec.TYPE),
                                // Step 7-2: a folder picture goes through the normal image import; the same picture (same sha256) is stored once.
                                importPicture = { file ->
                                    container.imagePipeline.importImage(
                                        android.net.Uri.fromFile(file),
                                        com.questionbank.app.media.ImageScope.TYPE_CQ,
                                        reuseSameDigest = true,
                                    )
                                },
                                isReadable = ImportStorageAccess::isDecodableImage,
                            )
                        }
                    )
com.questionbank.app.ui.question.ImportCategoryScope(container.typeCqData.observeCategories(), { n, c -> container.typeCqData.addCategory(n, c) }) {
                    CqImportPreviewScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        onBack = { navController.popBackStack() },
                        imageScope = com.questionbank.app.media.ImageScope.TYPE_CQ,
                        onEditQuestion = { index -> navController.navigate(Routes.questionImportEdit(topicId, index)) },
                    )
}
                }

                // Step 6 of the plan 2026-11-29: the existing editor, opened on one preview question. It writes nothing to the database;
                // "save" hands the edited draft back to the import page (CqImportViewModel of the import route's back-stack entry).
                composable(
                    route = Routes.QUESTION_IMPORT_EDIT,
                    arguments = listOf(
                        navArgument("topicId") { type = NavType.StringType },
                        navArgument("index") { type = NavType.IntType },
                    ),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val index = entry.arguments?.getInt("index") ?: 0
                    val importEntry = remember(entry) { runCatching { navController.getBackStackEntry(Routes.QUESTION_IMPORT) }.getOrNull() }
                    if (importEntry == null) {
                        androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        val importVm: CqImportViewModel = viewModel(viewModelStoreOwner = importEntry)
                        val importState by importVm.state.collectAsState()
                        val initial = remember(entry) { importVm.draftOf(index) }
                        if (initial == null) {
                            androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            val vm: QuestionEditorViewModel = viewModel(
                                factory = QuestionEditorViewModel.factory {
                                    QuestionEditorViewModel(
                                        topicId, questionRepo, container.appScope, container.typeCqData.observeQuestionTypes(),
                                        categoriesFlow = container.typeCqData.observeCategories(),
                                        addCategoryAction = { name, color -> container.typeCqData.addCategory(name, color) },
                                        importEdit = ImportEditSession(initial) { edited -> importVm.applyEdit(index, edited) },
                                    )
                                }
                            )
                            val editorTopicName by questionRepo.observeTopicName(topicId).collectAsState(initial = null)
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalImportImageFiles provides ((importState as? ImportPageState.Ready)?.imageFiles ?: emptyMap()),
                            ) {
                                QuestionEditorScreen(
                                    viewModel = vm,
                                    imagePipeline = container.imagePipeline,
                                    topicName = editorTopicName,
                                    onSaved = { navController.popBackStack() },
                                    onBack = { navController.popBackStack() },
                                    importAiNotes = remember(entry) { importVm.aiNotesOf(index) },
                                )
                            }
                        }
                    }
                }

                // "ফোল্ডার থেকে একাধিক টপিকে প্রশ্ন তৈরি কর" (⋮ menu of the topic list): reads Multi Create / অধ্যায় / টপিক and adds the questions
                // to their own topics. Separate from the single-topic import above, which is not changed.
                composable(
                    route = Routes.MULTI_IMPORT,
                    arguments = listOf(navArgument("chapterId") { type = NavType.StringType }),
                ) { entry ->
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val vm: CqMultiImportViewModel = viewModel(
                        factory = CqMultiImportViewModel.factory {
                            CqMultiImportViewModel(
                                repository = questionRepo,
                                conceptSaver = container.typeCqImportConceptSaver,
                                base = CqImportFolder.folderFor(CqScopeSpec.TYPE),
                                // Read again at every refresh, so a topic added (or renamed) later is found.
                                chapterInfo = {
                                    val path = repo.observeChapterPath(chapterId).first()
                                    if (path == null) null
                                    else MultiChapter(path.chapter.name, repo.observeTopics(chapterId).first().map { MultiTopic(it.id, it.name) })
                                },
                                importPicture = { file ->
                                    container.imagePipeline.importImage(
                                        android.net.Uri.fromFile(file),
                                        com.questionbank.app.media.ImageScope.TYPE_CQ,
                                        reuseSameDigest = true,
                                    )
                                },
                                isReadable = ImportStorageAccess::isDecodableImage,
                            )
                        }
                    )
com.questionbank.app.ui.question.ImportCategoryScope(container.typeCqData.observeCategories(), { n, c -> container.typeCqData.addCategory(n, c) }) {
                    CqMultiImportScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        onBack = { navController.popBackStack() },
                        onEditQuestion = { topicId, index -> navController.navigate(Routes.multiImportEdit(chapterId, topicId, index)) },
                    )
}
                }

                // The existing editor opened on one question of the multi-topic preview. It writes nothing to the database; "save" hands the
                // edited draft back to the multi-topic window (CqMultiImportViewModel of its back-stack entry).
                composable(
                    route = Routes.MULTI_IMPORT_EDIT,
                    arguments = listOf(
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("topicId") { type = NavType.StringType },
                        navArgument("index") { type = NavType.IntType },
                    ),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val index = entry.arguments?.getInt("index") ?: 0
                    val importEntry = remember(entry) { runCatching { navController.getBackStackEntry(Routes.MULTI_IMPORT) }.getOrNull() }
                    if (importEntry == null) {
                        androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        val importVm: CqMultiImportViewModel = viewModel(viewModelStoreOwner = importEntry)
                        val importState by importVm.state.collectAsState()
                        val initial = remember(entry) { importVm.draftOf(topicId, index) }
                        if (initial == null) {
                            androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            val vm: QuestionEditorViewModel = viewModel(
                                factory = QuestionEditorViewModel.factory {
                                    QuestionEditorViewModel(
                                        topicId, questionRepo, container.appScope, container.typeCqData.observeQuestionTypes(),
                                        categoriesFlow = container.typeCqData.observeCategories(),
                                        addCategoryAction = { name, color -> container.typeCqData.addCategory(name, color) },
                                        importEdit = ImportEditSession(initial) { edited -> importVm.applyEdit(topicId, index, edited) },
                                    )
                                }
                            )
                            val editorTopicName by questionRepo.observeTopicName(topicId).collectAsState(initial = null)
                            // This topic's pictures only (two topics may have a picture of the same name).
                            val topicImages = remember(importState) { (importState as? MultiPageState.Ready)?.sections?.firstOrNull { it.topic.id == topicId }?.imageFiles ?: emptyMap() }
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalImportImageFiles provides topicImages,
                            ) {
                                QuestionEditorScreen(
                                    viewModel = vm,
                                    imagePipeline = container.imagePipeline,
                                    topicName = editorTopicName,
                                    onSaved = { navController.popBackStack() },
                                    onBack = { navController.popBackStack() },
                                    importAiNotes = remember(entry) { importVm.aiNotesOf(topicId, index) },
                                )
                            }
                        }
                    }
                }

                composable(
                    route = Routes.QUESTION_DETAIL,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }, navArgument("groupKey") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    QuestionDetailScreen(
                        topicId = topicId, groupKey = groupKey, repository = questionRepo, imagePipeline = container.imagePipeline,
                        onEdit = { navController.navigate(Routes.questionEdit(topicId, groupKey)) },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = Routes.QUESTION_CONCEPTS,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    // Step C4-খ: the same page for both scopes (ConceptPageScreen); only the repository differs (plan §1.8).
                    val vm: ConceptPageViewModel = viewModel(
                        key = "concept-page-type_cq-$topicId",
                        factory = ConceptPageViewModel.factory { ConceptPageViewModel(container.typeCqConcepts, topicId) },
                    )
                    ConceptPageScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenCard = { groupKey ->
                            // Back to this topic's question list, scrolled to the card (the list is under this page; open it if it is not).
                            if (QuestionGroupKey.isContainer(groupKey)) {
                                navController.navigate(Routes.questionConcept(topicId, groupKey))
                            } else {
                                listFocus.request(topicId, groupKey)
                                if (!navController.popBackStack(Routes.QUESTIONS, false)) navController.navigate(Routes.questions(topicId))
                            }
                        },
                        images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.TYPE_CQ),
                    )
                }

                composable(
                    route = Routes.QUESTION_CONCEPT,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }, navArgument("groupKey") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    // Step C2: one window for both scopes (ConceptWindowScreen); only the repository differs (plan §1.8).
                    val vm: ConceptWindowViewModel = viewModel(
                        key = "concept-type_cq-$groupKey",
                        factory = ConceptWindowViewModel.factory { ConceptWindowViewModel(container.typeCqConcepts, groupKey) },
                    )
                    ConceptWindowRefreshOnSave(entry, vm)
                    val openEditor = { navController.navigate(Routes.questionConceptEdit(topicId, groupKey)) }
                    val containerName = remember(groupKey) {
                        if (QuestionGroupKey.isContainer(groupKey)) TypeCqHierarchySource(repo, topicId).observeCrumbs() else kotlinx.coroutines.flow.flowOf(emptyList<com.questionbank.app.domain.cq.CqCrumb>())
                    }.collectAsState(emptyList()).value.lastOrNull()?.label
                    ConceptWindowScreen(viewModel = vm, onBack = { navController.popBackStack() }, onAdd = openEditor, onEdit = openEditor, images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.TYPE_CQ), containerName = containerName)
                }

                composable(
                    route = Routes.QUESTION_CONCEPT_EDIT,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }, navArgument("groupKey") { type = NavType.StringType }),
                ) { entry ->
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    // Step C3-খ: the editor of the Type CQ concept; only the Type repository and Type draft store are given to it.
                    val vm: ConceptEditorViewModel = viewModel(
                        key = "concept-editor-type_cq-$groupKey",
                        factory = ConceptEditorViewModel.factory {
                            ConceptEditorViewModel(
                                container.typeCqConcepts, container.typeCqConceptDrafts, groupKey, container.appScope,
                                importImage = { uri -> container.imagePipeline.importImage(uri, com.questionbank.app.media.ImageScope.TYPE_CQ) },
                                dropImage = { imageId -> container.imagePipeline.deleteImage(imageId, com.questionbank.app.media.ImageScope.TYPE_CQ) },
                            )
                        },
                    )
                    ConceptEditorScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onSaved = { finishConceptEditor(navController) },
                        onManageCategories = { navController.navigate(Routes.TYPE_CONCEPT_CATEGORIES) },
                        images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.TYPE_CQ),
                    )
                }

                composable(
                    route = Routes.QUESTION_EDITOR,
                    arguments = listOf(navArgument("topicId") { type = NavType.StringType }),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val vm: QuestionEditorViewModel = viewModel(
                        factory = QuestionEditorViewModel.factory {
                            QuestionEditorViewModel(
                                topicId, questionRepo, container.appScope, container.typeCqData.observeQuestionTypes(),
                                categoriesFlow = container.typeCqData.observeCategories(),
                                duplicateChecker = { text -> container.typeCqData.isDuplicate(topicId, text) },
                                editorDraftRepository = container.editorDrafts,
                                defaultEditorMode = container.appSettings.defaultEditorMode,
                                addCategoryAction = { name, color -> container.typeCqData.addCategory(name, color) },
                            )
                        }
                    )
                    val editorTopicName by questionRepo.observeTopicName(topicId).collectAsState(initial = null)
                    QuestionEditorScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        topicName = editorTopicName,
                        onSaved = { count ->
                            navController.previousBackStackEntry?.savedStateHandle?.set(Routes.SAVED_COUNT_KEY, count)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(
                    route = Routes.QUESTION_EDIT,
                    arguments = listOf(
                        navArgument("topicId") { type = NavType.StringType },
                        navArgument("groupKey") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val topicId = entry.arguments?.getString("topicId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    val vm: QuestionEditViewModel = viewModel(
                        factory = QuestionEditViewModel.factory {
                            QuestionEditViewModel(
                                topicId, groupKey, questionRepo, container.appScope,
                                container.typeCqData.observeQuestionTypes(),
                                editorDraftRepository = container.editorDrafts,
                                defaultEditorMode = container.appSettings.defaultEditorMode,
                                categoriesFlow = container.typeCqData.observeCategories(),
                                addCategoryAction = { name, color -> container.typeCqData.addCategory(name, color) },
                            )
                        }
                    )
                    QuestionEditScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        onManageCategories = { navController.navigate(Routes.TYPE_CATEGORIES) },
                        onSaved = {
                            navController.previousBackStackEntry?.savedStateHandle?.set(Routes.EDITED_KEY, true)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                    )
                }
            }

            navigation(startDestination = Routes.CHAPTER_CQ_SUBJECTS, route = Routes.TAB_CHAPTER_CQ) {
                composable(Routes.CHAPTER_CQ_SUBJECTS) {
                    val chapterRepo = container.chapterCq
                    val vm: HierarchyListViewModel = viewModel(
                        factory = HierarchyListViewModel.factory {
                            HierarchyListViewModel(
                                rowsFlow = chapterRepo.observeSubjectRows(),
                                ancestorsFlow = flowOf(emptyList()),
                                addItem = chapterRepo::addSubjectItem,
                                renameItem = chapterRepo::renameSubjectItem,
                                deleteItem = chapterRepo::deleteSubjectItem,
                                reorderItems = chapterRepo::reorderSubjectItems,
                                importItems = chapterRepo::importSubjectsFromJson,
                                previewImportWarnings = { subjects ->
                                    listOfNotNull(com.questionbank.app.domain.hierarchy.HierarchyJsonImport.topicsDiscardedWarning(subjects, "Chapter CQ"))
                                },
                                countContents = chapterRepo::countSubjectContents,
                                deleteContents = chapterRepo::deleteSubjectsWithContents,
                                hasTopics = false,
                            )
                        }
                    )
                    HierarchyListScreen(
                        viewModel = vm,
                        labels = SUBJECT_LABELS,
                        onItemClick = { navController.navigate(Routes.chapterCqChapters(it.id)) },
                        onBack = null,
                        // Match the Type_CQ subject root: no redundant root crumb; reorder/import/delete actions live in the header menu.
                        rootCrumb = null,
                        showHeaderMenu = true,
                    )
                }
                composable(
                    route = Routes.CHAPTER_CQ_CHAPTERS,
                    arguments = listOf(navArgument("subjectId") { type = NavType.StringType }),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterRepo = container.chapterCq
                    val vm: HierarchyListViewModel = viewModel(
                        factory = HierarchyListViewModel.factory {
                            HierarchyListViewModel(
                                rowsFlow = chapterRepo.observeChapterRows(subjectId),
                                ancestorsFlow = chapterRepo.observeSubjects().map { rows -> listOfNotNull(rows.firstOrNull { it.subjectId == subjectId }?.name) },
                                addItem = { name -> chapterRepo.addChapterItem(subjectId, name) },
                                renameItem = chapterRepo::renameChapterItem,
                                deleteItem = chapterRepo::deleteChapterItem,
                                itemHasConcept = { id -> chapterRepo.chapterHasConcept(id) },
                                reorderItems = { ids -> chapterRepo.reorderChapterItems(subjectId, ids) },
                            )
                        }
                    )
                    HierarchyListScreen(
                        viewModel = vm,
                        labels = CHAPTER_LABELS.copy(childUnit = null),
                        onItemClick = { navController.navigate(Routes.chapterCqQuestions(subjectId, it.id)) },
                        onBack = { navController.popBackStack() },
                        rootCrumb = "বিষয় তালিকা",
                        onCrumbClick = { index -> if (index == 0) navController.popBackStack(Routes.CHAPTER_CQ_SUBJECTS, false) },
                    )
                }
                composable(
                    route = Routes.CHAPTER_CQ_QUESTIONS,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                    // Plan P2b: the Chapter list is the shared Type list; the store is the Chapter adapter, the scope is CHAPTER.
                    val vm: QuestionListViewModel = viewModel(
                        key = "chapter-cq-list-$chapterId",
                        factory = QuestionListViewModel.factory {
                            QuestionListViewModel(
                                topicId = chapterId,
                                repository = ChapterCqQuestionRepositoryAdapter(
                                    store = container.chapterCqQuestionStore,
                                    searchStore = container.chapterCqQuestionStore,
                                    clipboardStore = container.chapterCqQuestionStore,
                                    categoryStore = container.chapterCqQuestionStore,
                                    hierarchy = hierarchy,
                                ),
                                crumbsFlow = hierarchy.observeCrumbs(),
                                categoriesFlow = container.chapterCqQuestionStore.observeCategories().map(CqLegacyEntityBridge::categories),
                                questionTypesFlow = container.chapterCqQuestionStore.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes),
                                scopeSpec = CqScopeSpec.CHAPTER,
                                profile = CqListProfile.CHAPTER,
                                clipboard = container.cardClipboard,
                                concepts = container.chapterCqConcepts,
                                addCategoryAction = { name, color -> container.categories.addChapterCategory(name, color) },
                                savedCqParts = container.savedCqParts,
                            )
                        },
                    )
                    val savedCount by entry.savedStateHandle.getStateFlow(Routes.SAVED_COUNT_KEY, 0).collectAsState()
                    val edited by entry.savedStateHandle.getStateFlow(Routes.EDITED_KEY, false).collectAsState()
                    val pickedQuestions by container.selectedQuestions.items.collectAsState()
                    val pickedChapterKeys = remember(pickedQuestions) {
                        SelectedQuestions.keysOf(pickedQuestions, SelectedQuestions.SCOPE_CHAPTER_CQ)
                    }
                    val savedParts by container.savedCqParts.items.collectAsState()
                    val savedPartIds = remember(savedParts) { savedParts.filter { it.scope == SavedCqPart.CHAPTER_CQ }.map { it.questionId }.toSet() }
                    QuestionListScreen(
                        viewModel = vm,
                        savedCount = savedCount,
                        onSavedShown = { entry.savedStateHandle[Routes.SAVED_COUNT_KEY] = 0 },
                        edited = edited,
                        onEditedShown = { entry.savedStateHandle[Routes.EDITED_KEY] = false },
                        onAdd = { navController.navigate(Routes.chapterCqEditor(subjectId, chapterId)) },
                        onCreateFromFolder = { navController.navigate(Routes.chapterCqImport(subjectId, chapterId)) },
                        onEdit = { group -> QuestionGroupKey.of(group)?.let { navController.navigate(Routes.chapterCqEdit(subjectId, chapterId, it)) } },
                        onDelete = vm::deleteGroup,
                        onCopy = vm::duplicateGroup,
                        imagePipeline = container.imagePipeline,
                        onBack = { navController.popBackStack() },
                        // crumbs: 0 = subject, 1 = this chapter (not tappable). Like Type: the subject name opens the subject list; ← the chapter list.
                        onCrumbClick = { index -> if (index == 0) navController.popBackStack(Routes.CHAPTER_CQ_SUBJECTS, false) },
                        selectedKeys = pickedChapterKeys,
                        // G9: like Type, the counter shows the selection of all lists together.
                        selectedTotal = pickedQuestions.size,
                        onToggleSelected = { key ->
                            container.selectedQuestions.toggle(SelectedQuestionRef(SelectedQuestions.SCOPE_CHAPTER_CQ, key))
                        },
                        onSelectionChange = { keys, on ->
                            container.selectedQuestions.setAll(keys.map { SelectedQuestionRef(SelectedQuestions.SCOPE_CHAPTER_CQ, it) }, on)
                        },
                        onGroupsChanged = {
                            container.selectedQuestions.requestPrune()
                            container.savedCqParts.requestPrune()
                        },
                        clipboard = container.cardClipboard,
                        savedPartQuestionIds = savedPartIds,
                        onToggleSavedPart = container.savedCqParts::toggle,
                        savedScopeName = SavedCqPart.CHAPTER_CQ,
                        savedSubjectId = subjectId,
                        savedContainerId = chapterId,
                        scopeSpec = CqScopeSpec.CHAPTER,
                        onConcept = { group ->
                            QuestionGroupKey.of(group)?.let { navController.navigate(Routes.chapterCqConcept(subjectId, chapterId, it)) }
                        },
                        onAllConcepts = { navController.navigate(Routes.chapterCqConcepts(subjectId, chapterId)) },
                        onContainerConcept = {
                            navController.navigate(Routes.chapterCqConcept(subjectId, chapterId, QuestionGroupKey.ofChapter(chapterId)))
                        },
                        focusKey = listFocus.keyFor(chapterId),
                        onFocusHandled = { listFocus.clear(chapterId) },
                    )
                }
                composable(
                    route = Routes.CHAPTER_CQ_EDITOR,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                    val repository = remember(chapterId) {
                        ChapterCqQuestionRepositoryAdapter(
                            store = container.chapterCqQuestionStore,
                            searchStore = container.chapterCqQuestionStore,
                            clipboardStore = container.chapterCqQuestionStore,
                            categoryStore = container.chapterCqQuestionStore,
                            hierarchy = hierarchy,
                        )
                    }
                    val questionTypesFlow = remember(chapterId) {
                        container.chapterCqQuestionStore.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes)
                    }
                    val categoriesFlow = remember(chapterId) {
                        container.chapterCqQuestionStore.observeCategories().map(CqLegacyEntityBridge::categories)
                    }
                    val vm: QuestionEditorViewModel = viewModel(
                        key = "chapter-cq-editor-$chapterId",
                        factory = QuestionEditorViewModel.factory {
                            QuestionEditorViewModel(
                                topicId = chapterId,
                                repository = repository,
                                draftScope = container.appScope,
                                questionTypesFlow = questionTypesFlow,
                                categoriesFlow = categoriesFlow,
                                duplicateChecker = { text -> container.chapterCq.isDuplicate(chapterId, text) },
                                editorDraftRepository = container.editorDrafts,
                                defaultEditorMode = container.appSettings.defaultEditorMode,
                                addCategoryAction = { name, color -> container.categories.addChapterCategory(name, color) },
                                scopeSpec = CqScopeSpec.CHAPTER,
                                editorHierarchyIds = listOf(subjectId, chapterId),
                            )
                        },
                    )
                    val chapterNameFlow = remember(subjectId, chapterId) {
                        container.chapterCq.observeChapters(subjectId).map { rows ->
                            rows.firstOrNull { it.chapterId == chapterId }?.name
                        }
                    }
                    val chapterName by chapterNameFlow.collectAsState(initial = null)
                    QuestionEditorScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        topicName = chapterName,
                        onSaved = { count ->
                            // G10: like Type, the list shows "N টি প্রশ্ন সংরক্ষিত হয়েছে ✓". The list entry is looked up by route,
                            // so it is found even when the editor was not opened straight from the list.
                            runCatching { navController.getBackStackEntry(Routes.CHAPTER_CQ_QUESTIONS) }.getOrNull()
                                ?.savedStateHandle?.set(Routes.SAVED_COUNT_KEY, count)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                        imageScope = CqScopeSpec.CHAPTER.imageScope,
                        containerLabel = "অধ্যায়",
                        containerLocative = "অধ্যায়ে",
                    )
                }
                composable(
                    route = Routes.CHAPTER_CQ_EDIT,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("groupKey") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                    val repository = remember(chapterId) {
                        ChapterCqQuestionRepositoryAdapter(
                            store = container.chapterCqQuestionStore,
                            searchStore = container.chapterCqQuestionStore,
                            clipboardStore = container.chapterCqQuestionStore,
                            categoryStore = container.chapterCqQuestionStore,
                            hierarchy = hierarchy,
                        )
                    }
                    val questionTypesFlow = remember(chapterId) {
                        container.chapterCqQuestionStore.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes)
                    }
                    val categoriesFlow = remember(chapterId) {
                        container.chapterCqQuestionStore.observeCategories().map(CqLegacyEntityBridge::categories)
                    }
                    val vm: QuestionEditViewModel = viewModel(
                        key = "chapter-cq-edit-$chapterId-$groupKey",
                        factory = QuestionEditViewModel.factory {
                            QuestionEditViewModel(
                                topicId = chapterId,
                                groupKey = groupKey,
                                repository = repository,
                                draftScope = container.appScope,
                                questionTypesFlow = questionTypesFlow,
                                editorDraftRepository = container.editorDrafts,
                                categoriesFlow = categoriesFlow,
                                defaultEditorMode = container.appSettings.defaultEditorMode,
                                addCategoryAction = { name, color -> container.categories.addChapterCategory(name, color) },
                                scopeSpec = CqScopeSpec.CHAPTER,
                                editorHierarchyIds = listOf(subjectId, chapterId),
                            )
                        },
                    )
                    QuestionEditScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        onManageCategories = { navController.navigate(Routes.CHAPTER_CATEGORIES) },
                        onSaved = {
                            // G10: the message goes to the list entry, not to whatever is just below (a detail page opened from search).
                            runCatching { navController.getBackStackEntry(Routes.CHAPTER_CQ_QUESTIONS) }.getOrNull()
                                ?.savedStateHandle?.set(Routes.EDITED_KEY, true)
                            navController.popBackStack()
                        },
                        onBack = { navController.popBackStack() },
                        imageScope = CqScopeSpec.CHAPTER.imageScope,
                    )
                }
                // Plan P4: "ফোল্ডার থেকে প্রশ্ন তৈরি কর" for a chapter. The same CqImportViewModel / CqImportPreviewScreen / QuestionEditorScreen as Type;
                // every Chapter value is passed here, so none of Type's defaults can get in: repository, container id, picture namespace, words, categories.
                composable(
                    route = Routes.CHAPTER_CQ_IMPORT,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                    val repository = remember(chapterId) {
                        ChapterCqQuestionRepositoryAdapter(
                            store = container.chapterCqQuestionStore,
                            searchStore = container.chapterCqQuestionStore,
                            clipboardStore = container.chapterCqQuestionStore,
                            categoryStore = container.chapterCqQuestionStore,
                            hierarchy = hierarchy,
                        )
                    }
                    val vm: CqImportViewModel = viewModel(
                        key = "chapter-cq-import-$chapterId",
                        factory = CqImportViewModel.factory {
                            CqImportViewModel(
                                repository = repository,
                                topicId = chapterId,
                                conceptSaver = container.chapterCqImportConceptSaver,
                                folder = CqImportFolder.folderFor(CqScopeSpec.CHAPTER),
                                // A folder picture goes through the normal image import into the CHAPTER namespace; the same picture (same sha256) is stored once.
                                importPicture = { file ->
                                    container.imagePipeline.importImage(
                                        android.net.Uri.fromFile(file),
                                        CqScopeSpec.CHAPTER.imageScope,
                                        reuseSameDigest = true,
                                    )
                                },
                                isReadable = ImportStorageAccess::isDecodableImage,
                                containerMissingText = "অধ্যায়টি আর পাওয়া যাচ্ছে না।",
                            )
                        }
                    )
                    val chapterNameFlow = remember(subjectId, chapterId) {
                        container.chapterCq.observeChapters(subjectId).map { rows ->
                            rows.firstOrNull { it.chapterId == chapterId }?.name
                        }
                    }
                    val chapterName by chapterNameFlow.collectAsState(initial = null)
com.questionbank.app.ui.question.ImportCategoryScope(container.chapterCqQuestionStore.observeCategories().map(CqLegacyEntityBridge::categories), { n, c -> container.categories.addChapterCategory(n, c) }) {
                    CqImportPreviewScreen(
                        viewModel = vm,
                        imagePipeline = container.imagePipeline,
                        onBack = { navController.popBackStack() },
                        imageScope = CqScopeSpec.CHAPTER.imageScope,
                        onEditQuestion = { index -> navController.navigate(Routes.chapterCqImportEdit(subjectId, chapterId, index)) },
                        containerLabel = "অধ্যায়",
                        containerLocative = "অধ্যায়ে",
                        destinationName = chapterName,
                    )
}
                }

                // The editor opened on one preview question. It writes nothing to the database; "save" hands the edited draft back to the import page.
                composable(
                    route = Routes.CHAPTER_CQ_IMPORT_EDIT,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("index") { type = NavType.IntType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val index = entry.arguments?.getInt("index") ?: 0
                    val importEntry = remember(entry) { runCatching { navController.getBackStackEntry(Routes.CHAPTER_CQ_IMPORT) }.getOrNull() }
                    if (importEntry == null) {
                        androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                    } else {
                        val importVm: CqImportViewModel = viewModel(viewModelStoreOwner = importEntry, key = "chapter-cq-import-$chapterId")
                        val importState by importVm.state.collectAsState()
                        val initial = remember(entry) { importVm.draftOf(index) }
                        if (initial == null) {
                            androidx.compose.runtime.LaunchedEffect(Unit) { navController.popBackStack() }
                        } else {
                            val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                            val repository = remember(chapterId) {
                                ChapterCqQuestionRepositoryAdapter(
                                    store = container.chapterCqQuestionStore,
                                    searchStore = container.chapterCqQuestionStore,
                                    clipboardStore = container.chapterCqQuestionStore,
                                    categoryStore = container.chapterCqQuestionStore,
                                    hierarchy = hierarchy,
                                )
                            }
                            val questionTypesFlow = remember(chapterId) {
                                container.chapterCqQuestionStore.observeQuestionTypes().map(CqLegacyEntityBridge::questionTypes)
                            }
                            val categoriesFlow = remember(chapterId) {
                                container.chapterCqQuestionStore.observeCategories().map(CqLegacyEntityBridge::categories)
                            }
                            val vm: QuestionEditorViewModel = viewModel(
                                key = "chapter-cq-import-edit-$chapterId-$index",
                                factory = QuestionEditorViewModel.factory {
                                    QuestionEditorViewModel(
                                        topicId = chapterId,
                                        repository = repository,
                                        draftScope = container.appScope,
                                        questionTypesFlow = questionTypesFlow,
                                        categoriesFlow = categoriesFlow,
                                        addCategoryAction = { name, color -> container.categories.addChapterCategory(name, color) },
                                        importEdit = ImportEditSession(initial) { edited -> importVm.applyEdit(index, edited) },
                                        scopeSpec = CqScopeSpec.CHAPTER,
                                        editorHierarchyIds = listOf(subjectId, chapterId),
                                    )
                                }
                            )
                            val chapterNameFlow = remember(subjectId, chapterId) {
                                container.chapterCq.observeChapters(subjectId).map { rows ->
                                    rows.firstOrNull { it.chapterId == chapterId }?.name
                                }
                            }
                            val chapterName by chapterNameFlow.collectAsState(initial = null)
                            androidx.compose.runtime.CompositionLocalProvider(
                                LocalImportImageFiles provides ((importState as? ImportPageState.Ready)?.imageFiles ?: emptyMap()),
                            ) {
                                QuestionEditorScreen(
                                    viewModel = vm,
                                    imagePipeline = container.imagePipeline,
                                    topicName = chapterName,
                                    onSaved = { navController.popBackStack() },
                                    onBack = { navController.popBackStack() },
                                    importAiNotes = remember(entry) { importVm.aiNotesOf(index) },
                                    imageScope = CqScopeSpec.CHAPTER.imageScope,
                                    containerLabel = "অধ্যায়",
                                    containerLocative = "অধ্যায়ে",
                                )
                            }
                        }
                    }
                }
                composable(
                    route = Routes.CHAPTER_CQ_DETAIL,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("groupKey") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    val hierarchy = remember(subjectId, chapterId) { ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId) }
                    val repository = remember(chapterId) {
                        ChapterCqQuestionRepositoryAdapter(
                            store = container.chapterCqQuestionStore,
                            searchStore = container.chapterCqQuestionStore,
                            clipboardStore = container.chapterCqQuestionStore,
                            categoryStore = container.chapterCqQuestionStore,
                            hierarchy = hierarchy,
                        )
                    }
                    QuestionDetailScreen(
                        topicId = chapterId,
                        groupKey = groupKey,
                        repository = repository,
                        imagePipeline = container.imagePipeline,
                        onEdit = { navController.navigate(Routes.chapterCqEdit(subjectId, chapterId, groupKey)) },
                        onBack = { navController.popBackStack() },
                        imageScope = CqScopeSpec.CHAPTER.imageScope,
                    )
                }
                composable(
                    route = Routes.CHAPTER_CQ_CONCEPTS,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val vm: ConceptPageViewModel = viewModel(
                        key = "concept-page-chapter_cq-$chapterId",
                        factory = ConceptPageViewModel.factory { ConceptPageViewModel(container.chapterCqConcepts, chapterId) },
                    )
                    ConceptPageScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onOpenCard = { groupKey ->
                            if (QuestionGroupKey.isContainer(groupKey)) {
                                navController.navigate(Routes.chapterCqConcept(subjectId, chapterId, groupKey))
                            } else {
                                listFocus.request(chapterId, groupKey)
                                if (!navController.popBackStack(Routes.CHAPTER_CQ_QUESTIONS, false)) navController.navigate(Routes.chapterCqQuestions(subjectId, chapterId))
                            }
                        },
                        images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.CHAPTER_CQ),
                    )
                }

                composable(
                    route = Routes.CHAPTER_CQ_CONCEPT,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("groupKey") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val subjectId = entry.arguments?.getString("subjectId").orEmpty()
                    val chapterId = entry.arguments?.getString("chapterId").orEmpty()
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    val vm: ConceptWindowViewModel = viewModel(
                        key = "concept-chapter_cq-$groupKey",
                        factory = ConceptWindowViewModel.factory { ConceptWindowViewModel(container.chapterCqConcepts, groupKey) },
                    )
                    ConceptWindowRefreshOnSave(entry, vm)
                    val openEditor = { navController.navigate(Routes.chapterCqConceptEdit(subjectId, chapterId, groupKey)) }
                    val containerName = remember(groupKey) {
                        if (QuestionGroupKey.isContainer(groupKey)) ChapterCqHierarchySource(container.chapterCq, subjectId, chapterId).observeCrumbs() else kotlinx.coroutines.flow.flowOf(emptyList<com.questionbank.app.domain.cq.CqCrumb>())
                    }.collectAsState(emptyList()).value.lastOrNull()?.label
                    ConceptWindowScreen(viewModel = vm, onBack = { navController.popBackStack() }, onAdd = openEditor, onEdit = openEditor, images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.CHAPTER_CQ), containerName = containerName)
                }
                composable(
                    route = Routes.CHAPTER_CQ_CONCEPT_EDIT,
                    arguments = listOf(
                        navArgument("subjectId") { type = NavType.StringType },
                        navArgument("chapterId") { type = NavType.StringType },
                        navArgument("groupKey") { type = NavType.StringType },
                    ),
                ) { entry ->
                    val groupKey = entry.arguments?.getString("groupKey").orEmpty()
                    val vm: ConceptEditorViewModel = viewModel(
                        key = "concept-editor-chapter_cq-$groupKey",
                        factory = ConceptEditorViewModel.factory {
                            ConceptEditorViewModel(
                                container.chapterCqConcepts, container.chapterCqConceptDrafts, groupKey, container.appScope,
                                importImage = { uri -> container.imagePipeline.importImage(uri, com.questionbank.app.media.ImageScope.CHAPTER_CQ) },
                                dropImage = { imageId -> container.imagePipeline.deleteImage(imageId, com.questionbank.app.media.ImageScope.CHAPTER_CQ) },
                            )
                        },
                    )
                    ConceptEditorScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onSaved = { finishConceptEditor(navController) },
                        onManageCategories = { navController.navigate(Routes.CHAPTER_CONCEPT_CATEGORIES) },
                        images = com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.CHAPTER_CQ),
                    )
                }
            }

            navigation(startDestination = Routes.SAVED_HOME, route = Routes.TAB_SAVED) {
                composable(Routes.SAVED_HOME) {
                    val savedCqParts by container.savedCqParts.items.collectAsState()
                    val savedMcqRows by container.savedQuestionRepository.observeAll().collectAsState(initial = emptyList())
                    SavedQuestionsScreen(
                        cqParts = savedCqParts,
                        mcqQuestions = savedMcqRows,
                        onRemoveCq = container.savedCqParts::remove,
                        onRemoveMcq = { bookmarkId ->
                            navScope.launch {
                                try {
                                    container.savedQuestionRepository.remove(bookmarkId)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    android.widget.Toast.makeText(context, "Saved MCQ সরানো যায়নি। আবার চেষ্টা করুন।", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onClearCq = container.savedCqParts::clear,
                        onClearMcq = {
                            navScope.launch {
                                try {
                                    container.savedQuestionRepository.clearAll()
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    android.widget.Toast.makeText(context, "Saved MCQ সরানো যায়নি। আবার চেষ্টা করুন।", android.widget.Toast.LENGTH_LONG).show()
                                }
                            }
                        },
                        onOpenCq = { saved ->
                            val targetTab = if (saved.scope == SavedCqPart.TYPE_CQ) Routes.TAB_TYPE_CQ else Routes.TAB_CHAPTER_CQ
                            navController.navigate(targetTab) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                            val detailRoute = if (saved.scope == SavedCqPart.TYPE_CQ) {
                                Routes.questionDetail(saved.containerId, saved.groupKey)
                            } else {
                                Routes.chapterCqDetail(saved.subjectId, saved.containerId, saved.groupKey)
                            }
                            navController.navigate(detailRoute)
                        },
                    )
                }
            }

            navigation(startDestination = Routes.MCQ_HOME, route = Routes.TAB_MCQ) {
                composable(Routes.MCQ_HOME) { entry ->
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    val savedRows by container.savedQuestionRepository.observeAll().collectAsState(initial = emptyList())
                    val savedMcqIds = remember(savedRows) { savedRows.filter { it.sourceScope == SavedQuestionScope.MCQ }.mapTo(mutableSetOf()) { it.bookmarkId } }
                    McqHomeScreen(
                        viewModel = vm,
                        onAddQuestion = { navController.navigate(Routes.mcqEditor("new")) },
                        onEditQuestion = { id -> navController.navigate(Routes.mcqEditor(id)) },
                        onPractice = { navController.navigate(Routes.MCQ_PRACTICE_SETUP) },
                        onHistory = { navController.navigate(Routes.MCQ_HISTORY) },
                        savedQuestionIds = savedMcqIds,
                        onToggleSaved = { question ->
                            val bookmark = SavedQuestion(
                                bookmarkId = "mcq:${question.id}:MCQ",
                                sourceScope = SavedQuestionScope.MCQ,
                                sourceQuestionId = question.id,
                                sourceContainerId = question.chapter,
                                sourceSubjectId = question.subject,
                                groupKey = question.id,
                                partLabel = "",
                                questionText = question.text,
                                stimulusText = "",
                                subjectName = question.subject,
                                chapterName = question.chapter,
                                typeName = question.questionType,
                                optionA = question.options.getOrElse(0) { "" },
                                optionB = question.options.getOrElse(1) { "" },
                                optionC = question.options.getOrElse(2) { "" },
                                optionD = question.options.getOrElse(3) { "" },
                                correctOption = question.correctOption,
                                explanation = question.explanation,
                                savedAt = System.currentTimeMillis(),
                            )
                            navScope.launch {
                                try {
                                    container.savedQuestionRepository.toggle(bookmark)
                                } catch (cancelled: CancellationException) {
                                    throw cancelled
                                } catch (_: Exception) {
                                    vm.reportError("প্রশ্নটি Saved-এ রাখা যায়নি। আবার চেষ্টা করুন।")
                                }
                            }
                        },
                    )
                }
                composable(
                    route = Routes.MCQ_EDITOR,
                    arguments = listOf(navArgument("questionId") { type = NavType.StringType }),
                ) { entry ->
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    McqEditorScreen(
                        viewModel = vm,
                        questionId = entry.arguments?.getString("questionId").orEmpty(),
                        onBack = { navController.popBackStack() },
                        onSaved = { navController.popBackStack() },
                    )
                }
                composable(Routes.MCQ_PRACTICE_SETUP) {
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    McqPracticeSetupScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onStarted = { navController.navigate(Routes.MCQ_PRACTICE) },
                    )
                }
                composable(Routes.MCQ_PRACTICE) {
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    McqPracticeScreen(
                        viewModel = vm,
                        onExit = { vm.leavePractice(); navController.popBackStack(Routes.MCQ_HOME, false) },
                        onFinished = { navController.navigate(Routes.MCQ_RESULT) { popUpTo(Routes.MCQ_PRACTICE) { inclusive = true } } },
                    )
                }
                composable(Routes.MCQ_RESULT) {
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    McqResultScreen(
                        viewModel = vm,
                        onHome = { navController.popBackStack(Routes.MCQ_HOME, false) },
                        onPracticeAgain = { navController.popBackStack(Routes.MCQ_PRACTICE_SETUP, false) },
                    )
                }
                composable(Routes.MCQ_HISTORY) {
                    val owner = remember(navController) { navController.getBackStackEntry(Routes.TAB_MCQ) }
                    val vm: McqViewModel = viewModel(viewModelStoreOwner = owner, factory = McqViewModel.factory(container.mcqRepository))
                    McqHistoryScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }
            }

            navigation(startDestination = Routes.FILTER_HOME, route = Routes.TAB_FILTER) {
                composable(Routes.FILTER_HOME) {
                    val vm: com.questionbank.app.ui.question.CardFilterViewModel = viewModel(
                        factory = com.questionbank.app.ui.question.CardFilterViewModel.factory {
                            com.questionbank.app.ui.question.CardFilterViewModel(
                                repository = container.cardFilter,
                                observeGroups = { scope, containerId ->
                                    if (scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                        container.typeCqQuestionStore.observeGroups(containerId)
                                    } else {
                                        container.chapterCqQuestionStore.observeGroups(containerId)
                                    }
                                },
                                saveRating = { card, rating ->
                                    val store = if (card.scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                        container.typeCqQuestionStore
                                    } else {
                                        container.chapterCqQuestionStore
                                    }
                                    val key = card.groupKey
                                    store.setCardRating(card.containerId,
                                        key.removePrefix("s-").takeIf { key.startsWith("s-") },
                                        key.removePrefix("q-").takeIf { key.startsWith("q-") }, rating)
                                },
                                deleteCards = { scope, containerId, keys ->
                                    if (scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                        container.typeCqQuestionStore.deleteGroups(containerId, keys)
                                    } else {
                                        container.chapterCqQuestionStore.deleteGroups(containerId, keys).also { deleted ->
                                            // Same rule as the chapter list (K1): deleted cards leave the clipboard.
                                            if (deleted) container.cardClipboard.removeGroups(
                                                com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER_CQ, containerId, keys.toSet())
                                        }
                                    }
                                },
                                saveCategories = { card, group, ids ->
                                    val single = if (group.stimulusId == null) group.subQuestions.singleOrNull()?.id else null
                                    val store = if (card.scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                        container.typeCqQuestionStore
                                    } else {
                                        container.chapterCqQuestionStore
                                    }
                                    (group.stimulusId != null || single != null) &&
                                        store.setStimulusCategories(card.containerId, group.stimulusId, single, ids)
                                },
                            )
                        },
                    )
                    FilterDesignScreen(
                        viewModel = vm,
                        clipboard = container.cardClipboard,
                        cardRepository = { card ->
                            if (card.scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                container.typeCqQuestions
                            } else {
                                ChapterCqQuestionRepositoryAdapter(
                                    store = container.chapterCqQuestionStore,
                                    searchStore = container.chapterCqQuestionStore,
                                    clipboardStore = container.chapterCqQuestionStore,
                                    categoryStore = container.chapterCqQuestionStore,
                                    hierarchy = ChapterCqHierarchySource(container.chapterCq, card.subjectId, card.containerId),
                                )
                            }
                        },
                        selectionStore = container.selectedQuestions,
                        savedCqParts = container.savedCqParts,
                        boardsFlow = remember { container.typeCqQuestionStore.observeBoards() },
                        typeCategoriesFlow = remember { container.typeCqQuestionStore.observeCategories() },
                        chapterCategoriesFlow = remember { container.chapterCqQuestionStore.observeCategories() },
                        imagePipeline = container.imagePipeline,
                        onDetail = { item ->
                            val card = item.card
                            navController.navigate(
                                if (card.scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                    Routes.questionDetail(card.containerId, card.groupKey)
                                } else {
                                    Routes.chapterCqDetail(card.subjectId, card.containerId, card.groupKey)
                                }
                            )
                        },
                        onEdit = { item ->
                            val card = item.card
                            navController.navigate(
                                if (card.scope == com.questionbank.app.domain.search.FilterScope.TYPE_CQ) {
                                    Routes.questionEdit(card.containerId, card.groupKey)
                                } else {
                                    Routes.chapterCqEdit(card.subjectId, card.containerId, card.groupKey)
                                }
                            )
                        },
                    )
                }
            }

                composable(Routes.PROFILE_CONCEPTS) {
                    // Step C5-খ: one window over both sides. Each side gets only its own repository, hierarchy source and picture scope (plan §1.8).
                    val vm: ConceptFilterViewModel = viewModel(
                        factory = ConceptFilterViewModel.factory {
                            ConceptFilterViewModel(
                                memory = container.conceptFilterMemory,
                                typeConcepts = container.typeCqConcepts,
                                chapterConcepts = container.chapterCqConcepts,
                                typeSource = com.questionbank.app.data.repository.TypeCqConceptFilterSource(container.typeCqHierarchy),
                                chapterSource = com.questionbank.app.data.repository.ChapterCqConceptFilterSource(container.chapterCq),
                            )
                        },
                    )
                    ConceptFilterScreen(
                        viewModel = vm,
                        onBack = { navController.popBackStack() },
                        onManageTypeCategories = { navController.navigate(Routes.TYPE_CONCEPT_CATEGORIES) },
                        onManageChapterCategories = { navController.navigate(Routes.CHAPTER_CONCEPT_CATEGORIES) },
                        onOpenCard = { scope, card ->
                            val containerId = card.containerId
                            val subjectId = card.subjectId
                            when (scope) {
                                com.questionbank.app.domain.concept.ConceptFilterScope.TYPE_CQ ->
                                    if (containerId != null && QuestionGroupKey.isContainer(card.groupKey)) {
                                        navController.navigate(Routes.questionConcept(containerId, card.groupKey))
                                    } else if (containerId != null) {
                                        listFocus.request(containerId, card.groupKey)
                                        navController.navigate(Routes.questions(containerId))
                                    }
                                com.questionbank.app.domain.concept.ConceptFilterScope.CHAPTER_CQ ->
                                    if (containerId != null && subjectId != null && QuestionGroupKey.isContainer(card.groupKey)) {
                                        navController.navigate(Routes.chapterCqConcept(subjectId, containerId, card.groupKey))
                                    } else if (containerId != null && subjectId != null) {
                                        listFocus.request(containerId, card.groupKey)
                                        navController.navigate(Routes.chapterCqQuestions(subjectId, containerId))
                                    }
                            }
                        },
                        imagesFor = { scope ->
                            when (scope) {
                                com.questionbank.app.domain.concept.ConceptFilterScope.TYPE_CQ ->
                                    com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.TYPE_CQ)
                                com.questionbank.app.domain.concept.ConceptFilterScope.CHAPTER_CQ ->
                                    com.questionbank.app.ui.concept.ConceptImages(container.imagePipeline, com.questionbank.app.media.ImageScope.CHAPTER_CQ)
                            }
                        },
                    )
                }

                composable(Routes.TYPE_CONCEPT_CATEGORIES) {
                    val vm: ConceptCategoryManageViewModel = viewModel(
                        factory = ConceptCategoryManageViewModel.factory { ConceptCategoryManageViewModel(container.typeCqConcepts) },
                    )
                    ConceptCategoryManageScreen(vm, "Type CQ", onBack = { navController.popBackStack() })
                }

                composable(Routes.CHAPTER_CONCEPT_CATEGORIES) {
                    val vm: ConceptCategoryManageViewModel = viewModel(
                        factory = ConceptCategoryManageViewModel.factory { ConceptCategoryManageViewModel(container.chapterCqConcepts) },
                    )
                    ConceptCategoryManageScreen(vm, "Chapter CQ", onBack = { navController.popBackStack() })
                }

            navigation(startDestination = Routes.PROFILE_HOME, route = Routes.TAB_PROFILE) {
                composable(Routes.PROFILE_HOME) {
                    ProfileScreen(
                        settings = container.appSettings,
                        backupStatus = backupStatusLine(container.backupPrefs),
                        onOpenCategories = { navController.navigate(Routes.PROFILE_CATEGORIES) },
                        onOpenReferences = { navController.navigate(Routes.REFERENCE_HOME) },
                        onOpenConcepts = { navController.navigate(Routes.PROFILE_CONCEPTS) },
                        onOpenFilter = {
                            // Same tab switch as the bottom bar, so Filter keeps its own back stack.
                            navController.navigate(Routes.TAB_FILTER) {
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        },
                        onOpenBackup = { navController.navigate(Routes.BACKUP) },
                        onOpenMedia = { navController.navigate(Routes.MEDIA_LIBRARY) },
                        onOpenSettings = { navController.navigate(Routes.SETTINGS) },
                    )
                }

                composable(Routes.PROFILE_CATEGORIES) {
                    PaperCategoryManagementScreen(repository = container.papers, onBack = { navController.popBackStack() })
                }

                composable(Routes.SETTINGS) {
                    SettingsScreen(settings = container.appSettings, onBack = { navController.popBackStack() })
                }

                composable(Routes.MEDIA_LIBRARY) {
                    ImageLibraryScreen(
                        pipeline = container.imagePipeline,
                        typeImagesFlow = container.media.observeTypeImages(),
                        chapterImagesFlow = container.media.observeChapterImages(),
                        onBack = { navController.popBackStack() },
                    )
                }

                composable(Routes.BACKUP) {
                    val vm: BackupViewModel = viewModel(
                        factory = BackupViewModel.factory { BackupViewModel(container.backup, container.backupPrefs) }
                    )
                    BackupScreen(viewModel = vm, onBack = { navController.popBackStack() })
                }
            }
        }
    }
}

@Composable
private fun AppBottomBar(navController: NavHostController, currentDestination: NavDestination?) {
    val scrollState = rememberScrollState()
    val density = LocalDensity.current
    val selectedTabIndex = TABS.indexOfFirst { tab ->
        currentDestination?.hierarchy?.any { it.route == tab.route } == true
    }
    LaunchedEffect(selectedTabIndex, scrollState.maxValue) {
        if (selectedTabIndex >= 0 && scrollState.viewportSize > 0) {
            val tabWidthPx = with(density) { 72.dp.roundToPx() }
            val itemStart = selectedTabIndex * tabWidthPx
            val itemEnd = itemStart + tabWidthPx
            val visibleStart = scrollState.value
            val visibleEnd = visibleStart + scrollState.viewportSize
            val target = when {
                itemStart < visibleStart -> itemStart
                itemEnd > visibleEnd -> itemEnd - scrollState.viewportSize
                else -> visibleStart
            }.coerceIn(0, scrollState.maxValue)
            if (target != scrollState.value) scrollState.animateScrollTo(target)
        }
    }
    Surface(color = MaterialTheme.colorScheme.surface, modifier = Modifier.fillMaxWidth()) {
        Row(
            modifier = Modifier.fillMaxWidth()
                .windowInsetsPadding(WindowInsets.navigationBars)
                .horizontalScroll(scrollState)
                .height(56.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            TABS.forEach { tab ->
                val selected = currentDestination?.hierarchy?.any { it.route == tab.route } == true
                Column(
                    modifier = Modifier.width(72.dp).fillMaxHeight()
                        .clip(RoundedCornerShape(10.dp))
                        .clickable {
                            navController.navigate(tab.route) {
                                // One back stack per tab: leaving a tab saves where the owner was, coming back restores it.
                                popUpTo(navController.graph.findStartDestination().id) { saveState = true }
                                launchSingleTop = true
                                restoreState = true
                            }
                        }
                        .semantics {
                            role = Role.Tab
                            this.selected = selected
                            contentDescription = tab.label
                        }
                        .padding(horizontal = 2.dp, vertical = 2.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Text(
                        tab.glyph,
                        modifier = Modifier
                            .clip(RoundedCornerShape(8.dp))
                            .background(if (selected) MaterialTheme.colorScheme.primaryContainer else Color.Transparent)
                            .padding(horizontal = 8.dp, vertical = 0.dp),
                        color = if (selected) MaterialTheme.colorScheme.onPrimaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 15.sp,
                    )
                    Text(
                        tab.label,
                        color = if (selected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                        fontSize = 10.sp,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        maxLines = 1,
                        softWrap = false,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
        }
    }
}
