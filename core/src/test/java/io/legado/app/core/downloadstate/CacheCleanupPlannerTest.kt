package io.legado.app.core.downloadstate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [CacheCleanupPlanner] 缓存清理规划单测（纯 JVM，条目与容量注入）。
 *
 * 覆盖：保护当前阅读与内置包；上限淘汰最久未用且释放量正确；空输入 / 全保护不崩；
 * 容量未超不出淘汰表；异常条目落失败结论并保留原文件；清理失败带重试提示。
 */
class CacheCleanupPlannerTest {

    private fun entry(
        id: String,
        size: Long,
        lastUsedAt: Long,
        kind: CacheKind,
        isProtected: Boolean = false,
    ) = CacheEntry(id, size, lastUsedAt, isProtected, kind)

    @Test
    fun `保护当前阅读与内置包 不进淘汰表`() {
        val entries = listOf(
            entry("reading", 300L, 9000L, CacheKind.READING_CURRENT),
            entry("builtin", 500L, 1000L, CacheKind.BUILTIN_PACK),
            entry("old-article", 200L, 100L, CacheKind.ARTICLE),
        )
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 400L)
        assertTrue(verdict is CleanupVerdict.Planned)
        val planned = verdict as CleanupVerdict.Planned
        assertEquals(listOf("old-article"), planned.evicted.map { it.id })
        assertTrue(planned.retainedIds.contains("reading"))
        assertTrue(planned.retainedIds.contains("builtin"))
        assertEquals(800L, planned.protectedBytes)
    }

    @Test
    fun `上限淘汰 最久未用在前且释放量正确`() {
        val entries = listOf(
            entry("new", 300L, 200L, CacheKind.ARTICLE),
            entry("old", 100L, 100L, CacheKind.ARTICLE),
        )
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 250L)
        assertTrue(verdict is CleanupVerdict.Planned)
        val planned = verdict as CleanupVerdict.Planned
        assertEquals(listOf("old", "new"), planned.evicted.map { it.id })
        assertEquals(400L, planned.freedBytes)
        assertEquals(2, planned.totalEntries)
    }

    @Test
    fun `空输入 无可清理诊断不崩`() {
        val verdict = CacheCleanupPlanner.plan(emptyList(), capacityBytes = 1000L)
        assertTrue(verdict is CleanupVerdict.NothingToClean)
        assertTrue((verdict as CleanupVerdict.NothingToClean).note.contains("为空"))
    }

    @Test
    fun `全部受保护 无可清理诊断不崩`() {
        val entries = listOf(
            entry("reading", 300L, 9000L, CacheKind.READING_CURRENT),
            entry("builtin", 500L, 1000L, CacheKind.BUILTIN_PACK, isProtected = true),
        )
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 100L)
        assertTrue(verdict is CleanupVerdict.NothingToClean)
        assertTrue((verdict as CleanupVerdict.NothingToClean).note.contains("受保护"))
    }

    @Test
    fun `容量未超上限 不出淘汰表`() {
        val entries = listOf(
            entry("a", 100L, 100L, CacheKind.CACHE),
            entry("b", 150L, 200L, CacheKind.CACHE),
        )
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 500L)
        assertTrue(verdict is CleanupVerdict.Planned)
        val planned = verdict as CleanupVerdict.Planned
        assertTrue(planned.evicted.isEmpty())
        assertEquals(0L, planned.freedBytes)
        assertEquals(250L, planned.totalBytes)
    }

    @Test
    fun `异常条目 落失败结论并保留原文件`() {
        val entries = listOf(
            entry("bad", -10L, 100L, CacheKind.CACHE),
            entry("good", 100L, 200L, CacheKind.CACHE),
        )
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 500L)
        assertTrue(verdict is CleanupVerdict.Failed)
        val failed = verdict as CleanupVerdict.Failed
        assertEquals(listOf("bad", "good"), failed.retainedIds)
        assertTrue(failed.notice.reason.isNotBlank())
        assertTrue(failed.notice.nextAction.contains("重试"))
    }

    @Test
    fun `清理失败工厂 保留条目并带重试提示`() {
        val verdict = CacheCleanupPlanner.cleanupFailed(
            reason = "删除文件时被占用",
            retainedIds = listOf("a", "b"),
        )
        assertTrue(verdict is CleanupVerdict.Failed)
        val failed = verdict as CleanupVerdict.Failed
        assertEquals(listOf("a", "b"), failed.retainedIds)
        assertTrue(failed.notice.nextAction.contains("重试"))
        assertTrue(failed.notice.alternative.isNotBlank())
        assertFalse(failed.notice.message().isBlank())
    }

    @Test
    fun `非法容量 落失败结论不抛穿透`() {
        val entries = listOf(entry("a", 100L, 100L, CacheKind.CACHE))
        val verdict = CacheCleanupPlanner.plan(entries, capacityBytes = 0L)
        assertTrue(verdict is CleanupVerdict.Failed)
        assertEquals(listOf("a"), (verdict as CleanupVerdict.Failed).retainedIds)
    }
}
