package io.legado.app.core.host.inkvandyke

import io.legado.app.core.host.inkvandyke.InkvandykeEvent
import io.legado.app.core.host.inkvandyke.InkvandykeHost
import io.legado.app.core.host.inkvandyke.InkvandykeMark
import io.legado.app.core.host.inkvandyke.InkvandykeStage
import io.legado.app.core.host.inkvandyke.InkvandykeStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凡戴克棕墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkvandykeHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no green`() {
        val h = InkvandykeHost()
        assertEquals(InkvandykeStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.greened)
    }

    @Test
    fun `set peat seeds condition and leaves host non empty`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        assertTrue(h.stage != InkvandykeStage.Empty)
        assertEquals(36, h.state.spec.peatHours)
    }

    @Test
    fun `full peat and mild iron land ready without green`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(72))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.1f))
        // 72/72×0.5 + 0.1/0.5×0.5 = 0.5 + 0.1 = 0.6，铁盐 0.1 不判泛绿。
        assertEquals(0.6f, h.state.depth, 1e-4f)
        assertFalse(h.state.greened)
        assertEquals(InkvandykeStage.Ready, h.stage)
    }

    @Test
    fun `depth blends peat and iron parts`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.25f))
        // 36/72×0.5 + 0.25/0.5×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `peat below zero clamps to zero and counts clamped`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(-5))
        assertEquals(0, h.state.spec.peatHours)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkvandykeMark.CLAMPED, h.lastMark)
        assertEquals(InkvandykeStage.Degraded, h.stage)
    }

    @Test
    fun `peat above seventy two clamps to seventy two`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(90))
        assertEquals(72, h.state.spec.peatHours)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `iron below zero clamps to zero`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(-0.1f))
        assertEquals(0f, h.state.spec.ironSaltRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkvandykeMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `iron above half clamps to half`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.6f))
        assertEquals(0.5f, h.state.spec.ironSaltRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `iron over three tenth is flagged greened`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.31f))
        assertTrue(h.state.greened)
        assertEquals(1, h.stats.greenedCount)
        assertEquals(InkvandykeMark.GREENED, h.lastMark)
        assertEquals(InkvandykeStage.Degraded, h.stage)
    }

    @Test
    fun `iron exactly three tenth does not green`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.3f))
        assertFalse(h.state.greened)
        assertEquals(0, h.stats.greenedCount)
    }

    @Test
    fun `iron three tenth one just over greens`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.31f))
        assertTrue(h.state.greened)
        assertEquals(1, h.stats.greenedCount)
    }

    @Test
    fun `repeating same peat and iron is idempotent`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.25f))
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.25f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkvandykeMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `iron before peat is rejected and stays empty`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetIronSalt(0.25f))
        assertEquals(InkvandykeStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvandykeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite iron enters failed and later events are rejected`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(Float.NaN))
        assertEquals(InkvandykeStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkvandykeEvent.SetPeat(36))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkvandykeMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite iron enters failed`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(Float.POSITIVE_INFINITY))
        assertEquals(InkvandykeStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.25f))
        h.dispatch(InkvandykeEvent.Reset)
        assertEquals(InkvandykeStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(90))
        h.dispatch(InkvandykeEvent.SetPeat(36))
        assertEquals(InkvandykeStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(90))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.31f))
        h.dispatch(InkvandykeEvent.SetIronSalt(0.31f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["greenedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkvandykeStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names iron salt field`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(Float.NaN))
        assertTrue(h.reason!!.contains("铁盐比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkvandykeHost()
        h.dispatch(InkvandykeEvent.SetPeat(36))
        h.dispatch(InkvandykeEvent.SetIronSalt(Float.POSITIVE_INFINITY))
        h.dispatch(InkvandykeEvent.Reset)
        assertEquals(InkvandykeStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkvandykeMark.PLAIN, h.lastMark)
    }
}
