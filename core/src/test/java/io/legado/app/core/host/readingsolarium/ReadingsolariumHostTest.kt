package io.legado.app.core.host.readingsolarium

import io.legado.app.core.host.readingsolarium.ReadingsolariumEvent
import io.legado.app.core.host.readingsolarium.ReadingsolariumHost
import io.legado.app.core.host.readingsolarium.ReadingsolariumMark
import io.legado.app.core.host.readingsolarium.ReadingsolariumStage
import io.legado.app.core.host.readingsolarium.ReadingsolariumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 晒台状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingsolariumHostTest {

    @Test
    fun `fresh host starts empty with zero glare and not harsh`() {
        val h = ReadingsolariumHost()
        assertEquals(ReadingsolariumStage.Empty, h.stage)
        assertEquals(0f, h.state.glare, 1e-6f)
        assertFalse(h.state.harsh)
    }

    @Test
    fun `full terrace and no awnings compute full glare and harsh`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(6000))
        h.dispatch(ReadingsolariumEvent.SetAwnings(0))
        assertEquals(1f, h.state.glare, 1e-6f)
        assertTrue(h.state.harsh)
        // applyDerived 每条事件重判刺眼即计一次：terrace 事件以遮篷初值 0 先计一次，
        // awnings 落定后再计一次，故 harshCount=2。
        assertEquals(2, h.stats.harshCount)
        assertEquals(ReadingsolariumStage.Degraded, h.stage)
        assertEquals(ReadingsolariumMark.HARSH, h.lastMark)
    }

    @Test
    fun `min terrace and full awnings compute low glare and not harsh`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(1200))
        h.dispatch(ReadingsolariumEvent.SetAwnings(8))
        assertEquals(0.12f, h.state.glare, 1e-3f)
        assertFalse(h.state.harsh)
    }

    @Test
    fun `mid values compute point fifty six glare`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(4))
        assertEquals(0.56f, h.state.glare, 1e-6f)
    }

    @Test
    fun `terrace below twelve hundred and above six thousand both clamp`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(600))
        assertEquals(1200, h.state.spec.terraceMm)
        h.dispatch(ReadingsolariumEvent.SetTerrace(7000))
        assertEquals(6000, h.state.spec.terraceMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingsolariumStage.Degraded, h.stage)
    }

    @Test
    fun `awnings below zero and above eight both clamp`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(-1))
        assertEquals(0, h.state.spec.awnings)
        h.dispatch(ReadingsolariumEvent.SetAwnings(12))
        assertEquals(8, h.state.spec.awnings)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `repeated same terrace is idempotent and state unchanged`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        val before = h.state.glare
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ReadingsolariumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.glare, 1e-6f)
        assertEquals(3600, h.state.spec.terraceMm)
    }

    @Test
    fun `repeated same awnings is idempotent`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(4))
        h.dispatch(ReadingsolariumEvent.SetAwnings(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(4, h.state.spec.awnings)
    }

    @Test
    fun `awnings before terrace is rejected and stays empty`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetAwnings(3))
        assertEquals(ReadingsolariumStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingsolariumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(12))
        h.dispatch(ReadingsolariumEvent.Reset)
        assertEquals(ReadingsolariumStage.Empty, h.stage)
        assertEquals(0, h.state.spec.terraceMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(600))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingsolariumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `mid ready host stays ready without degradation`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(4))
        assertEquals(ReadingsolariumStage.Ready, h.stage)
        assertFalse(h.state.harsh)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(0, h.stats.harshCount)
    }

    // 主路径：设台宽 + 设遮篷两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        h.dispatch(ReadingsolariumEvent.SetAwnings(4))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设中位台宽 3600、遮篷未设取 0，光感 = 3600/6000×0.6 + (8−0)/8×0.4 = 0.36 + 0.4 = 0.76；未越 0.8 不判刺眼。
    @Test
    fun `terrace only blends zero awning part`() {
        val h = ReadingsolariumHost()
        h.dispatch(ReadingsolariumEvent.SetTerrace(3600))
        assertEquals(0.76f, h.state.glare, 1e-4f)
        assertFalse(h.state.harsh)
    }
}
