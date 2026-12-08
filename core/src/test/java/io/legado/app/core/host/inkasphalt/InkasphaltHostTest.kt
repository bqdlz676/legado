package io.legado.app.core.host.inkasphalt

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 地沥青状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkasphaltHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no bloom`() {
        val h = InkasphaltHost()
        assertEquals(InkasphaltStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.bloom)
        assertEquals(0f, h.state.spec.purity, 1e-4f)
        assertEquals(80, h.state.spec.grindMesh)
    }

    @Test
    fun `set purity seeds condition and lands ready`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        assertEquals(InkasphaltStage.Ready, h.stage)
        assertEquals(0.5f, h.state.spec.purity, 1e-4f)
    }

    @Test
    fun `standard purity and mesh compute depth without bloom`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        // 0.5×0.7 + 300/600×0.3 = 0.35 + 0.15 = 0.5，纯度 0.5 不判起霜。
        assertEquals(0.5f, h.state.depth, 1e-3f)
        assertFalse(h.state.bloom)
        assertEquals(InkasphaltStage.Ready, h.stage)
    }

    @Test
    fun `purity below zero clamps to zero and above one clamps to one`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(-0.2f))
        assertEquals(0f, h.state.spec.purity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkasphaltEvent.SetPurity(1.5f))
        assertEquals(1f, h.state.spec.purity, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `mesh below eighty clamps to eighty and above six hundred clamps to six hundred`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        h.dispatch(InkasphaltEvent.SetMesh(-1))
        assertEquals(80, h.state.spec.grindMesh)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(InkasphaltEvent.SetMesh(900))
        assertEquals(600, h.state.spec.grindMesh)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `purity above nine tenths marks bloom and degrades`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.95f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        assertTrue(h.state.bloom)
        assertEquals(1, h.stats.bloomCount)
        // 目数事件非钳制落 PLAIN（Host.kt:185/:191），不回写 BLOOM 标记
        assertEquals(InkasphaltMark.PLAIN, h.lastMark)
        assertEquals(InkasphaltStage.Degraded, h.stage)
    }

    @Test
    fun `purity exactly nine tenths does not bloom`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.9f))
        assertFalse(h.state.bloom)
    }

    @Test
    fun `mesh event reads back bloom without double counting`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.95f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        h.dispatch(InkasphaltEvent.SetMesh(320))
        assertTrue(h.state.bloom)
        assertEquals(1, h.stats.bloomCount)
        assertEquals(InkasphaltMark.PLAIN, h.lastMark)
    }

    @Test
    fun `depth reaches one at full purity and full mesh`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(1f))
        h.dispatch(InkasphaltEvent.SetMesh(600))
        assertEquals(1f, h.state.depth, 1e-4f)
        assertTrue(h.state.depth <= 1f)
    }

    @Test
    fun `depth stays within zero to one at bare extremes`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0f))
        h.dispatch(InkasphaltEvent.SetMesh(80))
        // 0 + 80/600×0.3 ≈ 0.04。
        assertEquals(0.04f, h.state.depth, 1e-3f)
        assertTrue(h.state.depth >= 0f)
        assertTrue(h.state.depth <= 1f)
    }

    @Test
    fun `repeating same purity and mesh is idempotent`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkasphaltMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-3f)
    }

    @Test
    fun `set mesh before purity is rejected and stays empty`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetMesh(300))
        assertEquals(InkasphaltStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkasphaltMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite nan purity enters failed and later events are rejected`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(Float.NaN))
        assertEquals(InkasphaltStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkasphaltEvent.SetMesh(300))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkasphaltMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite purity enters failed`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(Float.POSITIVE_INFINITY))
        assertEquals(InkasphaltStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        h.dispatch(InkasphaltEvent.Reset)
        assertEquals(InkasphaltStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(-0.2f))
        h.dispatch(InkasphaltEvent.SetPurity(0.5f))
        assertEquals(InkasphaltStage.Degraded, h.stage)
        assertEquals(0.5f, h.state.spec.purity, 1e-4f)
    }

    @Test
    fun `clamped high purity still reads bloom`() {
        val h = InkasphaltHost()
        // 原始 1.5 夹回上限 1，1 > 0.9 仍判起霜；钳制与起霜两条判定独立。
        h.dispatch(InkasphaltEvent.SetPurity(1.5f))
        assertEquals(1f, h.state.spec.purity, 1e-4f)
        assertTrue(h.state.bloom)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(-0.2f))
        h.dispatch(InkasphaltEvent.SetPurity(-0.2f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkasphaltStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InkasphaltEvent.Reset)
        assertEquals(InkasphaltStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkasphaltMark.PLAIN, h.lastMark)
    }

    @Test
    fun `purity point nine one blooms`() {
        val h = InkasphaltHost()
        h.dispatch(InkasphaltEvent.SetPurity(0.91f))
        h.dispatch(InkasphaltEvent.SetMesh(300))
        assertTrue(h.state.bloom)
        assertEquals(1, h.stats.bloomCount)
    }
}
