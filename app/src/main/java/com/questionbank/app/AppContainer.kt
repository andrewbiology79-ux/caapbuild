package com.questionbank.app

import android.content.Context
import com.questionbank.app.data.backup.BackupPrefs
import com.questionbank.app.data.backup.BackupService
import com.questionbank.app.data.local.QuestionBankDatabase
import com.questionbank.app.data.local.chapterCqFtsMatch
import com.questionbank.app.data.local.forceFullSync
import com.questionbank.app.data.local.typeCqFtsMatch
import com.questionbank.app.data.repository.TypeCqHierarchyRepositoryImpl
import com.questionbank.app.media.ImageScope
import com.questionbank.app.data.settings.AppSettings
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.data.repository.TypeCqQuestionRepositoryImpl
import com.questionbank.app.data.repository.ChapterCqRepositoryImpl
import com.questionbank.app.data.repository.PaperRepositoryImpl
import com.questionbank.app.data.repository.CategoryRepositoryImpl
import com.questionbank.app.data.repository.MediaRepositoryImpl
import com.questionbank.app.data.repository.TypeCqRepositoryImpl
import com.questionbank.app.data.repository.McqRepositoryImpl
import com.questionbank.app.domain.mcq.McqRepository
import com.questionbank.app.domain.saved.SavedQuestionRepository
import com.questionbank.app.data.repository.SavedQuestionRepositoryImpl
import com.questionbank.app.data.repository.EditorDraftRepositoryImpl
import com.questionbank.app.data.repository.cq.TypeCqQuestionStoreAdapter
import com.questionbank.app.data.repository.cq.ChapterCqQuestionStoreImpl
import com.questionbank.app.data.repository.cq.ChapterCqDraftOwnerGuard
import com.questionbank.app.domain.repository.ChapterCqRepository
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.domain.repository.CategoryRepository
import com.questionbank.app.domain.repository.MediaRepository
import com.questionbank.app.domain.repository.TypeCqRepository
import com.questionbank.app.domain.repository.EditorDraftRepository
import com.questionbank.app.domain.hierarchy.TypeCqHierarchyRepository
import com.questionbank.app.data.repository.ConceptRepositoryImpl
import com.questionbank.app.domain.repository.ConceptRepository
import com.questionbank.app.domain.question.TypeCqQuestionRepository
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

/**
 * Manual dependency container (ADR-002: no DI framework for now).
 *
 * Holds the single physical database. Repositories and use cases (Phase 4) are added here as
 * constructor-injected properties; the UI receives them, and never touches DAOs directly.
 * The database is opened lazily, on first use, not at process start.
 */
class AppContainer(private val appContext: Context) {
    /** Lives as long as the process. Used for draft writes that must not be cancelled when a screen is left. */
    val appScope: CoroutineScope = CoroutineScope(
        SupervisorJob() + Dispatchers.Default + CoroutineExceptionHandler { _, error ->
            // After a restore has been staged the database is closed on purpose; a late draft write must not crash the app.
            if (!databaseClosedForRestore) throw error
        }
    )

    @Volatile
    private var databaseClosedForRestore = false

    private val databaseHolder = lazy { QuestionBankDatabase.create(appContext) }
    val database: QuestionBankDatabase get() = databaseHolder.value

    /** Closes the database for good (until the process restarts). Used only after a restore has been staged. */
    fun closeDatabaseForRestore() {
        databaseClosedForRestore = true
        if (databaseHolder.isInitialized()) databaseHolder.value.close()
    }

    val backupPrefs: BackupPrefs by lazy { BackupPrefs(appContext) }

    /** Theme and text size (preferences, not the database: they are needed at the first frame). */
    val appSettings: AppSettings by lazy { AppSettings(appContext) }

    /** MCQ has its own repository and tables; it never rewrites Type CQ or Chapter CQ question rows. */
    val mcqRepository: McqRepository by lazy {
        McqRepositoryImpl(database.mcqDao()) { database.forceFullSync() }
    }

    /** Independent bookmark library; separate from SelectedQuestionStore used by Create/Paper. */
    val savedQuestionRepository: SavedQuestionRepository by lazy {
        SavedQuestionRepositoryImpl(database.savedQuestionDao()) { database.forceFullSync() }
    }

    /** Existing persistent CQ-part bookmarks (ক/খ); kept compatible with previously saved metadata. */
    val savedCqParts: com.questionbank.app.data.repository.SavedCqPartStore by lazy {
        com.questionbank.app.data.repository.SavedCqPartStore(database.sharedDataDao(), appScope)
    }

    val backup: BackupService by lazy {
        BackupService(
            context = appContext,
            database = { database },
            closeDatabase = { closeDatabaseForRestore() },
            prefs = backupPrefs,
            beforeMediaSnapshot = { imagePipeline.awaitRecoveryReady() },
        )
    }

    val typeCqHierarchy: TypeCqHierarchyRepository by lazy {
        TypeCqHierarchyRepositoryImpl(
            subjects = database.typeCqSubjectDao(),
            chapters = database.typeCqChapterDao(),
            topics = database.typeCqTopicDao(),
            beforeWrite = { database.forceFullSync() },
            // Pictures below a deleted subject: ImagePipeline.deleteImage refuses (false) while another card still uses the picture,
            // so a picture shared with a card outside the deleted subjects stays.
            cleanupImages = { ids ->
                var removed = 0
                for (id in ids) {
                    if (runCatching { imagePipeline.deleteImage(id, ImageScope.TYPE_CQ) }.getOrDefault(false)) removed++
                }
                removed
            },
            afterContentsDeleted = {
                try {
                    selectedQuestions.pruneMissing()
                } finally {
                    savedCqParts.pruneMissing()
                }
            },
        )
    }

    /**
     * Before every question save the writer connection is set to `synchronous=FULL`: each commit is flushed to storage
     * before "saved" is shown, so a power cut or crash right after saving cannot lose the question.
     */

    /** Filter tab (plan F1): cards of both scopes that match a [com.questionbank.app.domain.search.CardFilter]. */
    val cardFilter: com.questionbank.app.domain.search.CardFilterRepository by lazy {
        com.questionbank.app.data.repository.CardFilterRepositoryImpl(database)
    }

    /** One instance serves both doors below, so the question list and the import see the same repository. */
    private val typeCqQuestionsImpl: TypeCqQuestionRepositoryImpl by lazy {
        TypeCqQuestionRepositoryImpl(
            dao = database.typeCqQuestionDao(),
            beforeWrite = { database.forceFullSync() },
            ftsMatch = { topicId, match -> database.typeCqFtsMatch(topicId, match) },
        )
    }

    val typeCqQuestions: TypeCqQuestionRepository by lazy { typeCqQuestionsImpl }

    /** Plan ফ৪-ক: the folder import stores a Type CQ question and its concept through this door. */
    val typeCqImportConceptSaver: com.questionbank.app.domain.cqimport.CqImportConceptSaver by lazy { typeCqQuestionsImpl }

    /** Scope-neutral ports are introduced in Part 1; existing navigation still uses its legacy ViewModels until Part 2. */
    val typeCqQuestionStore by lazy { TypeCqQuestionStoreAdapter(typeCqQuestions, typeCqData) }
    val chapterCqQuestionStore by lazy {
        ChapterCqQuestionStoreImpl(
            dao = database.chapterCqDataDao(),
            sharedDao = database.sharedDataDao(),
            ftsMatch = { chapterId, match -> database.chapterCqFtsMatch(chapterId, match) },
            beforeWrite = { database.forceFullSync() },
            withImageCleanup = { collect, commit ->
                imagePipeline.runMutationWithImageCleanup(ImageScope.CHAPTER_CQ, collect, commit)
            },
        )
    }

    /** Plan ফ৪-খ: the Chapter folder import stores the concept with the card. */
    val chapterCqImportConceptSaver: com.questionbank.app.domain.cqimport.CqImportConceptSaver by lazy { chapterCqQuestionStore }

    /** Separate repositories preserve the Type_CQ / Chapter_CQ write boundary. */
    val typeCqData: TypeCqRepository by lazy { TypeCqRepositoryImpl(database.typeCqReferenceDao(), database.categoryDataDao(), database.sharedDataDao()) { database.forceFullSync() } }
    val chapterCq: ChapterCqRepository by lazy {
        ChapterCqRepositoryImpl(
            dao = database.chapterCqDataDao(),
            beforeWrite = { database.forceFullSync() },
            withCascadeMediaJournal = { collect, commit ->
                imagePipeline.runMutationWithImageCleanup(ImageScope.CHAPTER_CQ, collect, commit)
            },
            afterContentsDeleted = { deletedChapterIds ->
                try {
                    selectedQuestions.pruneMissing()
                } finally {
                    // Clipboard cleanup is synchronous and must still run if selection pruning fails/cancels.
                    cardClipboard.removeContainers(com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER_CQ, deletedChapterIds.toSet())
                }
                savedCqParts.pruneMissing()
            },
        )
    }
    /** Copy / cut clipboard of the Create list (step C). Lives here so it survives a tab change; it is lost when the app process ends. */
    val paperClipboard = kotlinx.coroutines.flow.MutableStateFlow<com.questionbank.app.domain.paper.PaperClipboard?>(null)

    /** The cards picked for a new paper (plan 2026-11-30, step D). Written by the Type CQ / Chapter CQ lists, read by the Create window. */
    val selectedQuestions: com.questionbank.app.data.repository.SelectedQuestionStore by lazy {
        com.questionbank.app.data.repository.SelectedQuestionStore(database.sharedDataDao(), appScope)
    }

    /** Cards copied or cut in the Type CQ list menu, waiting for "পেস্ট করুন". */
    val cardClipboard: com.questionbank.app.data.repository.CardClipboard by lazy {
        com.questionbank.app.data.repository.CardClipboard()
    }

    val papers: PaperRepository by lazy {
        PaperRepositoryImpl(
            dao = database.sharedDataDao(),
            typeDao = database.typeCqQuestionDao(),
            chapterDao = database.chapterCqDataDao(),
            imagePipeline = imagePipeline,
            beforeWrite = { database.forceFullSync() },
        )
    }
    val editorDrafts: EditorDraftRepository by lazy {
        EditorDraftRepositoryImpl(
            dao = database.sharedDataDao(),
            beforeWrite = { database.forceFullSync() },
            ownerExists = { scope, ownerId ->
                ChapterCqDraftOwnerGuard.ownerExistsForScope(database.chapterCqDataDao(), scope, ownerId)
            },
            releaseDraftImages = { scope, imageIds ->
                val imageScope = when (scope) {
                    "type_cq" -> ImageScope.TYPE_CQ
                    "chapter_cq" -> ImageScope.CHAPTER_CQ
                    else -> null
                }
                if (imageScope != null) imageIds.forEach { imageId ->
                    try { imagePipeline.deleteImage(imageId, imageScope) }
                    catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
                    catch (_: Exception) { /* image reference resolver prevents destructive cleanup */ }
                }
            },
        )
    }
    /** Concepts, one repository per scope (step C1-খ). No screen uses them yet. */
    val typeCqConcepts: ConceptRepository by lazy {
        ConceptRepositoryImpl.typeCq(
            dao = database.typeCqConceptDao(),
            media = database.mediaDataDao(),
            beforeWrite = { database.forceFullSync() },
            withImageCleanup = { collect, commit ->
                imagePipeline.runMutationWithImageCleanup(ImageScope.TYPE_CQ, collect, commit)
            },
        )
    }
    val chapterCqConcepts: ConceptRepository by lazy {
        ConceptRepositoryImpl.chapterCq(
            dao = database.chapterCqConceptDao(),
            media = database.mediaDataDao(),
            beforeWrite = { database.forceFullSync() },
            withImageCleanup = { collect, commit ->
                imagePipeline.runMutationWithImageCleanup(ImageScope.CHAPTER_CQ, collect, commit)
            },
        )
    }
    /** The last choice of the Profile concept window (step C5-ক); lives as long as the app process, nothing is stored. */
    val conceptFilterMemory: com.questionbank.app.domain.concept.ConceptFilterMemory by lazy {
        com.questionbank.app.domain.concept.ConceptFilterMemory()
    }
    /**
     * Pictures a concept draft no longer holds are deleted when nothing else uses them: ImagePipeline.deleteImage asks the
     * reference resolver (saved concepts, question drafts and concept drafts) and refuses while any reference is left.
     */
    private fun conceptDraftImageRelease(imageScope: ImageScope): suspend (Set<String>) -> Unit = { imageIds ->
        imageIds.forEach { imageId ->
            try { imagePipeline.deleteImage(imageId, imageScope) }
            catch (cancelled: kotlinx.coroutines.CancellationException) { throw cancelled }
            catch (_: Exception) { /* the resolver keeps a still-used picture; a failed cleanup only leaves an unused row */ }
        }
    }

    /** Unsaved concept-editor drafts, one store per scope (step C3-ক); the picture release is wired in step C3-গ-ক. */
    val typeCqConceptDrafts: com.questionbank.app.domain.repository.ConceptDraftRepository by lazy {
        com.questionbank.app.data.repository.ConceptDraftRepositoryImpl(
            dao = database.sharedDataDao(),
            scope = com.questionbank.app.domain.cq.CqScopeSpec.TYPE,
            cardExists = { groupKey -> typeCqConcepts.cardExists(groupKey) },
            beforeWrite = { database.forceFullSync() },
            releaseDraftImages = conceptDraftImageRelease(ImageScope.TYPE_CQ),
        )
    }
    val chapterCqConceptDrafts: com.questionbank.app.domain.repository.ConceptDraftRepository by lazy {
        com.questionbank.app.data.repository.ConceptDraftRepositoryImpl(
            dao = database.sharedDataDao(),
            scope = com.questionbank.app.domain.cq.CqScopeSpec.CHAPTER,
            cardExists = { groupKey -> chapterCqConcepts.cardExists(groupKey) },
            beforeWrite = { database.forceFullSync() },
            releaseDraftImages = conceptDraftImageRelease(ImageScope.CHAPTER_CQ),
        )
    }
    val categories: CategoryRepository by lazy { CategoryRepositoryImpl(database.categoryDataDao()) { database.forceFullSync() } }
    val media: MediaRepository by lazy { MediaRepositoryImpl(database.mediaDataDao()) { database.forceFullSync() } }

    /** Filesystem media operations are coordinated with the shared operation journal. */
    val imagePipeline: ImagePipeline by lazy { ImagePipeline(appContext, database.mediaDataDao(), database.sharedDataDao()) { database.forceFullSync() } }
}
