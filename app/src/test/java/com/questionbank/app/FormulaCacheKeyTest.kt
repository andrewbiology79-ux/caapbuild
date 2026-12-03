package com.questionbank.app

import com.questionbank.app.ui.question.formulaCacheKey
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test

class FormulaCacheKeyTest {
    private fun key(
        f: String = "x^2", size: Float = 16f, display: Boolean = false, color: Int = 0xFF000000.toInt(),
        density: Float = 2.5f, fontScale: Float = 1f,
    ) = formulaCacheKey(f, size, display, color, density, fontScale)

    @Test fun sameInputsGiveSameKey() = assertEquals(key(), key())

    @Test fun everythingThatChangesThePictureChangesTheKey() {
        val base = key()
        assertNotEquals(base, key(f = "x^3"))
        assertNotEquals(base, key(size = 18f))
        assertNotEquals(base, key(display = true))
        assertNotEquals(base, key(color = 0xFFFFFFFF.toInt()))
        assertNotEquals(base, key(density = 3f))
        assertNotEquals(base, key(fontScale = 1.3f))
    }
}
