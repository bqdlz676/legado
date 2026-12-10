package io.legado.app.core.host.shelfcatena

import io.legado.app.core.host.shelfcatena.CatenaEvent
import io.legado.app.core.host.shelfcatena.CatenaMark
import io.legado.app.core.host.shelfcatena.CatenaStage
import io.legado.app.core.host.shelfcatena.ShelfcatenaHost
import io.legado.app.core.host.shelfcatena.ShelfcatenaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 链索状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcatenaHostTest {

    @Test
    fun `fresh host starts empty with zero continuity and not brittle`() {
        val h = ShelfcatenaHost()
        assertEquals(CatenaStage.Empty, h.stage)
        assertEquals(0f, h.state.continuity, 1e-6f)
        assertFalse(h.state.brittle)
    }

    @Test
    fun `set links lands ready with configured links`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        assertEquals(CatenaStage.Ready, h.stage)
        assertEquals(10, h.state.spec.links)
    }

    @Test
    fun `full links and full link compute full continuity`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(20))
        h.dispatch(CatenaEvent.SetLink(90))
        assertEquals(1f, h.state.continuity, 1e-6f)
        assertEquals(CatenaStage.Ready, h.stage)
    }

    @Test
    fun `min links and min link compute low continuity`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(2))
        h.dispatch(CatenaEvent.SetLink(10))
        assertEquals(0.105f, h.state.continuity, 1e-3f)
    }

    @Test
    fun `mid values compute half continuity`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(50))
        assertEquals(0.525f, h.state.continuity, 1e-3f)
    }

    @Test
    fun `links below two and above twenty both clamp`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(-1))
        assertEquals(2, h.state.spec.links)
        h.dispatch(CatenaEvent.SetLinks(25))
        assertEquals(20, h.state.spec.links)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(CatenaStage.Degraded, h.stage)
    }

    @Test
    fun `link below ten and above ninety both clamp`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(5))
        assertEquals(10, h.state.spec.linkMm)
        h.dispatch(CatenaEvent.SetLink(99))
        assertEquals(90, h.state.spec.linkMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `short link marks brittle and counts`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(20))
        assertTrue(h.state.brittle)
        assertEquals(1, h.stats.brittleCount)
        assertEquals(CatenaStage.Degraded, h.stage)
        assertEquals(CatenaMark.BRITTLE, h.lastMark)
    }

    @Test
    fun `link at twenty five stays not brittle`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(25))
        assertFalse(h.state.brittle)
        assertEquals(0, h.stats.brittleCount)
    }

    @Test
    fun `repeated same links is idempotent and state unchanged`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        val before = h.state.continuity
        h.dispatch(CatenaEvent.SetLinks(10))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(CatenaMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.continuity, 1e-6f)
        assertEquals(10, h.state.spec.links)
    }

    @Test
    fun `repeated same link is idempotent`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(50))
        h.dispatch(CatenaEvent.SetLink(50))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(50, h.state.spec.linkMm)
    }

    @Test
    fun `link before links is rejected`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLink(50))
        assertEquals(CatenaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(CatenaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(-1))
        h.dispatch(CatenaEvent.SetLink(99))
        h.dispatch(CatenaEvent.Reset)
        assertEquals(CatenaStage.Empty, h.stage)
        assertEquals(0, h.state.spec.links)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(-1))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfcatenaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：链节数等于下限 2 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `links equal lower bound clamps neither`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(2))
        assertEquals(2, h.state.spec.links)
        assertEquals(CatenaMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：节长等于上限 90mm 不钳制，不计 clamped。
    @Test
    fun `link equal upper bound clamps neither`() {
        val h = ShelfcatenaHost()
        h.dispatch(CatenaEvent.SetLinks(10))
        h.dispatch(CatenaEvent.SetLink(90))
        assertEquals(90, h.state.spec.linkMm)
        assertEquals(0, h.stats.clampedCount)
    }
}
