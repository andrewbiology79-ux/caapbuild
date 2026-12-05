package com.questionbank.app.perf

import android.os.SystemClock
import android.util.Log

/** Low-overhead opt-in performance markers. Captured separately by the instrumented GitHub workflow. */
internal object QbPerf {
    private const val TAG = "QB_PERF"

    fun event(name: String, elapsedMs: Long? = null, details: String = "") {
        // Disabled by default: enable with `adb shell setprop log.tag.QB_PERF INFO` when measuring.
        // This keeps normal UI rendering free of diagnostic log I/O and avoids distorting measurements.
        if (!Log.isLoggable(TAG, Log.INFO)) return
        val duration = elapsedMs?.let { " elapsed_ms=$it" }.orEmpty()
        val suffix = details.takeIf { it.isNotBlank() }?.let { " $it" }.orEmpty()
        Log.i(TAG, "event=$name$duration$suffix")
    }

    fun isEnabled(): Boolean = Log.isLoggable(TAG, Log.INFO)

    /** Builds the detail text only when logging is on, so a normal run pays no string-building cost. */
    inline fun eventLazy(name: String, elapsedMs: Long? = null, details: () -> String) {
        if (!isEnabled()) return
        event(name, elapsedMs, details())
    }

    fun nowNanos(): Long = SystemClock.elapsedRealtimeNanos()
    fun elapsedMs(startNanos: Long): Long = ((SystemClock.elapsedRealtimeNanos() - startNanos) / 1_000_000L).coerceAtLeast(0L)
}

