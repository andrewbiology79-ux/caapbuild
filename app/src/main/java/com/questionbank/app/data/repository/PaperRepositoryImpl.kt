package com.questionbank.app.data.repository

import com.questionbank.app.data.local.dao.ChapterCqDataDao
import com.questionbank.app.data.local.dao.PaperSourceRowDb
import com.questionbank.app.data.local.dao.SharedDataDao
import com.questionbank.app.domain.model.PaperCardSummary
import com.questionbank.app.domain.model.PaperCategorySummary
import com.questionbank.app.domain.paper.NewPaperRequest
import com.questionbank.app.domain.paper.PaperEditRequest
import com.questionbank.app.domain.paper.PaperUse
import com.questionbank.app.domain.paper.PaperLabelRules
import com.questionbank.app.domain.paper.SelectedQuestionRef
import com.questionbank.app.domain.paper.SelectedQuestions
import com.questionbank.app.domain.question.QuestionGroupKey
import com.questionbank.app.domain.repository.MissingQuestionException
import com.questionbank.app.domain.model.PaperListSummary
import com.questionbank.app.data.local.dao.TypeCqQuestionDao
import com.questionbank.app.data.local.entity.PaperImagesEntity
import com.questionbank.app.data.local.entity.PaperItemImagesEntity
import com.questionbank.app.data.local.entity.PaperItemOverridesEntity
import com.questionbank.app.data.local.entity.PaperQuestionItemsEntity
import com.questionbank.app.data.local.entity.PaperCategoriesEntity
import com.questionbank.app.data.local.entity.PaperSectionsEntity
import com.questionbank.app.data.local.entity.PapersEntity
import com.questionbank.app.domain.repository.PaperRepository
import com.questionbank.app.domain.repository.PaperValidation
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import java.io.File
import java.util.UUID
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import org.json.JSONObject

private fun isReservedUncategorizedName(name: String): Boolean =
    name.trim() in setOf("অশ্রেণিবদ্ধ", "অশ্রেণীবদ্ধ")

class PaperRepositoryImpl(
    private val dao: SharedDataDao,
    private val typeDao: TypeCqQuestionDao,
    private val chapterDao: ChapterCqDataDao,
    private val imagePipeline: ImagePipeline,
    private val beforeWrite: suspend () -> Unit = {},
    private val clock: () -> Long = { System.currentTimeMillis() },
) : PaperRepository {
    override fun observeCategories() = dao.observePaperCategories()
    override fun observeCategorySummaries() = dao.observePaperCategorySummaries().map { rows ->
        rows.map { PaperCategorySummary(it.categoryId, it.name, it.sortOrder, it.isSystem != 0L, it.paperCount, it.questionCount) }
    }
    override fun observePaperSummaries(categoryId: String) = dao.observePaperListSummaries(categoryId).map { rows ->
        rows.map { PaperListSummary(it.paperId, it.title, it.subjectLine, it.sortOrder, it.questionCount) }
    }
    override fun observeAllPaperSummaries(query: String, categoryId: String?) = dao.observePaperCards(categoryId, query.trim().take(160)).map { rows ->
        rows.map { PaperCardSummary(it.paperId, it.categoryId, it.shortName, it.title, it.subjectLine, it.totalMarks, it.questionCount, it.createdAt) }
    }
    override fun observePapers(categoryId: String) = dao.observePapers(categoryId)
    override fun observeSections(paperId: String) = dao.observePaperSections(paperId)
    override fun observeItems(paperId: String) = dao.observePaperItems(paperId)

    override suspend fun loadSourcePage(scope: String, query: String, limit: Int, after: PaperSourceRowDb?): List<PaperSourceRowDb> {
        require(scope in setOf("ALL", "TYPE_CQ", "CHAPTER_CQ"))
        return dao.paperSourcePage(
            scope = scope,
            query = query.trim().take(160),
            limit = limit.coerceIn(1, 100) + 1,
            afterSubject = after?.subjectName,
            afterChapter = after?.chapterName,
            afterContainer = after?.containerName,
            afterQuestionId = after?.questionId,
            afterScope = after?.scope,
        )
    }

    override suspend fun loadPaper(paperId: String): PapersEntity? = dao.paper(paperId)

    override suspend fun createCategory(name: String): String {
        val clean = name.trim().take(60)
        require(clean.isNotEmpty()) { "ক্যাটাগরির নাম লিখুন" }
        require(!isReservedUncategorizedName(clean)) { "অশ্রেণিবদ্ধ ক্যাটাগরিটি স্থায়ী; এই নামে নতুন ক্যাটাগরি তৈরি করা যাবে না" }
        require(dao.paperCategoryNameExists(clean) == 0) { "এই নামে ক্যাটাগরি আগে থেকেই আছে" }
        beforeWrite()
        val now = clock()
        val id = "paper_category_${UUID.randomUUID()}"
        dao.insertPaperCategory(
            PaperCategoriesEntity(
                paperCategoryId = id, name = clean, description = "", color = "", icon = "",
                sortOrder = dao.nextPaperCategorySortOrder(), isSystem = 0L, createdAt = now, updatedAt = now,
            )
        )
        return id
    }

    override suspend fun createPaper(title: String, categoryId: String): String {
        val clean = title.trim()
        require(clean.isNotEmpty()) { "প্রশ্নপত্রের নাম লিখুন" }
        val categoryName = dao.paperCategoryName(categoryId)
        require(categoryName != null) { "Paper category does not exist" }
        beforeWrite()
        val now = clock()
        val id = "paper_${UUID.randomUUID()}"
        val paper = PapersEntity(
            paperId = id,
            paperCategoryId = categoryId,
            shortName = PaperLabelRules.nextLabel(categoryName, dao.paperShortNamesInCategory(categoryId)),
            title = clean,
            subjectLine = "",
            durationText = "",
            totalMarks = null,
            noteText = "",
            sortOrder = dao.nextPaperSortOrder(categoryId),
            createdAt = now,
            updatedAt = now,
        )
        val section = PaperSectionsEntity("section_${UUID.randomUUID()}", id, "সাধারণ অংশ", 0)
        dao.createPaperWithSection(paper, section)
        return id
    }

    override suspend fun createPaperWithQuestions(request: NewPaperRequest, cards: List<SelectedQuestionRef>): String {
        val title = request.title.trim()
        require(title.isNotEmpty()) { "প্রশ্নপত্রের নাম লিখুন" }
        val totalMarks = request.totalMarks
        require(totalMarks == null || (totalMarks.isFinite() && totalMarks >= 0.0)) { "পূর্ণমান ঠিক নয়" }
        val categoryName = dao.paperCategoryName(request.categoryId)
        require(categoryName != null) { "ক্যাটাগরি পাওয়া যায়নি" }

        // 1. Read every selected card first; a deleted card stops everything before anything is written.
        val loaded = cards.distinct().map { ref -> loadCard(ref) ?: throw MissingQuestionException() }

        val now = clock()
        val paperId = "paper_${UUID.randomUUID()}"
        val sectionId = "section_${UUID.randomUUID()}"
        val itemRows = mutableListOf<PaperQuestionItemsEntity>()
        val imageRows = mutableListOf<PaperImagesEntity>()
        val linkRows = mutableListOf<PaperItemImagesEntity>()
        val copiedFiles = mutableListOf<String>()
        try {
            // 2. Copy the picture files, build the rows (no database write yet).
            buildCardRows(loaded, paperId, sectionId, 0L, now, itemRows, imageRows, linkRows, copiedFiles)
            // 3. One transaction writes the paper, its section, every item and every picture row.
            beforeWrite()
            val paper = PapersEntity(
                paperId = paperId,
                paperCategoryId = request.categoryId,
                shortName = PaperLabelRules.nextLabel(categoryName, dao.paperShortNamesInCategory(request.categoryId)),
                title = title,
                subjectLine = request.subjectLine.trim(),
                durationText = request.durationText.trim(),
                totalMarks = totalMarks,
                noteText = request.noteText.trim(),
                sortOrder = dao.nextPaperSortOrder(request.categoryId),
                createdAt = now,
                updatedAt = now,
            )
            dao.createPaperWithItems(paper, PaperSectionsEntity(sectionId, paperId, "সাধারণ অংশ", 0), itemRows, imageRows, linkRows)
            return paperId
        } catch (error: Exception) {
            // Nothing was committed: remove the copied picture files again.
            copiedFiles.forEach { path -> runCatching { imagePipeline.deletePaperStorageAsset(path) } }
            throw error
        }
    }

    /**
     * Builds the item, picture and link rows of full CQ cards (copies the picture files; nothing is written to the database).
     * The caller owns the lists, so that it can remove the copied files again when a later step fails. Item sort orders start at [firstSortOrder].
     */
    private suspend fun buildCardRows(
        loaded: List<LoadedCard>,
        paperId: String,
        sectionId: String?,
        firstSortOrder: Long,
        now: Long,
        itemRows: MutableList<PaperQuestionItemsEntity>,
        imageRows: MutableList<PaperImagesEntity>,
        linkRows: MutableList<PaperItemImagesEntity>,
        copiedFiles: MutableList<String>,
    ) {
        loaded.forEachIndexed { index, card ->
            val itemId = "paper_item_${UUID.randomUUID()}"
            val anchorId = card.parts.first().source.questionId
            itemRows += PaperQuestionItemsEntity(
                itemId = itemId,
                paperId = paperId,
                sectionId = sectionId,
                typeCqQuestionId = anchorId.takeIf { card.scope == SelectedQuestions.SCOPE_TYPE_CQ },
                chapterCqQuestionId = anchorId.takeIf { card.scope == SelectedQuestions.SCOPE_CHAPTER_CQ },
                snapshotJson = PaperSnapshotCodec.encodeCard(card.parts.map { CardPartSnapshot(it.source, it.solutions) }),
                sortOrder = firstSortOrder + index,
                marksOverride = null,
                createdAt = now,
            )
            val sourceImages = mutableListOf<Triple<String, String, Long>>()
            card.stimulusImages.sortedBy { it.third }.forEach { sourceImages += it }
            card.parts.forEach { part ->
                part.solutionRows.forEachIndexed { solutionIndex, row ->
                    val solutionImageId = row.third
                    if (row.first.equals("IMAGE", true) && solutionImageId != null) {
                        sourceImages.add(Triple(solutionImageId, "SOLUTION", solutionIndex.toLong()))
                    }
                }
            }
            sourceImages.forEachIndexed { position, sourceImage ->
                val paperImageId = "paper_image_${UUID.randomUUID()}"
                val asset = imagePipeline.copyImageToPaperStorage(
                    imageId = sourceImage.first,
                    scope = if (card.scope == SelectedQuestions.SCOPE_TYPE_CQ) ImageScope.TYPE_CQ else ImageScope.CHAPTER_CQ,
                    paperImageId = paperImageId,
                ) ?: error("প্রশ্নের সঙ্গে যুক্ত একটি ছবি পাওয়া যায়নি")
                copiedFiles += asset.relativePath
                imageRows += PaperImagesEntity(
                    paperImageId = paperImageId,
                    relativePath = asset.relativePath,
                    mimeType = asset.mimeType,
                    width = asset.width,
                    height = asset.height,
                    byteSize = asset.byteSize,
                    sha256 = asset.sha256,
                    createdAt = now,
                )
                val placement = when (sourceImage.second) {
                    "TOP" -> "STIMULUS_TOP"
                    "BOTTOM" -> "STIMULUS_BOTTOM"
                    "SOLUTION" -> "SOLUTION"
                    else -> error("অজানা ছবির অবস্থান")
                }
                linkRows += PaperItemImagesEntity(itemId, paperImageId, position.toLong(), placement)
            }
        }
    }

    private class LoadedPart(
        val source: PaperSourceRowDb,
        val solutionRows: List<Triple<String, String?, String?>>,
    ) {
        val solutions: List<Pair<String, String?>> get() = solutionRows.map { it.first to it.second }
    }

    private class LoadedCard(
        val scope: String,
        val parts: List<LoadedPart>,
        val stimulusImages: List<Triple<String, String, Long>>,
    )

    /** One selected card with all its parts in ক, খ, গ, ঘ order; null when the card (or all its questions) no longer exists. */
    private suspend fun loadCard(ref: SelectedQuestionRef): LoadedCard? {
        val type = ref.scope == SelectedQuestions.SCOPE_TYPE_CQ
        if (!type && ref.scope != SelectedQuestions.SCOPE_CHAPTER_CQ) return null
        val ids: List<String> = when (val parsed = QuestionGroupKey.parse(ref.key)) {
            is QuestionGroupKey.Parsed.Stimulus ->
                if (type) typeDao.questionIdsOfStimulus(parsed.id) else chapterDao.questionIdsOfStimulus(parsed.id)
            is QuestionGroupKey.Parsed.Single -> listOf(parsed.id)
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> return null
            null -> return null
        }
        val sources = ids.mapNotNull { id -> if (type) typeDao.paperSource(id) else chapterDao.paperSource(id) }
        if (sources.isEmpty()) return null
        // the order of the parts: ক, খ, গ, ঘ (anything else after them, in the order the database gave)
        val ordered = sources.withIndex().sortedWith(compareBy({ labelOrder(it.value.label) }, { it.index })).map { it.value }
        val parts = ordered.map { source ->
            val rows = if (type) typeDao.solutionParts(source.questionId).map { Triple(it.partType, it.textContent, it.imageId) }
            else chapterDao.solutionParts(source.questionId).map { Triple(it.partType, it.textContent, it.imageId) }
            LoadedPart(source, rows)
        }
        val stimulusId = ordered.first().stimulusId
        val stimulusImages = if (stimulusId == null) emptyList() else if (type) {
            typeDao.stimulusImagesFor(stimulusId).map { Triple(it.imageId, it.placement, it.position) }
        } else {
            chapterDao.stimulusImages(stimulusId).map { Triple(it.imageId, it.placement, it.position) }
        }
        return LoadedCard(ref.scope, parts, stimulusImages)
    }

    override suspend fun totalMarksOfCards(cards: List<SelectedQuestionRef>): Double =
        cards.distinct().sumOf { ref -> runCatching { marksOfCard(ref) }.getOrDefault(0.0) }

    private suspend fun marksOfCard(ref: SelectedQuestionRef): Double {
        val type = ref.scope == SelectedQuestions.SCOPE_TYPE_CQ
        if (!type && ref.scope != SelectedQuestions.SCOPE_CHAPTER_CQ) return 0.0
        val ids: List<String> = when (val parsed = QuestionGroupKey.parse(ref.key)) {
            is QuestionGroupKey.Parsed.Stimulus ->
                if (type) typeDao.questionIdsOfStimulus(parsed.id) else chapterDao.questionIdsOfStimulus(parsed.id)
            is QuestionGroupKey.Parsed.Single -> listOf(parsed.id)
            is QuestionGroupKey.Parsed.Topic, is QuestionGroupKey.Parsed.Chapter, is QuestionGroupKey.Parsed.ShortCard -> return 0.0
            null -> return 0.0
        }
        return ids.sumOf { id ->
            val source = if (type) typeDao.paperSource(id) else chapterDao.paperSource(id)
            source?.marks?.takeIf { it.isFinite() && it > 0.0 } ?: 0.0
        }
    }

    private fun labelOrder(label: String): Int = when (label.trim()) { "ক" -> 0; "খ" -> 1; "গ" -> 2; "ঘ" -> 3; else -> 9 }

    override suspend fun renameCategory(categoryId: String, name: String): Boolean {
        val clean = name.trim().take(60)
        if (clean.isEmpty() || categoryId == PaperRepository.DEFAULT_CATEGORY_ID || isReservedUncategorizedName(clean)) return false
        if (dao.paperCategoryNameExists(clean) > 0) {
            val current = dao.allPaperCategories().firstOrNull { it.paperCategoryId == categoryId }
            if (current?.name?.trim()?.equals(clean, ignoreCase = true) != true) return false
        }
        beforeWrite()
        return runCatching { dao.renamePaperCategoryAndLabels(categoryId, clean, clock()) }.getOrDefault(false)
    }

    override suspend fun deleteCategoryAndContents(categoryId: String): Boolean =
        deleteCategoriesAndContents(listOf(categoryId)) == 1

    override suspend fun deleteCategoriesAndContents(categoryIds: List<String>): Int {
        if (categoryIds.isEmpty() || categoryIds.all { it == PaperRepository.DEFAULT_CATEGORY_ID }) return 0
        beforeWrite()
        val deleted = dao.deletePaperCategoriesWithPapers(categoryIds.filter { it != PaperRepository.DEFAULT_CATEGORY_ID })
        if (deleted > 0) collectOrphanMedia()
        return deleted
    }

    override suspend fun reorderCategories(orderedCategoryIds: List<String>): Boolean {
        beforeWrite()
        return dao.reorderPaperCategories(orderedCategoryIds, clock())
    }

    override suspend fun deletePapersByIds(paperIds: List<String>): Int {
        if (paperIds.isEmpty()) return 0
        beforeWrite()
        val deleted = dao.deletePapers(paperIds)
        if (deleted > 0) collectOrphanMedia()
        return deleted
    }

    override suspend fun movePapers(paperIds: List<String>, categoryId: String): Int {
        if (paperIds.isEmpty()) return 0
        beforeWrite()
        return dao.movePapersToCategory(paperIds, categoryId, clock())
    }

    override suspend fun duplicatePapers(paperIds: List<String>, categoryId: String): List<String> {
        if (paperIds.isEmpty()) return emptyList()
        beforeWrite()
        return dao.duplicatePapersInto(paperIds, categoryId, clock())
    }

    override suspend fun deletePaper(paperId: String): Boolean {
        if (dao.paperExists(paperId) == 0) return false
        beforeWrite()
        val deleted = dao.deletePaper(paperId) == 1
        if (deleted) collectOrphanMedia()
        return deleted
    }

    override suspend fun addSection(paperId: String, title: String): String {
        require(dao.paperExists(paperId) == 1) { "প্রশ্নপত্র পাওয়া যায়নি" }
        val clean = title.trim().ifBlank { "নতুন অংশ" }
        val id = "section_${UUID.randomUUID()}"
        beforeWrite()
        dao.insertPaperSection(PaperSectionsEntity(id, paperId, clean, dao.nextSectionSortOrder(paperId)))
        return id
    }

    override suspend fun moveSection(paperId: String, sectionId: String, direction: Int): Boolean {
        if (direction !in setOf(-1, 1)) return false
        val rows = dao.observePaperSections(paperId).first()
        val current = rows.indexOfFirst { it.sectionId == sectionId }
        val target = current + direction
        if (current < 0 || target !in rows.indices) return false
        val reordered = rows.toMutableList().apply { add(target, removeAt(current)) }
        beforeWrite()
        dao.reorderPaperSections(paperId, reordered)
        return true
    }

    override suspend fun deleteEmptySection(paperId: String, sectionId: String): Boolean {
        if (dao.sectionBelongsToPaper(sectionId, paperId) == 0) return false
        if (dao.countItemsInPaperSection(sectionId, paperId) != 0) return false
        beforeWrite()
        return dao.deleteEmptyPaperSection(sectionId, paperId) == 1
    }

    override suspend fun renamePaper(paperId: String, title: String): Boolean {
        val clean = title.trim()
        if (clean.isEmpty()) return false
        beforeWrite()
        return dao.renamePaper(paperId, clean, clock()) == 1
    }

    override suspend fun updatePaperMetadata(
        paperId: String,
        subjectLine: String,
        durationText: String,
        noteText: String,
        totalMarks: Double?,
    ): Boolean {
        if (totalMarks != null && (!totalMarks.isFinite() || totalMarks < 0.0)) return false
        beforeWrite()
        return dao.updatePaperMetadata(paperId, subjectLine.trim(), durationText.trim(), noteText.trim(), totalMarks, clock()) == 1
    }

    override suspend fun addQuestionSnapshot(
        paperId: String,
        sectionId: String?,
        scope: String,
        questionId: String,
    ): Boolean {
        require(scope == "TYPE_CQ" || scope == "CHAPTER_CQ") { "অজানা প্রশ্নের ধরন" }
        val source = (if (scope == "TYPE_CQ") typeDao.paperSource(questionId) else chapterDao.paperSource(questionId))
            ?: return false
        require(source.scope == scope) { "প্রশ্নের scope মেলেনি" }
        val itemId = "paper_item_${UUID.randomUUID()}"
        val solutionRows = if (scope == "TYPE_CQ") {
            typeDao.solutionParts(questionId).map { Triple(it.partType, it.textContent, it.imageId) }
        } else {
            chapterDao.solutionParts(questionId).map { Triple(it.partType, it.textContent, it.imageId) }
        }
        val solutionText = solutionRows.map { it.first to it.second }
        val snapshot = PaperSnapshotCodec.encode(source, solutionText)
        val now = clock()
        val item = PaperQuestionItemsEntity(
            itemId = itemId,
            paperId = paperId,
            sectionId = sectionId,
            typeCqQuestionId = questionId.takeIf { scope == "TYPE_CQ" },
            chapterCqQuestionId = questionId.takeIf { scope == "CHAPTER_CQ" },
            snapshotJson = snapshot,
            sortOrder = dao.nextItemSortOrder(paperId, sectionId),
            marksOverride = null,
            createdAt = now,
        )
        val sourceImages = mutableListOf<Triple<String, String, Long>>()
        source.stimulusId?.let { stimulusId ->
            val rows = if (scope == "TYPE_CQ") typeDao.stimulusImagesFor(stimulusId).map { Triple(it.imageId, it.placement, it.position) }
                else chapterDao.stimulusImages(stimulusId).map { Triple(it.imageId, it.placement, it.position) }
            rows.sortedBy { it.third }.forEach { sourceImages += it }
        }
        solutionRows.forEachIndexed { index, row ->
            val solutionImageId = row.third
            if (row.first.equals("IMAGE", true) && solutionImageId != null) {
                sourceImages.add(Triple(solutionImageId, "SOLUTION", index.toLong()))
            }
        }

        val paperImageRows = mutableListOf<PaperImagesEntity>()
        val paperItemImageRows = mutableListOf<PaperItemImagesEntity>()
        val copiedFiles = mutableListOf<String>()
        return try {
            sourceImages.forEachIndexed { position, sourceImage ->
                val paperImageId = "paper_image_${UUID.randomUUID()}"
                val asset = imagePipeline.copyImageToPaperStorage(
                    imageId = sourceImage.first,
                    scope = if (scope == "TYPE_CQ") ImageScope.TYPE_CQ else ImageScope.CHAPTER_CQ,
                    paperImageId = paperImageId,
                ) ?: error("প্রশ্নের সঙ্গে যুক্ত একটি ছবি পাওয়া যায়নি")
                copiedFiles += asset.relativePath
                paperImageRows += PaperImagesEntity(
                    paperImageId = paperImageId,
                    relativePath = asset.relativePath,
                    mimeType = asset.mimeType,
                    width = asset.width,
                    height = asset.height,
                    byteSize = asset.byteSize,
                    sha256 = asset.sha256,
                    createdAt = now,
                )
                val placement = when (sourceImage.second) {
                    "TOP" -> "STIMULUS_TOP"
                    "BOTTOM" -> "STIMULUS_BOTTOM"
                    "SOLUTION" -> "SOLUTION"
                    else -> error("অজানা ছবির অবস্থান")
                }
                paperItemImageRows += PaperItemImagesEntity(itemId, paperImageId, position.toLong(), placement)
            }
            beforeWrite()
            val result = dao.addSnapshotItemWithAssets(item, paperImageRows, paperItemImageRows)
            if (!result) copiedFiles.forEach { path -> imagePipeline.deletePaperStorageAsset(path) }
            result
        } catch (error: Exception) {
            copiedFiles.forEach { path -> runCatching { imagePipeline.deletePaperStorageAsset(path) } }
            throw error
        }
    }

    override suspend fun addSnapshotItem(item: PaperQuestionItemsEntity): Boolean {
        beforeWrite()
        return dao.addSnapshotItem(item)
    }

    override suspend fun updateItemMarks(paperId: String, itemId: String, marks: Double?): Boolean {
        if (marks != null && (!marks.isFinite() || marks < 0.0)) return false
        beforeWrite()
        return dao.updatePaperItemMarks(itemId, paperId, marks) == 1
    }

    override suspend fun removeItem(paperId: String, itemId: String): Boolean {
        if (dao.paperItem(itemId)?.paperId != paperId) return false
        beforeWrite()
        val removed = dao.deletePaperItem(itemId, paperId) == 1
        if (removed) collectOrphanMedia()
        return removed
    }

    override suspend fun updateItemOverride(
        paperId: String,
        itemId: String,
        questionText: String?,
        stimulusText: String?,
        shortAnswer: String?,
        solutionJson: String?,
    ): Boolean {
        if (dao.paperItem(itemId)?.paperId != paperId) return false
        beforeWrite()
        dao.replacePaperItemOverride(
            PaperItemOverridesEntity(itemId, questionText, stimulusText, shortAnswer, solutionJson, null, clock())
        )
        return true
    }

    override suspend fun loadItemOverride(itemId: String): PaperItemOverridesEntity? = dao.paperItemOverride(itemId)

    override suspend fun loadItemImages(itemId: String): List<PaperImagesEntity> = dao.paperItemImageAssets(itemId)

    override suspend fun loadItemImageLinks(itemId: String): List<PaperItemImagesEntity> = dao.paperItemImages(itemId)

    override suspend fun moveItem(paperId: String, itemId: String, direction: Int): Boolean {
        if (direction !in setOf(-1, 1)) return false
        val allRows = dao.observePaperItems(paperId).first()
        val targetRow = allRows.firstOrNull { it.itemId == itemId } ?: return false
        val sameSection = allRows.filter { it.sectionId == targetRow.sectionId }
        val current = sameSection.indexOfFirst { it.itemId == itemId }
        val target = current + direction
        if (current < 0 || target !in sameSection.indices) return false
        val reordered = sameSection.toMutableList().apply { add(target, removeAt(current)) }
        beforeWrite()
        dao.reorderPaperItems(paperId, targetRow.sectionId, reordered)
        return true
    }

    override suspend fun collectOrphanMedia(): Int {
        val rows = dao.unreferencedPaperImages()
        var cleaned = 0
        rows.forEach { row ->
            val fileRemoved = runCatching { imagePipeline.deletePaperStorageAsset(row.relativePath) }.getOrDefault(false)
            if (fileRemoved) {
                beforeWrite()
                if (dao.deleteUnreferencedPaperImage(row.paperImageId) == 1) cleaned++
            }
        }
        // Recover files copied before a DB insert committed (e.g. process death in the copy/insert gap).
        val knownPaths = dao.allPaperImages().map { it.relativePath }.toSet()
        cleaned += imagePipeline.collectUntrackedPaperFiles(knownPaths)
        return cleaned
    }

    override suspend fun addCardsToPaper(paperId: String, cards: List<SelectedQuestionRef>): List<String> {
        val distinctCards = cards.distinct()
        if (distinctCards.isEmpty()) return emptyList()
        if (dao.paper(paperId) == null) return emptyList()
        val sectionId = dao.paperSectionsOf(paperId).firstOrNull()?.sectionId

        // 1. Read every card first; a deleted card stops everything before anything is written.
        val loaded = distinctCards.map { ref -> loadCard(ref) ?: throw MissingQuestionException() }

        val now = clock()
        val itemRows = mutableListOf<PaperQuestionItemsEntity>()
        val imageRows = mutableListOf<PaperImagesEntity>()
        val linkRows = mutableListOf<PaperItemImagesEntity>()
        val copiedFiles = mutableListOf<String>()
        try {
            // 2. Copy the picture files, build the rows (no database write yet). The new cards go after the last one.
            buildCardRows(loaded, paperId, sectionId, dao.nextItemSortOrder(paperId, sectionId), now, itemRows, imageRows, linkRows, copiedFiles)
            // 3. One transaction writes every item and picture row.
            beforeWrite()
            val added = dao.addCardItemsWithAssets(paperId, itemRows, imageRows, linkRows)
            if (!added) {
                copiedFiles.forEach { path -> runCatching { imagePipeline.deletePaperStorageAsset(path) } }
                return emptyList()
            }
            return itemRows.map { it.itemId }
        } catch (error: Exception) {
            // Nothing was committed: remove the copied picture files again.
            copiedFiles.forEach { path -> runCatching { imagePipeline.deletePaperStorageAsset(path) } }
            throw error
        }
    }

    override suspend fun savePaperEdits(paperId: String, request: PaperEditRequest): Boolean {
        beforeWrite()
        val saved = dao.applyPaperEdits(paperId, request, clock())
        if (saved && request.removedItemIds.isNotEmpty()) collectOrphanMedia()
        return saved
    }

    override suspend fun loadPaperUsesOfQuestions(questionIds: List<String>): List<PaperUse> =
        questionIds.filter { it.isNotBlank() }.distinct()
            .flatMap { id -> dao.papersUsingQuestion(id, "\"questionId\":\"$id\"") }
            .distinctBy { it.paperId }
            .map { PaperUse(it.paperId, it.shortName, it.title) }

    override suspend fun validatePaper(paperId: String): PaperValidation {
        val paper = dao.paper(paperId)
        if (paper == null) return PaperValidation(false, 0, 0.0, listOf("প্রশ্নপত্র পাওয়া যায়নি"))
        val rows = dao.observePaperItems(paperId).first()
        val issues = mutableListOf<String>()
        if (paper.title.isBlank()) issues += "প্রশ্নপত্রের শিরোনাম নেই"
        if (rows.isEmpty()) issues += "কমপক্ষে একটি প্রশ্ন যোগ করুন"
        var marks = 0.0
        rows.forEach { item ->
            val override = dao.paperItemOverride(item.itemId)
            val itemMarks = item.marksOverride ?: override?.marksOverride ?: PaperSnapshotCodec.marks(item.snapshotJson)
            if (!itemMarks.isFinite()) {
                issues += "একটি প্রশ্নের নম্বর বৈধ finite সংখ্যা নয়"
            } else if (itemMarks < 0.0) {
                issues += "একটি প্রশ্নের নম্বর ঋণাত্মক"
            } else {
                marks += itemMarks
            }
            runCatching {
                val json = JSONObject(item.snapshotJson)
                require(json.getInt("schemaVersion") in 1..PaperSnapshotCodec.CURRENT_SCHEMA_VERSION)
                require((override?.questionTextOverride ?: json.optString("question")).isNotBlank())
                override?.solutionJsonOverride?.takeIf { it.isNotBlank() }?.let { raw ->
                    val validObject = runCatching { JSONObject(raw) }.isSuccess
                    val validArray = runCatching { org.json.JSONArray(raw) }.isSuccess
                    require(validObject || validArray) { "Invalid solution override JSON" }
                }
            }.onFailure { issues += "একটি প্রশ্নের snapshot বা override পড়া যাচ্ছে না" }
            dao.paperItemImageAssets(item.itemId).forEach { image ->
                if (!imagePipeline.verifyPaperStorageAsset(image.relativePath, image.sha256)) {
                    issues += "একটি Paper snapshot ছবি অনুপস্থিত বা নষ্ট (${image.paperImageId})"
                }
            }
        }
        if (!marks.isFinite()) {
            issues += "প্রশ্নগুলোর যোগফল finite সংখ্যার সীমা অতিক্রম করেছে"
        }
        if (paper.totalMarks != null && !paper.totalMarks.isFinite()) {
            issues += "ঘোষিত মোট নম্বর বৈধ finite সংখ্যা নয়"
        } else if (paper.totalMarks != null && marks.isFinite() && kotlin.math.abs(paper.totalMarks - marks) > 0.01) {
            issues += "ঘোষিত মোট নম্বর ও প্রশ্নগুলোর যোগফল মেলেনি"
        }
        return PaperValidation(issues.isEmpty(), rows.size, marks, issues.distinct())
    }
}
