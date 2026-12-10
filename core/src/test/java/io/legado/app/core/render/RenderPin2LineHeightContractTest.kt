package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [LineHeightResolver] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [LineHeightResolverTest] 已覆盖默认 18×1.8=32.4、字号夹取下 / 上界、倍数夹取下 / 上界、
 * 行高上限反推、字号 / 倍数 0 与负值拒绝、非有限字号拒绝、幂等、事件首尾、夹取原值带回、行高未触上限
 * 不反推、默认常量锚定；本件只钉既有测试未显式锚定的其余阈值常量、默认规格配置、非有限倍数与无穷大
 * 字号拒绝、双夹取重排信号、仅行高上限反推的信号位、拒绝事件检视节点与夹取成因短句。
 * 沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源被 pin 行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/LineHeightResolver.kt
 *  - core/src/main/java/io/legado/app/core/render/LineHeightState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPin2LineHeightContractTest {

    private fun clamped(state: LineHeightState): LineHeightState.Clamped =
        state as LineHeightState.Clamped

    private fun rejected(state: LineHeightState): LineHeightState.Rejected =
        state as LineHeightState.Rejected

    @Test
    fun `规格区间与默认常量沿用现状逐项钉住`() {
        // 被 pin：阈值常量 LineHeightState.kt:27,33,39,46,52,58,65,68。
        // 沿用既有实现，不新增口径；本件只锁定当前取值。
        assertEquals("默认字号", 18f, LineHeightThresholds.DEFAULT_FONT_SIZE, 1e-9f)
        assertEquals("默认行距倍数", 1.8f, LineHeightThresholds.DEFAULT_LINE_RATIO, 1e-9f)
        assertEquals("字号下限", 10f, LineHeightThresholds.FONT_SIZE_MIN, 1e-9f)
        assertEquals("字号上限", 24f, LineHeightThresholds.FONT_SIZE_MAX, 1e-9f)
        assertEquals("倍数下限", 1.0f, LineHeightThresholds.RATIO_MIN, 1e-9f)
        assertEquals("倍数上限", 3.0f, LineHeightThresholds.RATIO_MAX, 1e-9f)
        assertEquals("单行高上限", 48f, LineHeightThresholds.MAX_LINE_HEIGHT, 1e-9f)
        assertEquals("浮点比较容差", 1e-6f, LineHeightThresholds.EPSILON, 1e-12f)
    }

    @Test
    fun `默认规格配置与阈值常量逐项相等`() {
        // 被 pin：ResolveConfig 缺省口径 LineHeightResolver.kt:31-42；默认规格 :41。
        val config = LineHeightResolver.ResolveConfig.Default
        assertEquals("默认字号下限", LineHeightThresholds.FONT_SIZE_MIN, config.fontMin, 1e-9f)
        assertEquals("默认字号上限", LineHeightThresholds.FONT_SIZE_MAX, config.fontMax, 1e-9f)
        assertEquals("默认倍数下限", LineHeightThresholds.RATIO_MIN, config.ratioMin, 1e-9f)
        assertEquals("默认倍数上限", LineHeightThresholds.RATIO_MAX, config.ratioMax, 1e-9f)
        assertEquals("默认单行高上限", LineHeightThresholds.MAX_LINE_HEIGHT, config.maxLineHeight, 1e-9f)
        assertEquals("默认容差", LineHeightThresholds.EPSILON, config.epsilon, 1e-12f)
    }

    @Test
    fun `非有限倍数落拒绝倍数非有限`() {
        // 被 pin：倍数有限值闸 LineHeightResolver.kt:89-95；既有件只钉过 NaN 字号，本件补 NaN 倍数。
        val state = LineHeightResolver.resolve(
            LineHeightRequest(fontSize = 18f, lineRatio = Float.NaN),
        )
        assertEquals(LineHeightRejectReason.RATIO_NOT_FINITE, rejected(state).reasonCode)
    }

    @Test
    fun `无穷大字号落拒绝字号非有限`() {
        // 被 pin：字号有限值闸 LineHeightResolver.kt:82-88；±Infinity 等价越出合法字号域。
        val state = LineHeightResolver.resolve(
            LineHeightRequest(fontSize = Float.POSITIVE_INFINITY, lineRatio = 1.8f),
        )
        assertEquals(LineHeightRejectReason.FONT_SIZE_NOT_FINITE, rejected(state).reasonCode)
    }

    @Test
    fun `字号倍数双夹取重排信号双调`() {
        // 被 pin：双维度夹取 LineHeightResolver.kt:117-153；重排信号 :173-174。
        // 字号 30 夹到 24、倍数 5 夹到 3.0；24×3.0=72 再触行高上限反推。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 30f, lineRatio = 5f))
        val clamped = clamped(state)
        assertTrue(ClampFlag.FONT_SIZE_UPPER in clamped.flags)
        assertTrue(ClampFlag.RATIO_UPPER in clamped.flags)
        assertEquals(RelayoutSignal.BOTH_ADJUSTED, clamped.relayout)
    }

    @Test
    fun `仅行高上限反推重排信号为倍数调整`() {
        // 被 pin：行高上限反推 LineHeightResolver.kt:158-167；ratioAdjusted 口径 :170-172；
        // 信号 :176。24×3.0=72>48，反推倍数 2.0；字号未被夹取，信号只落倍数调整。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 24f, lineRatio = 3.0f))
        val clamped = clamped(state)
        assertTrue(ClampFlag.LINE_HEIGHT_CAP in clamped.flags)
        assertTrue(ClampFlag.FONT_SIZE_UPPER !in clamped.flags)
        assertEquals(RelayoutSignal.LINE_RATIO_ADJUSTED, clamped.relayout)
        assertEquals(48.0, clamped.lineHeight.toDouble(), 1e-6)
    }

    @Test
    fun `拒绝事件序列先记检视非法再落定`() {
        // 被 pin：拒绝事件收口 LineHeightResolver.kt:238,240；检视事件 LineHeightState.kt:203。
        val outcome = LineHeightResolver.resolveWithEvents(
            LineHeightRequest(fontSize = 18f, lineRatio = Float.NaN),
        )
        val checked = outcome.events.filterIsInstance<LineHeightEvent.ValidityChecked>()
        assertEquals(1, checked.size)
        assertTrue("检视事件记非法", !checked.first().valid)
        assertNotNull(checked.first().reason)
        assertTrue(outcome.events.last() is LineHeightEvent.DecisionRecorded)
    }

    @Test
    fun `夹取成因短句非空并带回原值与边界值`() {
        // 被 pin：成因短句装配 LineHeightResolver.kt:196,206-229；原值与生效值同时带回。
        val state = LineHeightResolver.resolve(LineHeightRequest(fontSize = 5f, lineRatio = 0.5f))
        val clamped = clamped(state)
        assertTrue("成因短句非空", clamped.reason.isNotBlank())
        assertTrue("成因带回字号原值", clamped.reason.contains("字号"))
        assertTrue("成因带回倍数原值", clamped.reason.contains("倍数"))
        assertEquals(5f, clamped.originalFontSize, 1e-6f)
        assertEquals(0.5f, clamped.originalRatio, 1e-6f)
    }
}
