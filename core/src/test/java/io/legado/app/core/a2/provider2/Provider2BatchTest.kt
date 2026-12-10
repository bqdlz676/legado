package io.legado.app.core.a2.provider2

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书源能力纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：能力位判定、分值口径、缺省 Clamped、关键字段 Invalid、
 * 优先级排队、失效源降级、排队回执分桶。非法类用例断言「不抛异常且落到 Invalid 或
 * Clamped」。每条标注改坏哪条规则会让它红。
 */
class Provider2BatchTest {

    private fun profile(
        sourceId: String,
        priority: Int = 0,
        alive: Boolean = true,
        search: Boolean = true,
        detail: Boolean = true,
        toc: Boolean = true,
        content: Boolean = true,
    ) = SourceCapability.SourceProfile(
        sourceId = sourceId,
        hasSearch = search,
        hasDetail = detail,
        hasToc = toc,
        hasContent = content,
        priority = priority,
        alive = alive,
    )

    @Test
    fun `①齐备画像判 Assumed 分值为能力数乘十加优先级`() {
        // 红点：分值口径漏算能力位或优先级，断言会红。
        val outcome = SourceCapability.evaluate(profile("src-1", priority = 3))
        assertTrue(outcome is SourceCapability.CapabilityOutcome.Assumed)
        assertEquals(43, (outcome as SourceCapability.CapabilityOutcome.Assumed).score.score)
    }

    @Test
    fun `②非存活源按兜底能力位出 Clamped`() {
        // 红点：失效源被当成齐备放行，断言会红。
        val outcome = SourceCapability.evaluate(profile("src-2", alive = false))
        assertTrue(outcome is SourceCapability.CapabilityOutcome.Clamped)
        assertEquals("source-not-alive", (outcome as SourceCapability.CapabilityOutcome.Clamped).reason)
    }

    @Test
    fun `③源标识为空返回 Invalid 兜底零分`() {
        // 红点：空标识走进能力位比较，断言会红。
        val outcome = SourceCapability.evaluate(profile("  "))
        assertTrue(outcome is SourceCapability.CapabilityOutcome.Invalid)
        assertEquals(0, (outcome as SourceCapability.CapabilityOutcome.Invalid).fallback.score)
    }

    @Test
    fun `④负优先级按零计入不抬高分值`() {
        // 红点：负优先级被当成加分项，断言会红。
        val outcome = SourceCapability.evaluate(profile("src-3", priority = -5))
        val score = (outcome as SourceCapability.CapabilityOutcome.Assumed).score
        assertEquals(40, score.score)
    }

    @Test
    fun `⑤全不支持能力位判 supportsAny 为假`() {
        // 红点：死源被报可用，断言会红。
        val dead = SourceCapability.AbilityScore(false, false, false, false, 0)
        assertFalse(SourceCapability.supportsAny(dead))
    }

    @Test
    fun `⑥能力位互补判定一方缺口另一方补齐`() {
        // 红点：互补条件漏判缺口或填充，断言会红。
        val left = SourceCapability.AbilityScore(true, false, true, false, 0)
        val right = SourceCapability.AbilityScore(false, true, false, true, 0)
        assertTrue(SourceCapability.complements(left, right))
        val same = SourceCapability.AbilityScore(true, true, false, false, 0)
        assertFalse(SourceCapability.complements(same, left))
    }

    @Test
    fun `⑦能力覆盖度按可用能力数占四成计算`() {
        // 红点：覆盖度分母 / 分子口径错，断言会红。
        val score = SourceCapability.AbilityScore(true, true, false, false, 0)
        assertEquals(0.5, SourceCapability.coverage(score), 1e-9)
    }

    @Test
    fun `⑧排队存活源按分值降序`() {
        // 红点：排队方向反了，首位不是最高分，断言会红。
        val entries = listOf(
            SourceQueue.RankEntry("a", 30.0, alive = true),
            SourceQueue.RankEntry("b", 90.0, alive = true),
            SourceQueue.RankEntry("c", 50.0, alive = true),
        )
        val outcome = SourceQueue.prioritize(entries)
        val order = (outcome as SourceQueue.QueueOutcome.Assumed).order
        assertEquals(listOf("b", "c", "a"), order.map { it.sourceId })
    }

    @Test
    fun `⑨失效源降到队尾且回执 Clamped 带降级数`() {
        // 红点：失效源未沉底，或降级数没进回执，断言会红。
        val entries = listOf(
            SourceQueue.RankEntry("a", 30.0, alive = true),
            SourceQueue.RankEntry("b", 90.0, alive = false),
            SourceQueue.RankEntry("c", 50.0, alive = false),
        )
        val outcome = SourceQueue.prioritize(entries)
        assertTrue(outcome is SourceQueue.QueueOutcome.Clamped)
        assertEquals(2, (outcome as SourceQueue.QueueOutcome.Clamped).degradedCount)
        assertEquals("a", outcome.order.first().sourceId)
    }

    @Test
    fun `⑩空队列表返回 Invalid 兜底空表`() {
        // 红点：空表走进排队排序，断言会红。
        val outcome = SourceQueue.prioritize(emptyList())
        assertTrue(outcome is SourceQueue.QueueOutcome.Invalid)
        assertTrue((outcome as SourceQueue.QueueOutcome.Invalid).fallback.isEmpty())
    }

    @Test
    fun `⑪降级操作返回失效副本不改原条目`() {
        // 红点：降级写回原条目对象，断言会红。
        val entry = SourceQueue.RankEntry("src-9", 20.0, alive = true)
        val degraded = SourceQueue.degrade(entry)
        assertFalse(degraded.alive)
        assertTrue(entry.alive)
    }

    @Test
    fun `⑫取队首空表返回 null`() {
        // 红点：空表猜源，或队首取错，断言会红。
        val entries = listOf(SourceQueue.RankEntry("x", 10.0, alive = true))
        assertEquals("x", SourceQueue.pickBest(entries)?.sourceId)
        assertNull(SourceQueue.pickBest(emptyList()))
    }

    @Test
    fun `⑬存活源分值合计不计失效源`() {
        // 红点：失效源分值被累加，断言会红。
        val entries = listOf(
            SourceQueue.RankEntry("a", 12.0, alive = true),
            SourceQueue.RankEntry("b", 30.0, alive = false),
            SourceQueue.RankEntry("c", 8.0, alive = true),
        )
        assertEquals(20.0, SourceQueue.aliveScoreTotal(entries), 1e-9)
    }

    @Test
    fun `⑭标识空或分值为负的脏条目拒绝入队`() {
        // 红点：脏条目通过校验，断言会红。
        assertFalse(SourceQueue.isValidEntry(SourceQueue.RankEntry("", 10.0, alive = true)))
        assertFalse(SourceQueue.isValidEntry(SourceQueue.RankEntry("x", -1.0, alive = true)))
        assertTrue(SourceQueue.isValidEntry(SourceQueue.RankEntry("y", 5.0, alive = true)))
    }

    @Test
    fun `⑮记录器按三态分桶归集`() {
        // 红点：能力 / 排队回执混桶计数，快照各桶对不上，断言会红。
        val recorder = ProviderAbilityStats.Recorder()
        recorder.recordCapability(SourceCapability.evaluate(profile("s1")))
        recorder.recordCapability(SourceCapability.evaluate(profile("s2", alive = false)))
        recorder.recordCapability(SourceCapability.evaluate(profile("  ")))
        recorder.recordQueue(SourceQueue.prioritize(emptyList()))
        recorder.recordDegraded(2)
        val snapshot = recorder.snapshot()
        assertEquals(3, snapshot.evaluatedCount)
        assertEquals(1, snapshot.assumedCount)
        assertEquals(1, snapshot.clampedCount)
        assertEquals(1, snapshot.invalidCount)
        assertEquals(2, snapshot.degradedCount)
        assertTrue(recorder.hasValidEntry())
    }
}
