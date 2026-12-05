package com.questionbank.app

import android.content.Context
import android.graphics.Color
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.questionbank.app.ui.question.FormulaBitmapRenderer
import com.questionbank.app.ui.question.formulaCacheKey
import com.questionbank.app.ui.question.formulaFontSizeDp
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith

/** Probes the actual bundled RaTeX 0.1.15 parser; unsupported commands are reported for import-preview warnings. */
@RunWith(AndroidJUnit4::class)
class RaTeXCompatibilityTest {
    @Test fun supportedAndRiskyComparisonCommandsDoNotCrash() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fontDp = formulaFontSizeDp(16f, context.resources.configuration.fontScale)
        val color = Color.BLACK
        val formulas = listOf(
            "\\frac{a}{b}",
            "a \\ngtr b",
            "a \\nleq b",
            "a \\not\\geq b",
            "a \\geq b",
        )
        formulas.forEach { latex ->
            val key = formulaCacheKey(latex, fontDp, false, color, context.resources.displayMetrics.density, context.resources.configuration.fontScale)
            val bitmap = runCatching { FormulaBitmapRenderer.render(context, latex, fontDp, false, color, key) }.getOrNull()
            Log.i("QB_PERF", "event=ratex_compat formula=$latex supported=${bitmap != null}")
            // Plain \\frac is the baseline every card relies on: it must render. The other commands are only reported.
            if (latex == "\\frac{a}{b}") assertTrue("RaTeX could not render \\frac", bitmap != null)
        }
    }
}
