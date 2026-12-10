package io.legado.app.core.host.syncclock

import io.legado.app.core.host.syncclock.ClockEvent
import io.legado.app.core.host.syncclock.ClockMark
import io.legado.app.core.host.syncclock.ClockStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** 逻辑时钟对齐纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class SyncclockHostTest {

    private fun host() = SyncclockHost()

    private fun align(
        h: SyncclockHost,
        deviceNowMs: Long = 1000L,
        offsetMs: Long = 20L,
        toleranceMs: Long = 100L,
        nowMs: Long = 1000L,
    ) {
        h.dispatch(ClockEvent.Align(deviceNowMs, offsetMs, toleranceMs, nowMs))
    }

    @Test
    fun `initial state empty with zero corrected`() {
        val h = host()
        assertFalse(h.state.aligned)
        assertEquals(0L, h.state.correctedMs)
        assertEquals(ClockStage.Empty, h.stage)
    }

    @Test
    fun `within tolerance aligns ready`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = 20L, toleranceMs = 100L)
        assertEquals(980L, h.state.correctedMs)
        assertEquals(20L, h.state.bandMs)
        assertTrue(h.state.aligned)
        assertEquals(ClockMark.ALIGNED, h.lastMark)
        assertEquals(ClockStage.Ready, h.stage)
        assertEquals(1, h.stats.alignedCount)
    }

    @Test
    fun `negative offset uses absolute band`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = -20L, toleranceMs = 100L)
        assertEquals(1020L, h.state.correctedMs)
        assertEquals(1000L, h.state.lowerBoundMs)
        assertEquals(1040L, h.state.upperBoundMs)
    }

    @Test
    fun `over threshold drifts degraded but keeps interval`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = 150L, toleranceMs = 100L)
        assertFalse(h.state.aligned)
        assertEquals(850L, h.state.correctedMs)
        assertEquals(700L, h.state.lowerBoundMs)
        assertEquals(1000L, h.state.upperBoundMs)
        assertEquals(ClockMark.DRIFTED, h.lastMark)
        assertEquals(ClockStage.Degraded, h.stage)
        assertEquals(1, h.stats.driftedCount)
    }

    @Test
    fun `offset equal tolerance stays ready`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = 100L, toleranceMs = 100L)
        assertTrue(h.state.aligned)
        assertEquals(ClockStage.Ready, h.stage)
    }

    @Test
    fun `zero offset aligns with zero band`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = 0L, toleranceMs = 100L)
        assertEquals(1000L, h.state.correctedMs)
        assertEquals(1000L, h.state.upperBoundMs)
    }

    @Test
    fun `corrected time subtracts offset`() {
        val h = host()
        align(h, deviceNowMs = 2000L, offsetMs = 130L, toleranceMs = 200L)
        assertEquals(1870L, h.state.correctedMs)
        assertEquals(130L, h.state.offsetMs)
    }

    @Test
    fun `negative nowMs fails`() {
        val h = host()
        align(h, nowMs = -1L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ClockMark.INVALID, h.lastMark)
        assertEquals(ClockStage.Failed, h.stage)
    }

    @Test
    fun `negative device time fails`() {
        val h = host()
        align(h, deviceNowMs = -1L)
        assertEquals(ClockStage.Failed, h.stage)
        assertEquals("clock-input-not-positive", h.reason)
    }

    @Test
    fun `negative tolerance fails`() {
        val h = host()
        align(h, toleranceMs = -1L)
        assertEquals(1, h.stats.invalidCount)
        assertEquals(ClockStage.Failed, h.stage)
    }

    @Test
    fun `reset restores defaults and empty stage`() {
        val h = host()
        align(h, offsetMs = 150L, toleranceMs = 100L)
        h.dispatch(ClockEvent.Reset)
        assertFalse(h.state.aligned)
        assertEquals(0L, h.state.correctedMs)
        assertEquals(ClockStage.Empty, h.stage)
    }

    // 主路径：设备时刻与 nowMs 均为 0 等号非负下限，合法不判非法，修正时刻落 0。
    @Test
    fun `zero device time and now accepted lower bound`() {
        val h = host()
        align(h, deviceNowMs = 0L, offsetMs = 0L, toleranceMs = 100L, nowMs = 0L)
        assertTrue(h.state.aligned)
        assertEquals(0L, h.state.correctedMs)
        assertEquals(ClockStage.Ready, h.stage)
    }

    // 边界：容忍上限 0 等号配零偏移，band 不超阈值，仍落 Ready。
    @Test
    fun `zero tolerance equal with zero offset ready`() {
        val h = host()
        align(h, deviceNowMs = 1000L, offsetMs = 0L, toleranceMs = 0L, nowMs = 1000L)
        assertTrue(h.state.aligned)
        assertEquals(0L, h.state.bandMs)
        assertEquals(ClockStage.Ready, h.stage)
    }
}
