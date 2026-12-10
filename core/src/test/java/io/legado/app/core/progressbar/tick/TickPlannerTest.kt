package io.legado.app.core.progressbar.tick

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [TickPlanner] 刻度规划单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：位置钳制、脏章序剔除、最小间距重合去重、章界强制保留、
 * 密度自适应稀疏化、强制开关可关、同输入确定性。
 * 每条用例标注「改坏哪条生产规则会让它红」。
 */
class TickPlannerTest {

    /** 夹具快捷构造刻度；位置 / 章序 / 文案 / 强制标记可覆写。 */
    private fun tick(pos: Float, chapter: Int = 0, label: String = "", forced: Boolean = false): TickMark =
        TickMark(pos, chapter, label, forced)

    /** 夹具快捷发起规划；策略可覆写，时刻入参固定为 1000L。 */
    private fun plan(raw: List<TickMark>, density: TickDensity = TickDensity.defaultDensity()) =
        TickPlanner.plan(raw, density, nowMs = 1000L)

    @Test
    fun `空表出空结果且计数归零`() {
        // 红点：空表走进规划分支产出幽灵刻度，或 inputCount 残留脏值。
        val outcome = plan(emptyList())
        assertEquals(0, outcome.ticks.size)
        assertEquals(0, outcome.report.inputCount)
        assertEquals(0, outcome.report.outputCount)
    }

    @Test
    fun `正常刻度保留并按位置升序输出`() {
        // 红点：合法刻度被误剔，或输出顺序不受确定性排序约束。
        val outcome = plan(listOf(tick(0.8f, label = "b"), tick(0.2f, label = "a")))
        assertEquals(2, outcome.ticks.size)
        assertEquals(0.2f, outcome.ticks.first().position, 1e-6f)
        assertEquals(0.8f, outcome.ticks.last().position, 1e-6f)
    }

    @Test
    fun `间距小于最小阈值判重合去重并计数`() {
        // 红点：重合刻度漏剔进输出，或 dedupDropped 未计数。
        val outcome = plan(listOf(tick(0.5f), tick(0.50001f)))
        assertEquals(1, outcome.ticks.size)
        assertEquals(1, outcome.report.dedupDropped)
    }

    @Test
    fun `阈值之上的两条刻度都保留`() {
        // 红点：minGap 阈值被放大，合法相邻刻度被误去重。
        val outcome = plan(listOf(tick(0.3f), tick(0.5f)))
        assertEquals(2, outcome.ticks.size)
        assertEquals(0, outcome.report.dedupDropped)
    }

    @Test
    fun `章界强制刻度在密度裁剪中保留`() {
        // 红点：稀疏化把强制章界刻度裁掉，或 forcedKept 未计数。
        val density = TickDensity(minGap = 1e-4f, maxTicks = 3, forceChapterBoundaries = true)
        val raw = listOf(
            tick(0.2f), tick(0.4f), tick(0.6f), tick(0.8f),
            tick(0.55f, forced = true, label = "章界"),
        )
        val outcome = plan(raw, density)
        assertEquals(3, outcome.ticks.size)
        assertEquals(1, outcome.report.forcedKept)
        assertTrue(outcome.ticks.any { it.forced })
    }

    @Test
    fun `脏章序刻度剔除并留痕`() {
        // 红点：chapterIndex<0 被当成合法刻度规划，invalidDropped 未计数。
        val outcome = plan(listOf(tick(0.3f, chapter = -1)))
        assertEquals(0, outcome.ticks.size)
        assertEquals(1, outcome.report.invalidDropped)
    }

    @Test
    fun `越界位置钳制到边界并留痕`() {
        // 红点：越界位置未钳制直接进输出，或钳制动作无留痕。
        val outcome = plan(listOf(tick(1.4f), tick(-0.2f)))
        assertEquals(2, outcome.ticks.size)
        assertEquals(0f, outcome.ticks.first().position, 1e-6f)
        assertEquals(1f, outcome.ticks.last().position, 1e-6f)
        assertTrue(outcome.report.traces.any { it.reason.contains("钳制") })
    }

    @Test
    fun `密度超上限时等距稀疏化非强制刻度`() {
        // 红点：超上限未裁剪，或裁剪数与输出数对不上。
        val density = TickDensity(minGap = 1e-4f, maxTicks = 3, forceChapterBoundaries = true)
        val raw = listOf(tick(0.1f), tick(0.3f), tick(0.5f), tick(0.7f), tick(0.9f))
        val outcome = plan(raw, density)
        assertEquals(3, outcome.ticks.size)
        assertEquals(2, outcome.report.densityTrimmed)
    }

    @Test
    fun `强制开关关闭时强制刻度同权参与稀疏`() {
        // 红点：forceChapterBoundaries=false 仍给强制刻度优先权，策略开关未生效。
        val density = TickDensity(minGap = 1e-4f, maxTicks = 2, forceChapterBoundaries = false)
        val raw = listOf(tick(0.2f, forced = true), tick(0.4f), tick(0.6f), tick(0.8f))
        val outcome = plan(raw, density)
        assertEquals(2, outcome.ticks.size)
        assertEquals(0, outcome.report.forcedKept)
    }

    @Test
    fun `上限为零时只留强制刻度`() {
        // 红点：maxTicks<=0 仍保留非强制刻度，预算钳制未生效。
        val density = TickDensity(minGap = 1e-4f, maxTicks = 0, forceChapterBoundaries = true)
        val raw = listOf(tick(0.2f), tick(0.4f), tick(0.6f, forced = true))
        val outcome = plan(raw, density)
        assertEquals(1, outcome.ticks.size)
        assertEquals(true, outcome.ticks.first().forced)
    }

    @Test
    fun `首尾端点刻度都保留`() {
        // 红点：0 或 1 端点刻度被边界钳制逻辑误剔。
        val outcome = plan(listOf(tick(0f, label = "首"), tick(1f, label = "尾")))
        assertEquals(2, outcome.ticks.size)
        assertEquals(0f, outcome.ticks.first().position, 1e-6f)
        assertEquals(1f, outcome.ticks.last().position, 1e-6f)
    }

    @Test
    fun `同输入两次调用结果逐字一致`() {
        // 红点：规划含哈希 / 顺序不确定遍历，两次输出不等。
        val raw = listOf(tick(0.7f), tick(0.1f), tick(0.4f, forced = true))
        val first = plan(raw)
        val second = plan(raw)
        assertEquals(first.ticks, second.ticks)
        assertEquals(first.report.traces, second.report.traces)
    }
}
