package io.legado.app.core.host.inksmoke

import io.legado.app.core.host.inksmoke.InksmokeEvent
import io.legado.app.core.host.inksmoke.InksmokeHost
import io.legado.app.core.host.inksmoke.InksmokeMark
import io.legado.app.core.host.inksmoke.InksmokeStage
import io.legado.app.core.host.inksmoke.InksmokeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨烟状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InksmokeHostTest {

    @Test
    fun `fresh host is empty with zero curling`() {
        val h = InksmokeHost()
        assertEquals(InksmokeStage.Empty, h.stage)
        assertEquals(0f, h.state.curling, 1e-6f)
        assertFalse(h.state.turbid)
    }

    @Test
    fun `set wisps lands ready with stored count`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        assertEquals(InksmokeStage.Ready, h.stage)
        assertEquals(6, h.state.spec.wispCount)
    }

    @Test
    fun `dispersion before wisps is rejected`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetDispersion(0.4f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksmokeMark.REJECTED, h.lastMark)
        assertEquals(InksmokeStage.Empty, h.stage)
    }

    @Test
    fun `wisps below lower bound clamps to one`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(0))
        assertEquals(1, h.state.spec.wispCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksmokeMark.CLAMPED, h.lastMark)
        assertEquals(InksmokeStage.Degraded, h.stage)
    }

    @Test
    fun `wisps above upper bound clamps to twelve`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(20))
        assertEquals(12, h.state.spec.wispCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dispersion below lower bound clamps to zero`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(-0.3f))
        assertEquals(0f, h.state.spec.inkDispersion, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InksmokeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `dispersion above upper bound clamps to one`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(1.5f))
        assertEquals(1f, h.state.spec.inkDispersion, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `dispersion above zero point nine flags turbid`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        h.dispatch(InksmokeEvent.SetDispersion(0.95f))
        assertTrue(h.state.turbid)
        assertEquals(1, h.stats.turbidCount)
        assertEquals(InksmokeMark.TURBID, h.lastMark)
        assertEquals(InksmokeStage.Degraded, h.stage)
    }

    @Test
    fun `dispersion at zero point nine is not turbid`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        h.dispatch(InksmokeEvent.SetDispersion(0.9f))
        assertFalse(h.state.turbid)
        assertEquals(0, h.stats.turbidCount)
        assertEquals(InksmokeStage.Ready, h.stage)
    }

    @Test
    fun `curling formula matches manual value`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        h.dispatch(InksmokeEvent.SetDispersion(0.4f))
        assertEquals(0.45f, h.state.curling, 1e-6f)
    }

    @Test
    fun `curling caps at one`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(12))
        h.dispatch(InksmokeEvent.SetDispersion(1f))
        assertEquals(1f, h.state.curling, 1e-6f)
    }

    @Test
    fun `same wisps and dispersion repeated is idempotent`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        h.dispatch(InksmokeEvent.SetDispersion(0.4f))
        h.dispatch(InksmokeEvent.SetWisps(6))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InksmokeMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `non finite dispersion fails to failed`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(Float.NaN))
        assertEquals(InksmokeStage.Failed, h.stage)
        assertEquals(InksmokeMark.INVALID, h.lastMark)
        assertEquals(0, h.stats.rejectedCount)
    }

    @Test
    fun `after failed later events are rejected`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(Float.NaN))
        h.dispatch(InksmokeEvent.SetDispersion(0.2f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InksmokeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset clears state but keeps accumulated stats`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(5))
        h.dispatch(InksmokeEvent.SetDispersion(0.3f))
        h.dispatch(InksmokeEvent.Reset)
        assertEquals(InksmokeStage.Empty, h.stage)
        assertEquals(0, h.state.spec.wispCount)
        assertTrue(h.stats.eventTotal > 0)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["successCount"])
        val emptySnap = InksmokeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names dispersion field`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(Float.NaN))
        val reason = requireNotNull(h.reason) { "failed reason names dispersion field 用例应产出 reason" }
        assertTrue(reason.contains("墨散度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(4))
        h.dispatch(InksmokeEvent.SetDispersion(Float.POSITIVE_INFINITY))
        h.dispatch(InksmokeEvent.Reset)
        assertEquals(InksmokeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InksmokeMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second wisps dispatch does not double count turbid`() {
        val h = InksmokeHost()
        h.dispatch(InksmokeEvent.SetWisps(6))
        h.dispatch(InksmokeEvent.SetDispersion(0.95f))
        assertEquals(1, h.stats.turbidCount)
        h.dispatch(InksmokeEvent.SetWisps(8))
        assertEquals(1, h.stats.turbidCount)
    }
}
