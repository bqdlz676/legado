package io.legado.app.core.host.skeltonblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 骨架跳过判定状态机单测：覆盖极速正常路径、临界带上下限、负耗时兜底与复位空态。
 * 口径回源 Host：耗时 <150 极速跳过；[150,200) 临界偏慢；≥200 展示骨架；负耗时 Failed。
 * 纯 JVM，只用 org.junit 断言，不依赖平台时钟。
 */
class SkeltonblankHostTest {

    private val host = SkeltonblankHost()

    @Test
    fun `极速加载跳过骨架落 Ready`() {
        // 手算：耗时 100 < FAST_LIMIT_MS(150)，非缓存非离线，落 fast_load 跳过态。
        val result = host.accept(
            BlankSkipEvent.Evaluate(durationMs = 100L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.OK, result.mark)
        val snapshot = (host.state() as BlankSkipHostState.Ready).snapshot
        assertTrue(snapshot.skip)
        assertEquals("fast_load", snapshot.reasonCode)
        val stats = host.stats()
        assertEquals(1L, stats.events)
        assertEquals(1L, stats.byFast)
        assertEquals(1L, stats.skipped)
        assertEquals(0L, stats.rejected)
    }

    @Test
    fun `耗时恰好等于下限一百五落临界偏慢`() {
        // 手算：150 不满足 `<150`，非缓存非离线，且 `150 < 200` 成立，落 borderline 临界带。
        val result = host.accept(
            BlankSkipEvent.Evaluate(durationMs = 150L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.OK, result.mark)
        val snapshot = (host.state() as BlankSkipHostState.Degraded).snapshot
        assertFalse(snapshot.skip)
        assertEquals("borderline", snapshot.reasonCode)
    }

    @Test
    fun `耗时恰好等于上界二百落展示骨架`() {
        // 手算：200 不满足 `<200`，越过临界带，落 show_skeleton 稳态 Ready。
        val result = host.accept(
            BlankSkipEvent.Evaluate(durationMs = 200L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.OK, result.mark)
        val snapshot = (host.state() as BlankSkipHostState.Ready).snapshot
        assertFalse(snapshot.skip)
        assertEquals("show_skeleton", snapshot.reasonCode)
        assertEquals("", snapshot.copyKey)
    }

    // 手算：149 < FAST_LIMIT(150) 邻外下界仍落极速跳过；199 < BORDERLINE_END(200) 邻外上界仍在临界带。
    @Test
    fun `临界带两侧邻外第一值各自归属`() {
        val fast = host.accept(
            BlankSkipEvent.Evaluate(durationMs = 149L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.OK, fast.mark)
        assertTrue((host.state() as BlankSkipHostState.Ready).snapshot.skip)

        val degraded = host.accept(
            BlankSkipEvent.Evaluate(durationMs = 199L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.OK, degraded.mark)
        assertTrue(host.state() is BlankSkipHostState.Degraded)
    }

    @Test
    fun `负耗时判 Failed 并计入拒绝`() {
        // 手算：duration <0 直接拦截，落 Failed，标记 INVALID，拒绝数 +1。
        val result = host.accept(
            BlankSkipEvent.Evaluate(durationMs = -1L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        assertEquals(BlankSkipMark.INVALID, result.mark)
        assertEquals("negativeDuration", result.reasonCode)
        assertTrue(host.state() is BlankSkipHostState.Failed)
        assertEquals(1L, host.stats().rejected)
    }

    @Test
    fun `复位回到空闲空态`() {
        // 先推一条正常判定，再 Reset；复位后 configured 归 false，落 Empty 快照。
        host.accept(
            BlankSkipEvent.Evaluate(durationMs = 100L, cacheHit = false, offline = false, nowMs = 1000L)
        )
        val result = host.accept(BlankSkipEvent.Reset)
        assertEquals(BlankSkipMark.OK, result.mark)
        assertEquals(BlankSkipStage.Empty, host.stage())
        val snapshot = (host.state() as BlankSkipHostState.Empty).snapshot
        assertFalse(snapshot.skip)
        assertEquals("", snapshot.reasonCode)
    }
}
