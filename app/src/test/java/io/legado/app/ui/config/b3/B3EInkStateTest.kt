package io.legado.app.ui.config.b3

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * R14 墨水屏静态模式聚合件单测（纯 JVM，无 Android / Compose 依赖）。
 * 覆盖：全关、全开、只开部分、四项独立性边界。
 */
class B3EInkStateTest {

    @Test
    fun `all off is standard mode and summary lists nothing`() {
        val state = B3EInkState(
            animDisabled = false,
            particlesDisabled = false,
            threeDDisabled = false,
            grayPalette = false,
        )
        assertFalse(state.animDisabled)
        assertFalse(state.particlesDisabled)
        assertFalse(state.threeDDisabled)
        assertFalse(state.grayPalette)
        assertFalse(state.isEInkMode)
        assertEquals(0, state.degradedCount)
        assertEquals("标准模式", state.summary)
    }

    @Test
    fun `all on is e-ink mode and summary lists four in spec order`() {
        val state = B3EInkState(true, true, true, true)
        assertTrue(state.isEInkMode)
        assertEquals(4, state.degradedCount)
        assertTrue(state.animDisabled)
        assertTrue(state.particlesDisabled)
        assertTrue(state.threeDDisabled)
        assertTrue(state.grayPalette)
        assertEquals("已降级 · 关动画 · 关粒子 · 关 3D · 黑白灰配色", state.summary)
    }

    @Test
    fun `partial on lists only active entries in spec order`() {
        val state = B3EInkState(
            animDisabled = true,
            particlesDisabled = false,
            threeDDisabled = false,
            grayPalette = true,
        )
        assertTrue(state.isEInkMode)
        assertEquals(2, state.degradedCount)
        assertTrue(state.animDisabled)
        assertTrue(state.grayPalette)
        assertEquals("已降级 · 关动画 · 黑白灰配色", state.summary)
    }

    @Test
    fun `switches are independent one at a time`() {
        val onlyAnim = B3EInkState(true, false, false, false)
        assertTrue(onlyAnim.animDisabled)
        assertFalse(onlyAnim.particlesDisabled)
        assertFalse(onlyAnim.threeDDisabled)
        assertFalse(onlyAnim.grayPalette)
        assertEquals("已降级 · 关动画", onlyAnim.summary)

        val onlyParticles = B3EInkState(false, true, false, false)
        assertTrue(onlyParticles.particlesDisabled)
        assertFalse(onlyParticles.animDisabled)
        assertFalse(onlyParticles.threeDDisabled)
        assertFalse(onlyParticles.grayPalette)
        assertEquals("已降级 · 关粒子", onlyParticles.summary)

        val onlyThreeD = B3EInkState(false, false, true, false)
        assertTrue(onlyThreeD.threeDDisabled)
        assertFalse(onlyThreeD.animDisabled)
        assertFalse(onlyThreeD.particlesDisabled)
        assertFalse(onlyThreeD.grayPalette)
        assertEquals("已降级 · 关 3D", onlyThreeD.summary)

        val onlyGray = B3EInkState(false, false, false, true)
        assertTrue(onlyGray.grayPalette)
        assertFalse(onlyGray.animDisabled)
        assertFalse(onlyGray.particlesDisabled)
        assertFalse(onlyGray.threeDDisabled)
        assertEquals("已降级 · 黑白灰配色", onlyGray.summary)
    }

    @Test
    fun `two non-adjacent switches do not drag the rest`() {
        val state = B3EInkState(animDisabled = true, particlesDisabled = false, threeDDisabled = true, grayPalette = false)
        assertTrue(state.animDisabled)
        assertTrue(state.threeDDisabled)
        assertFalse(state.particlesDisabled)
        assertFalse(state.grayPalette)
        assertEquals(2, state.degradedCount)
        assertEquals("已降级 · 关动画 · 关 3D", state.summary)
    }
}
