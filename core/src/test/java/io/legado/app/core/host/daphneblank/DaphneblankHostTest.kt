package io.legado.app.core.host.daphneblank

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 瑞香纹空态归因纯 JVM 单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class DaphneblankHostTest {

    private fun host() = DaphneblankHost()

    private fun inspect(h: DaphneblankHost, clusters: Int, diameter: Int, spikes: Int, nowMs: Long = 0L) {
        h.dispatch(BlankEvent.Inspect(clusterCount = clusters, clusterDiameter = diameter, spikeCount = spikes, nowMs = nowMs))
    }

    @Test
    fun `initial state empty and unresolved`() {
        val h = host()
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(0, h.stats.eventTotal)
    }

    @Test
    fun `full inputs resolve ready`() {
        val h = host()
        inspect(h, 6, 30, 4)
        assertTrue(h.state.resolved)
        assertEquals(6, h.state.clusterCount)
        assertEquals(30, h.state.clusterDiameter)
        assertEquals(4, h.state.spikeCount)
        assertEquals(BlankReason.READY, h.state.reason)
        assertEquals("daphneblank-ready", h.state.messageKey)
        assertEquals("daphneblank-advice-none", h.state.adviceKey)
        assertEquals(BlankMark.READY, h.lastMark)
        assertEquals(BlankStage.Ready, h.stage)
    }

    @Test
    fun `cluster zero reports empty key`() {
        val h = host()
        inspect(h, 0, 30, 4)
        assertFalse(h.state.resolved)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals("daphneblank-count-zero", h.state.messageKey)
        assertEquals("daphneblank-advice-set-count", h.state.adviceKey)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `spike zero reports empty key`() {
        val h = host()
        inspect(h, 6, 30, 0)
        assertEquals(BlankReason.SPIKE_ZERO, h.state.reason)
        assertEquals("daphneblank-spike-zero", h.state.messageKey)
        assertEquals("daphneblank-advice-set-spikes", h.state.adviceKey)
        assertEquals(BlankMark.SPIKE_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `illegal diameter fails with check advice`() {
        val h = host()
        inspect(h, 6, -1, 4)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals("daphneblank-diameter-illegal", h.state.messageKey)
        assertEquals("daphneblank-advice-check-diameter", h.state.adviceKey)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.diameterIllegalCount)
    }

    @Test
    fun `negative cluster fails invalid`() {
        val h = host()
        inspect(h, -2, 30, 4)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals("daphneblank-invalid-input", h.lastHint)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `negative spike fails invalid`() {
        val h = host()
        inspect(h, 6, 30, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
        assertEquals(1, h.reasonCode)
        assertEquals(1, h.stats.invalidCount)
    }

    @Test
    fun `illegal diameter precedes zero states`() {
        val h = host()
        inspect(h, 0, -1, 0)
        assertEquals(BlankReason.DIAMETER_ILLEGAL, h.state.reason)
        assertEquals(BlankMark.DIAMETER_ILLEGAL, h.lastMark)
        assertEquals(BlankStage.Failed, h.stage)
    }

    @Test
    fun `cluster zero precedes spike zero`() {
        val h = host()
        inspect(h, 0, 30, 0)
        assertEquals(BlankReason.COUNT_ZERO, h.state.reason)
        assertEquals(BlankMark.COUNT_ZERO, h.lastMark)
        assertEquals(BlankStage.Empty, h.stage)
    }

    @Test
    fun `reset clears conclusion but keeps stats`() {
        val h = host()
        inspect(h, 6, 30, 4)
        h.dispatch(BlankEvent.Reset)
        assertFalse(h.state.resolved)
        assertEquals("", h.state.messageKey)
        assertEquals(BlankStage.Empty, h.stage)
        assertEquals(2, h.stats.eventTotal)
        assertEquals(1, h.stats.readyCount)
    }

    @Test
    fun `ready count accumulates across inspects`() {
        val h = host()
        inspect(h, 6, 30, 4)
        inspect(h, 8, 25, 5)
        assertEquals(2, h.stats.readyCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `empty count accumulates`() {
        val h = host()
        inspect(h, 0, 30, 4)
        inspect(h, 6, 30, 0)
        assertEquals(2, h.stats.emptyCount)
        assertEquals(1, h.stats.countZeroCount)
        assertEquals(1, h.stats.spikeZeroCount)
    }

    @Test
    fun `invalid count accumulates`() {
        val h = host()
        inspect(h, -2, 30, 4)
        inspect(h, 6, 30, -1)
        assertEquals(2, h.stats.invalidCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `diameter illegal count accumulates`() {
        val h = host()
        inspect(h, 6, -1, 4)
        inspect(h, 8, -3, 5)
        assertEquals(2, h.stats.diameterIllegalCount)
        assertEquals(2, h.stats.eventTotal)
    }

    @Test
    fun `snapshot exposes stable keys`() {
        val h = host()
        inspect(h, 6, 30, 4)
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["readyCount"])
        assertEquals(0, snap["emptyCount"])
        assertEquals(0, snap["countZeroCount"])
        assertEquals(0, snap["spikeZeroCount"])
    }

    @Test
    fun `ready event total matches dispatch count`() {
        val h = host()
        inspect(h, 6, 30, 4)
        inspect(h, 8, 25, 5)
        inspect(h, 6, 30, 4)
        assertEquals(3, h.stats.eventTotal)
        assertEquals(3, h.stats.readyCount)
    }

    // 对账 · 复位后面孔回退：错误码归零、提示清空、标记回到 READY。
    @Test
    fun `reset reverts mark hint and reason code`() {
        val h = host()
        inspect(h, 6, 30, 4)
        h.dispatch(BlankEvent.Reset)
        assertEquals(0, h.reasonCode)
        assertEquals("", h.lastHint)
        assertEquals(BlankMark.READY, h.lastMark)
    }

    // 对账 · 簇数与花序同时为负仍归非法输入；簇径非法计数进快照键。
    @Test
    fun `both negative fields invalid and diameter snapshot key`() {
        val h = host()
        inspect(h, -2, 30, -1)
        assertEquals(BlankMark.INVALID, h.lastMark)
        assertEquals(1, h.reasonCode)
        inspect(h, 6, -1, 4)
        assertEquals(1, h.stats.snapshot()["diameterIllegalCount"])
    }
}
