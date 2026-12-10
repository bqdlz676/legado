package io.legado.app.core.cache.budget.hits

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [HitStatTracker] 命中统计纯函数单测（纯 JVM，只用 org.junit）。
 *
 * 断言回源生产件 KDoc 口径：hit/miss 累加、总数 0 命中率 0.0 不除零、滑动窗口分桶
 * 保留最近 N 桶、过期剪除只按入参 nowMs 计算、配置与时刻非法走 Rejected、
 * 同输入两次逐序一致。每条用例标注「改坏哪条生产规则会让它红」。
 */
class HitStatTestLegacy {

    /** 建空快照：默认窗口 100ms、桶长 50ms。 */
    private fun fresh(windowMs: Long = 100L, bucketMs: Long = 50L): HitSnapshot {
        val verdict = HitStatTracker.create(windowMs, bucketMs)
        assertTrue("create 应走 Recorded 分支", verdict is HitVerdict.Recorded)
        return (verdict as HitVerdict.Recorded).snapshot
    }

    /** 记一次访问并回传新快照；非 Recorded 分支直接断言失败。 */
    private fun record(prev: HitSnapshot, isHit: Boolean, nowMs: Long): HitSnapshot {
        val verdict = HitStatTracker.record(prev, isHit, nowMs)
        assertTrue("record 应走 Recorded 分支", verdict is HitVerdict.Recorded)
        return (verdict as HitVerdict.Recorded).snapshot
    }

    @Test
    fun `命中计入累计命中数未动未命中数`() {
        // 红点：命中 / 未命中累加串列，totalMisses 被误加。
        val next = record(fresh(), isHit = true, nowMs = 0L)
        assertEquals(1L, next.totalHits)
        assertEquals(0L, next.totalMisses)
    }

    @Test
    fun `未命中计入累计未命中数`() {
        // 红点：未命中累加被跳过，totalMisses 恒为 0。
        val next = record(fresh(), isHit = false, nowMs = 0L)
        assertEquals(1L, next.totalMisses)
    }

    @Test
    fun `总数为 0 时命中率返 0 不除零`() {
        // 红点：空快照命中率走 0/0 分支出 NaN 或抛异常。
        assertEquals(0.0, HitStatTracker.hitRate(fresh()), 1e-12)
    }

    @Test
    fun `命中率按命中总数比计算`() {
        // 红点：分子分母取反，或漏算未命中。
        var snap = fresh()
        repeat(3) { snap = record(snap, isHit = true, nowMs = 0L) }
        snap = record(snap, isHit = false, nowMs = 0L)
        assertEquals(0.75, HitStatTracker.hitRate(snap), 1e-12)
    }

    @Test
    fun `同刻访问并入同一分桶`() {
        // 红点：同刻每记一次开新桶，桶列表膨胀。
        var snap = fresh()
        snap = record(snap, isHit = true, nowMs = 10L)
        snap = record(snap, isHit = true, nowMs = 20L)
        assertEquals(1, snap.buckets.size)
        assertEquals(2L, snap.buckets.first().hits)
    }

    @Test
    fun `跨过桶边界开新桶`() {
        // 红点：桶对齐粒度失效，跨边界仍并入旧桶。
        var snap = fresh(bucketMs = 50L)
        snap = record(snap, isHit = true, nowMs = 10L)
        snap = record(snap, isHit = true, nowMs = 60L)
        assertEquals(2, snap.buckets.size)
    }

    @Test
    fun `早于窗口下界的过期桶被剪除`() {
        // 红点：过期桶不剪除，窗口统计被历史段拉长。
        var snap = fresh(windowMs = 100L, bucketMs = 50L)
        snap = record(snap, isHit = true, nowMs = 0L)
        snap = record(snap, isHit = true, nowMs = 150L)
        assertEquals(1, snap.buckets.size)
        assertEquals(150L, snap.buckets.first().bucketStartMs)
    }

    @Test
    fun `窗口内相邻桶一并保留`() {
        // 红点：保留条件过严，窗口内未过期桶被误剪。
        var snap = fresh(windowMs = 100L, bucketMs = 50L)
        snap = record(snap, isHit = true, nowMs = 0L)
        snap = record(snap, isHit = false, nowMs = 40L)
        assertEquals(1, snap.buckets.size)
    }

    @Test
    fun `桶起点按入参 nowMs 对齐不取系统钟`() {
        // 红点：分桶起点读了系统当前时刻，测试时刻与桶起点对不上。
        val snap = record(fresh(bucketMs = 50L), isHit = true, nowMs = 123L)
        assertEquals(100L, snap.buckets.first().bucketStartMs)
    }

    @Test
    fun `负访问时刻走拒绝分支`() {
        // 红点：负时刻被当成 0 对齐，窗口判断失真。
        val verdict = HitStatTracker.record(fresh(), isHit = true, nowMs = -1L)
        assertTrue(verdict is HitVerdict.Rejected)
    }

    @Test
    fun `窗口长度非正走拒绝分支`() {
        val verdict = HitStatTracker.create(windowMs = 0L, bucketMs = 50L)
        assertTrue(verdict is HitVerdict.Rejected)
    }

    @Test
    fun `桶长非正走拒绝分支`() {
        val verdict = HitStatTracker.create(windowMs = 100L, bucketMs = 0L)
        assertTrue(verdict is HitVerdict.Rejected)
    }

    @Test
    fun `桶长超窗口走拒绝分支`() {
        val verdict = HitStatTracker.create(windowMs = 50L, bucketMs = 100L)
        assertTrue(verdict is HitVerdict.Rejected)
    }

    @Test
    fun `窗口命中率只统计未过期桶`() {
        // 红点：窗口命中率把已剪除的历史桶也算进分母。
        var snap = fresh(windowMs = 100L, bucketMs = 50L)
        snap = record(snap, isHit = false, nowMs = 0L)
        snap = record(snap, isHit = true, nowMs = 80L)
        snap = record(snap, isHit = true, nowMs = 90L)
        assertEquals(2.0 / 3.0, HitStatTracker.windowHitRate(snap, nowMs = 90L), 1e-12)
    }

    @Test
    fun `同输入两次记录逐序一致`() {
        // 红点：桶序依赖哈希表迭代序，两次结果错位。
        val first = record(record(fresh(), true, 10L), false, 60L)
        val second = record(record(fresh(), true, 10L), false, 60L)
        assertEquals(
            first.buckets.map { it.bucketStartMs to it.hits to it.misses },
            second.buckets.map { it.bucketStartMs to it.hits to it.misses },
        )
    }
}
