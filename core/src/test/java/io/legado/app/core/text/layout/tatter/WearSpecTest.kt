package io.legado.app.core.text.layout.tatter

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 磨损规格钳制单测（纯 JVM，只用 org.junit）。
 *
 * 覆盖派单①孔数负值钳 0 标 clamped；②撕裂深度 / 缺角超短页边 1/3 钳制标 clamped。
 * 夹具页 300×480，短边 300，1/3 上限 100。
 */
class WearSpecTest {

    private fun spec(
        holeCount: Int = 2,
        holeRadiusPx: Double = 10.0,
        tearDepthPx: Double = 30.0,
        cornerCutPx: Double = 30.0,
        pageW: Double = 300.0,
        pageH: Double = 480.0,
    ) = WearSpec.of(holeCount, holeRadiusPx, tearDepthPx, cornerCutPx, pageW, pageH)

    // ① holeCount <0 钳到 0 并标 clamped；正值不标。
    @Test
    fun `negative hole count clamped to zero`() {
        val negative = spec(holeCount = -3)
        assertEquals(0, negative.holeCount)
        assertTrue(negative.clamped)

        val zero = spec(holeCount = 0)
        assertFalse(zero.clamped)

        val positive = spec(holeCount = 5)
        assertFalse(positive.clamped)
    }

    // ② tearDepth / cornerCut 超短页边 1/3（100）钳到上限并标 clamped；限内不标。
    @Test
    fun `tear and corner over one third clamped`() {
        val over = spec(tearDepthPx = 150.0, cornerCutPx = 150.0)
        assertEquals(100.0, over.tearDepthPx, 1e-9)
        assertEquals(100.0, over.cornerCutPx, 1e-9)
        assertTrue(over.clamped)

        val within = spec(tearDepthPx = 50.0, cornerCutPx = 50.0)
        assertEquals(50.0, within.tearDepthPx, 1e-9)
        assertEquals(50.0, within.cornerCutPx, 1e-9)
        assertFalse(within.clamped)
    }
}
