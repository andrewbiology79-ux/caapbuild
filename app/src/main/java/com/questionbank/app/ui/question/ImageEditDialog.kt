package com.questionbank.app.ui.question

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Color as AndroidColor
import android.graphics.Matrix
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.FilterChip
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.foundation.border
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.questionbank.app.media.ImagePipeline
import com.questionbank.app.media.ImageScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.max
import kotlin.math.roundToInt

private enum class ImageScanMode { ORIGINAL, CLEAN_GRAY, BLACK_WHITE }
private enum class CropSide(val label: String) { TOP("উপর"), BOTTOM("নিচ"), LEFT("বাম"), RIGHT("ডান") }

/** One tap on a crop − / + button moves the edge by this many percent (holding the button repeats the same step). */
private const val CROP_STEP = 0.30f
/** The pen width range shown to the user, in pixels of the picture. */
private const val BRUSH_MIN_PX = 1f
private const val BRUSH_MAX_PX = 100f
/** The picture window takes this share of the screen height and stays fixed; only the options below it scroll. */
private const val VIEWPORT_SCREEN_SHARE = 0.35f
/** One tap on a filter − / + button moves the value by this much (point 30); holding repeats the same step. */
private const val FILTER_STEP = 0.30f

private fun baseKeyOf(rotation: Int, scan: ImageScanMode, filters: ImageFilters): String = "$rotation|${scan.name}|$filters"

/**
 * Picture editor. Layout: a ribbon (undo, redo, size, resize), the picture in a fixed window (zoom and move), a zoom row,
 * then folding bars (crop, filters, draw, rotate) that scroll. Full screen: Back (left of undo) asks before leaving, the tick (right of resize) saves.
 * Order of work when saving: rotate -> scan mode -> filters -> drawing -> crop -> resize.
 */
@Composable
internal fun ImageEditDialog(
    pipeline: ImagePipeline,
    imageId: String,
    imageScope: ImageScope,
    onDismiss: () -> Unit,
    onSaved: (String) -> Unit,
) {
    val scope = rememberCoroutineScope()
    val sourceState = remember(imageId) { mutableStateOf<Bitmap?>(null) }
    val previewState = remember(imageId) { mutableStateOf<Bitmap?>(null) }
    // The full (rotated + scan-mode + filtered) picture shown while editing. It never shrinks: the cut part is only shaded on top of it.
    val baseState = remember(imageId) { mutableStateOf<Bitmap?>(null) }
    // Which rotation / scan mode / filters the base picture above was made for (so a stale one is never used for Save).
    var baseKey by remember(imageId) { mutableStateOf("") }
    var loading by remember(imageId) { mutableStateOf(true) }
    var saving by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var rotation by remember(imageId) { mutableStateOf(0) }
    var top by remember(imageId) { mutableStateOf(0f) }
    var bottom by remember(imageId) { mutableStateOf(0f) }
    var left by remember(imageId) { mutableStateOf(0f) }
    var right by remember(imageId) { mutableStateOf(0f) }
    var scan by remember(imageId) { mutableStateOf(ImageScanMode.ORIGINAL) }
    var filters by remember(imageId) { mutableStateOf(ImageFilters()) }
    // Resize target (0 = keep size). Applied after rotate/crop/scan; the whole picture is scaled to exactly this size (it may stretch).
    var targetW by remember(imageId) { mutableStateOf(0) }
    var targetH by remember(imageId) { mutableStateOf(0) }
    // Drawing (pen): the strokes (in the picture's own proportions), the stroke being drawn now, and the pen settings.
    var strokes by remember(imageId) { mutableStateOf<List<InkStroke>>(emptyList()) }
    // Counts every change of [strokes], so the preview / undo logic never has to compare whole point lists.
    var inkRev by remember(imageId) { mutableStateOf(0) }
    var liveStroke by remember(imageId) { mutableStateOf<InkStroke?>(null) }
    var inkTool by remember { mutableStateOf(InkTool.BRUSH) }
    var inkColor by remember { mutableStateOf(INK_COLORS.first()) }
    var inkSize by remember { mutableStateOf(INK_DEFAULT_SIZE) }
    var pickMode by remember { mutableStateOf(false) }
    var pickedColors by remember { mutableStateOf<List<Int>>(emptyList()) }
    // The folding bars: all closed at first. Drawing is on while the "আঁকুন" bar is open.
    var cropOpen by remember(imageId) { mutableStateOf(false) }
    var filterOpen by remember(imageId) { mutableStateOf(false) }
    var drawOpen by remember(imageId) { mutableStateOf(false) }
    var rotateOpen by remember(imageId) { mutableStateOf(false) }
    // Zoom / move of the picture window (only how it is shown, never part of the saved picture).
    var view by remember(imageId) { mutableStateOf(ViewTransform()) }
    var viewW by remember { mutableStateOf(0f) }
    var viewH by remember { mutableStateOf(0f) }
    // On: one finger only zooms / moves the picture, nothing is drawn.
    var panLock by remember { mutableStateOf(false) }
    fun setStrokes(list: List<InkStroke>) {
        strokes = list
        inkRev += 1
    }
    val context = LocalContext.current
    // Pictures of an unsaved folder import ("pending-file:...") are not in the image pipeline yet; they are read from the import folder.
    val pendingFiles = LocalImportImageFiles.current
    var customSizes by remember { mutableStateOf(loadCustomSizes(context)) }
    var resizeMenuOpen by remember { mutableStateOf(false) }
    var leaveAsk by remember { mutableStateOf(false) }
    var deleteSizeAsk by remember { mutableStateOf<Pair<Int, Int>?>(null) }
    var addSizeOpen by remember { mutableStateOf(false) }
    // A crop/rotation/scan/filter change invalidates the old preview immediately. Do not allow Save
    // until the preview that matches the current controls has finished rendering.
    var previewKey by remember(imageId) { mutableStateOf("") }
    val currentPreviewKey = "$rotation|$top|$bottom|$left|$right|${scan.name}|$filters|$targetW|$targetH|$inkRev"
    val hasEdits = targetW > 0 || rotation != 0 || top > 0f || bottom > 0f || left > 0f || right > 0f ||
        scan != ImageScanMode.ORIGINAL || !filters.isNone || strokes.isNotEmpty()

    LaunchedEffect(imageId, pendingFiles) {
        loading = true
        error = ""
        val decoded = withContext(Dispatchers.IO) {
            val file = fileForCardImage(pipeline, imageId, imageScope, pendingFiles) ?: return@withContext null
            BitmapFactory.decodeFile(file.absolutePath)
        }
        sourceState.value = decoded
        loading = false
        if (decoded == null) error = "ছবিটি খোলা যায়নি।"
    }

    val source = sourceState.value
    // Order of work, so that what you see is what gets saved: rotate -> scan mode on the WHOLE picture -> filters -> crop -> resize.
    // Choose black-and-white and the picture itself turns black-and-white; cropping then cuts that black-and-white picture.
    LaunchedEffect(source, rotation, scan, filters) {
        if (source == null) return@LaunchedEffect
        // A burst of changes (dragging a bar, holding −/+) waits a moment, so only the last one is rendered.
        if (baseState.value != null) delay(120)
        val renderKey = baseKeyOf(rotation, scan, filters)
        val full = withContext(Dispatchers.Default) {
            val renderScope = this
            renderBase(source, rotation, scan, filters) { renderScope.ensureActive() }
        }
        baseState.value = full
        baseKey = renderKey
    }
    val base = baseState.value
    LaunchedEffect(base, baseKey, rotation, top, bottom, left, right, scan, filters, targetW, targetH, inkRev) {
        if (base == null || baseKey != baseKeyOf(rotation, scan, filters)) return@LaunchedEffect
        val renderKey = "$rotation|$top|$bottom|$left|$right|${scan.name}|$filters|$targetW|$targetH|$inkRev"
        val inkNow = strokes
        // Order of work: the drawing goes on the rotated + scanned + filtered picture, then comes the crop and the resize.
        val next = withContext(Dispatchers.Default) { cropAndResize(renderInk(base, inkNow), top, bottom, left, right, targetW, targetH) }
        previewState.value = next
        previewKey = renderKey
    }

    // Undo / redo of every edit in this window (rotate, crop, scan mode, filters, resize, drawing). A burst of changes (dragging a bar,
    // typing a number, holding −/+) is one step: it is stored once the controls have been still for a moment, or when Undo / Redo is pressed.
    val undoStack = remember(imageId) { mutableStateListOf<ImageEditState>() }
    val redoStack = remember(imageId) { mutableStateListOf<ImageEditState>() }
    var committed by remember(imageId) { mutableStateOf(ImageEditState()) }
    val currentEdit = ImageEditState(rotation, top, bottom, left, right, scan, targetW, targetH, strokes, filters)
    fun commitPending() {
        val now = ImageEditState(rotation, top, bottom, left, right, scan, targetW, targetH, strokes, filters)
        if (now != committed) {
            undoStack.add(committed)
            redoStack.clear()
            committed = now
        }
    }
    fun restoreEdit(state: ImageEditState) {
        rotation = state.rotation
        top = state.top
        bottom = state.bottom
        left = state.left
        right = state.right
        scan = state.scan
        filters = state.filters
        targetW = state.targetW
        targetH = state.targetH
        liveStroke = null
        setStrokes(state.strokes)
        committed = state
    }
    fun undoEdit() {
        commitPending()
        if (undoStack.isEmpty()) return
        redoStack.add(committed)
        restoreEdit(undoStack.removeAt(undoStack.lastIndex))
    }
    fun redoEdit() {
        commitPending()
        if (redoStack.isEmpty()) return
        undoStack.add(committed)
        restoreEdit(redoStack.removeAt(redoStack.lastIndex))
    }
    LaunchedEffect(rotation, top, bottom, left, right, scan, filters, targetW, targetH, inkRev) {
        delay(350)
        commitPending()
    }
    val canUndo = !saving && (undoStack.isNotEmpty() || currentEdit != committed)
    val canRedo = !saving && redoStack.isNotEmpty() && currentEdit == committed

    fun updateCrop(side: CropSide, raw: Float) {
        val value = raw.coerceIn(0f, 100f)
        when (side) {
            CropSide.TOP -> top = value
            CropSide.BOTTOM -> bottom = value
            CropSide.LEFT -> left = value
            CropSide.RIGHT -> right = value
        }
    }

    fun applyView(zoomFactor: Float, focusX: Float, focusY: Float, panDx: Float, panDy: Float) {
        val b = baseState.value ?: return
        val fit = fitSize(viewW, viewH, b.width.toFloat() / b.height.toFloat().coerceAtLeast(1f))
        view = transformView(view, zoomFactor, focusX, focusY, panDx, panDy, viewW, viewH, fit)
    }

    fun rotateBy(delta: Int) {
        rotation = (rotation + delta) % 360
        top = 0f; bottom = 0f; left = 0f; right = 0f
        liveStroke = null
        view = ViewTransform()
        if (strokes.isNotEmpty()) setStrokes(if (delta == 90) rotateInkRight(strokes) else rotateInkLeft(strokes))
    }

    fun pickColorAt(p: InkPoint) {
        val b = baseState.value ?: return
        val x = (p.x * (b.width - 1)).roundToInt().coerceIn(0, b.width - 1)
        val y = (p.y * (b.height - 1)).roundToInt().coerceIn(0, b.height - 1)
        val argb = b.getPixel(x, y) or (0xFF shl 24)
        inkColor = argb
        inkTool = InkTool.BRUSH
        pickMode = false
        pickedColors = (listOf(argb) + pickedColors.filter { it != argb }).take(8)
    }

    if (addSizeOpen) {
        AddResizeSizeDialog(
            onDismiss = { addSizeOpen = false },
            onAdd = { w, h ->
                if ((w to h) !in DEFAULT_RESIZE_SIZES && (w to h) !in customSizes) {
                    customSizes = customSizes + (w to h)
                    saveCustomSizes(context, customSizes)
                }
                targetW = w
                targetH = h
                addSizeOpen = false
            },
        )
    }

    fun saveNow() {
        if (saving || previewKey != currentPreviewKey) return
        if (!hasEdits) { onDismiss(); return }
        val edited = previewState.value ?: return
        saving = true
        error = ""
        scope.launch {
            runCatching { pipeline.importBitmap(edited, imageScope) }
                .onSuccess { newId -> onSaved(newId) }
                .onFailure { error = it.message ?: "সম্পাদিত ছবি সংরক্ষণ করা যায়নি।"; saving = false }
        }
    }
    val canSave = !saving && previewState.value != null && previewKey == currentPreviewKey

    if (leaveAsk) {
        AlertDialog(
            onDismissRequest = { leaveAsk = false },
            title = { Text("বাতিল করবেন?") },
            text = { Text("এই ছবিতে করা পরিবর্তন সংরক্ষণ হবে না।") },
            confirmButton = { TextButton(onClick = { leaveAsk = false; onDismiss() }) { Text("বাতিল করুন", color = MaterialTheme.colorScheme.error) } },
            dismissButton = { TextButton(onClick = { leaveAsk = false }) { Text("থাকুন") } },
        )
    }
    deleteSizeAsk?.let { (w, h) ->
        AlertDialog(
            onDismissRequest = { deleteSizeAsk = null },
            title = { Text("মাপ মুছবেন?") },
            text = { Text("$w×$h মাপটি তালিকা থেকে মুছে যাবে।") },
            confirmButton = {
                TextButton(onClick = {
                    customSizes = customSizes.filterNot { it.first == w && it.second == h }
                    saveCustomSizes(context, customSizes)
                    if (targetW == w && targetH == h) { targetW = 0; targetH = 0 }
                    deleteSizeAsk = null
                }) { Text("মুছে ফেলুন", color = MaterialTheme.colorScheme.error) }
            },
            dismissButton = { TextButton(onClick = { deleteSizeAsk = null }) { Text("থাকুন") } },
        )
    }

    val screenHeightDp = LocalConfiguration.current.screenHeightDp
    val viewportHeight = (screenHeightDp * VIEWPORT_SCREEN_SHARE).dp
    val editEnabled = !saving && source != null
    val role = when {
        saving || panLock -> PointerRole.MOVE
        pickMode && drawOpen -> PointerRole.PICK
        drawOpen -> PointerRole.DRAW
        else -> PointerRole.MOVE
    }
    // The pen size is shown in pixels of the picture; it is kept as a fraction of the longer side (so it survives rotation and resize).
    val longSide = (base?.let { max(it.width, it.height) } ?: 1000).toFloat()
    val brushPx = (inkSize * longSide).coerceIn(BRUSH_MIN_PX, BRUSH_MAX_PX)

    Dialog(
        // The phone's Back key asks first instead of closing at once.
        onDismissRequest = { if (!saving) leaveAsk = true },
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnClickOutside = false),
    ) {
        Surface(
            modifier = Modifier.fillMaxSize(),
            shape = RectangleShape,
            color = MaterialTheme.colorScheme.surface,
            tonalElevation = 8.dp,
        ) {
            Column(Modifier.statusBarsPadding().navigationBarsPadding().padding(horizontal = 12.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                // Ribbon: undo / redo, current resolution, resize dropdown (left to right).
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    EditHistoryButton("←", "পিছনে", !saving) { leaveAsk = true }
                    EditHistoryButton("↶", "আনডু", canUndo) { undoEdit() }
                    EditHistoryButton("↷", "রিডু", canRedo) { redoEdit() }
                    val shown = previewState.value
                    val sizeText = if (shown != null && previewKey == currentPreviewKey) "${shown.width}×${shown.height}" else "…"
                    Text(
                        "মাপ: $sizeText",
                        modifier = Modifier.weight(1f),
                        style = MaterialTheme.typography.bodyMedium.copy(fontSize = 13.sp),
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 2,
                    )
                    Box {
                        OutlinedButton(
                            enabled = editEnabled,
                            onClick = { resizeMenuOpen = true },
                            contentPadding = PaddingValues(horizontal = 8.dp),
                        ) {
                            Text(if (targetW > 0) "রিসাইজ: $targetW×$targetH ▾" else "রিসাইজ ▾", fontSize = 13.sp)
                        }
                        DropdownMenu(expanded = resizeMenuOpen, onDismissRequest = { resizeMenuOpen = false }) {
                            DropdownMenuItem(
                                text = { Text(if (targetW == 0) "✓ রিসাইজ নেই" else "রিসাইজ নেই") },
                                onClick = { targetW = 0; targetH = 0; resizeMenuOpen = false },
                            )
                            DEFAULT_RESIZE_SIZES.forEach { (w, h) ->
                                DropdownMenuItem(
                                    text = { Text((if (targetW == w && targetH == h) "✓ " else "") + "$w×$h") },
                                    onClick = { targetW = w; targetH = h; resizeMenuOpen = false },
                                )
                            }
                            // The sizes the user added can be deleted (after a confirmation).
                            customSizes.filterNot { it in DEFAULT_RESIZE_SIZES }.forEach { (w, h) ->
                                DropdownMenuItem(
                                    text = { Text((if (targetW == w && targetH == h) "✓ " else "") + "$w×$h") },
                                    onClick = { targetW = w; targetH = h; resizeMenuOpen = false },
                                    trailingIcon = {
                                        Box(
                                            Modifier.size(32.dp)
                                                .clip(RoundedCornerShape(8.dp))
                                                .clickable { resizeMenuOpen = false; deleteSizeAsk = w to h }
                                                .semantics { contentDescription = "$w×$h মাপ মুছুন" },
                                            contentAlignment = Alignment.Center,
                                        ) { Text("🗑", fontSize = 16.sp) }
                                    },
                                )
                            }
                            HorizontalDivider()
                            DropdownMenuItem(
                                text = { Text("+ নতুন মাপ যোগ করুন", color = MaterialTheme.colorScheme.primary) },
                                onClick = { resizeMenuOpen = false; addSizeOpen = true },
                            )
                        }
                    }
                    // Save: the tick next to "রিসাইজ".
                    if (saving) {
                        Box(Modifier.size(34.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp) }
                    } else {
                        EditHistoryButton("✓", "সংরক্ষণ", canSave) { saveNow() }
                    }
                }
                // The picture window: fixed (it does not scroll with the options below), the picture is shown whole and can be zoomed.
                Surface(
                    modifier = Modifier.fillMaxWidth().height(viewportHeight),
                    color = MaterialTheme.colorScheme.surfaceVariant,
                    shape = MaterialTheme.shapes.medium,
                ) {
                    when {
                        loading -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Text("ছবি লোড হচ্ছে…")
                            }
                        }
                        base != null -> EditViewport(
                            base = base,
                            top = top, bottom = bottom, left = left, right = right,
                            transform = view,
                            role = role,
                            ink = InkInput(
                                strokes = strokes,
                                live = liveStroke,
                                onStart = { p ->
                                    val width = if (inkTool == InkTool.ERASER) inkSize * INK_ERASER_FACTOR else inkSize
                                    liveStroke = InkStroke(listOf(p), inkColor, width, erase = inkTool == InkTool.ERASER)
                                },
                                onMove = { p -> liveStroke = liveStroke?.let { it.copy(points = it.points + p) } },
                                onEnd = {
                                    liveStroke?.let { setStrokes(strokes + it) }
                                    liveStroke = null
                                    commitPending()
                                },
                                onCancel = { liveStroke = null },
                            ),
                            onViewSize = { w, h -> viewW = w; viewH = h },
                            onTransform = { z, fx, fy, dx, dy -> applyView(z, fx, fy, dx, dy) },
                            onPick = { p -> pickColorAt(p) },
                            modifier = Modifier.fillMaxSize(),
                        )
                        source != null -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Column(horizontalAlignment = Alignment.CenterHorizontally) {
                                CircularProgressIndicator()
                                Text("প্রিভিউ তৈরি হচ্ছে…")
                            }
                        }
                        else -> Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                            Text(error.ifBlank { "ছবি দেখা যাচ্ছে না।" }, modifier = Modifier.padding(20.dp))
                        }
                    }
                }
                // Zoom group (one bordered box): reset, "only zoom / move" switch, zoom percent, zoom out, zoom in.
                Row(
                    Modifier.fillMaxWidth()
                        .border(1.dp, MaterialTheme.colorScheme.outline, RoundedCornerShape(12.dp))
                        .padding(horizontal = 8.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    ToolChip("↺ রিসেট", selected = false, enabled = base != null) { view = ViewTransform() }
                    ToolChip(if (panLock) "✋ সরানো চালু" else "✋ সরান", selected = panLock, enabled = base != null) { panLock = !panLock }
                    Spacer(Modifier.weight(1f))
                    if (previewState.value != null && previewKey != currentPreviewKey && !loading) {
                        CircularProgressIndicator(Modifier.size(14.dp), strokeWidth = 2.dp)
                    }
                    Text("🔍 ${(view.zoom * 100).roundToInt()}%", style = MaterialTheme.typography.labelMedium)
                    RepeatStepButton("−", base != null && view.zoom > ZOOM_MIN, description = "জুম আউট", size = 34) { n ->
                        applyView(if (n == 0) 1f / ZOOM_TAP_FACTOR else 1f / ZOOM_HOLD_FACTOR, 0f, 0f, 0f, 0f)
                    }
                    RepeatStepButton("+", base != null && view.zoom < ZOOM_MAX, description = "জুম ইন", size = 34) { n ->
                        applyView(if (n == 0) ZOOM_TAP_FACTOR else ZOOM_HOLD_FACTOR, 0f, 0f, 0f, 0f)
                    }
                }
                // The options: only this part scrolls.
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    EditorBar("ক্রপ করুন (কেটে ফেলার অংশ)", cropOpen, { cropOpen = !cropOpen }) {
                        CropSide.entries.forEach { side ->
                            val value = when (side) {
                                CropSide.TOP -> top
                                CropSide.BOTTOM -> bottom
                                CropSide.LEFT -> left
                                CropSide.RIGHT -> right
                            }
                            ValueRow(
                                label = side.label,
                                value = value,
                                min = 0f,
                                max = 100f,
                                step = CROP_STEP,
                                enabled = editEnabled,
                                unit = "%",
                                onChange = { updateCrop(side, it) },
                            )
                        }
                    }
                    EditorBar("ফিল্টার", filterOpen, { filterOpen = !filterOpen }) {
                        Text("স্ক্যান মোড (কাগজের ছবির জন্য)", style = MaterialTheme.typography.labelMedium)
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                            FilterChip(selected = scan == ImageScanMode.ORIGINAL, onClick = { scan = ImageScanMode.ORIGINAL }, label = { Text("যেমন আছে") }, enabled = !saving, modifier = Modifier.weight(1f))
                            FilterChip(selected = scan == ImageScanMode.CLEAN_GRAY, onClick = { scan = ImageScanMode.CLEAN_GRAY }, label = { Text("পরিষ্কার (গ্রে)") }, enabled = !saving, modifier = Modifier.weight(1f))
                            FilterChip(selected = scan == ImageScanMode.BLACK_WHITE, onClick = { scan = ImageScanMode.BLACK_WHITE }, label = { Text("সাদা-কালো") }, enabled = !saving, modifier = Modifier.weight(1f))
                        }
                        ValueRow("Contrast (কনট্রাস্ট)", filters.contrast, -100f, 100f, FILTER_STEP, editEnabled, "%", { filters = filters.copy(contrast = it) }, snap = 1f, stacked = true)
                        ValueRow("B&W High Contrast", filters.bwHigh, 0f, 100f, FILTER_STEP, editEnabled, "%", { filters = filters.copy(bwHigh = it) }, snap = 1f, stacked = true)
                        ValueRow("Sharpen (শার্পেন)", filters.sharpen, 0f, 100f, FILTER_STEP, editEnabled, "%", { filters = filters.copy(sharpen = it) }, snap = 1f, stacked = true)
                        ValueRow("Auto Tone (অটো টোন)", filters.autoTone, 0f, 100f, FILTER_STEP, editEnabled, "%", { filters = filters.copy(autoTone = it) }, snap = 1f, stacked = true)
                    }
                    EditorBar("আঁকুন", drawOpen, { drawOpen = !drawOpen; if (!drawOpen) pickMode = false }) {
                        InkControls(
                            enabled = editEnabled,
                            tool = inkTool,
                            onTool = { inkTool = it; pickMode = false },
                            color = inkColor,
                            onColor = { inkColor = it; inkTool = InkTool.BRUSH; pickMode = false },
                            pickMode = pickMode,
                            onPickMode = { pickMode = it },
                            pickedColors = pickedColors,
                            sizePx = brushPx,
                            onSizePx = { px -> inkSize = px.coerceIn(BRUSH_MIN_PX, BRUSH_MAX_PX) / longSide },
                            hasStrokes = strokes.isNotEmpty(),
                            onClearAll = { liveStroke = null; setStrokes(emptyList()); commitPending() },
                        )
                    }
                    EditorBar("ঘোরাও (রোটেট)", rotateOpen, { rotateOpen = !rotateOpen }) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            OutlinedButton(
                                enabled = editEnabled,
                                modifier = Modifier.weight(1f),
                                onClick = { rotateBy(270) },
                            ) { Text("↶ বাঁয়ে ঘোরাও") }
                            OutlinedButton(
                                enabled = editEnabled,
                                modifier = Modifier.weight(1f),
                                onClick = { rotateBy(90) },
                            ) { Text("↷ ডানে ঘোরাও") }
                        }
                    }
                    Spacer(Modifier.height(4.dp))
                }
                if (error.isNotBlank() && !loading && source != null) {
                    Text(error, color = MaterialTheme.colorScheme.error, style = MaterialTheme.typography.bodySmall)
                }
            }
        }
    }
}

/** Everything the window can change; one snapshot is one undo / redo step. */
private data class ImageEditState(
    val rotation: Int = 0,
    val top: Float = 0f,
    val bottom: Float = 0f,
    val left: Float = 0f,
    val right: Float = 0f,
    val scan: ImageScanMode = ImageScanMode.ORIGINAL,
    val targetW: Int = 0,
    val targetH: Int = 0,
    val strokes: List<InkStroke> = emptyList(),
    val filters: ImageFilters = ImageFilters(),
)

/** Undo / redo button of the ribbon (same ↶ / ↷ signs as the editor's top bar). */
@Composable
private fun EditHistoryButton(symbol: String, description: String, enabled: Boolean, onClick: () -> Unit) {
    val cs = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(8.dp)
    Box(
        Modifier.size(34.dp)
            .clip(shape)
            .background(if (enabled) cs.primaryContainer else cs.surfaceVariant)
            .clickable(enabled = enabled, onClick = onClick)
            .semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        Text(symbol, color = if (enabled) cs.primary else cs.onSurface.copy(alpha = 0.3f), fontSize = 20.sp, fontWeight = FontWeight.SemiBold)
    }
}

/** The pen controls: brush / eraser / colour picker, the colour palette, the pen size and "clear all drawing". */
@Composable
private fun InkControls(
    enabled: Boolean,
    tool: InkTool,
    onTool: (InkTool) -> Unit,
    color: Int,
    onColor: (Int) -> Unit,
    pickMode: Boolean,
    onPickMode: (Boolean) -> Unit,
    pickedColors: List<Int>,
    sizePx: Float,
    onSizePx: (Float) -> Unit,
    hasStrokes: Boolean,
    onClearAll: () -> Unit,
) {
    val cs = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolChip("🖌 ব্রাশ", selected = tool == InkTool.BRUSH && !pickMode, enabled = enabled) { onTool(InkTool.BRUSH) }
            ToolChip("🧽 ইরেজার", selected = tool == InkTool.ERASER && !pickMode, enabled = enabled) { onTool(InkTool.ERASER) }
            ToolChip("💧 রং নিন", selected = pickMode, enabled = enabled) { onPickMode(!pickMode) }
        }
        Text(
            if (pickMode) "ছবির যেকোনো জায়গায় ট্যাপ করুন, সেই জায়গার রং ব্রাশের রং হবে। জুম করে নিলে আরও নিখুঁত রং পাওয়া যায়।"
            else "এক আঙুলে আঁকুন, দুই আঙুলে জুম ও সরান। শুধু জুম বা সরাতে চাইলে ছবির নিচের ✋ সরান চালু করুন। ইরেজার শুধু আঁকা অংশ মোছে, ছবি নয়।",
            style = MaterialTheme.typography.bodySmall,
            color = cs.onSurfaceVariant,
        )
        Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(10.dp), verticalAlignment = Alignment.CenterVertically) {
            (pickedColors + INK_COLORS).distinct().forEach { c ->
                ColorSwatch(c, picked = tool == InkTool.BRUSH && c == color, enabled = enabled) { onColor(c) }
            }
        }
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            ColorSwatch(color, picked = false, enabled = false) {}
            Text(String.format(java.util.Locale.US, "#%06X", color and 0xFFFFFF), style = MaterialTheme.typography.bodySmall)
            Spacer(Modifier.weight(1f))
            TextButton(enabled = enabled && hasStrokes, onClick = onClearAll) { Text("সব মুছুন", color = cs.error) }
        }
        ValueRow(
            label = "ব্রাশের মাপ",
            value = sizePx,
            min = BRUSH_MIN_PX,
            max = BRUSH_MAX_PX,
            step = 0.1f,
            enabled = enabled,
            unit = "px",
            onChange = onSizePx,
            snap = 0.1f,
            stacked = true,
        )
    }
}

private val DEFAULT_RESIZE_SIZES = listOf(1024 to 350, 1024 to 400)
private const val RESIZE_PREFS = "image_edit_prefs"
private const val RESIZE_PREFS_KEY = "custom_resize_sizes"
/** The saved image pipeline never stores an edge above this (see ImagePipeline.MAX_EDGE_PX). */
private const val RESIZE_MAX_EDGE = 2048

private fun loadCustomSizes(context: android.content.Context): List<Pair<Int, Int>> =
    context.getSharedPreferences(RESIZE_PREFS, android.content.Context.MODE_PRIVATE)
        .getString(RESIZE_PREFS_KEY, "").orEmpty().split(';').mapNotNull { item ->
            val parts = item.split('x')
            val w = parts.getOrNull(0)?.toIntOrNull()
            val h = parts.getOrNull(1)?.toIntOrNull()
            if (w != null && h != null && w in 1..RESIZE_MAX_EDGE && h in 1..RESIZE_MAX_EDGE) w to h else null
        }

private fun saveCustomSizes(context: android.content.Context, sizes: List<Pair<Int, Int>>) {
    context.getSharedPreferences(RESIZE_PREFS, android.content.Context.MODE_PRIVATE).edit()
        .putString(RESIZE_PREFS_KEY, sizes.joinToString(";") { "${it.first}x${it.second}" }).apply()
}

/** Asks for a width and height; the new size is saved so it appears in the list next time. */
@Composable
private fun AddResizeSizeDialog(onDismiss: () -> Unit, onAdd: (Int, Int) -> Unit) {
    var widthText by remember { mutableStateOf("") }
    var heightText by remember { mutableStateOf("") }
    val w = widthText.toIntOrNull()
    val h = heightText.toIntOrNull()
    val valid = w != null && h != null && w in 1..RESIZE_MAX_EDGE && h in 1..RESIZE_MAX_EDGE
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("নতুন রিসাইজ মাপ") },
        text = {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
                    value = widthText,
                    onValueChange = { widthText = it.filter(Char::isDigit).take(4) },
                    label = { Text("প্রস্থ (px)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                OutlinedTextField(
                    value = heightText,
                    onValueChange = { heightText = it.filter(Char::isDigit).take(4) },
                    label = { Text("উচ্চতা (px)") },
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                )
                Text("সর্বোচ্চ $RESIZE_MAX_EDGE px", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        },
        confirmButton = { TextButton(enabled = valid, onClick = { onAdd(w!!, h!!) }) { Text("যোগ করুন") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("বাতিল") } },
    )
}

/** Step 1-3: rotate, apply the scan mode (grey / black-and-white) to the whole picture, then the filters (contrast, sharpen ...). */
private fun renderBase(source: Bitmap, rotation: Int, scan: ImageScanMode, filters: ImageFilters, check: () -> Unit): Bitmap {
    val working = source.copy(Bitmap.Config.ARGB_8888, true)
    val rotated = if (rotation % 360 == 0) working else {
        val matrix = Matrix().apply { postRotate(rotation.toFloat()) }
        Bitmap.createBitmap(working, 0, 0, working.width, working.height, matrix, true).also { if (it !== working) working.recycle() }
    }
    if (scan != ImageScanMode.ORIGINAL) applyScanMode(rotated, scan)
    check()
    applyImageFilters(rotated, filters, check)
    return rotated
}

/** Step 3-4: cut the chosen edges off the (already scanned) base picture, then resize. The base itself is never changed or recycled. */
private fun cropAndResize(
    base: Bitmap,
    top: Float,
    bottom: Float,
    left: Float,
    right: Float,
    targetW: Int,
    targetH: Int,
): Bitmap {
    val x = (base.width * (left / 100f)).roundToInt().coerceIn(0, base.width - 1)
    val y = (base.height * (top / 100f)).roundToInt().coerceIn(0, base.height - 1)
    val cropWidth = (base.width * (1f - (left + right) / 100f)).roundToInt().coerceAtLeast(1).coerceAtMost(base.width - x)
    val cropHeight = (base.height * (1f - (top + bottom) / 100f)).roundToInt().coerceAtLeast(1).coerceAtMost(base.height - y)
    val cropped = Bitmap.createBitmap(base, x, y, cropWidth, cropHeight)
    if (targetW > 0 && targetH > 0 && (cropped.width != targetW || cropped.height != targetH)) {
        val resized = Bitmap.createScaledBitmap(cropped, targetW, targetH, true)
        if (resized !== cropped && cropped !== base) cropped.recycle()
        return resized
    }
    return cropped
}

private fun applyScanMode(bitmap: Bitmap, scan: ImageScanMode) {
    val count = bitmap.width * bitmap.height
    val pixels = IntArray(count)
    bitmap.getPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
    val luminance = IntArray(count)
    val histogram = IntArray(256)
    for (i in pixels.indices) {
        val color = pixels[i]
        val luma = (0.299 * AndroidColor.red(color) + 0.587 * AndroidColor.green(color) + 0.114 * AndroidColor.blue(color)).roundToInt().coerceIn(0, 255)
        luminance[i] = luma
        histogram[luma]++
    }
    if (scan == ImageScanMode.BLACK_WHITE) {
        val threshold = otsuThreshold(histogram)
        for (i in pixels.indices) {
            val value = if (luminance[i] > threshold) 255 else 0
            pixels[i] = AndroidColor.rgb(value, value, value)
        }
    } else {
        val cut = max(1, (count * 0.02).toInt())
        var accumulated = 0
        var low = 0
        for (i in 0..255) {
            accumulated += histogram[i]
            if (accumulated >= cut) { low = i; break }
        }
        accumulated = 0
        var high = 255
        for (i in 255 downTo 0) {
            accumulated += histogram[i]
            if (accumulated >= cut) { high = i; break }
        }
        if (high - low < 10) { low = 0; high = 255 }
        val scale = 255f / (high - low).coerceAtLeast(1)
        for (i in pixels.indices) {
            val value = ((luminance[i] - low) * scale).roundToInt().coerceIn(0, 255)
            pixels[i] = AndroidColor.rgb(value, value, value)
        }
    }
    bitmap.setPixels(pixels, 0, bitmap.width, 0, 0, bitmap.width, bitmap.height)
}

private fun otsuThreshold(histogram: IntArray): Int {
    val total = histogram.sum()
    if (total == 0) return 128
    var sumAll = 0L
    for (i in 0..255) sumAll += i.toLong() * histogram[i]
    var weightBackground = 0L
    var sumBackground = 0L
    var bestThreshold = 0
    var bestVariance = -1.0
    for (threshold in 0..255) {
        weightBackground += histogram[threshold]
        if (weightBackground == 0L) continue
        val weightForeground = total - weightBackground
        if (weightForeground == 0L) break
        sumBackground += threshold.toLong() * histogram[threshold]
        val meanBackground = sumBackground.toDouble() / weightBackground
        val meanForeground = (sumAll - sumBackground).toDouble() / weightForeground
        val delta = meanBackground - meanForeground
        val variance = weightBackground.toDouble() * weightForeground * delta * delta
        if (variance > bestVariance) { bestVariance = variance; bestThreshold = threshold }
    }
    return bestThreshold
}
