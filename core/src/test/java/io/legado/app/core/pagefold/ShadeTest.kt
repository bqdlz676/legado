package io.legado.app.core.pagefold

import io.legado.app.core.pagefold.shade.ShadeBacklight
import io.legado.app.core.pagefold.shade.ShadeClamp
import io.legado.app.core.pagefold.shade.ShadeGradient
import io.legado.app.core.pagefold.shade.ShadeSample
import io.legado.app.core.pagefold.shade.ShadeSide
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 明暗梯度 / 背光压暗 / 端点钳制单测（纯 JVM，只用 org.junit + Assert.*，浮点带容差）。
 *
 * 覆盖口径：线性插值中点与两端；越界参数位钳制；脏端点拒入；背光侧乘衰减；迎光面与
 * 朝向不明不动；强度超界钳一；全压暗到 0；值域内保留；越值域夹回；非有限回落暗部；
 * 采样有限性。
 */
class ShadeTest {

    @Test
    fun `gradient interpolates interior parameter`() {
        val result = ShadeGradient.lightAt(u = 0.5, lightAtStart = 0.2, lightAtEnd = 0.8)
        assertFalse(result.illegal)
        assertEquals(0.5, result.light, 1e-12)
        assertFalse(result.uClamped)
    }

    @Test
    fun `gradient returns start stop at zero`() {
        val result = ShadeGradient.lightAt(u = 0.0, lightAtStart = 0.2, lightAtEnd = 0.8)
        assertEquals(0.2, result.light, 1e-12)
    }

    @Test
    fun `gradient returns end stop at one`() {
        val result = ShadeGradient.lightAt(u = 1.0, lightAtStart = 0.2, lightAtEnd = 0.8)
        assertEquals(0.8, result.light, 1e-12)
    }

    @Test
    fun `gradient clamps u above one to end stop`() {
        val result = ShadeGradient.lightAt(u = 1.5, lightAtStart = 0.2, lightAtEnd = 0.8)
        assertTrue(result.uClamped)
        assertEquals(0.8, result.light, 1e-12)
    }

    @Test
    fun `gradient clamps u below zero to start stop`() {
        val result = ShadeGradient.lightAt(u = -0.4, lightAtStart = 0.2, lightAtEnd = 0.8)
        assertTrue(result.uClamped)
        assertEquals(0.2, result.light, 1e-12)
    }

    @Test
    fun `gradient rejects non finite stop`() {
        val result = ShadeGradient.lightAt(u = 0.5, lightAtStart = Double.POSITIVE_INFINITY, lightAtEnd = 0.8)
        assertTrue(result.illegal)
        assertEquals(0.0, result.light, 1e-12)
    }

    @Test
    fun `backlight darkens back side by strength`() {
        val result = ShadeBacklight.apply(light = 0.8, side = ShadeSide.BACK, strength = 0.5)
        assertTrue(result.valid)
        assertTrue(result.suppressed)
        assertEquals(0.4, result.light, 1e-12)
    }

    @Test
    fun `backlight leaves front side unchanged`() {
        val result = ShadeBacklight.apply(light = 0.8, side = ShadeSide.FRONT, strength = 0.5)
        assertFalse(result.suppressed)
        assertEquals(0.8, result.light, 1e-12)
    }

    @Test
    fun `backlight clamps strength above one to full darken`() {
        val result = ShadeBacklight.apply(light = 0.8, side = ShadeSide.BACK, strength = 2.0)
        assertTrue(result.strengthClamped)
        assertEquals(0.0, result.light, 1e-12)
    }

    @Test
    fun `backlight leaves unknown side untouched`() {
        val result = ShadeBacklight.apply(light = 0.6, side = ShadeSide.UNKNOWN, strength = 0.7)
        assertFalse(result.suppressed)
        assertEquals(0.6, result.light, 1e-12)
    }

    @Test
    fun `clamp keeps in range light unchanged`() {
        val result = ShadeClamp.clamp(0.5)
        assertFalse(result.clamped)
        assertFalse(result.illegalFallback)
        assertEquals(0.5, result.light, 1e-12)
    }

    @Test
    fun `clamp pulls over range light to high end`() {
        val result = ShadeClamp.clamp(1.4)
        assertTrue(result.clamped)
        assertEquals(ShadeClamp.HI, result.light, 1e-12)
    }

    @Test
    fun `clamp pulls under range light to low end`() {
        val result = ShadeClamp.clamp(-0.2)
        assertTrue(result.clamped)
        assertEquals(ShadeClamp.LO, result.light, 1e-12)
    }

    @Test
    fun `clamp falls back to low end on non finite`() {
        val result = ShadeClamp.clamp(Double.NaN)
        assertTrue(result.illegalFallback)
        assertEquals(ShadeClamp.LO, result.light, 1e-12)
    }

    @Test
    fun `sample finite check separates dirty sample`() {
        val clean = ShadeSample(u = 0.3, light = 0.7)
        val dirty = ShadeSample(u = Double.NEGATIVE_INFINITY, light = 0.7)
        assertTrue(clean.isFinite())
        assertFalse(dirty.isFinite())
    }
}
