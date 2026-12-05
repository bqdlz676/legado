package io.legado.app.core.text.layout.axle

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心扣除单测：扣除口径、非法页体、挤瘦保一行、尺寸恒正。纯 JVM 夹具。
 */
class InsetTest {

    private val rightSpec = AxleSpec.of(
        headPx = 40f, tailPx = 30f, rollPx = 20f,
        headGapPx = 10f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
    )

    // ③ 可排矩形 = 页尺寸 − 上下轴头 − 卷边 − 两处留白；右侧卷起时左沿对齐 0。
    @Test
    fun `rectangle subtracts axles roll edge and both gaps`() {
        val inset = AxleInset.inset(rightSpec, pageWidthPx = 300f, pageHeightPx = 300f)
        assertFalse(inset.invalid)
        assertFalse(inset.exhausted)
        assertFalse(inset.shrunk)
        // 高：300 − 40 − 30 − 2×10 = 210；上沿 = 40 + 10 = 50。
        assertEquals(50f, inset.rect.y, 1e-6f)
        assertEquals(210f, inset.rect.h, 1e-6f)
        // 宽：300 − 20（卷边）− 8（横留白）= 272；右卷，左沿 = 0。
        assertEquals(0f, inset.rect.x, 1e-6f)
        assertEquals(272f, inset.rect.w, 1e-6f)
    }

    // ③ 左侧卷起时左沿让出卷边 + 横留白；NONE 两侧都不扣横向。
    @Test
    fun `left roll pads left edge and none keeps full width`() {
        val leftSpec = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.LEFT, pageHeightPx = 300f,
        )
        val left = AxleInset.inset(leftSpec, pageWidthPx = 300f, pageHeightPx = 300f)
        assertEquals(28f, left.rect.x, 1e-6f)
        assertEquals(272f, left.rect.w, 1e-6f)

        val noneSpec = AxleSpec.of(
            headPx = 40f, tailPx = 30f, rollPx = 20f,
            headGapPx = 10f, rollGapPx = 8f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        val none = AxleInset.inset(noneSpec, pageWidthPx = 300f, pageHeightPx = 300f)
        assertEquals(0f, none.rect.x, 1e-6f)
        assertEquals(300f, none.rect.w, 1e-6f)
    }

    // ④ 页宽 / 页高 ≤0 判 invalid，返空矩形。
    @Test
    fun `nonpositive page size is invalid with empty rectangle`() {
        val zeroW = AxleInset.inset(rightSpec, pageWidthPx = 0f, pageHeightPx = 300f)
        assertTrue(zeroW.invalid)
        assertEquals(0f, zeroW.rect.w, 1e-6f)
        assertEquals(0f, zeroW.rect.h, 1e-6f)

        val negH = AxleInset.inset(rightSpec, pageWidthPx = 300f, pageHeightPx = -12f)
        assertTrue(negH.invalid)
        assertEquals(0f, negH.rect.w, 1e-6f)
        assertEquals(0f, negH.rect.h, 1e-6f)
    }

    // ⑤ 扣除后可排为负判 exhausted；轴头按比例缩到刚好留一行，标 shrunk。
    @Test
    fun `exhausted space shrinks axles to keep one line`() {
        val line = 20f
        val pageH = 120f
        val head = 70f
        val tail = 70f
        val gap = 5f
        val pageW = 300f
        // 规格钳制按大页高（300）判 tooTall，避免上下轴头在规格层被前置压到四分之一；
        // 挤瘦路径由 inset 按实际小页高 120 触发。
        val spec = AxleSpec.of(
            headPx = head, tailPx = tail, rollPx = 0f,
            headGapPx = gap, rollGapPx = 0f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        val inset = AxleInset.inset(spec, pageWidthPx = pageW, pageHeightPx = pageH, lineHeightPx = line)
        assertTrue(inset.exhausted)
        assertTrue(inset.shrunk)
        // 挤瘦后可排高 = 一行行高；上下轴头按同比例缩，合计不超页体。
        assertEquals(line, inset.rect.h, 1e-6f)
        assertTrue(inset.rect.y + inset.rect.h <= pageH + 1e-6f)
    }

    // ⑥ shrunk 之后可排宽 / 高恒为正，绝不返负尺寸。
    @Test
    fun `shrunk rectangle dimensions stay positive`() {
        // 竖向挤瘦：两轴吃光页高；规格按大页高钳制，避免 tooTall 前置压轴头。
        val tallSpec = AxleSpec.of(
            headPx = 70f, tailPx = 70f, rollPx = 0f,
            headGapPx = 5f, rollGapPx = 0f, side = AxleSide.NONE, pageHeightPx = 300f,
        )
        val tall = AxleInset.inset(tallSpec, pageWidthPx = 300f, pageHeightPx = 120f, lineHeightPx = 20f)
        assertTrue(tall.shrunk)
        assertTrue(tall.rect.w > 0f)
        assertTrue(tall.rect.h > 0f)

        // 横向挤瘦：卷边吃光页宽。
        val wideSpec = AxleSpec.of(
            headPx = 0f, tailPx = 0f, rollPx = 80f,
            headGapPx = 0f, rollGapPx = 8f, side = AxleSide.RIGHT, pageHeightPx = 300f,
        )
        val wide = AxleInset.inset(wideSpec, pageWidthPx = 60f, pageHeightPx = 300f, lineHeightPx = 20f)
        assertTrue(wide.exhausted)
        assertTrue(wide.shrunk)
        assertTrue(wide.rect.w > 0f)
        assertTrue(wide.rect.h > 0f)
    }
}
