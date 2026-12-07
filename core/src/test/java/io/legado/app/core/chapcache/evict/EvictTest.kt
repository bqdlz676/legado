package io.legado.app.core.chapcache.evict

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [EvictEntry] / [EvictThresholds] / [EvictPlanner] 纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：冷章先于热章、同级大章先丢、当前章前后 N 章受保护、未超预算
 * 不淘汰、计数与清单 / 腾位一致、冷热大分类计数回报、淘汰后占用不越预算、并列章号兜底、
 * 各类非法输入走拒绝分支。每条用例标注「改坏哪条生产规则会让它红」。
 */
class EvictTest {

    private val nowMs = 5_000L

    /** 造候选：章号 / 字节 / 访问时刻。 */
    private fun entry(index: Int, bytes: Long, lastAccessMs: Long) =
        EvictEntry(chapterIndex = index, bytes = bytes, lastAccessMs = lastAccessMs)

    /** 造档位：空闲阈值 1000ms / 大章 200B / 保护邻章 1 / 预算 300B。 */
    private fun thresholds(
        idleMs: Long = 1_000L,
        heavyBytes: Long = 200L,
        protectN: Int = 1,
        budget: Long = 300L,
    ) = EvictThresholds(
        idleThresholdMs = idleMs,
        heavyThresholdBytes = heavyBytes,
        protectNeighbors = protectN,
        budgetBytes = budget,
    )

    /** 跑一轮决策；非 Freed 分支直接断言失败。 */
    private fun plan(
        entries: List<EvictEntry>,
        thresholds: EvictThresholds = thresholds(),
        currentChapter: Int = 5,
        nowMs: Long = this.nowMs,
    ): EvictReport.Freed {
        val report = EvictPlanner.plan(entries, thresholds, currentChapter, nowMs)
        assertTrue("应走 Freed 分支", report is EvictReport.Freed)
        return report as EvictReport.Freed
    }

    @Test
    fun `冷章先于热章且冷组内大章先淘汰`() {
        // 红点：排序键退回访问时刻倒序或字节序，冷热 / 大小优先级错位。
        val entries = listOf(
            entry(0, 100L, 100L),   // 冷、小
            entry(8, 250L, 200L),   // 冷、大
            entry(9, 150L, 4_800L), // 热
        )
        val result = plan(entries, thresholds(budget = 150L))
        assertEquals(listOf(8, 0), result.evicted.map { it.chapterIndex })
        assertTrue(result.evicted[0].cold)
        assertTrue(result.evicted[0].heavy)
        assertEquals(EvictReport.DropReason.COLD, result.evicted[0].reason)
    }

    @Test
    fun `同冷热级别内大章先丢腾位快`() {
        // 红点：同级内小章先丢，腾位节奏被拖慢。
        val entries = listOf(
            entry(2, 250L, 4_900L), // 热、大
            entry(3, 100L, 4_900L), // 热、小
        )
        val result = plan(entries, thresholds(budget = 150L))
        assertEquals(2, result.evicted.first().chapterIndex)
        assertEquals(EvictReport.DropReason.OVER_BUDGET, result.evicted.first().reason)
        assertTrue(result.evicted.first().heavy)
    }

    @Test
    fun `当前章及前后邻章受保护不进淘汰队列`() {
        // 红点：保护距离口径写反，当前章或邻章被丢。
        val entries = listOf(
            entry(4, 100L, 4_900L),
            entry(5, 100L, 4_900L),
            entry(6, 100L, 4_900L),
            entry(8, 250L, 200L),
        )
        val result = plan(entries, thresholds(budget = 100L))
        assertEquals(3, result.protectedCount)
        assertTrue(result.evicted.none { it.chapterIndex == 4 })
        assertTrue(result.evicted.none { it.chapterIndex == 5 })
        assertTrue(result.evicted.none { it.chapterIndex == 6 })
        assertEquals(listOf(8), result.evicted.map { it.chapterIndex })
    }

    @Test
    fun `未超硬预算不触发淘汰`() {
        // 红点：预算比较写反，宽松预算也先丢一轮。
        val entries = listOf(entry(0, 100L, 100L), entry(8, 250L, 200L))
        val result = plan(entries, thresholds(budget = 1_000L))
        assertTrue(result.evicted.isEmpty())
        assertEquals(0, result.evictedCount)
        assertEquals(0L, result.freedBytes)
    }

    @Test
    fun `淘汰计数与条目清单一致`() {
        // 红点：条数计数与实际淘汰条目对不上。
        val entries = listOf(
            entry(0, 100L, 100L),
            entry(8, 250L, 200L),
            entry(9, 150L, 4_800L),
        )
        val result = plan(entries, thresholds(budget = 150L))
        assertEquals(result.evicted.size, result.evictedCount)
        assertEquals(result.evicted.sumOf { it.bytes }, result.freedBytes)
    }

    @Test
    fun `冷章与大章分类计数分别回报`() {
        // 红点：分类计数混入另一档，或与条目标记对不上。
        val entries = listOf(
            entry(0, 100L, 100L),   // 冷、小
            entry(8, 250L, 200L),   // 冷、大
            entry(9, 150L, 4_800L), // 热、不大
        )
        val result = plan(entries, thresholds(budget = 150L))
        assertEquals(2, result.coldEvicted)
        assertEquals(1, result.heavyEvicted)
    }

    @Test
    fun `淘汰后占用不高于硬预算`() {
        // 红点：停止条件漏掉预算比较，淘汰多轮越过预算线。
        val entries = listOf(
            entry(0, 120L, 100L),
            entry(1, 120L, 100L),
            entry(2, 120L, 100L),
        )
        val result = plan(entries, thresholds(budget = 200L))
        assertTrue(result.occupiedBytesAfter <= 200L)
    }

    @Test
    fun `同刻同大小按章号升序兜底`() {
        // 红点：并列时退回哈希序，淘汰章号错位。
        val entries = listOf(
            entry(3, 100L, 100L),
            entry(2, 100L, 100L),
        )
        val result = plan(entries, thresholds(budget = 50L))
        assertEquals(2, result.evicted.first().chapterIndex)
    }

    @Test
    fun `候选字节为负走拒绝分支`() {
        val report = EvictPlanner.plan(
            listOf(entry(0, -1L, 100L)),
            thresholds(),
            currentChapter = 5,
            nowMs = nowMs,
        )
        assertTrue(report is EvictReport.Rejected)
    }

    @Test
    fun `候选访问时刻为负走拒绝分支`() {
        val report = EvictPlanner.plan(
            listOf(entry(0, 100L, -1L)),
            thresholds(),
            currentChapter = 5,
            nowMs = nowMs,
        )
        assertTrue(report is EvictReport.Rejected)
    }

    @Test
    fun `空闲阈值为零走拒绝分支`() {
        val report = EvictPlanner.plan(
            listOf(entry(0, 100L, 100L)),
            thresholds(idleMs = 0L),
            currentChapter = 5,
            nowMs = nowMs,
        )
        assertTrue(report is EvictReport.Rejected)
    }

    @Test
    fun `决策时刻为负走拒绝分支`() {
        val report = EvictPlanner.plan(
            listOf(entry(0, 100L, 100L)),
            thresholds(),
            currentChapter = 5,
            nowMs = -1L,
        )
        assertTrue(report is EvictReport.Rejected)
    }

    @Test
    fun `当前章号为负走拒绝分支`() {
        val report = EvictPlanner.plan(
            listOf(entry(0, 100L, 100L)),
            thresholds(),
            currentChapter = -1,
            nowMs = nowMs,
        )
        assertTrue(report is EvictReport.Rejected)
    }

    @Test
    fun `可淘汰项清完仍超预算照常返回全清清单`() {
        // 红点：清完仍超预算时另造异常分支或留下未淘汰条目。
        val entries = listOf(entry(0, 1_000L, 100L))
        val result = plan(entries, thresholds(budget = 100L))
        assertEquals(1, result.evictedCount)
        assertEquals(0L, result.occupiedBytesAfter)
    }

    @Test
    fun `热章承压淘汰记超预算原因而非冷章原因`() {
        // 红点：热章被错标久未访问，原因留痕失真。
        val entries = listOf(entry(2, 250L, 4_900L))
        val result = plan(entries, thresholds(budget = 150L))
        assertFalse(result.evicted.first().cold)
        assertEquals(EvictReport.DropReason.OVER_BUDGET, result.evicted.first().reason)
        assertEquals(0, result.coldEvicted)
    }
}
