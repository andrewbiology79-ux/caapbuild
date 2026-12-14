package com.questionbank.app.ui.concept

import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LifecycleEventEffect
import com.questionbank.app.domain.concept.ConceptEditorPart
import com.questionbank.app.domain.concept.ConceptEditorState
import com.questionbank.app.domain.concept.ConceptPart
import com.questionbank.app.domain.concept.ConceptPartKind
import com.questionbank.app.ui.format.toBengali
import com.questionbank.app.ui.question.EdIcon
import com.questionbank.app.ui.question.EdIconButton
import com.questionbank.app.ui.question.EdIconGlyph
import com.questionbank.app.ui.question.EdTextArea
import com.questionbank.app.ui.question.EdThumbnail
import com.questionbank.app.ui.question.EditorModeTabs
import com.questionbank.app.ui.question.EditorTopBar
import com.questionbank.app.ui.question.RichLatexText
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * The full-screen concept editor of one card (plan §1.4, step C3-খ): heading and body boxes, Minimum / Full, the Σ menu
 * (Full only), the eye, add-box and add-picture buttons, a corner "x" per box, save and cancel with a confirmation.
 * The category is chosen or newly made here; managed on its own page.
 *
 * [onSaved] runs once after a successful save (the caller tells the concept window to read again and goes back);
 * [onBack] runs when the editor is left without saving.
 */
@Composable
fun ConceptEditorScreen(
    viewModel: ConceptEditorViewModel,
    onBack: () -> Unit,
    onSaved: () -> Unit,
    /** The pictures of the card's own scope. Null: the picture buttons stay grey. */
    images: ConceptImages? = null,
    /** Opens the category management page of the card's own scope. */
    onManageCategories: (() -> Unit)? = null,
) {
    var askDiscard by rememberSaveable { mutableStateOf(false) }
    var previewOpen by rememberSaveable { mutableStateOf(false) }
    val editor = viewModel.editor
    val loaded = viewModel.load == ConceptEditorLoad.READY && editor != null
    val dirty = viewModel.hasUnsavedChanges
    val saving = viewModel.saving
    val needsAsk = loaded && dirty && !saving

    // A saved editor goes on to onSaved; a discarded one goes back. This is the only place that leaves the screen after
    // save or discard, so the screen never pops twice.
    LaunchedEffect(viewModel.finished) {
        if (viewModel.finished) {
            if (viewModel.saved) onSaved() else onBack()
        }
    }
    // The last typing is written to the draft whenever the screen stops (home button, another app, ...).
    LifecycleEventEffect(Lifecycle.Event.ON_STOP) { viewModel.flushDraft() }
    val categoryScope = rememberCoroutineScope()
    LifecycleEventEffect(Lifecycle.Event.ON_RESUME) { if (loaded) categoryScope.launch { viewModel.refreshCategories() } }
    BackHandler(enabled = needsAsk) { askDiscard = true }
    BackHandler(enabled = saving) { /* a save in progress is not interrupted */ }

    if (askDiscard) {
        AlertDialog(
            onDismissRequest = { askDiscard = false },
            title = { Text("পরিবর্তন সংরক্ষিত হয়নি") },
            text = { Text("এখন বের হলে আপনার করা পরিবর্তন ও তার ড্রাফট ফেলে দেওয়া হবে। কনসেপ্ট সংরক্ষিত অবস্থায় যেমন আছে তেমনই থাকবে।") },
            confirmButton = {
                TextButton(
                    onClick = {
                        askDiscard = false
                        viewModel.discard()
                    },
                    modifier = Modifier.testTag("concept_ed_discard_confirm"),
                ) { Text("ফেলে দিন") }
            },
            dismissButton = {
                TextButton(onClick = { askDiscard = false }, modifier = Modifier.testTag("concept_ed_discard_cancel")) {
                    Text("সম্পাদনা চালিয়ে যান")
                }
            },
        )
    }

    Scaffold(
        topBar = {
            EditorTopBar(
                title = "কনসেপ্ট সম্পাদনা",
                unsaved = loaded && dirty,
                canUndo = false,
                canRedo = false,
                saving = saving,
                // A save while a picture is still being stored would leave that picture out.
                saveEnabled = ConceptEditorUiRules.canSave(loaded, dirty, saving) && !viewModel.importing,
                onClose = {
                    if (!saving) {
                        if (needsAsk) {
                            askDiscard = true
                        } else {
                            onBack()
                        }
                    }
                },
                onUndo = {},
                onRedo = {},
                onSave = viewModel::save,
                showHistory = false,
            )
        },
    ) { innerPadding ->
        Box(Modifier.fillMaxSize().padding(innerPadding).imePadding()) {
            when (viewModel.load) {
                ConceptEditorLoad.LOADING -> CircularProgressIndicator(Modifier.align(Alignment.Center))
                ConceptEditorLoad.FAILED -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("কনসেপ্ট এডিটর খোলা যায়নি।", color = MaterialTheme.colorScheme.error)
                    TextButton(onClick = viewModel::reload) { Text("আবার চেষ্টা করুন") }
                }
                ConceptEditorLoad.CARD_MISSING -> Column(
                    modifier = Modifier.align(Alignment.Center).padding(24.dp).testTag("concept_ed_card_missing"),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Text("কার্ডটি আর নেই, তাই কনসেপ্ট এডিট করা যাবে না।")
                    TextButton(onClick = onBack) { Text("পিছনে যান") }
                }
                ConceptEditorLoad.READY -> {
                    if (editor != null) {
                        ConceptEditorBody(
                            viewModel = viewModel,
                            state = editor,
                            previewOpen = previewOpen,
                            onTogglePreview = { previewOpen = !previewOpen },
                            images = images,
                            onManageCategories = onManageCategories,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun ConceptEditorBody(
    viewModel: ConceptEditorViewModel,
    state: ConceptEditorState,
    previewOpen: Boolean,
    onTogglePreview: () -> Unit,
    images: ConceptImages?,
    onManageCategories: (() -> Unit)?,
) {
    val cs = MaterialTheme.colorScheme
    val busy = viewModel.saving
    val scroll = rememberScrollState()
    // Which picture box the file picker was opened for (null: a new box). Saveable: the activity may be recreated meanwhile.
    var replaceKey by rememberSaveable { mutableStateOf<String?>(null) }
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        val target = replaceKey
        replaceKey = null
        if (uri != null) {
            if (target == null) viewModel.addPicture(uri) else viewModel.replacePicture(target, uri)
        }
    }
    val pickImage: (String?) -> Unit = { target ->
        replaceKey = target
        picker.launch(arrayOf("image/*"))
    }
    val canPick = images != null && !busy && !viewModel.importing
    var lastCount by remember { mutableIntStateOf(state.parts.size) }
    // A box added by the top-right button lands at the end, possibly off screen: scroll down to it.
    LaunchedEffect(state.parts.size) {
        if (ConceptEditorUiRules.grew(lastCount, state.parts.size)) {
            delay(80)
            scroll.animateScrollTo(scroll.maxValue)
        }
        lastCount = state.parts.size
    }
    Column(
        modifier = Modifier.fillMaxSize().verticalScroll(scroll).padding(horizontal = 12.dp, vertical = 10.dp).testTag("concept_ed_body"),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        EditorModeTabs(
            mode = ConceptEditorUiRules.toUiMode(state.mode),
            enabled = !busy,
            onChange = { viewModel.setMode(ConceptEditorUiRules.toDomainMode(it)) },
        )
        when (ConceptEditorUiRules.draftNotice(viewModel.restoredFromDraft, viewModel.draftIsStale)) {
            ConceptEditorUiRules.DraftNotice.NONE -> {}
            ConceptEditorUiRules.DraftNotice.RESTORED -> NoticeBox(
                "আগের অসংরক্ষিত লেখা ফিরিয়ে আনা হয়েছে।",
                cs.surfaceVariant, cs.onSurfaceVariant, "concept_ed_notice_restored",
            )
            ConceptEditorUiRules.DraftNotice.CONCEPT_CHANGED_ELSEWHERE -> NoticeBox(
                "আপনার ড্রাফট লেখার পর এই কনসেপ্ট অন্য জায়গায় বদলেছে। সংরক্ষণ করলে এখনকার লেখা সেটির জায়গায় বসবে।",
                cs.errorContainer, cs.onErrorContainer, "concept_ed_notice_stale",
            )
        }
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("ক্যাটাগরি", style = MaterialTheme.typography.labelMedium, color = cs.onSurfaceVariant)
            EdConceptCategoryDropdown(
                categories = viewModel.categories,
                current = viewModel.currentCategory,
                enabled = !busy,
                onChoose = viewModel::setCategory,
                create = viewModel::createCategory,
                onManage = onManageCategories,
            )
        }
        // Top right: heading, eye, picture (heading sits to the left of the other two, plan §1.4).
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            EdIconButton(
                EdIcon.HEADING, "হেডিং যোগ করুন", viewModel::addHeading,
                modifier = Modifier.testTag("concept_ed_heading_top"), enabled = !busy, dashed = true,
            )
            EdIconButton(
                EdIcon.EYE, "কনসেপ্টের প্রিভিউ", onTogglePreview,
                modifier = Modifier.testTag("concept_ed_eye"), enabled = !busy, selected = previewOpen,
            )
            EdIconButton(
                EdIcon.IMAGE_ADD, "ছবি যোগ করুন", { pickImage(null) },
                modifier = Modifier.testTag("concept_ed_image_top"), enabled = canPick, dashed = true,
            )
        }
        state.parts.forEachIndexed { index, part ->
            key(part.key) { ConceptEditorBox(viewModel, state, part, index, busy, images, canPick, pickImage) }
        }
        if (viewModel.importing) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.testTag("concept_ed_importing")) {
                CircularProgressIndicator(Modifier.size(18.dp), strokeWidth = 2.dp)
                Text("ছবি যোগ হচ্ছে…", fontSize = 12.sp, color = cs.onSurfaceVariant)
            }
        }
        viewModel.imageError?.let { message ->
            Text(message, color = cs.error, modifier = Modifier.testTag("concept_ed_image_error"))
        }
        if (previewOpen) ConceptEditorPreview(ConceptEditorUiRules.previewParts(state), images)
        viewModel.saveError?.let { message ->
            Text(message, color = cs.error, modifier = Modifier.testTag("concept_ed_error"))
        }
        // Bottom row: heading, picture, add a body box.
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
            EdIconButton(
                EdIcon.HEADING, "হেডিং যোগ করুন", viewModel::addHeading,
                modifier = Modifier.testTag("concept_ed_heading_bottom"), enabled = !busy, dashed = true,
            )
            EdIconButton(
                EdIcon.IMAGE_ADD, "ছবি যোগ করুন", { pickImage(null) },
                modifier = Modifier.testTag("concept_ed_image_bottom"), enabled = canPick, dashed = true,
            )
            EdIconButton(
                EdIcon.PLUS_BOX, "আরেকটি লেখার ঘর যোগ করুন", viewModel::addText,
                modifier = Modifier.testTag("concept_ed_add_text"), enabled = !busy, dashed = true,
            )
        }
        Spacer(Modifier.height(48.dp))
    }
}

@Composable
private fun ConceptEditorBox(
    viewModel: ConceptEditorViewModel,
    state: ConceptEditorState,
    part: ConceptEditorPart,
    index: Int,
    busy: Boolean,
    images: ConceptImages?,
    canPick: Boolean,
    pickImage: (String?) -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    val canRemove = ConceptEditorUiRules.canRemove(state.parts.size, part.kind)
    val number = ConceptEditorUiRules.numberAmongKind(state.parts, index).toBengali()
    when (part.kind) {
        ConceptPartKind.TEXT, ConceptPartKind.HEADING -> {
            val heading = part.kind == ConceptPartKind.HEADING
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    if (heading) "হেডিং $number" else "লেখা $number",
                    style = MaterialTheme.typography.labelMedium,
                    color = cs.onSurfaceVariant,
                )
                Box(Modifier.testTag("concept_ed_box_$index")) {
                    EdTextArea(
                        value = part.text,
                        onValueChange = { next -> viewModel.editText(part.key, next) },
                        enabled = !busy,
                        minHeight = ConceptEditorUiRules.minHeightDp(state.mode, part.kind).dp,
                        placeholder = if (heading) "হেডিং লিখুন" else "কনসেপ্টের লেখা লিখুন",
                        showMathBar = ConceptEditorUiRules.showMathBar(state.mode, part.kind),
                        previewTitle = if (heading) "হেডিং $number প্রিভিউ (KaTeX)" else "লেখা $number প্রিভিউ (KaTeX)",
                        showPreviewToggle = false,
                    )
                    if (canRemove) {
                        ConceptBoxRemoveButton(
                            onClick = { viewModel.remove(part.key) },
                            enabled = !busy,
                            modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).testTag("concept_ed_remove_$index"),
                        )
                    }
                }
            }
        }
        ConceptPartKind.IMAGE -> Box(Modifier.fillMaxWidth().testTag("concept_ed_box_$index"), contentAlignment = Alignment.Center) {
            val imageId = part.imageId
            if (images != null && imageId != null) {
                // The same picture box as the solution editor: replace / export / edit / large preview in Full mode.
                val pictures = state.parts.filter { it.kind == ConceptPartKind.IMAGE && it.imageId != null }
                EdThumbnail(
                    pipeline = images.pipeline,
                    imageId = imageId,
                    imageScope = images.scope,
                    enabled = canPick,
                    onReplace = { pickImage(part.key) },
                    onRemove = { if (canRemove) viewModel.remove(part.key) },
                    fullFeatures = ConceptEditorUiRules.toUiMode(state.mode) == com.questionbank.app.ui.question.EditorMode.FULL,
                    onImageEdited = { newId -> viewModel.usePictureEdit(part.key, newId) },
                    previewImageIds = pictures.mapNotNull { it.imageId },
                    previewIndex = pictures.indexOfFirst { it.key == part.key }.coerceAtLeast(0),
                )
            } else {
                Text("ছবি অনুপলব্ধ", fontSize = 12.sp, color = cs.onSurfaceVariant, modifier = Modifier.padding(24.dp))
                ConceptBoxRemoveButton(
                    onClick = { viewModel.remove(part.key) },
                    enabled = !busy,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).testTag("concept_ed_remove_$index"),
                )
            }
        }
    }
}

/** The small corner "x" of a box. Its own composable because the solution box's button says "solution" in its description. */
@Composable
private fun ConceptBoxRemoveButton(onClick: () -> Unit, enabled: Boolean, modifier: Modifier = Modifier) {
    val cs = MaterialTheme.colorScheme
    Box(
        modifier.size(22.dp).clip(CircleShape)
            .background(if (enabled) Color(0xFFFFE8E8) else cs.surfaceVariant)
            .border(1.dp, Color(0xFFF2B8B8), CircleShape)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = "এই ঘর মুছুন" },
        contentAlignment = Alignment.Center,
    ) { EdIconGlyph(EdIcon.CLOSE, Color(0xFFB42318), Modifier.size(12.dp)) }
}

@Composable
private fun NoticeBox(text: String, container: Color, content: Color, tag: String) {
    Box(
        Modifier.fillMaxWidth()
            .background(container, RoundedCornerShape(8.dp))
            .padding(horizontal = 10.dp, vertical = 8.dp)
            .testTag(tag),
    ) { Text(text, fontSize = 12.sp, color = content) }
}

/** The eye: the concept as a save would store it (the same look as the solution preview card of the question editor). */
@Composable
private fun ConceptEditorPreview(parts: List<ConceptPart>, images: ConceptImages?) {
    val cs = MaterialTheme.colorScheme
    Surface(
        modifier = Modifier.fillMaxWidth().testTag("concept_ed_preview"),
        shape = RoundedCornerShape(14.dp),
        color = Color(0xFFF8FAFF),
        border = BorderStroke(1.dp, Color(0xFFD5D9E2)),
    ) {
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                EdIconGlyph(EdIcon.EYE, Color(0xFF2A3BB0), Modifier.size(16.dp))
                Text("কনসেপ্ট প্রিভিউ (KaTeX)", color = Color(0xFF2A3BB0), fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
            }
            HorizontalDivider(color = Color(0xFFE2E8F0))
            if (parts.isEmpty()) {
                Text("উপরে লিখলে এখানে প্রিভিউ দেখা যাবে।", color = cs.onSurfaceVariant, fontSize = 12.sp)
            } else {
                parts.forEach { part ->
                    when (part.kind) {
                        ConceptPartKind.HEADING -> RichLatexText(
                            part.text.orEmpty(), Modifier.fillMaxWidth().padding(top = 4.dp),
                            color = Color(0xFF1B1F2A), fontWeight = FontWeight.Bold,
                        )
                        ConceptPartKind.TEXT -> RichLatexText(part.text.orEmpty(), Modifier.fillMaxWidth(), color = Color(0xFF1B1F2A))
                        ConceptPartKind.IMAGE -> {
                            val imageId = part.imageId
                            if (images != null && imageId != null) ConceptPicture(images, imageId)
                            else Text("[ছবি]", color = cs.onSurfaceVariant, fontSize = 12.sp)
                        }
                    }
                }
            }
        }
    }
}
