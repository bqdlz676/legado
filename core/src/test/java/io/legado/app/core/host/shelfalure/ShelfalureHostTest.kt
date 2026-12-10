package io.legado.app.core.host.shelfalure

import io.legado.app.core.host.shelfalure.AlureMark
import io.legado.app.core.host.shelfalure.AlureStage
import io.legado.app.core.host.shelfalure.ShelfalureEvent
import io.legado.app.core.host.shelfalure.ShelfalureHost
import io.legado.app.core.host.shelfalure.ShelfalureStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架廊道状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfalureHostTest {

    @Test
    fun `fresh host starts empty with zero flow and no congested`() {
        val h = ShelfalureHost()
        assertEquals(AlureStage.Empty, h.stage)
        assertEquals(0f, h.state.flow, 1e-4f)
        assertFalse(h.state.congested)
        assertEquals(60f, h.state.spec.aileWidthCm, 1e-4f)
        assertEquals(0f, h.state.spec.trafficDensity, 1e-4f)
    }

    @Test
    fun `set width seeds condition and lands ready`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        assertEquals(AlureStage.Ready, h.stage)
        assertEquals(120f, h.state.spec.aileWidthCm, 1e-4f)
        assertEquals(0.76f, h.state.flow, 1e-4f)
    }

    @Test
    fun `width out of range clamps to bounds`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(30f))
        assertEquals(60f, h.state.spec.aileWidthCm, 1e-4f)
        h.dispatch(ShelfalureEvent.SetWidth(300f))
        assertEquals(200f, h.state.spec.aileWidthCm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(AlureMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `density out of range clamps to bounds`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        h.dispatch(ShelfalureEvent.SetDensity(-0.5f))
        assertEquals(0f, h.state.spec.trafficDensity, 1e-4f)
        h.dispatch(ShelfalureEvent.SetDensity(1.5f))
        assertEquals(1f, h.state.spec.trafficDensity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow width with dense flow flags congested and counts it`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(60f))
        h.dispatch(ShelfalureEvent.SetDensity(1f))
        assertEquals(0.18f, h.state.flow, 1e-4f)
        assertTrue(h.state.congested)
        assertEquals(1, h.stats.congestedCount)
        assertEquals(AlureMark.CONGESTED, h.lastMark)
        assertEquals(AlureStage.Degraded, h.stage)
    }

    @Test
    fun `set density before width set is rejected and stays empty`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetDensity(0.5f))
        assertEquals(AlureStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(AlureMark.REJECTED, h.lastMark)
        assertEquals(0f, h.state.spec.trafficDensity, 1e-4f)
    }

    @Test
    fun `repeating same width and density is idempotent and keeps state`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        h.dispatch(ShelfalureEvent.SetDensity(0.5f))
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        h.dispatch(ShelfalureEvent.SetDensity(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(AlureMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.spec.trafficDensity, 1e-4f)
    }

    @Test
    fun `resubmitting a clamped value still counts clamped not idempotent`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(30f))
        h.dispatch(ShelfalureEvent.SetWidth(30f))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `flow at exactly thirty percent does not congest`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(100f))
        h.dispatch(ShelfalureEvent.SetDensity(1f))
        assertEquals(0.3f, h.state.flow, 1e-4f)
        assertFalse(h.state.congested)
        assertEquals(0, h.stats.congestedCount)
    }

    @Test
    fun `flow blends width and density terms`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(100f))
        h.dispatch(ShelfalureEvent.SetDensity(0.5f))
        assertEquals(0.5f, h.state.flow, 1e-4f)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(60f))
        h.dispatch(ShelfalureEvent.SetDensity(1f))
        h.dispatch(ShelfalureEvent.Reset)
        assertEquals(AlureStage.Empty, h.stage)
        assertFalse(h.state.congested)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite density enters failed and later events are rejected`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        h.dispatch(ShelfalureEvent.SetDensity(Float.NaN))
        assertEquals(AlureStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfalureEvent.SetWidth(100f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(AlureMark.REJECTED, h.lastMark)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(30f))
        h.dispatch(ShelfalureEvent.SetWidth(30f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ShelfalureStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：廊宽等于下限 60 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `width equal lower bound clamps neither`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(60f))
        assertEquals(60f, h.state.spec.aileWidthCm, 1e-4f)
        assertEquals(AlureMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：人流密度等于上限 1 不钳制，不计 clamped。
    @Test
    fun `density equal upper bound clamps neither`() {
        val h = ShelfalureHost()
        h.dispatch(ShelfalureEvent.SetWidth(120f))
        h.dispatch(ShelfalureEvent.SetDensity(1f))
        assertEquals(1f, h.state.spec.trafficDensity, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
