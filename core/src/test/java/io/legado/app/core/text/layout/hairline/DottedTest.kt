package io.legado.app.core.text.layout.hairline

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 虚线排布单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单⑦dash/gap ≤0 判 invalid；⑧段数超上限截断标 overCap；
 * ⑨首段扣相位、相位非零时首段短于后续段；附相位越界归一化留痕。
 */
class DottedTest {

    // ⑦ dashPx / gapPx ≤0 判 invalid，回落默认 dash/gap，仍出段列不抛空。
    @Test
    fun `dash 或 gap 非正判 invalid 回落默认`() {
        val zeroDash = DottedResult.dotted(lengthPx = 40f, dashPx = 0f, gapPx = 4f, phase = 0f)
        assertTrue(zeroDash.invalid)
        assertTrue(zeroDash.segments.isNotEmpty())

        val negativeGap = DottedResult.dotted(lengthPx = 40f, dashPx = 4f, gapPx = -1f, phase = 0f)
        assertTrue(negativeGap.invalid)
        assertTrue(negativeGap.segments.isNotEmpty())

        val valid = DottedResult.dotted(lengthPx = 40f, dashPx = 4f, gapPx = 4f, phase = 0f)
        assertFalse(valid.invalid)
    }

    // ⑧ 段数超 [DottedResult.SEGMENT_CAP] 截断，标 overCap；段列只留前段。
    @Test
    fun `虚线段数超上限截断标 overCap`() {
        val dotted = DottedResult.dotted(lengthPx = 20000f, dashPx = 1f, gapPx = 1f, phase = 0f)

        assertTrue(dotted.overCap)
        assertEquals(DottedResult.SEGMENT_CAP, dotted.segmentCount)
    }

    // ⑨ 首段长度扣相位偏移：相位非零时首段短于后续完整 dash；相位为零首段即完整 dash。
    @Test
    fun `首段扣相位非零时短于后续段`() {
        val phased = DottedResult.dotted(lengthPx = 100f, dashPx = 6f, gapPx = 4f, phase = 2f)
        assertEquals(4f, phased.segments.first().lengthPx, 0f)
        assertTrue(phased.segments[1].lengthPx > phased.segments.first().lengthPx)
        assertEquals(6f, phased.segments[1].lengthPx, 0f)

        val plain = DottedResult.dotted(lengthPx = 100f, dashPx = 6f, gapPx = 4f, phase = 0f)
        assertEquals(6f, plain.segments.first().lengthPx, 0f)
    }

    // 相位越界按周期归一化并标 clamped；归一化后首段同样扣相位。
    @Test
    fun `越界相位按周期归一化标 clamped`() {
        val period = 6f + 4f
        val dotted = DottedResult.dotted(lengthPx = 60f, dashPx = 6f, gapPx = 4f, phase = period + 2f)

        assertTrue(dotted.clamped)
        assertEquals(4f, dotted.segments.first().lengthPx, 0f)
    }
}
