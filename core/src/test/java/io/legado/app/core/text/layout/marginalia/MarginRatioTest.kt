package io.legado.app.core.text.layout.marginalia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 留白比单测：非法回落、上限压缩、满幅留痕。纯 JVM 夹具。
 */
class MarginRatioTest {

    // ① 任一比值为负判 invalid，回落默认 3:2 / 2:2。
    @Test
    fun `negative ratio is invalid and falls back to default`() {
        val ratio = MarginRatio.of(top = -0.1f, bottom = 0.2f, outer = 0.2f, inner = 0.2f)
        assertTrue(ratio.invalid)
        assertFalse(ratio.squeezed)
        val def = MarginRatio.default()
        assertEquals(def.top, ratio.top, 1e-6f)
        assertEquals(def.bottom, ratio.bottom, 1e-6f)
        assertEquals(def.outer, ratio.outer, 1e-6f)
        assertEquals(def.inner, ratio.inner, 1e-6f)
    }

    // ② 四项和超上限等比压缩标 squeezed，版心不低于四成（留白合计不超上限）。
    @Test
    fun `ratio over cap is squeezed and core keeps at least forty percent`() {
        val ratio = MarginRatio.of(top = 0.3f, bottom = 0.3f, outer = 0.3f, inner = 0.3f)
        assertTrue(ratio.squeezed)
        assertFalse(ratio.invalid)
        // 压缩后留白合计贴上限，版心占比 = 1 − 合计 ≥ 0.4。
        assertTrue(ratio.total <= MarginRatio.DEFAULT_MAX_RATIO + 1e-6f)
        assertTrue(1f - ratio.total >= 0.4f - 1e-6f)
        // 等比压缩：四项相对比例不变，仍两两相等。
        assertEquals(ratio.top, ratio.bottom, 1e-6f)
        assertEquals(ratio.outer, ratio.inner, 1e-6f)
    }

    // ③ 四项全为 0 标 edgeToEdge，无留白满幅排布。
    @Test
    fun `all zero ratio is edge to edge`() {
        val ratio = MarginRatio.of(0f, 0f, 0f, 0f)
        assertTrue(ratio.edgeToEdge)
        assertFalse(ratio.squeezed)
        assertEquals(0f, ratio.total, 1e-6f)
    }

    // 正常比例不挂任何留痕标记。
    @Test
    fun `healthy ratio carries no flag`() {
        val ratio = MarginRatio.of(top = 0.18f, bottom = 0.12f, outer = 0.15f, inner = 0.15f)
        assertFalse(ratio.invalid)
        assertFalse(ratio.squeezed)
        assertFalse(ratio.edgeToEdge)
    }
}
