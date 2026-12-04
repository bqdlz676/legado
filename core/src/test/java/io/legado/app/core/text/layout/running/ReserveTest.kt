package io.legado.app.core.text.layout.running

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 版心扣除单测：可用高扣除口径、非法页高、挤瘦补救、负高钳 0。纯 JVM 夹具。
 */
class ReserveTest {

    private val openBand = RunningBand.of(40f, 30f, 10f, false, true, true)

    // ③ 可用高 = 页高 − 页眉带 − 页脚带 − 上下两段呼吸（2×gutter）。
    @Test
    fun `available height subtracts both bands and top bottom gutters`() {
        val reserve = Reserve.reserve(openBand, pageHeight = 300f, lineHeightPx = 20f)
        // 300 − 40 − 30 − 2×10 = 210；不低于三行最小高（60）。
        assertEquals(210f, reserve.availableHeightPx, 1e-6f)
        assertFalse(reserve.invalid)
        assertFalse(reserve.starved)
        assertFalse(reserve.clamped)
    }

    // ④ pageHeight ≤0：判 invalid 返 0，不给补救标记。
    @Test
    fun `nonpositive page height is invalid with zero available`() {
        val zero = Reserve.reserve(openBand, pageHeight = 0f)
        assertTrue(zero.invalid)
        assertEquals(0f, zero.availableHeightPx, 1e-6f)
        assertFalse(zero.suggestCloseHeader)
        assertFalse(zero.suggestCloseFooter)

        val negative = Reserve.reserve(openBand, pageHeight = -12f)
        assertTrue(negative.invalid)
        assertEquals(0f, negative.availableHeightPx, 1e-6f)
    }

    // ⑤ 可用高低于最小正文高：判 starved，页眉页脚都开着时给两种补救标记。
    @Test
    fun `starved body suggests closing both bands`() {
        val band = RunningBand.of(40f, 20f, 5f, false, true, true)
        val reserve = Reserve.reserve(band, pageHeight = 70f, lineHeightPx = 20f)
        // 70 − 40 − 20 − 2×5 = 0 < 三行最小高 60。
        assertTrue(reserve.starved)
        assertTrue(reserve.suggestCloseHeader)
        assertTrue(reserve.suggestCloseFooter)
    }

    // ⑥ 扣除后为负：钳 0 标 clamped；已关掉的带不再进补救建议。
    @Test
    fun `negative available clamps to zero`() {
        val band = RunningBand.of(40f, 30f, 5f, false, true, true)
        val reserve = Reserve.reserve(band, pageHeight = 50f, lineHeightPx = 20f)
        // 50 − 40 − 30 − 2×5 = −30。
        assertTrue(reserve.clamped)
        assertEquals(0f, reserve.availableHeightPx, 1e-6f)

        val headerHidden = RunningBand.of(40f, 30f, 5f, false, false, true)
        val hiddenReserve = Reserve.reserve(headerHidden, pageHeight = 20f, lineHeightPx = 20f)
        assertTrue(hiddenReserve.starved)
        assertFalse(hiddenReserve.suggestCloseHeader)
        assertTrue(hiddenReserve.suggestCloseFooter)
    }
}
