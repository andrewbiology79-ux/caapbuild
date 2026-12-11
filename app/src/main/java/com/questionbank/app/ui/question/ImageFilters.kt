package com.questionbank.app.ui.question

import android.graphics.Bitmap
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * Picture filters of the picture editor. Every filter has one number; 0 means "off".
 * [contrast] -100..100, the others 0..100.
 */
internal data class ImageFilters(
    val contrast: Float = 0f,
    val bwHigh: Float = 0f,
    val sharpen: Float = 0f,
    val autoTone: Float = 0f,
) {
    val isNone: Boolean get() = contrast == 0f && bwHigh == 0f && sharpen == 0f && autoTone == 0f
}

/** The classic contrast factor: 1 = no change, below 1 = flatter, far above 1 = nearly black and white. */
internal fun contrastFactor(value: Float): Float {
    val c = value.coerceIn(-100f, 100f) * 2.55f
    return (259f * (c + 255f)) / (255f * (259f - c))
}

private fun mapChannels(pixels: IntArray, red: IntArray, green: IntArray, blue: IntArray, check: () -> Unit) {
    for (i in pixels.indices) {
        if (i and 0xFFFF == 0) check()
        val p = pixels[i]
        val r = red[(p shr 16) and 255]
        val g = green[(p shr 8) and 255]
        val b = blue[p and 255]
        pixels[i] = (p and (0xFF shl 24)) or (r shl 16) or (g shl 8) or b
    }
}

/** Contrast: every colour value moves away from (or towards) the middle grey. */
internal fun applyContrast(pixels: IntArray, value: Float, check: () -> Unit = {}) {
    if (value == 0f) return
    val f = contrastFactor(value)
    val lut = IntArray(256) { (f * (it - 128) + 128f).roundToInt().coerceIn(0, 255) }
    mapChannels(pixels, lut, lut, lut, check)
}

/** Auto tone: each colour channel is stretched to the full range (the darkest / brightest 0.5% are ignored), [strength] 0..100 = how much. */
internal fun applyAutoTone(pixels: IntArray, strength: Float, check: () -> Unit = {}) {
    if (strength <= 0f || pixels.isEmpty()) return
    val amount = (strength / 100f).coerceIn(0f, 1f)
    val hist = Array(3) { IntArray(256) }
    for (i in pixels.indices) {
        if (i and 0xFFFF == 0) check()
        val p = pixels[i]
        hist[0][(p shr 16) and 255]++
        hist[1][(p shr 8) and 255]++
        hist[2][p and 255]++
    }
    val cut = max(1, (pixels.size * 0.005).toInt())
    val luts = Array(3) { ch ->
        var accumulated = 0
        var low = 0
        for (v in 0..255) { accumulated += hist[ch][v]; if (accumulated >= cut) { low = v; break } }
        accumulated = 0
        var high = 255
        for (v in 255 downTo 0) { accumulated += hist[ch][v]; if (accumulated >= cut) { high = v; break } }
        if (high - low < 10) { low = 0; high = 255 }
        val scale = 255f / (high - low).coerceAtLeast(1)
        IntArray(256) { v ->
            val stretched = ((v - low) * scale).coerceIn(0f, 255f)
            (v + (stretched - v) * amount).roundToInt().coerceIn(0, 255)
        }
    }
    mapChannels(pixels, luts[0], luts[1], luts[2], check)
}

/** Sharpen (unsharp mask): each pixel moves away from the average of its 3x3 neighbourhood; [strength] 0..100. */
internal fun applySharpen(pixels: IntArray, width: Int, height: Int, strength: Float, check: () -> Unit = {}) {
    if (strength <= 0f || width < 3 || height < 3 || pixels.size < width * height) return
    val amount = strength / 100f * 2.5f
    val src = pixels.copyOf()
    for (y in 0 until height) {
        check()
        val y0 = max(y - 1, 0) * width
        val y1 = y * width
        val y2 = minOf(y + 1, height - 1) * width
        for (x in 0 until width) {
            val xm = max(x - 1, 0)
            val xp = minOf(x + 1, width - 1)
            var sr = 0; var sg = 0; var sb = 0
            for (dy in 0..2) {
                val row = if (dy == 0) y0 else if (dy == 1) y1 else y2
                for (dx in 0..2) {
                    val xx = if (dx == 0) xm else if (dx == 1) x else xp
                    val p = src[row + xx]
                    sr += (p shr 16) and 255
                    sg += (p shr 8) and 255
                    sb += p and 255
                }
            }
            val centre = src[y1 + x]
            val r = (centre shr 16) and 255
            val g = (centre shr 8) and 255
            val b = centre and 255
            val nr = (r + amount * (r - sr / 9f)).roundToInt().coerceIn(0, 255)
            val ng = (g + amount * (g - sg / 9f)).roundToInt().coerceIn(0, 255)
            val nb = (b + amount * (b - sb / 9f)).roundToInt().coerceIn(0, 255)
            pixels[y1 + x] = (centre and (0xFF shl 24)) or (nr shl 16) or (ng shl 8) or nb
        }
    }
}

/** Otsu's threshold of a 256-level histogram (the level that best separates dark ink from light paper). */
internal fun otsuLevel(histogram: IntArray): Int {
    val total = histogram.sum()
    if (total == 0) return 128
    var sumAll = 0L
    for (i in 0..255) sumAll += i.toLong() * histogram[i]
    var weightBackground = 0L
    var sumBackground = 0L
    var best = 128
    var bestVariance = -1.0
    for (t in 0..255) {
        weightBackground += histogram[t]
        if (weightBackground == 0L) continue
        val weightForeground = total - weightBackground
        if (weightForeground == 0L) break
        sumBackground += t.toLong() * histogram[t]
        val meanBackground = sumBackground.toDouble() / weightBackground
        val meanForeground = (sumAll - sumBackground).toDouble() / weightForeground
        val delta = meanBackground - meanForeground
        val variance = weightBackground.toDouble() * weightForeground * delta * delta
        if (variance > bestVariance) { bestVariance = variance; best = t }
    }
    return best
}

/** The 256-entry grey curve of "B&W High Contrast": an S-curve around [threshold]; [strength] 1..100 (100 = nearly pure black and white). */
internal fun bwHighContrastCurve(threshold: Int, strength: Float): IntArray {
    val s = (strength / 100f).coerceIn(0f, 1f)
    val gain = 0.01 + (s * s).toDouble() * 3.0
    fun sig(level: Int): Double = 1.0 / (1.0 + exp(-gain * (level - threshold - 0.5)))
    val lo = sig(0)
    val hi = sig(255)
    val span = (hi - lo).coerceAtLeast(1e-9)
    return IntArray(256) { (((sig(it) - lo) / span) * 255.0).roundToInt().coerceIn(0, 255) }
}

/** B&W High Contrast: the picture becomes grey, then the S-curve pushes dark to black and light to white. */
internal fun applyBwHighContrast(pixels: IntArray, strength: Float, check: () -> Unit = {}) {
    if (strength <= 0f || pixels.isEmpty()) return
    val histogram = IntArray(256)
    val luma = IntArray(pixels.size)
    for (i in pixels.indices) {
        if (i and 0xFFFF == 0) check()
        val p = pixels[i]
        val l = (0.299 * ((p shr 16) and 255) + 0.587 * ((p shr 8) and 255) + 0.114 * (p and 255)).roundToInt().coerceIn(0, 255)
        luma[i] = l
        histogram[l]++
    }
    val curve = bwHighContrastCurve(otsuLevel(histogram), strength)
    for (i in pixels.indices) {
        val v = curve[luma[i]]
        pixels[i] = (pixels[i] and (0xFF shl 24)) or (v shl 16) or (v shl 8) or v
    }
}

/** Applies every filter that is on, in this order: auto tone, contrast, sharpen, B&W high contrast. [bitmap] must be mutable. */
internal fun applyImageFilters(bitmap: Bitmap, filters: ImageFilters, check: () -> Unit = {}) {
    if (filters.isNone) return
    val w = bitmap.width
    val h = bitmap.height
    val pixels = IntArray(w * h)
    bitmap.getPixels(pixels, 0, w, 0, 0, w, h)
    applyAutoTone(pixels, filters.autoTone, check)
    applyContrast(pixels, filters.contrast, check)
    applySharpen(pixels, w, h, filters.sharpen, check)
    applyBwHighContrast(pixels, filters.bwHigh, check)
    bitmap.setPixels(pixels, 0, w, 0, 0, w, h)
}
