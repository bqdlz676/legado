package io.legado.app.core.host.detailstage

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阶段机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DetailstageHostTest {

    @Test
    fun `fresh host is empty idle with zero retry and backoff`() {
        val h = DetailstageHost()
        assertEquals(StagePhase.Idle, h.state.phase)
        assertEquals(DetailstageStage.Empty, h.stage)
        assertEquals(0, h.state.retryCount)
        assertEquals(0L, h.state.backoffMs)
        assertEquals(0L, h.state.nextRetryAtMs)
    }

    @Test
    fun `start load moves into loading phase`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        assertEquals(StagePhase.Loading, h.state.phase)
        assertEquals(DetailstageStage.Empty, h.stage)
    }

    @Test
    fun `plain succeed settles ready and resets retry`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        h.dispatch(DetailstageEvent.Succeed(1200L, degraded = false))
        assertEquals(DetailstageStage.Ready, h.stage)
        assertEquals(StagePhase.Idle, h.state.phase)
        assertEquals(0, h.state.retryCount)
    }

    @Test
    fun `degraded succeed settles degraded stage`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        h.dispatch(DetailstageEvent.Succeed(1200L, degraded = true))
        assertEquals(DetailstageStage.Degraded, h.stage)
        assertEquals(1, h.stats.degradedCount)
        assertEquals(DetailstageMark.DEGRADED, h.lastMark)
    }

    @Test
    fun `empty result settles empty stage`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        h.dispatch(DetailstageEvent.SucceedEmpty(1200L))
        assertEquals(DetailstageStage.Empty, h.stage)
        assertEquals(StagePhase.Idle, h.state.phase)
    }

    @Test
    fun `first failure counts retry once with base backoff`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "网络断开"))
        val failed = h.stage as DetailstageStage.Failed
        assertEquals("网络断开", failed.reason)
        assertEquals(1, h.state.retryCount)
        assertEquals(800L, h.state.backoffMs)
        assertEquals(1800L, h.state.nextRetryAtMs)
        assertEquals(1, h.stats.failureCount)
    }

    @Test
    fun `second failure doubles backoff to sixteen hundred`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "第一次"))
        h.dispatch(DetailstageEvent.Fail(1800L, "第二次"))
        assertEquals(2, h.state.retryCount)
        assertEquals(1600L, h.state.backoffMs)
        assertEquals(3400L, h.state.nextRetryAtMs)
    }

    @Test
    fun `fifth and sixth failures cap backoff at ten thousand`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "一"))
        h.dispatch(DetailstageEvent.Fail(1800L, "二"))
        h.dispatch(DetailstageEvent.Fail(3400L, "三"))
        h.dispatch(DetailstageEvent.Fail(6600L, "四"))
        h.dispatch(DetailstageEvent.Fail(13000L, "五"))
        assertEquals(5, h.state.retryCount)
        assertEquals(10000L, h.state.backoffMs)
        h.dispatch(DetailstageEvent.Fail(23000L, "六"))
        assertEquals(6, h.state.retryCount)
        assertEquals(10000L, h.state.backoffMs)
    }

    @Test
    fun `retry before backoff deadline is rejected`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "断网"))
        h.dispatch(DetailstageEvent.Retry(1500L))
        assertEquals(DetailstageMark.REJECTED, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertTrue(h.stage is DetailstageStage.Failed)
    }

    @Test
    fun `retry at or after deadline re-enters loading`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "断网"))
        h.dispatch(DetailstageEvent.Retry(1800L))
        assertEquals(DetailstageMark.RETRIED, h.lastMark)
        assertEquals(1, h.stats.retryCount)
        assertEquals(StagePhase.Loading, h.state.phase)
        assertEquals(0L, h.state.backoffMs)
    }

    @Test
    fun `start load from failed stage is rejected`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "断网"))
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        assertEquals(DetailstageMark.REJECTED, h.lastMark)
        assertTrue(h.stage is DetailstageStage.Failed)
    }

    @Test
    fun `blank failure reason falls into failed with missing reason`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "   "))
        val failed = h.stage as DetailstageStage.Failed
        assertEquals("原因缺失", failed.reason)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `reset clears retry backoff and stage back to empty`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "断网"))
        h.dispatch(DetailstageEvent.Fail(1800L, "又断"))
        h.dispatch(DetailstageEvent.Reset)
        assertEquals(DetailstageStage.Empty, h.stage)
        assertEquals(StagePhase.Idle, h.state.phase)
        assertEquals(0, h.state.retryCount)
        assertEquals(0L, h.state.backoffMs)
        assertEquals(0L, h.state.nextRetryAtMs)
    }

    @Test
    fun `succeed clears accumulated retry count`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "一"))
        h.dispatch(DetailstageEvent.Fail(1800L, "二"))
        h.dispatch(DetailstageEvent.Retry(3400L))
        h.dispatch(DetailstageEvent.Succeed(3500L, degraded = false))
        assertEquals(DetailstageStage.Ready, h.stage)
        assertEquals(0, h.state.retryCount)
    }

    @Test
    fun `negative clock reading is rejected without stage change`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(-1L))
        assertEquals(DetailstageMark.REJECTED, h.lastMark)
        assertEquals(DetailstageStage.Empty, h.stage)
        h.dispatch(DetailstageEvent.Fail(-5L, "断网"))
        // StartLoad(-1) 与 Fail(-5) 均按 nowMs<0 挡回（DetailstageHost:65-67、:124-126），拒计 2 条
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.Fail(1000L, "断网"))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["failureCount"])
        val emptySnap = DetailstageStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `成功计数与重试计数快照`() {
        val h = DetailstageHost()
        h.dispatch(DetailstageEvent.StartLoad(1000L))
        h.dispatch(DetailstageEvent.Succeed(1200L, degraded = false))
        assertEquals(2, h.stats.successCount)
        h.dispatch(DetailstageEvent.Fail(1300L, "断网"))
        h.dispatch(DetailstageEvent.Retry(2100L))
        assertEquals(1, h.stats.retryCount)
    }
}
