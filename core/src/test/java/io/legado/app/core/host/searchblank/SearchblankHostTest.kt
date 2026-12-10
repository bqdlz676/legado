package io.legado.app.core.host.searchblank

import io.legado.app.core.host.searchblank.BlankEvent
import io.legado.app.core.host.searchblank.BlankHostState
import io.legado.app.core.host.searchblank.BlankMark
import io.legado.app.core.host.searchblank.BlankScenario
import io.legado.app.core.host.searchblank.BlankStage
import io.legado.app.core.host.searchblank.BlankState
import io.legado.app.core.host.searchblank.SearchblankHost
import io.legado.app.core.host.searchblank.SearchblankStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * searchblank 空结果装配纯 JVM 单测。
 *
 * 覆盖：三场景文案键与重试建议、原始码识别、未知码 Failed、重试计数与降级阈值、
 * 空闲态重试拦截、关闭 / 复位 / 场景计数 / 统计对账。文案键断言到具体字符串。
 */
class SearchblankHostTest {

    private fun host(): SearchblankHost = SearchblankHost()

    private fun snap(result: io.legado.app.core.host.searchblank.BlankResult): BlankState =
        when (result.state) {
            is BlankHostState.Ready -> result.state.snapshot
            is BlankHostState.Degraded -> result.state.snapshot
            is BlankHostState.Empty -> result.state.snapshot
            is BlankHostState.Failed -> result.state.snapshot
        }

    // 正例①：无结果场景装配固定文案键与改词重试建议。
    @Test
    fun `no result maps copy and retry keys`() {
        val h = host()
        val result = h.accept(BlankEvent.Report(BlankScenario.NoResult, 2000L))
        val state = snap(result)
        assertTrue(result.state is BlankHostState.Ready)
        assertEquals("no_result", state.scenarioCode)
        assertEquals("search.blank.no_result", state.copyKey)
        assertEquals("search.blank.retry.edit_keyword", state.retryKey)
        assertTrue(state.retryable)
        assertEquals(2000L, state.nowMs)
    }

    // 正例②：断网场景装配检查网络重试建议。
    @Test
    fun `offline maps network retry key`() {
        val h = host()
        val result = h.accept(BlankEvent.Report(BlankScenario.Offline, 2000L))
        val state = snap(result)
        assertEquals("offline", state.scenarioCode)
        assertEquals("search.blank.offline", state.copyKey)
        assertEquals("search.blank.retry.check_network", state.retryKey)
    }

    // 正例③：超时场景装配再次重试建议。
    @Test
    fun `timeout maps again retry key`() {
        val h = host()
        val result = h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        val state = snap(result)
        assertEquals("timeout", state.scenarioCode)
        assertEquals("search.blank.timeout", state.copyKey)
        assertEquals("search.blank.retry.again", state.retryKey)
    }

    // 正例④：原始登记码可映射到对应场景。
    @Test
    fun `raw known code maps scenario`() {
        val h = host()
        val result = h.accept(BlankEvent.ReportRaw("offline", 2000L))
        assertEquals("offline", snap(result).scenarioCode)
        assertTrue(result.state is BlankHostState.Ready)
    }

    // 非法⑤：未登记场景码进入 Failed，计 rejected，原因码原样保留。
    @Test
    fun `unknown raw code fails`() {
        val h = host()
        val result = h.accept(BlankEvent.ReportRaw("rate_limited", 2000L))
        assertTrue(result.state is BlankHostState.Failed)
        assertEquals("rate_limited", (result.state as BlankHostState.Failed).reasonCode)
        assertEquals(BlankMark.INVALID, result.mark)
        assertEquals(1L, h.stats().rejected)
    }

    // 边界⑥：重试累加次数，未到阈值仍为 Ready。
    @Test
    fun `retry increments attempts stays ready below threshold`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        h.accept(BlankEvent.Retry)
        val result = h.accept(BlankEvent.Retry)
        val state = snap(result)
        assertEquals(2, state.attemptCount)
        assertTrue(result.state is BlankHostState.Ready)
        assertEquals(2L, h.stats().retries)
    }

    // 边界⑦：第三次重试达到阈值，落 Degraded 弱引导。
    @Test
    fun `third retry degrades`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        h.accept(BlankEvent.Retry)
        h.accept(BlankEvent.Retry)
        val result = h.accept(BlankEvent.Retry)
        assertTrue(result.state is BlankHostState.Degraded)
        assertEquals(3, snap(result).attemptCount)
    }

    // 非法⑧：空闲态发起重试被拦截，状态不动。
    @Test
    fun `retry in idle rejected`() {
        val h = host()
        val result = h.accept(BlankEvent.Retry)
        assertEquals(BlankMark.INVALID, result.mark)
        assertEquals("retryNotAllowed", result.reasonCode)
        assertEquals(1L, h.stats().rejected)
        assertTrue(result.state is BlankHostState.Empty)
    }

    // 边界⑨：Dismiss 回到空闲态，文案清空。
    @Test
    fun `dismiss returns to idle`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.Offline, 2000L))
        val result = h.accept(BlankEvent.Dismiss)
        val state = snap(result)
        assertTrue(result.state is BlankHostState.Empty)
        assertEquals("", state.scenarioCode)
        assertEquals("", state.copyKey)
        assertFalse(state.retryable)
    }

    // 边界⑩：Reset 回到空闲态，累计统计不清零。
    @Test
    fun `reset keeps stats`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.Offline, 2000L))
        h.accept(BlankEvent.Retry)
        h.accept(BlankEvent.Reset)
        assertTrue(h.state() is BlankHostState.Empty)
        assertTrue(h.stats().events >= 3)
        assertEquals(1L, h.stats().byOffline)
        assertEquals(1L, h.stats().retries)
    }

    // 边界⑪：重新上报场景把重试计数归零。
    @Test
    fun `re report resets attempt count`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        h.accept(BlankEvent.Retry)
        h.accept(BlankEvent.Retry)
        val result = h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        assertEquals(0, snap(result).attemptCount)
        assertTrue(result.state is BlankHostState.Ready)
    }

    // 正例⑫：三场景分别累计到对应计数器。
    @Test
    fun `scenario counters recorded separately`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.NoResult, 1L))
        h.accept(BlankEvent.Report(BlankScenario.Offline, 2L))
        h.accept(BlankEvent.Report(BlankScenario.Timeout, 3L))
        assertEquals(1L, h.stats().byNoResult)
        assertEquals(1L, h.stats().byOffline)
        assertEquals(1L, h.stats().byTimeout)
    }

    // 边界⑬：空白原始码视为未知场景，Failed 原因码为空串。
    @Test
    fun `blank raw code fails with empty reason`() {
        val h = host()
        val result = h.accept(BlankEvent.ReportRaw("   ", 2000L))
        assertTrue(result.state is BlankHostState.Failed)
        assertEquals("", (result.state as BlankHostState.Failed).reasonCode)
    }

    // 对账⑭：统计快照键名固定；Empty 基线与实测快照不同对象。
    @Test
    fun `stats snapshot keys and empty baseline`() {
        val h = host()
        h.accept(BlankEvent.Report(BlankScenario.NoResult, 2000L))
        val stats: SearchblankStats = h.stats()
        assertEquals(
            setOf("events", "rejected", "byNoResult", "byOffline", "byTimeout", "retries"),
            stats.snapshot().keys,
        )
        assertFalse(SearchblankStats.Empty === stats)
        assertEquals(0, SearchblankStats.Empty.snapshot()["retries"])
    }

    // 主路径：原始码 no_result 映射到无结果场景，落 Ready。
    @Test
    fun `raw no result code maps scenario`() {
        val h = host()
        val result = h.accept(BlankEvent.ReportRaw("no_result", 2000L))
        assertEquals("no_result", snap(result).scenarioCode)
        assertTrue(result.state is BlankHostState.Ready)
    }

    // 边界：空闲宿主 stage 为 Empty，上报场景后 stage 转 Ready。
    @Test
    fun `stage starts empty and turns ready after report`() {
        val h = host()
        assertEquals(BlankStage.Empty, h.stage())
        h.accept(BlankEvent.Report(BlankScenario.Timeout, 2000L))
        assertEquals(BlankStage.Ready, h.stage())
    }
}
