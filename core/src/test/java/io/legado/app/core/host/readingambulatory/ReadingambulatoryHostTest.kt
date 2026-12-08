package io.legado.app.core.host.readingambulatory

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 回廊状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingambulatoryHostTest {

    @Test
    fun `fresh host starts empty with zero ease and no disoriented`() {
        val h = ReadingambulatoryHost()
        assertEquals(ReadingambulatoryStage.Empty, h.stage)
        assertEquals(0f, h.state.ease, 1e-4f)
        assertFalse(h.state.disoriented)
        assertEquals(4, h.state.spec.vaultBays)
        assertEquals(10, h.state.spec.pathMeters)
    }

    @Test
    fun `set bays seeds condition and lands ready`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        assertEquals(ReadingambulatoryStage.Ready, h.stage)
        assertEquals(32, h.state.spec.vaultBays)
    }

    @Test
    fun `standard bays and path compute ease without disoriented`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        // (64-32)/60×0.45 + 200/400×0.55 = 0.24 + 0.275 = 0.515，200 米不判迷向。
        assertEquals(0.515f, h.state.ease, 1e-3f)
        assertFalse(h.state.disoriented)
        assertEquals(ReadingambulatoryStage.Ready, h.stage)
    }

    @Test
    fun `bays below four clamps to four and above sixty four clamps to sixty four`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(2))
        assertEquals(4, h.state.spec.vaultBays)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingambulatoryEvent.SetBays(80))
        assertEquals(64, h.state.spec.vaultBays)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `path below ten clamps to ten and above four hundred clamps to four hundred`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(5))
        assertEquals(10, h.state.spec.pathMeters)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(ReadingambulatoryEvent.SetPath(500))
        assertEquals(400, h.state.spec.pathMeters)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `long path marks disoriented and degrades`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(360))
        assertTrue(h.state.disoriented)
        assertEquals(1, h.stats.disorientedCount)
        assertEquals(ReadingambulatoryMark.DISORIENTED, h.lastMark)
        assertEquals(ReadingambulatoryStage.Degraded, h.stage)
    }

    @Test
    fun `path exactly three twenty does not disoriented`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(320))
        // 严格大于 320 才判迷向，临界值 320 不判。
        assertFalse(h.state.disoriented)
    }

    @Test
    fun `path three twenty one disoriented`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(321))
        assertTrue(h.state.disoriented)
    }

    @Test
    fun `bays event reads back disoriented without double counting`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(360))
        h.dispatch(ReadingambulatoryEvent.SetBays(40))
        assertTrue(h.state.disoriented)
        assertEquals(1, h.stats.disorientedCount)
        assertEquals(ReadingambulatoryMark.PLAIN, h.lastMark)
    }

    @Test
    fun `ease reaches one at fewest bays and longest path`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(4))
        h.dispatch(ReadingambulatoryEvent.SetPath(400))
        assertEquals(1f, h.state.ease, 1e-4f)
        assertTrue(h.state.ease <= 1f)
    }

    @Test
    fun `ease stays near floor at most bays and shortest path`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(64))
        h.dispatch(ReadingambulatoryEvent.SetPath(10))
        // 0 + 10/400×0.55 = 0.01375，不低于 0、不高于 1。
        assertEquals(0.01375f, h.state.ease, 1e-4f)
        assertTrue(h.state.ease >= 0f)
    }

    @Test
    fun `repeating same bays and path is idempotent`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingambulatoryMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.515f, h.state.ease, 1e-3f)
    }

    @Test
    fun `set path before bays is rejected and stays empty`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        assertEquals(ReadingambulatoryStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingambulatoryMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        h.dispatch(ReadingambulatoryEvent.Reset)
        assertEquals(ReadingambulatoryStage.Empty, h.stage)
        assertEquals(0f, h.state.ease, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degradation stays sticky after later compliant input`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(-2))
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        assertEquals(ReadingambulatoryStage.Degraded, h.stage)
        assertEquals(32, h.state.spec.vaultBays)
    }

    @Test
    fun `clamped long path still reads disoriented`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        // 原始 500 夹回上限 400，400 > 320 仍判迷向；钳制与迷向两条判定独立。
        h.dispatch(ReadingambulatoryEvent.SetPath(500))
        assertEquals(400, h.state.spec.pathMeters)
        assertTrue(h.state.disoriented)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(-2))
        h.dispatch(ReadingambulatoryEvent.SetBays(-2))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ReadingambulatoryStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `disoriented clears when path shortened`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(360))
        assertTrue(h.state.disoriented)
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        assertFalse(h.state.disoriented)
        assertEquals(1, h.stats.disorientedCount)
        assertEquals(0.515f, h.state.ease, 1e-3f)
        assertEquals(ReadingambulatoryStage.Degraded, h.stage)
    }

    @Test
    fun `event total accumulates across events`() {
        val h = ReadingambulatoryHost()
        h.dispatch(ReadingambulatoryEvent.SetBays(32))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        h.dispatch(ReadingambulatoryEvent.SetPath(200))
        assertEquals(3, h.stats.eventTotal)
    }
}
