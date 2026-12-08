package io.legado.app.core.host.readinggazophylacium2

import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Event
import io.legado.app.core.host.readinggazophylacium2.ReadingGazophylacium2Host
import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Mark
import io.legado.app.core.host.readinggazophylacium2.Readinggazophylacium2Stage
import io.legado.app.core.host.readinggazophylacium2.ReadingGazophylacium2Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 宝库状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingGazophylacium2HostTest {

    @Test
    fun `fresh host starts empty with zero hoard and not sealed`() {
        val h = ReadingGazophylacium2Host()
        assertEquals(Readinggazophylacium2Stage.Empty, h.stage)
        assertEquals(0f, h.state.hoard, 1e-6f)
        assertFalse(h.state.sealed)
    }

    @Test
    fun `full chests and full aisle computes full hoard`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(9))
        h.dispatch(Readinggazophylacium2Event.SetAisle(2000))
        assertEquals(1f, h.state.hoard, 1e-6f)
        assertEquals(Readinggazophylacium2Stage.Ready, h.stage)
    }

    @Test
    fun `min chests and min aisle computes low hoard`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(1))
        h.dispatch(Readinggazophylacium2Event.SetAisle(700))
        assertEquals(0.2306f, h.state.hoard, 1e-3f)
    }

    @Test
    fun `mid chests and mid aisle computes middle hoard`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(1350))
        assertEquals(0.6153f, h.state.hoard, 1e-3f)
    }

    @Test
    fun `aisle eight hundred is sealed and eight fifty is not`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(800))
        assertTrue(h.state.sealed)
        h.dispatch(Readinggazophylacium2Event.SetAisle(850))
        assertFalse(h.state.sealed)
    }

    @Test
    fun `chests below one and above nine both clamp`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(-3))
        assertEquals(1, h.state.spec.chests)
        h.dispatch(Readinggazophylacium2Event.SetChests(15))
        assertEquals(9, h.state.spec.chests)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Readinggazophylacium2Stage.Degraded, h.stage)
    }

    @Test
    fun `aisle below seven hundred and above two thousand both clamp`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(300))
        assertEquals(700, h.state.spec.aisleMm)
        h.dispatch(Readinggazophylacium2Event.SetAisle(2600))
        assertEquals(2000, h.state.spec.aisleMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `setting aisle before chests stays empty and rejected`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetAisle(1200))
        assertEquals(Readinggazophylacium2Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Readinggazophylacium2Mark.REJECTED, h.lastMark)
    }

    @Test
    fun `repeated identical chests is idempotent`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(1350))
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readinggazophylacium2Mark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical aisle is idempotent`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(1350))
        h.dispatch(Readinggazophylacium2Event.SetAisle(1350))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Readinggazophylacium2Mark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `low aisle marks sealed and counts`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(800))
        assertTrue(h.state.sealed)
        assertEquals(1, h.stats.sealedCount)
        assertEquals(Readinggazophylacium2Mark.SEALED, h.lastMark)
        assertEquals(Readinggazophylacium2Stage.Degraded, h.stage)
    }

    @Test
    fun `aisle eight forty nine is sealed and eight fifty stays open`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(849))
        assertTrue(h.state.sealed)
        h.dispatch(Readinggazophylacium2Event.SetAisle(850))
        assertFalse(h.state.sealed)
        assertEquals(1, h.stats.sealedCount)
    }

    @Test
    fun `clamped chests marks clamped and degrades`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(15))
        assertEquals(Readinggazophylacium2Mark.CLAMPED, h.lastMark)
        assertEquals(Readinggazophylacium2Stage.Degraded, h.stage)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(15))
        h.dispatch(Readinggazophylacium2Event.SetAisle(2600))
        h.dispatch(Readinggazophylacium2Event.Reset)
        assertEquals(Readinggazophylacium2Stage.Empty, h.stage)
        assertEquals(1, h.state.spec.chests)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(15))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ReadingGazophylacium2Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `sealed flag does not fire before aisle is set`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        assertFalse(h.state.sealed)
        assertEquals(0, h.stats.sealedCount)
    }

    // 主路径：设柜数 + 设过道宽两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(1350))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设柜数 9、过道宽未设取下限 700，珍藏感 = 9/9×0.5 + 700/2000×0.5 = 0.675，未封塞。
    @Test
    fun `chests only blends minimum aisle part`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(9))
        assertEquals(0.675f, h.state.hoard, 1e-6f)
        assertFalse(h.state.sealed)
    }

    // 封塞状态延续到柜数事件时，柜数事件只回读标记，不二次累计封塞计数。
    @Test
    fun `remaining sealed on chests event does not increment count again`() {
        val h = ReadingGazophylacium2Host()
        h.dispatch(Readinggazophylacium2Event.SetChests(5))
        h.dispatch(Readinggazophylacium2Event.SetAisle(800))
        assertTrue(h.state.sealed)
        assertEquals(1, h.stats.sealedCount)
        h.dispatch(Readinggazophylacium2Event.SetChests(6))
        assertTrue(h.state.sealed)
        assertEquals(1, h.stats.sealedCount)
    }
}
