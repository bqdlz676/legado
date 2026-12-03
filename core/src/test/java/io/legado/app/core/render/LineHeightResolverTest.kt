package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LineHeightResolver] 行距字号联动换算单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：默认字号默认倍数直排、字号 ×1.8 落点、字号夹取下界 / 上界、倍数超上限夹取、倍数低于
 * 下限夹取、最大行高反推夹取倍数、字号 0 / 倍数 0 / 负字号 / 负倍数拒绝、非有限值拒绝、幂等、
 * 倍数恰好 1.8、极小字号、极大字号、大样本抽样合法域、事件序列确定序、夹取原值带回、行高未触
 * 上限不反推、默认常量锚定。单测只写不跑，留 B 段云端 CI 执行。
 */
class LineHeightResolverTest {

    /** 取已换算分支；类型不符即失败，等价类型断言。 */
    private fun converted(state: LineHeightState): LineHeightState.Converted =
        state as LineHeightState.Converted

    /** 取已夹取分支；类型不符即失败。 */
    private fun clamped(state: LineHeightState): LineHeightState.Clamped =
        state as LineHeightState.Clamped

    /** 取拒绝分支；类型不符即失败。 */
    private fun rejected(state: LineHeightState): LineHeightState.Rejected =
        state as LineHeightState.Rejected

    @Test
    fun `默认请求换算单行高为字号乘1点8`() {
        val state = LineHeightResolver.resolve(LineHeightRequest.Default)
        val converted = converted(state)
        assertEquals(18.0, converted.fontSize.toDouble(), 1e-6)
        assertEquals(1.8, converted.lineRatio.toDouble(), 1e-6)
        assertEquals(32.4, converted.lineHeight.toDouble(), 1e-4) // Float 直出舍入噪声（≤1 ULP≈3.8e-6），容差取 Float 量级 1e-4；期望值不变
        assertEquals(RelayoutSignal.NONE, converted.relayout)
    }

    @Test
    fun `字号20按1点8倍换算落点36`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 20f, lineRatio = 1.8f))
        val converted = converted(state)
        assertEquals(20.0, converted.fontSize.toDouble(), 1e-6)
        assertEquals(36.0, converted.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `字号低于下限夹取到10`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 5f, lineRatio = 1.8f))
        val clamped = clamped(state)
        assertEquals(10.0, clamped.effectiveFontSize.toDouble(), 1e-6)
        assertTrue(ClampFlag.FONT_SIZE_LOWER in clamped.flags)
        assertEquals(RelayoutSignal.FONT_ADJUSTED, clamped.relayout)
        assertEquals(18.0, clamped.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `字号高于上限夹取到24`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 30f, lineRatio = 1.8f))
        val clamped = clamped(state)
        assertEquals(24.0, clamped.effectiveFontSize.toDouble(), 1e-6)
        assertTrue(ClampFlag.FONT_SIZE_UPPER in clamped.flags)
        assertEquals(43.2, clamped.lineHeight.toDouble(), 1e-4) // Float 直出舍入噪声（≤1 ULP≈3.8e-6），容差取 Float 量级 1e-4；期望值不变
    }

    @Test
    fun `倍数超上限夹取到3点0`() {
        // 取字号下限 10：夹取后 10 × 3.0 = 30，不触行高上限，隔离倍数上限分支。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 10f, lineRatio = 5f))
        val clamped = clamped(state)
        assertEquals(3.0, clamped.effectiveRatio.toDouble(), 1e-6)
        assertTrue(ClampFlag.RATIO_UPPER in clamped.flags)
        assertFalse(ClampFlag.LINE_HEIGHT_CAP in clamped.flags)
        assertEquals(30.0, clamped.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `倍数低于下限夹取到1点0`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 18f, lineRatio = 0.5f))
        val clamped = clamped(state)
        assertEquals(1.0, clamped.effectiveRatio.toDouble(), 1e-6)
        assertTrue(ClampFlag.RATIO_LOWER in clamped.flags)
        assertEquals(18.0, clamped.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `单行高超上限反推夹取倍数`() {
        // 24 × 3.0 = 72 > 48；反推倍数 = 48 / 24 = 2.0，行高压到 48。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 24f, lineRatio = 3.0f))
        val clamped = clamped(state)
        assertTrue(ClampFlag.LINE_HEIGHT_CAP in clamped.flags)
        assertEquals(2.0, clamped.effectiveRatio.toDouble(), 1e-6)
        assertEquals(48.0, clamped.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `字号0拒绝`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 0f, lineRatio = 1.8f))
        val rejected = rejected(state)
        assertEquals(LineHeightRejectReason.FONT_SIZE_NON_POSITIVE, rejected.reasonCode)
    }

    @Test
    fun `倍数0拒绝`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 18f, lineRatio = 0f))
        val rejected = rejected(state)
        assertEquals(LineHeightRejectReason.RATIO_NON_POSITIVE, rejected.reasonCode)
    }

    @Test
    fun `负字号拒绝`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = -5f, lineRatio = 1.8f))
        val rejected = rejected(state)
        assertEquals(LineHeightRejectReason.FONT_SIZE_NON_POSITIVE, rejected.reasonCode)
    }

    @Test
    fun `负倍数拒绝`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 18f, lineRatio = -1f))
        val rejected = rejected(state)
        assertEquals(LineHeightRejectReason.RATIO_NON_POSITIVE, rejected.reasonCode)
    }

    @Test
    fun `同输入重复换算结果幂等`() {
        val request = LineHeightRequest(fontSize = 22f, lineRatio = 2.2f)
        val first = LineHeightResolver.resolveWithEvents(request)
        val second = LineHeightResolver.resolveWithEvents(request)
        assertEquals(first.state, second.state)
        assertEquals(first.events, second.events)
    }

    @Test
    fun `倍数恰好1点8直排换算`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 18f, lineRatio = 1.8f))
        val converted = converted(state)
        assertEquals(1.8, converted.lineRatio.toDouble(), 1e-6)
        assertEquals(32.4, converted.lineHeight.toDouble(), 1e-4) // Float 直出舍入噪声（≤1 ULP≈3.8e-6），容差取 Float 量级 1e-4；期望值不变
    }

    @Test
    fun `极小字号夹取下限`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 0.5f, lineRatio = 1.8f))
        val clamped = clamped(state)
        assertEquals(10.0, clamped.effectiveFontSize.toDouble(), 1e-6)
        assertTrue(ClampFlag.FONT_SIZE_LOWER in clamped.flags)
    }

    @Test
    fun `极大字号夹取上界`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 100f, lineRatio = 1.8f))
        val clamped = clamped(state)
        assertEquals(24.0, clamped.effectiveFontSize.toDouble(), 1e-6)
        assertTrue(ClampFlag.FONT_SIZE_UPPER in clamped.flags)
    }

    @Test
    fun `大样本抽样全部落在合法区间或拒绝`() {
        val samples = listOf(
            10f to 1.0f, 12f to 1.5f, 14f to 1.8f, 16f to 2.0f,
            18f to 1.8f, 20f to 2.4f, 22f to 1.2f, 24f to 1.5f,
            8f to 1.8f, 30f to 2.0f, 18f to 0.2f, 18f to 4.0f,
            5f to 3.0f, 24f to 3.0f, 11f to 2.8f, 19f to 1.1f,
        )
        samples.forEach { (font, ratio) ->
            val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = font, lineRatio = ratio))
            when (state) {
                is LineHeightState.Converted -> {
                    assertTrue(state.fontSize in 10f..24f)
                    assertTrue(state.lineRatio in 1.0f..3.0f)
                    assertTrue(state.lineHeight <= 48.0 + 1e-6)
                }
                is LineHeightState.Clamped -> {
                    assertTrue(state.effectiveFontSize in 10f..24f)
                    assertTrue(state.effectiveRatio in 1.0f..3.0f)
                    assertTrue(state.lineHeight <= 48.0 + 1e-6)
                }
                is LineHeightState.Rejected -> assertTrue(false)
            }
        }
    }

    @Test
    fun `事件序列确定且首尾固定`() {
        val request = LineHeightRequest(fontSize = 16f, lineRatio = 2.0f)
        val first = LineHeightResolver.resolveWithEvents(request)
        val second = LineHeightResolver.resolveWithEvents(request)
        assertTrue(first.events.first() is LineHeightEvent.RequestReceived)
        assertTrue(first.events.last() is LineHeightEvent.DecisionRecorded)
        assertEquals(first.events, second.events)
    }

    @Test
    fun `夹取结果带回原始字号与倍数`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 30f, lineRatio = 5f))
        val clamped = clamped(state)
        assertEquals(30.0, clamped.originalFontSize.toDouble(), 1e-6)
        assertEquals(5.0, clamped.originalRatio.toDouble(), 1e-6)
        assertEquals(24.0, clamped.effectiveFontSize.toDouble(), 1e-6)
    }

    @Test
    fun `行高未触上限不反推倍数`() {
        // 16 × 2.4 = 38.4 ≤ 48，直排；倍数不被行高闸改动。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 16f, lineRatio = 2.4f))
        val converted = converted(state)
        assertEquals(2.4, converted.lineRatio.toDouble(), 1e-6)
        assertEquals(38.4, converted.lineHeight.toDouble(), 1e-4) // Float 直出舍入噪声（≤1 ULP≈3.8e-6），容差取 Float 量级 1e-4；期望值不变
    }

    @Test
    fun `非有限字号拒绝`() {
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = Float.NaN, lineRatio = 1.8f))
        val rejected = rejected(state)
        assertEquals(LineHeightRejectReason.FONT_SIZE_NOT_FINITE, rejected.reasonCode)
    }

    @Test
    fun `默认请求常量锚定18与1点8`() {
        assertEquals(18.0, LineHeightRequest.Default.fontSize.toDouble(), 1e-6)
        assertEquals(1.8, LineHeightRequest.Default.lineRatio.toDouble(), 1e-6)
    }
}
