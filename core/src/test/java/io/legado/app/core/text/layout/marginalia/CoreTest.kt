package io.legado.app.core.text.layout.marginalia

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心几何单测：非法页体、最小可排兜底、竖排换轴。纯 JVM 夹具。
 */
class CoreTest {

    // ④ 页宽 / 页高 ≤0 判 invalid，返空矩形。
    @Test
    fun `nonpositive page size is invalid with empty rectangle`() {
        val ratio = MarginRatio.default()
        val zeroW = Core.core(ratio, pageW = 0f, pageH = 300f)
        assertTrue(zeroW.invalid)
        assertEquals(0f, zeroW.rect.w, 1e-6f)
        assertEquals(0f, zeroW.rect.h, 1e-6f)

        val negH = Core.core(ratio, pageW = 300f, pageH = -12f)
        assertTrue(negH.invalid)
        assertEquals(0f, negH.rect.w, 1e-6f)
        assertEquals(0f, negH.rect.h, 1e-6f)
    }

    // ⑤ 版心小于最小可排判 starved，留白等比压到刚好达标，标 shrunk。
    @Test
    fun `starved core shrinks margins to just fit minimum rows`() {
        // 上下留白偏重：原始可排高 48，小于三行门槛 60。
        val ratio = MarginRatio.of(
            top = 0.2f, bottom = 0.2f, outer = 0.05f, inner = 0.05f,
        )
        val core = Core.core(
            ratio, pageW = 80f, pageH = 80f,
            minLines = 3, lineHeightPx = 20f, minCols = 1, charWidthPx = 20f,
        )
        assertTrue(core.starved)
        assertTrue(core.shrunk)
        // 挤瘦后可排高刚好够三行（60），且不越出页体。
        assertEquals(60f, core.rect.h, 1e-6f)
        assertTrue(core.rect.y + core.rect.h <= 80f + 1e-6f)
        assertTrue(core.rect.w > 0f)
    }

    // ⑥ 竖排显式换轴：外/内落上下，天头/地脚落左右，结果与横排不同。
    @Test
    fun `vertical swaps axes and differs from horizontal`() {
        // 直接构造非对称比例，避免上限压缩扰动几何对照。
        val ratio = MarginRatio(top = 0.30f, bottom = 0.10f, outer = 0.20f, inner = 0.10f)
        val horizontal = Core.core(ratio, pageW = 300f, pageH = 300f, vertical = false)
        val vertical = Core.core(ratio, pageW = 300f, pageH = 300f, vertical = true)

        assertFalse(horizontal.invalid)
        assertFalse(vertical.invalid)
        // 横排 x 取 outer、y 取 top；竖排 x 取 top、y 取 outer，两轴必须错开。
        assertTrue(horizontal.rect.x != vertical.rect.x || horizontal.rect.y != vertical.rect.y)
        assertEquals(60f, horizontal.rect.x, 1e-6f)
        assertEquals(90f, horizontal.rect.y, 1e-6f)
        assertEquals(90f, vertical.rect.x, 1e-6f)
        assertEquals(60f, vertical.rect.y, 1e-6f)
    }

    // 正常页体不挂 starved / shrunk，版心落在页体内。
    @Test
    fun `healthy core stays inside page`() {
        val ratio = MarginRatio.default()
        val core = Core.core(ratio, pageW = 300f, pageH = 300f)
        assertFalse(core.invalid)
        assertFalse(core.starved)
        assertFalse(core.shrunk)
        assertTrue(core.rect.w > 0f)
        assertTrue(core.rect.h > 0f)
        assertTrue(core.rect.right <= 300f + 1e-6f)
        assertTrue(core.rect.bottom <= 300f + 1e-6f)
    }
}
