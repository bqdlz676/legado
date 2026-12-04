package io.legado.app.core.text.layout.marginalia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 手动覆写单测：有效值压过默认、负值忽略、无有效覆写沿用。纯 JVM 夹具。
 */
class OverrideTest {

    private val base = MarginRatio.of(top = 0.1f, bottom = 0.1f, outer = 0.1f, inner = 0.1f)

    // ⑦ 有效手动值以 manual 为准，未覆写方向沿用 base。
    @Test
    fun `valid manual overrides base`() {
        val result = Override.override(base, ManualMargin(top = 0.25f))
        assertFalse(result.noOverride)
        assertFalse(result.ignored)
        assertEquals(0.25f, result.ratio.top, 1e-6f)
        assertEquals(base.bottom, result.ratio.bottom, 1e-6f)
        assertEquals(base.outer, result.ratio.outer, 1e-6f)
        assertEquals(base.inner, result.ratio.inner, 1e-6f)
    }

    // ⑧ manual 负值判忽略标 ignored，该项沿用 base；有效项仍生效。
    @Test
    fun `negative manual is ignored and keeps base`() {
        val result = Override.override(base, ManualMargin(top = 0.25f, bottom = -1f))
        assertTrue(result.ignored)
        assertFalse(result.noOverride)
        assertEquals(0.25f, result.ratio.top, 1e-6f)
        assertEquals(base.bottom, result.ratio.bottom, 1e-6f)
    }

    // ⑨ 无任何有效覆写标 noOverride，原样沿用 base。
    @Test
    fun `no valid override keeps base and flags noOverride`() {
        val result = Override.override(base, ManualMargin())
        assertTrue(result.noOverride)
        assertFalse(result.ignored)
        assertEquals(base.top, result.ratio.top, 1e-6f)
        assertEquals(base.bottom, result.ratio.bottom, 1e-6f)
        assertEquals(base.outer, result.ratio.outer, 1e-6f)
        assertEquals(base.inner, result.ratio.inner, 1e-6f)
    }

    // 覆写后总和超上限仍走同一口径压缩，标 squeezed。
    @Test
    fun `overwritten sum over cap is squeezed`() {
        val result = Override.override(base, ManualMargin(top = 0.5f, outer = 0.5f))
        assertTrue(result.ratio.squeezed)
        assertTrue(result.ratio.total <= MarginRatio.DEFAULT_MAX_RATIO + 1e-6f)
    }
}
