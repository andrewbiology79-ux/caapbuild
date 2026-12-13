package com.questionbank.app.ui.question

import com.questionbank.app.perf.QbPerf
import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.util.LruCache
import android.view.View
import android.view.ViewGroup
import android.widget.FrameLayout
import android.widget.HorizontalScrollView
import io.ratex.RaTeXView
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.sync.withPermit
import java.io.BufferedInputStream
import java.io.BufferedOutputStream
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.Executors
import java.util.concurrent.TimeUnit
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext

/** One formula already drawn at the size it has on the screen: [bitmap] is [bitmap].width x [bitmap].height pixels. */
internal class FormulaBitmap(val bitmap: Bitmap)

/**
 * The key of a drawn formula. Everything that changes the picture is in it: the text, the font size, the display mode, the colour, and the
 * screen density and font scale (the view turns the size into pixels with them).
 */
internal fun formulaCacheKey(formula: String, fontSize: Float, displayMode: Boolean, colorArgb: Int, density: Float, fontScale: Float): String =
    "$formula\u0000$fontSize|$displayMode|$colorArgb|$density|$fontScale"

/**
 * Process-wide cache of drawn formulas. A list item that leaves the screen is thrown away by LazyColumn; without this cache every
 * formula was built and drawn again when the item came back (first frame empty, then the text moved when the formula got its size).
 * With it a formula that was drawn once is shown at once, at its final size. Bitmaps are never recycled: Compose may still be drawing them.
 */
internal object FormulaBitmapCache {
    private val cache = object : LruCache<String, FormulaBitmap>(budgetBytes()) {
        override fun sizeOf(key: String, value: FormulaBitmap): Int = value.bitmap.allocationByteCount
    }

    fun get(key: String): FormulaBitmap? = cache.get(key)

    fun put(key: String, value: FormulaBitmap, sizeKey: String? = null) {
        cache.put(key, value)
        FormulaSizeIndex.put(sizeKey ?: key, value.bitmap.width, value.bitmap.height)
    }

    private fun budgetBytes(): Int =
        (Runtime.getRuntime().maxMemory() / 16L).coerceIn(4L * 1024L * 1024L, 24L * 1024L * 1024L).toInt()
}

/**
 * The key of a formula's measured size. The size does not depend on the colour, so a light/dark switch keeps every known size.
 */
internal fun formulaSizeKey(formula: String, fontSize: Float, displayMode: Boolean, density: Float, fontScale: Float): String =
    "$formula\u0000$fontSize|$displayMode|$density|$fontScale"

/**
 * Process-wide record of how big each drawn formula was (16 bytes per formula). It outlives the bitmap in [FormulaBitmapCache]: when
 * a bitmap was evicted and the list item comes back, the formula is drawn again, but its place in the layout is already the exact size,
 * so the text around it does not move.
 *
 * The record is also kept in the app's private folder (filesDir, not visible to other apps), so after the app is closed and opened again
 * the first frame of every formula seen before already has its exact size. Only sizes are stored, never pictures: a size is a few bytes,
 * reading the whole file takes a few milliseconds, and drawing a formula again is still the way the picture itself is made.
 * Entries are keyed by a 64-bit hash of [formulaSizeKey]. The file is written in the background a few seconds after the last change.
 */
internal object FormulaSizeIndex {
    private const val MAX_ENTRIES = 20_000
    private const val FILE_NAME = "formula_sizes_v1.bin"
    private const val MAGIC = 0x46535A31
    private const val SAVE_DELAY_MS = 3_000L

    private val lock = Any()
    private val sizes = object : LinkedHashMap<Long, Long>(256, 0.75f, true) {
        override fun removeEldestEntry(eldest: MutableMap.MutableEntry<Long, Long>?): Boolean = size > MAX_ENTRIES
    }
    private var file: File? = null
    private var loaded = false
    private var savePending = false
    private val saver by lazy {
        Executors.newSingleThreadScheduledExecutor { r -> Thread(r, "formula-size-store").apply { isDaemon = true } }
    }

    /** Called once at app start with the app's private folder; reads the saved sizes in the background. */
    fun init(dir: File) {
        synchronized(lock) {
            if (file != null) return
            file = File(dir, FILE_NAME)
        }
        saver.execute { synchronized(lock) { ensureLoadedLocked() } }
    }

    fun get(key: String): FormulaSizePx? = synchronized(lock) {
        ensureLoadedLocked()
        sizes[hash(key)]?.let { unpack(it) }
    }

    fun put(key: String, width: Int, height: Int) {
        if (width <= 0 || height <= 0) return
        synchronized(lock) {
            ensureLoadedLocked()
            val packed = pack(width, height)
            if (sizes.put(hash(key), packed) == packed) return
            if (file != null && !savePending) {
                savePending = true
                saver.schedule({ save() }, SAVE_DELAY_MS, TimeUnit.MILLISECONDS)
            }
        }
    }

    private fun ensureLoadedLocked() {
        if (loaded) return
        val target = file ?: return
        loaded = true
        try {
            if (!target.isFile) return
            DataInputStream(BufferedInputStream(target.inputStream())).use { input ->
                if (input.readInt() != MAGIC) return
                val count = input.readInt()
                if (count !in 0..MAX_ENTRIES) return
                repeat(count) {
                    val k = input.readLong()
                    val v = input.readLong()
                    // a size measured in this run is newer than the saved one
                    if (!sizes.containsKey(k)) sizes[k] = v
                }
            }
        } catch (_: Exception) {
            // a damaged or cut file only means the sizes are measured again
        }
    }

    private fun save() {
        val target: File
        val snapshot: List<Map.Entry<Long, Long>>
        synchronized(lock) {
            savePending = false
            target = file ?: return
            snapshot = sizes.entries.map { java.util.AbstractMap.SimpleEntry(it.key, it.value) }
        }
        try {
            val tmp = File(target.parentFile, "$FILE_NAME.tmp")
            DataOutputStream(BufferedOutputStream(tmp.outputStream())).use { out ->
                out.writeInt(MAGIC)
                out.writeInt(snapshot.size)
                snapshot.forEach { out.writeLong(it.key); out.writeLong(it.value) }
            }
            if (!tmp.renameTo(target)) {
                target.delete()
                tmp.renameTo(target)
            }
        } catch (_: Exception) {
            // not saved this time; the next change tries again
        }
    }

    private fun pack(width: Int, height: Int): Long = (width.toLong() shl 32) or (height.toLong() and 0xFFFFFFFFL)

    private fun unpack(value: Long): FormulaSizePx = FormulaSizePx((value ushr 32).toInt(), (value and 0xFFFFFFFFL).toInt())

    /** FNV-1a, 64 bit. */
    private fun hash(key: String): Long {
        var h = -3750763034362895579L
        for (c in key) {
            h = h xor c.code.toLong()
            h *= 1099511628211L
        }
        return h
    }
}

/**
 * Draws one formula into a bitmap with the same RaTeX view and the same settings the screen uses ([RichLatexText]), so the picture looks
 * as the live view did. The method is the one the PDF export already uses (PdfFormulaRenderer): the view sits in a HorizontalScrollView
 * host, is measured on the main thread, measured again after a short wait while it still has no size, and then drawn into a Canvas.
 * Gives null when the formula cannot be drawn this way; the caller then falls back to the live view.
 */
internal object FormulaBitmapRenderer {
    private const val WAIT_STEP_MS = 50L
    private const val MAX_WAIT_STEPS = 12
    private val inFlightMutex = Mutex()
    private val inFlight = ConcurrentHashMap<String, CompletableDeferred<FormulaBitmap?>>()
    // At most three renders in flight: bounds off-screen native RaTeX memory (each bitmap <= ~6 MiB) while one slow
    // formula that is still waiting for its size (up to ~600 ms) cannot block every other visible formula.
    private val renderPermit = Semaphore(3)

    suspend fun render(
        context: Context,
        latex: String,
        fontSizeDp: Float,
        displayMode: Boolean,
        colorArgb: Int,
        cacheKey: String = formulaCacheKey(latex, fontSizeDp, displayMode, colorArgb, context.resources.displayMetrics.density, context.resources.configuration.fontScale),
        sizeKey: String? = null,
    ): FormulaBitmap? {
        if (latex.isBlank() || fontSizeDp <= 0f) return null
        FormulaBitmapCache.get(cacheKey)?.let {
            QbPerf.event("formula_cache_hit")
            return it
        }
        val (deferred, owner) = inFlightMutex.withLock {
            val current = inFlight[cacheKey]
            if (current != null) current to false else {
                CompletableDeferred<FormulaBitmap?>().also { inFlight[cacheKey] = it } to true
            }
        }
        if (!owner) return deferred.await()
        val started = QbPerf.nowNanos()
        var renderSucceeded = false
        try {
            val result = renderPermit.withPermit {
                withContext(Dispatchers.Main) {
                    try {
                        val appContext = context.applicationContext
                        val view = RaTeXView(appContext)
                        view.latex = latex
                        view.fontSize = fontSizeDp
                        view.displayMode = displayMode
                        view.color = colorArgb
                        val host = HorizontalScrollView(appContext).apply {
                            isHorizontalScrollBarEnabled = false
                            isVerticalScrollBarEnabled = false
                            addView(view, FrameLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT))
                        }
                        val atMost = View.MeasureSpec.makeMeasureSpec(MAX_FORMULA_BITMAP_SIDE_PX, View.MeasureSpec.AT_MOST)
                        var width: Int
                        var height: Int
                        var waited = 0
                        while (true) {
                            host.measure(atMost, atMost)
                            width = view.measuredWidth
                            height = view.measuredHeight
                            if (width <= 0 || height <= 0) {
                                view.measure(atMost, atMost)
                                width = view.measuredWidth
                                height = view.measuredHeight
                            }
                            if (width > 0 && height > 0) break
                            if (waited >= MAX_WAIT_STEPS) return@withContext null
                            waited++
                            delay(WAIT_STEP_MS)
                        }
                        // Side limits alone still permit large allocations; the total-pixel cap keeps this bitmap near 6 MiB.
                        // Larger formulas use the live horizontally-scrollable RaTeX view instead.
                        if (!isFormulaBitmapSizeSafe(width, height)) return@withContext null
                        view.layout(0, 0, width, height)
                        val bitmap = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888)
                        view.draw(Canvas(bitmap))
                        FormulaBitmap(bitmap).also { FormulaBitmapCache.put(cacheKey, it, sizeKey) }
                    } catch (cancelled: CancellationException) {
                        throw cancelled
                    } catch (_: Exception) {
                        null
                    } catch (_: LinkageError) {
                        null
                    } catch (_: OutOfMemoryError) {
                        null
                    }
                }
            }
            renderSucceeded = result != null
            deferred.complete(result)
            return result
        } catch (cancelled: CancellationException) {
            // A waiting visible card must not inherit the owner's cancellation and remain stuck on its placeholder.
            // Complete the shared attempt as unavailable; waiters can fall back to the live RaTeX view.
            deferred.complete(null)
            throw cancelled
        } catch (error: Throwable) {
            deferred.completeExceptionally(error)
            throw error
        } finally {
            QbPerf.eventLazy("formula_render", QbPerf.elapsedMs(started)) { "success=$renderSucceeded" }
            withContext(NonCancellable) {
                inFlightMutex.withLock { if (inFlight[cacheKey] === deferred) inFlight.remove(cacheKey) }
            }
        }
    }
}
