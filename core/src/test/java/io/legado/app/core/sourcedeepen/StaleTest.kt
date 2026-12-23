package io.legado.app.core.sourcedeepen

import io.legado.app.core.sourcedeepen.stale.Cause
import io.legado.app.core.sourcedeepen.stale.StaleDetector
import io.legado.app.core.sourcedeepen.stale.StalePlan
import io.legado.app.core.sourcedeepen.stale.StaleRule
import io.legado.app.core.sourcedeepen.stale.Verdict
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * sourcedeepen/stale 单测（纯 JVM，只用 org.junit，不引 Android / androidx / 协程 / IO）。
 * 覆盖：阈值判定、零命中 / 低命中分组、样本不足闸门、参数非法、分组与计数、时刻回传。
 */
class StaleTest {

    private fun rule(
        id: String,
        hit: Int,
        sample: Int,
        source: String = "src",
        group: String = "grp",
    ) = StaleRule(id = id, source = source, group = group, hitCount = hit, sampleCount = sample)

    private fun detectSuccess(
        rules: List<StaleRule>,
        threshold: Double = 0.5,
        minSamples: Int = 3,
        nowMs: Long = 1700000000000L,
    ) = (StaleDetector.detect(rules, threshold, minSamples, nowMs) as StalePlan.Success)

    @Test
    fun `达标且高于阈值判可用`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 8, sample = 10)))
        val entry = plan.entries[0]
        assertEquals(Verdict.FRESH, entry.verdict)
        assertEquals(Cause.NONE, entry.cause)
        assertEquals(0.8, entry.hitRate, 1e-9)
    }

    @Test
    fun `低于阈值判衰退失效`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 2, sample = 10)), threshold = 0.5)
        val entry = plan.entries[0]
        assertEquals(Verdict.STALE, entry.verdict)
        assertEquals(Cause.LOW_RATE, entry.cause)
    }

    @Test
    fun `零命中判完全失效`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 0, sample = 10)))
        val entry = plan.entries[0]
        assertEquals(Verdict.STALE, entry.verdict)
        assertEquals(Cause.ZERO_HIT, entry.cause)
        assertEquals(0.0, entry.hitRate, 1e-9)
    }

    @Test
    fun `样本低于下限判不足`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 1, sample = 2)), minSamples = 5)
        val entry = plan.entries[0]
        assertEquals(Verdict.INSUFFICIENT, entry.verdict)
        assertEquals(Cause.INSUFFICIENT_SAMPLE, entry.cause)
    }

    @Test
    fun `零样本判不足且不除零`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 0, sample = 0)))
        val entry = plan.entries[0]
        assertEquals(Verdict.INSUFFICIENT, entry.verdict)
        assertEquals(0.0, entry.hitRate, 1e-9)
    }

    @Test
    fun `命中率等于阈值判可用`() {
        val plan = detectSuccess(listOf(rule("r1", hit = 5, sample = 10)), threshold = 0.5)
        assertEquals(Verdict.FRESH, plan.entries[0].verdict)
    }

    @Test
    fun `负命中出非法回执`() {
        val plan = StaleDetector.detect(listOf(rule("r1", hit = -1, sample = 10)), 0.5, 3, 1L)
        assertTrue(plan is StalePlan.InvalidParameter)
        assertEquals(listOf("r1"), (plan as StalePlan.InvalidParameter).badIds)
    }

    @Test
    fun `命中超过样本出非法回执`() {
        val plan = StaleDetector.detect(listOf(rule("r1", hit = 11, sample = 10)), 0.5, 3, 1L)
        assertTrue(plan is StalePlan.InvalidParameter)
    }

    @Test
    fun `阈值越界出非法回执`() {
        val plan = StaleDetector.detect(listOf(rule("r1", 1, 2)), 1.5, 3, 1L)
        assertTrue(plan is StalePlan.InvalidParameter)
    }

    @Test
    fun `负样本下限出非法回执`() {
        val plan = StaleDetector.detect(listOf(rule("r1", 1, 2)), 0.5, -1, 1L)
        assertTrue(plan is StalePlan.InvalidParameter)
    }

    @Test
    fun `空表出空回执`() {
        val plan = StaleDetector.detect(emptyList(), 0.5, 3, 1L)
        assertTrue(plan is StalePlan.Empty)
    }

    @Test
    fun `按失效原因分组`() {
        val rules = listOf(
            rule("low", hit = 2, sample = 10),
            rule("zero", hit = 0, sample = 10),
            rule("ok", hit = 9, sample = 10),
        )
        val plan = detectSuccess(rules)
        assertEquals(listOf("low"), plan.groups[Cause.LOW_RATE])
        assertEquals(listOf("zero"), plan.groups[Cause.ZERO_HIT])
        assertTrue(!plan.groups.containsKey(Cause.NONE))
    }

    @Test
    fun `三类计数回报`() {
        val rules = listOf(
            rule("ok", hit = 9, sample = 10),
            rule("low", hit = 2, sample = 10),
            rule("few", hit = 1, sample = 2),
        )
        val plan = detectSuccess(rules, minSamples = 3)
        assertEquals(1, plan.freshCount)
        assertEquals(1, plan.staleCount)
        assertEquals(1, plan.insufficientCount)
    }

    @Test
    fun `检测时刻原样回传`() {
        val plan = detectSuccess(listOf(rule("r1", 8, 10)), nowMs = 1700000000123L)
        assertEquals(1700000000123L, plan.recordedAtMs)
    }

    @Test
    fun `空白 id 出非法回执`() {
        val plan = StaleDetector.detect(listOf(rule("  ", 1, 2)), 0.5, 3, 1L)
        assertTrue(plan is StalePlan.InvalidParameter)
        assertEquals(1, (plan as StalePlan.InvalidParameter).badIds.size)
    }
}
