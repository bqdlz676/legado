package io.legado.app.core.render

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InlineImagePlacer] 决策表回归 pin 测试（纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [InlineImagePlacerTest] 已覆盖等比换算、超上限压缩、压缩后宽高比、原 / 新尺寸回报、
 * 三档偏移、=上限不压、超上限压、原宽 / 原高 / 目标宽 / 行高非法拒绝、幂等、极小图、超大图、
 * 压缩后偏移与事件首尾；本件只钉既有测试未显式锚定的上限倍率 / 容差常量、负目标宽与负原高原因码、
 * 压缩 / 定位两条事件序、便捷入口与全量入口一致性、落位宽与对齐档原样带回。
 * 沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源被 pin 行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/render/InlineImagePlacer.kt
 *  - core/src/main/java/io/legado/app/core/render/InlineImageState.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class RenderPin2InlineImageContractTest {

    private fun model(originalWidth: Float, originalHeight: Float, targetWidth: Float) =
        InlineImageModel(originalWidth, originalHeight, targetWidth)

    private fun located(state: InlineImageState): InlineImageState.Located =
        state as InlineImageState.Located

    private fun scaled(state: InlineImageState): InlineImageState.ScaledDown =
        state as InlineImageState.ScaledDown

    private fun rejected(state: InlineImageState): InlineImageState.Rejected =
        state as InlineImageState.Rejected

    @Test
    fun `上限倍率与浮点容差常量沿用现状钉住`() {
        // 被 pin：阈值常量 InlineImageState.kt:29 MAX_HEIGHT_MULTIPLIER = 2.0；
        // :32 SQUEEZE_EPSILON = 1e-6。沿用既有实现，不新增口径。
        assertEquals("行高上限倍率", 2.0f, InlineImageThresholds.MAX_HEIGHT_MULTIPLIER, 1e-9f)
        assertEquals("浮点比较容差", 1e-6f, InlineImageThresholds.SQUEEZE_EPSILON, 1e-12f)
    }

    @Test
    fun `目标宽为负落拒绝原因码目标宽非法`() {
        // 被 pin：目标宽闸 InlineImagePlacer.kt:76-82；既有件只钉过目标宽 0，本件补负值。
        val state = InlineImagePlacer.place(model(100f, 200f, -50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.TARGET_WIDTH_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `原始高为负落拒绝原因码原高非法`() {
        // 被 pin：原高闸 InlineImagePlacer.kt:67-73；既有件以文案断言覆盖负原高，本件补原因码钉住。
        val state = InlineImagePlacer.place(model(100f, -5f, 50f), lineHeight = 20f, align = InlineAlign.TOP)
        assertEquals(RejectReason.ORIGIN_HEIGHT_NON_POSITIVE, rejected(state).reasonCode)
    }

    @Test
    fun `压缩态事件序列记换算高度与压缩节点`() {
        // 被 pin：事件序 InlineImagePlacer.kt:55,97,107,133；事件类型 InlineImageState.kt:136,143,146,153。
        // model(100,200,50)：ratio=2.0，换算高 100 > 上限 40，进压缩；压缩宽 20、压缩高 40。
        val outcome = InlineImagePlacer.placeWithEvents(model(100f, 200f, 50f), 20f, InlineAlign.TOP)
        assertTrue(outcome.events.first() is InlineImageEvent.ImageReceived)
        val computed = outcome.events.filterIsInstance<InlineImageEvent.ProportionalHeightComputed>()
        assertEquals(1, computed.size)
        assertEquals(50f, computed.first().width, 1e-6f)
        assertEquals(100f, computed.first().height, 1e-6f)
        val capped = outcome.events.filterIsInstance<InlineImageEvent.HeightCapped>()
        assertEquals(1, capped.size)
        assertEquals(100f, capped.first().originalHeight, 1e-6f)
        assertEquals(20f, capped.first().compressedWidth, 1e-6f)
        assertEquals(40f, capped.first().compressedHeight, 1e-6f)
        val last = outcome.events.last() as InlineImageEvent.PlacementRecorded
        assertEquals(outcome.state, last.state)
    }

    @Test
    fun `定位态事件序列无压缩节点`() {
        // 被 pin：定位分支 InlineImagePlacer.kt:122-131；未超上限不补 HeightCapped 事件。
        val outcome = InlineImagePlacer.placeWithEvents(model(100f, 100f, 10f), 20f, InlineAlign.CENTER)
        assertTrue(outcome.events.first() is InlineImageEvent.ImageReceived)
        assertTrue("定位态不产生压缩事件",
            outcome.events.none { it is InlineImageEvent.HeightCapped })
        val computed = outcome.events.filterIsInstance<InlineImageEvent.ProportionalHeightComputed>()
        assertEquals(1, computed.size)
        assertEquals(10f, computed.first().width, 1e-6f)
        assertEquals(10f, computed.first().height, 1e-6f)
        assertTrue(outcome.events.last() is InlineImageEvent.PlacementRecorded)
    }

    @Test
    fun `便捷入口与全量入口状态一致`() {
        // 被 pin：便捷入口委托 InlineImagePlacer.kt:36-40；place 只取 placeWithEvents().state。
        val input = model(100f, 150f, 30f)
        val byConvenience = InlineImagePlacer.place(input, lineHeight = 20f, align = InlineAlign.CENTER)
        val byEvents = InlineImagePlacer.placeWithEvents(input, 20f, InlineAlign.CENTER).state
        assertEquals("两入口状态逐项相等", byEvents, byConvenience)
    }

    @Test
    fun `定位态落位宽等于目标宽且对齐档原样带回`() {
        // 被 pin：Located 字段 InlineImagePlacer.kt:126,129；状态模型 InlineImageState.kt:89-95。
        val state = InlineImagePlacer.place(model(100f, 100f, 12f), lineHeight = 20f, align = InlineAlign.TOP)
        val located = located(state)
        assertEquals("落位宽 = 目标宽", 12f, located.imageWidth, 1e-6f)
        assertEquals("对齐档原样带回", InlineAlign.TOP, located.align)
        assertFalse("定位态非压缩态", state is InlineImageState.ScaledDown)
    }

    @Test
    fun `压缩态对齐档与原尺寸原样带回`() {
        // 被 pin：ScaledDown 字段 InlineImagePlacer.kt:113-121；状态模型 InlineImageState.kt:108-116。
        val state = InlineImagePlacer.place(model(100f, 200f, 50f), lineHeight = 20f, align = InlineAlign.BASELINE)
        val scaled = scaled(state)
        assertEquals("原始宽原样带回", 100f, scaled.originalWidth, 1e-6f)
        assertEquals("原始高原样带回", 200f, scaled.originalHeight, 1e-6f)
        assertEquals("对齐档原样带回", InlineAlign.BASELINE, scaled.align)
    }
}
