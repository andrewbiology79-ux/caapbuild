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
            "a \\nless b",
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

    /**
     * STEP 8 of the AI instruction (QuestionBank_AI_Instruction.txt) tells the AI to write these commands, so the app must be able to
     * draw every one of them. Here they are real LaTeX (the doubled backslashes of the JSON text are already undone). All formulas are
     * tried; the failure message lists every one that RaTeX could not draw, so one run shows the whole picture. A command that fails
     * here must be moved into the "only reported" test above or forbidden in the instruction.
     */
    @Test fun commandsTheAiInstructionAsksForCanBeDrawn() = runBlocking {
        val context = ApplicationProvider.getApplicationContext<Context>()
        val fontDp = formulaFontSizeDp(16f, context.resources.configuration.fontScale)
        val color = Color.BLACK
        // (latex, displayMode): display mode is what "$$ ... $$" uses.
        val formulas: List<Pair<String, Boolean>> = listOf(
            """\frac{v-u}{t}""" to false,
            """\sqrt{4^2 + 3^2}""" to false,
            """20\,\text{m/s}""" to false,
            """5.3\,\text{kmh}^{-1}""" to false,
            """9.8\,\text{m/s}^2""" to false,
            """30^\circ""" to false,
            """5\%""" to false,
            """10\,\Omega""" to false,
            """\vec{A} \cdot \vec{B}""" to false,
            """\overrightarrow{AB}""" to false,
            """|\vec{A}|""" to false,
            """\left| \frac{a}{b} \right|""" to false,
            """\hat{i} + \hat{j} + \hat{k}""" to false,
            """\nabla \times \vec{F}""" to false,
            """\vec{\nabla}""" to false,
            """\frac{\partial f}{\partial t}""" to false,
            """\frac{\partial^2 f}{\partial x^2}""" to false,
            """\therefore a = 4""" to false,
            """\because a = 4""" to false,
            """a \Rightarrow b""" to false,
            """a \neq b""" to false,
            """a \geq b""" to false,
            """a \leq b""" to false,
            """a \approx b""" to false,
            """a \pm b""" to false,
            """a \times b""" to false,
            """a \div b""" to false,
            """\Delta OMN""" to false,
            """\theta + \alpha + \beta + \pi""" to false,
            """\sin\theta + \cos^{-1} x + \tan x + \log x""" to false,
            """R_x^2""" to false,
            """V_{AB}""" to false,
            """x_{1}""" to false,
            """F_{x_{1}}""" to false,
            """\vec{F}_{x_{1}}""" to false,
            """\left\{ \frac{a}{b} \right\}""" to false,
            """\{ a, b \}""" to false,
            """A(1, -1, 2)""" to false,
            """\text{t} = \frac{\text{নদীর প্রস্থ}}{\text{প্রস্থ বরাবর বেগের উপাংশ}}""" to false,
            """\begin{aligned} a &= \frac{v-u}{t} \\ &= \frac{20-0}{5} \\ &= 4\,\text{m/s}^2 \end{aligned}""" to true,
            """\begin{vmatrix} \hat{i} & \hat{j} & \hat{k} \\ \frac{\partial}{\partial x} & \frac{\partial}{\partial y} & \frac{\partial}{\partial z} \\ x^2y & y^2z & z^2x \end{vmatrix}""" to true,
        )
        val failed = formulas.filter { (latex, display) ->
            val key = formulaCacheKey(latex, fontDp, display, color, context.resources.displayMetrics.density, context.resources.configuration.fontScale)
            val bitmap = runCatching { FormulaBitmapRenderer.render(context, latex, fontDp, display, color, key) }.getOrNull()
            Log.i("QB_PERF", "event=ratex_ai_instruction formula=$latex display=$display supported=${bitmap != null}")
            bitmap == null
        }.map { it.first }
        assertTrue("RaTeX could not draw ${failed.size} of ${formulas.size} formulas the AI instruction asks for:\n" + failed.joinToString("\n"), failed.isEmpty())
    }
}
