package io.legado.app.core.shelfdensity.prefetch

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [PrefetchPlanner] 书架预取单测（纯 JVM，只用 org.junit，不引 Android / ui / 系统钟类型）。
 *
 * 断言回源生产件 KDoc 口径：总数闸、时间戳闸、中心钳制、半径区间、TTL 命中复用、
 * 抖动抑制、TTL 过期重算、槽位回查与确定性；每条用例标注「改坏哪条规则会让它红」。
 */
class PrefetchTest {

    private fun planner() = PrefetchPlanner()

    private fun computed(result: PrefetchResult) = result as PrefetchResult.Computed

    @Test
    fun `total count below minimum goes to insufficient data branch`() {
        // 红点：书架未就绪被出空计划兜底，分支断言会红。
        val result = planner().plan(centerIndex = 0, totalCount = 0, nowMs = 0L)
        assertTrue(result is PrefetchResult.InsufficientData)
    }

    @Test
    fun `negative now timestamp goes to insufficient data branch`() {
        // 红点：负时间戳被兜底成 0 钟点，分支断言会红。
        val result = planner().plan(centerIndex = 0, totalCount = 10, nowMs = -1L)
        assertTrue(result is PrefetchResult.InsufficientData)
    }

    @Test
    fun `fresh plan carries radius indices around center`() {
        // 红点：半径取值或区间折算错位，序号 / 出处断言会红。
        val plan = computed(planner().plan(centerIndex = 4, totalCount = 10, nowMs = 0L)).plan
        assertEquals(4, plan.centerIndex)
        assertEquals(PrefetchConstants.RADIUS_BEFORE, plan.radiusBefore)
        assertEquals(PrefetchConstants.RADIUS_AFTER, plan.radiusAfter)
        assertEquals(listOf(2, 3, 4, 5, 6), plan.indices)
        assertEquals(PrefetchOutcome.FRESH, plan.outcome)
    }

    @Test
    fun `out of range center is clamped to nearest endpoint`() {
        // 红点：越界中心未钳制，中心 / 序号断言会红。
        val plan = computed(planner().plan(centerIndex = 99, totalCount = 10, nowMs = 0L)).plan
        assertEquals(9, plan.centerIndex)
        assertEquals(listOf(7, 8, 9), plan.indices)
    }

    @Test
    fun `same center within ttl reuses cached plan`() {
        // 红点：TTL 内重复请求重算或出处标记错误，复用断言会红。
        val planner = planner()
        planner.plan(centerIndex = 4, totalCount = 10, nowMs = 0L)
        val reused = computed(planner.plan(centerIndex = 4, totalCount = 10, nowMs = 1_000L)).plan
        assertEquals(PrefetchOutcome.REUSED, reused.outcome)
        assertEquals(listOf(2, 3, 4, 5, 6), reused.indices)
    }

    @Test
    fun `small drift inside jitter window suppresses duplicate prefetch`() {
        // 红点：抖动窗内小漂移另起预取，抑制出处 / 旧计划留痕断言会红。
        val planner = planner()
        planner.plan(centerIndex = 4, totalCount = 10, nowMs = 0L)
        val suppressed = computed(planner.plan(centerIndex = 5, totalCount = 10, nowMs = 50L)).plan
        assertEquals(PrefetchOutcome.SUPPRESSED, suppressed.outcome)
        assertEquals(listOf(2, 3, 4, 5, 6), suppressed.indices)
    }

    @Test
    fun `drift outside jitter window does not suppress`() {
        // 红点：超出抖动窗仍压复用判定，出处断言会红。
        val planner = planner()
        planner.plan(centerIndex = 4, totalCount = 10, nowMs = 0L)
        val plan = computed(planner.plan(centerIndex = 5, totalCount = 10, nowMs = 200L)).plan
        assertEquals(PrefetchOutcome.FRESH, plan.outcome)
        assertEquals(listOf(3, 4, 5, 6, 7), plan.indices)
    }

    @Test
    fun `expired ttl plan recomputes as fresh`() {
        // 红点：超 TTL 仍误复用旧计划，出处断言会红。
        val planner = planner()
        planner.plan(centerIndex = 4, totalCount = 10, nowMs = 0L)
        val plan = computed(planner.plan(centerIndex = 4, totalCount = 10, nowMs = 30_001L)).plan
        assertEquals(PrefetchOutcome.FRESH, plan.outcome)
        assertEquals(listOf(2, 3, 4, 5, 6), plan.indices)
    }

    @Test
    fun `describe maps plan indices back to slot ids`() {
        // 红点：槽位回查漏序号或次序错乱，标识清单断言会红。
        val planner = planner()
        val plan = computed(planner.plan(centerIndex = 4, totalCount = 10, nowMs = 0L)).plan
        val slots = List(10) { PrefetchSlot(id = "b$it", index = it) }
        assertEquals(listOf("b2", "b3", "b4", "b5", "b6"), planner.describe(plan, slots))
    }

    @Test
    fun `fresh plans from two planners agree deterministically`() {
        // 红点：计划混入随机 / 系统钟导致两次推演发散，序号相等断言会红。
        val first = computed(planner().plan(centerIndex = 4, totalCount = 10, nowMs = 0L)).plan
        val second = computed(planner().plan(centerIndex = 4, totalCount = 10, nowMs = 0L)).plan
        assertEquals(first.indices, second.indices)
        assertEquals(first.centerIndex, second.centerIndex)
    }

    @Test
    fun `edge center keeps radius clamped at lower boundary`() {
        // 红点：首端中心未吃掉向前越界序号，区间断言会红。
        val plan = computed(planner().plan(centerIndex = 0, totalCount = 10, nowMs = 0L)).plan
        assertEquals(listOf(0, 1, 2), plan.indices)
    }
}
