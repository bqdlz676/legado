package io.legado.app.core.host.shelfmutulus

import io.legado.app.core.host.shelfmutulus.MutulusEvent
import io.legado.app.core.host.shelfmutulus.MutulusMark
import io.legado.app.core.host.shelfmutulus.MutulusStage
import io.legado.app.core.host.shelfmutulus.ShelfmutulusHost
import io.legado.app.core.host.shelfmutulus.ShelfmutulusStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 托块状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfmutulusHostTest {

    @Test
    fun `fresh host starts empty with zero hold and not loose`() {
        val h = ShelfmutulusHost()
        assertEquals(MutulusStage.Empty, h.stage)
        assertEquals(0f, h.state.hold, 1e-6f)
        assertFalse(h.state.loose)
    }

    @Test
    fun `set block lands ready with configured block`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        assertEquals(MutulusStage.Ready, h.stage)
        assertEquals(120, h.state.spec.blockMm)
    }

    @Test
    fun `full block and four pegs computes full hold`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(240))
        h.dispatch(MutulusEvent.SetPegs(4))
        assertEquals(1f, h.state.hold, 1e-6f)
        assertEquals(MutulusStage.Ready, h.stage)
    }

    @Test
    fun `min block and one peg computes low hold`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(30))
        h.dispatch(MutulusEvent.SetPegs(1))
        assertEquals(0.1875f, h.state.hold, 1e-3f)
    }

    @Test
    fun `mid values compute half hold`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        h.dispatch(MutulusEvent.SetPegs(2))
        assertEquals(0.5f, h.state.hold, 1e-6f)
    }

    @Test
    fun `block below thirty and above two-forty both clamp`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(20))
        assertEquals(30, h.state.spec.blockMm)
        h.dispatch(MutulusEvent.SetBlock(300))
        assertEquals(240, h.state.spec.blockMm)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(MutulusStage.Degraded, h.stage)
    }

    @Test
    fun `pegs below one and above four both clamp`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        h.dispatch(MutulusEvent.SetPegs(0))
        assertEquals(1, h.state.spec.pegs)
        h.dispatch(MutulusEvent.SetPegs(5))
        assertEquals(4, h.state.spec.pegs)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `single peg marks loose and counts`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(240))
        h.dispatch(MutulusEvent.SetPegs(1))
        assertTrue(h.state.loose)
        assertEquals(1, h.stats.looseCount)
        assertEquals(MutulusStage.Degraded, h.stage)
        assertEquals(MutulusMark.LOOSE, h.lastMark)
    }

    @Test
    fun `two pegs stays not loose`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(240))
        h.dispatch(MutulusEvent.SetPegs(2))
        assertFalse(h.state.loose)
        assertEquals(0, h.stats.looseCount)
    }

    @Test
    fun `repeated same block is idempotent and state unchanged`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        val before = h.state.hold
        h.dispatch(MutulusEvent.SetBlock(120))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(MutulusMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.hold, 1e-6f)
        assertEquals(120, h.state.spec.blockMm)
    }

    @Test
    fun `repeated same pegs is idempotent`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        h.dispatch(MutulusEvent.SetPegs(3))
        h.dispatch(MutulusEvent.SetPegs(3))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(3, h.state.spec.pegs)
    }

    @Test
    fun `set pegs before block is rejected`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetPegs(3))
        assertEquals(MutulusStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MutulusMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.pegs)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(20))
        h.dispatch(MutulusEvent.SetPegs(5))
        h.dispatch(MutulusEvent.Reset)
        assertEquals(MutulusStage.Empty, h.stage)
        assertEquals(0, h.state.spec.blockMm)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(20))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfmutulusStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：块长等于下限 30mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `block equal lower bound clamps neither`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(30))
        assertEquals(30, h.state.spec.blockMm)
        assertEquals(MutulusMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：栓数等于上限 4 不钳制，不计 clamped。
    @Test
    fun `pegs equal upper bound clamps neither`() {
        val h = ShelfmutulusHost()
        h.dispatch(MutulusEvent.SetBlock(120))
        h.dispatch(MutulusEvent.SetPegs(4))
        assertEquals(4, h.state.spec.pegs)
        assertEquals(0, h.stats.clampedCount)
    }
}
