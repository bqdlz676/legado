package io.legado.app.ui.main.search

import io.legado.app.core.host.searchblank.BlankMark
import io.legado.app.core.host.searchblank.BlankScenario
import io.legado.app.core.host.searchblank.BlankStage
import io.legado.app.core.port.ClockPort
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 固定时钟桩：不读系统钟。 */
private class BlankFixedClock(private val ms: Long) : ClockPort {
    override fun nowMillis(): Long = ms
}

/**
 * [SearchBlankBridge] 桥层等价断言（纯 JVM）。
 *
 * 断言分组：
 * ① 行为不变：场景文案键 / 可重试标记与 core 既有场景映射对齐。
 * ② 确实走 core：上报 / 重试经桥进入 core Host，attempts / stats / 四态可观测。
 * ③ 差异边界：未知场景码落 Failed 并计 rejected；重试达阈值降级弱引导；关闭回空闲。
 */
class SearchBlankBridgeTest {

    private fun bridge() = SearchBlankBridge(BlankFixedClock(1_000L))

    @Test
    fun `场景文案键与可重试标记对齐 core 映射`() {
        val b = bridge()
        b.report(BlankScenario.NoResult)
        assertEquals("search.blank.no_result", b.copy()?.copyKey)
        assertTrue(b.copy()?.retryable == true)
        assertEquals(BlankStage.Ready, b.stage())
    }

    @Test
    fun `重试计数进入 core 累计可观测`() {
        val b = bridge()
        b.report(BlankScenario.Offline)
        b.retry()
        b.retry()
        assertEquals(2, b.attempts())
        assertTrue(b.stats().retries >= 2)
        assertTrue(b.stats().events >= 2)
        assertEquals(BlankMark.OK, b.lastMark())
    }

    @Test
    fun `未知场景码落 Failed 并计 rejected`() {
        val b = bridge()
        b.reportRaw("not-registered")
        assertEquals(BlankStage.Failed, b.stage())
        assertEquals(1, b.stats().rejected)
        assertEquals(BlankMark.INVALID, b.lastMark())
    }

    @Test
    fun `重试达三次阈值降级为弱引导`() {
        val b = bridge()
        b.report(BlankScenario.Timeout)
        repeat(3) { b.retry() }
        assertEquals(3, b.attempts())
        assertEquals(BlankStage.Degraded, b.stage())
    }

    @Test
    fun `关闭空态后回到空闲态`() {
        val b = bridge()
        b.report(BlankScenario.NoResult)
        b.dismiss()
        assertEquals(BlankStage.Empty, b.stage())
        assertTrue(b.snapshot().scenarioCode.isEmpty())
    }
}
