package io.legado.app.ui.map.globe.astro.cosmo

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 三挂件四态判定单测（纯 JVM）。
 *
 * 为什么这些必须能单测：验收两条判据是“三态各有可见差异”“禁用态不响应点击”。
 * 前者是 alpha 表是否两两可分（可算），后者是手势修饰是否挂上（结构保证，见 CosmoWidgetPhaseUi）。
 * 若不给判据任何可跑证据，这活只能靠人眼看，二十条线各做一遍就各不相同。
 */
class CosmoWidgetPhaseTest {

    @Test
    fun `禁用优先于按住与悬停`() {
        assertEquals(CosmoWidgetPhase.DISABLED, phaseOf(enabled = false, pressed = true, hovered = true))
        assertEquals(CosmoWidgetPhase.DISABLED, phaseOf(enabled = false, pressed = false, hovered = true))
        assertEquals(CosmoWidgetPhase.DISABLED, phaseOf(enabled = false, pressed = false, hovered = false))
    }

    @Test
    fun `按下优先于悬停`() {
        assertEquals(CosmoWidgetPhase.PRESSED, phaseOf(enabled = true, pressed = true, hovered = true))
    }

    @Test
    fun `空闲与悬停可区分`() {
        assertEquals(CosmoWidgetPhase.HOVER, phaseOf(enabled = true, pressed = false, hovered = true))
        assertEquals(CosmoWidgetPhase.IDLE, phaseOf(enabled = true, pressed = false, hovered = false))
    }

    @Test
    fun `按下与禁用各自独占一个透明度`() {
        val pressed = alphaOf(CosmoWidgetPhase.PRESSED)
        val disabled = alphaOf(CosmoWidgetPhase.DISABLED)
        assertNotEquals(pressed, disabled)
        assertTrue("按下应比禁用更实", pressed > disabled)
        assertTrue("禁用应在 0.4 以下，暗底上要能看出不能点", disabled < 0.4f)
    }

    @Test
    fun `四态透明度至少三个不同值`() {
        assertTrue(CosmoWidgetPhase.isDistinguishable())
        assertEquals(setOf(1f, 0.86f, 0.38f), CosmoWidgetPhase.entries.map { alphaOf(it) }.toSet())
    }

    @Test
    fun `读屏标签四态各不相同`() {
        val labels = CosmoWidgetPhase.entries.map { textOf(it) }
        assertEquals(labels.size, labels.toSet().size)
    }

    @Test
    fun `悬停辉光放大比例大于一`() {
        assertTrue(HOVER_GLOW_SCALE > 1f)
    }
}
