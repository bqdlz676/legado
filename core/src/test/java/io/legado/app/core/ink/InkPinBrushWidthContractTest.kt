package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkBrushDefaults] / [InkBrushSelector] 线宽档位决策表回归 pin 测试
 * （纯 JVM，只用 org.junit，不引 Android / androidx / ui 类型）。
 *
 * 〔定位〕既有 [InkBrushSelectorTest] 已覆盖选档 / 夹取 / 拒绝各分支行为；本件只对既有测试
 * 未显式钉住的上下限常量字面值、默认六档表逐项宽值与色键、闭区间边界归属补回归钉住。
 * 沿用既有实现，不新增口径；不引入新语义，只钉既有行为（W22）。每条断言注释回源源码行号。
 *
 * 被 pin 源码：
 *  - core/src/main/java/io/legado/app/core/ink/InkBrushState.kt
 *  - core/src/main/java/io/legado/app/core/ink/InkBrushSelector.kt
 *
 * 单测只写不跑，留 B 段云端 CI 执行。
 */
class InkPinBrushWidthContractTest {

    /** 线宽 Double 比对容差。 */
    private val delta = 1e-6

    private fun requireSelected(state: InkBrushState): InkBrushState.Selected = state as InkBrushState.Selected

    private fun requireClamped(state: InkBrushState): InkBrushState.Clamped = state as InkBrushState.Clamped

    private fun requireRejected(state: InkBrushState): InkBrushState.Rejected = state as InkBrushState.Rejected

    @Test
    fun `线宽上下限常量沿用既有取值`() {
        // 被 pin：InkBrushState.kt:49 MIN_WIDTH=2.4；:56 MAX_WIDTH=8.0；:59 档间距 (8.0−2.4)/5=1.12。
        // 沿用既有实现，不新增口径。
        assertEquals(2.4, InkBrushDefaults.MIN_WIDTH, delta)
        assertEquals(8.0, InkBrushDefaults.MAX_WIDTH, delta)
        assertEquals((8.0 - 2.4) / 5.0, 1.12, delta)
    }

    @Test
    fun `默认六档线宽与色键逐项钉住`() {
        // 被 pin：InkBrushState.kt:62-69 默认档表六条目，色键按规格序，线宽区间内等距兜底。
        val table = InkBrushDefaults.DEFAULT_TABLE
        assertEquals(6, table.size)
        val expectedWidths = listOf(2.4, 3.52, 4.64, 5.76, 6.88, 8.0)
        val expectedKeys = listOf("朱砂", "墨灰", "花青", "藤黄", "暖金", "石青")
        table.forEachIndexed { index, tier ->
            assertEquals(index, tier.index)
            assertEquals(expectedWidths[index], tier.width, delta)
            assertEquals(expectedKeys[index], tier.colorKey)
        }
    }

    @Test
    fun `等于下限落 Selected 不夹取`() {
        // 被 pin：InkBrushSelector.kt:121-130 低于下限才夹取，闭区间 [MIN_WIDTH, MAX_WIDTH] 内落 Selected。
        val state = InkBrushSelector.select(1, requestedWidth = 2.4)
        assertTrue(state is InkBrushState.Selected)
        assertEquals(2.4, requireSelected(state).width, delta)
    }

    @Test
    fun `等于上限落 Selected 不拒绝`() {
        // 被 pin：InkBrushSelector.kt:112-118 超上限（>MAX_WIDTH）才拒绝；:130 闭区间内选中。
        val state = InkBrushSelector.select(3, requestedWidth = 8.0)
        assertTrue(state is InkBrushState.Selected)
        assertEquals(8.0, requireSelected(state).width, delta)
    }

    @Test
    fun `低于下限显式夹取并回带原值`() {
        // 被 pin：InkBrushSelector.kt:121-127 Clamped 回带 originalWidth，effectiveWidth 等于 MIN_WIDTH。
        val state = InkBrushSelector.select(0, requestedWidth = 1.0)
        assertTrue(state is InkBrushState.Clamped)
        val clamped = requireClamped(state)
        assertEquals(1.0, clamped.originalWidth, delta)
        assertEquals(2.4, clamped.effectiveWidth, delta)
    }

    @Test
    fun `超上限拒绝不静默夹到上限`() {
        // 被 pin：InkBrushSelector.kt:112-118 WIDTH_ABOVE_MAX，上限之上不出墨、不夹取。
        val state = InkBrushSelector.select(0, requestedWidth = 9.0)
        assertTrue(state is InkBrushState.Rejected)
        assertEquals(BrushFailureReason.WIDTH_ABOVE_MAX, requireRejected(state).reason)
    }

    @Test
    fun `档未知拒绝不就近替选`() {
        // 被 pin：InkBrushSelector.kt:74-79 UNKNOWN_TIER，未命中回显请求序号。
        val state = InkBrushSelector.select(99)
        assertTrue(state is InkBrushState.Rejected)
        assertEquals(BrushFailureReason.UNKNOWN_TIER, requireRejected(state).reason)
        assertEquals(99, requireRejected(state).requestedIndex)
    }

    @Test
    fun `空色键拒绝为 EMPTY_COLOR_KEY`() {
        // 被 pin：InkBrushSelector.kt:82-88 色键纯空白拒绝，内核不解析色值。
        val table = listOf(InkBrushTier(index = 0, width = 4.0, colorKey = "   "))
        val state = InkBrushSelector.select(0, table = table)
        assertTrue(state is InkBrushState.Rejected)
        assertEquals(BrushFailureReason.EMPTY_COLOR_KEY, requireRejected(state).reason)
    }

    @Test
    fun `档表为空拒绝为 EMPTY_TABLE`() {
        // 被 pin：InkBrushSelector.kt:65-71 封闭集无条目，拒绝而非默认落第一档。
        val state = InkBrushSelector.select(0, table = emptyList())
        assertTrue(state is InkBrushState.Rejected)
        assertEquals(BrushFailureReason.EMPTY_TABLE, requireRejected(state).reason)
    }

    @Test
    fun `线宽非正与非有限分别拒入`() {
        // 被 pin：InkBrushSelector.kt:94-100 NON_FINITE_INPUT；:103-109 WIDTH_NON_POSITIVE。
        val zero = InkBrushSelector.select(0, requestedWidth = 0.0)
        val negative = InkBrushSelector.select(0, requestedWidth = -1.5)
        val nan = InkBrushSelector.select(0, requestedWidth = Double.NaN)
        assertEquals(BrushFailureReason.WIDTH_NON_POSITIVE, requireRejected(zero).reason)
        assertEquals(BrushFailureReason.WIDTH_NON_POSITIVE, requireRejected(negative).reason)
        assertEquals(BrushFailureReason.NON_FINITE_INPUT, requireRejected(nan).reason)
    }

    @Test
    fun `同输入重复裁决幂等复现`() {
        // 被 pin：InkBrushSelector.kt:8-9 纯函数不持可变成员，同档同宽同表逐次复现同一结论。
        val first = InkBrushSelector.select(2, requestedWidth = 5.5)
        val second = InkBrushSelector.select(2, requestedWidth = 5.5)
        assertEquals(first, second)
    }
}
