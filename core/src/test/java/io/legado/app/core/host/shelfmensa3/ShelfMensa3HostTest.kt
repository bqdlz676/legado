package io.legado.app.core.host.shelfmensa3

import io.legado.app.core.host.shelfmensa3.Mensa3Spec
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Event
import io.legado.app.core.host.shelfmensa3.ShelfMensa3Host
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Mark
import io.legado.app.core.host.shelfmensa3.Shelfmensa3Stage
import io.legado.app.core.host.shelfmensa3.ShelfMensa3Stats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 案桌状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 测试框架：org.junit 4（core 仅声明 junit:junit，未引入 kotlin-test）。
 */
class ShelfMensa3HostTest {

    @Test
    fun `fresh host starts empty with zero surface and not rickety`() {
        val h = ShelfMensa3Host()
        assertEquals(Shelfmensa3Stage.Empty, h.stage)
        assertEquals(0f, h.state.surface, 1e-6f)
        assertFalse(h.state.rickety)
    }

    @Test
    fun `set tables lands ready with configured tables`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        assertEquals(Shelfmensa3Stage.Ready, h.stage)
        assertEquals(4, h.state.spec.tables)
    }

    @Test
    fun `full eight tables and ninety six top computes full surface`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(8))
        h.dispatch(Shelfmensa3Event.SetTop(96))
        assertEquals(1f, h.state.surface, 1e-6f)
        assertEquals(Shelfmensa3Stage.Ready, h.stage)
    }

    @Test
    fun `low one table and eighteen top computes minimal surface`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(1))
        h.dispatch(Shelfmensa3Event.SetTop(18))
        // 判据③下界：1/8×0.45 + 18/96×0.55 ≈ 0.1594
        assertEquals(0.1594f, h.state.surface, 1e-3f)
    }

    @Test
    fun `mid four tables and fifty six top computes mid surface`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(56))
        // 判据③中值：4/8×0.45 + 56/96×0.55 ≈ 0.5458
        assertEquals(0.5458f, h.state.surface, 1e-3f)
    }

    @Test
    fun `tables below one and above eight both clamp`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(0))
        assertEquals(1, h.state.spec.tables)
        h.dispatch(Shelfmensa3Event.SetTables(9))
        assertEquals(8, h.state.spec.tables)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(Shelfmensa3Mark.CLAMPED, h.lastMark)
    }

    @Test
    fun `top below eighteen and above ninety six both clamp`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(10))
        assertEquals(18, h.state.spec.topMm)
        h.dispatch(Shelfmensa3Event.SetTop(120))
        assertEquals(96, h.state.spec.topMm)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `top below twenty eight marks rickety and counts`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(24))
        assertTrue(h.state.rickety)
        assertEquals(1, h.stats.ricketyCount)
        assertEquals(Shelfmensa3Stage.Degraded, h.stage)
        assertEquals(Shelfmensa3Mark.RICKETY, h.lastMark)
    }

    @Test
    fun `top at twenty eight stays not rickety`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(28))
        assertFalse(h.state.rickety)
        assertEquals(0, h.stats.ricketyCount)
    }

    @Test
    fun `top before tables is rejected and stays empty`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTop(56))
        assertEquals(Shelfmensa3Stage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(Shelfmensa3Mark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.topMm)
    }

    @Test
    fun `tables alone does not mark rickety`() {
        // 二阶守卫：首字段刚设、台面厚仍为默认值时，不得误判晃荡。
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        assertFalse(h.state.rickety)
        assertEquals(0, h.stats.ricketyCount)
    }

    @Test
    fun `repeated same tables is idempotent and state unchanged`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(56))
        val before = h.state.surface
        h.dispatch(Shelfmensa3Event.SetTables(4))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(Shelfmensa3Mark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.surface, 1e-6f)
        assertEquals(4, h.state.spec.tables)
    }

    @Test
    fun `repeated same top is idempotent`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(56))
        h.dispatch(Shelfmensa3Event.SetTop(56))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(56, h.state.spec.topMm)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(0))
        h.dispatch(Shelfmensa3Event.SetTop(120))
        h.dispatch(Shelfmensa3Event.Reset)
        assertEquals(Shelfmensa3Stage.Empty, h.stage)
        assertEquals(0, h.state.spec.tables)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(0))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfMensa3Stats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `clamped tables keeps degraded stage`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(9))
        assertEquals(Shelfmensa3Stage.Degraded, h.stage)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `in range pair lands ready and counts success`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(4))
        h.dispatch(Shelfmensa3Event.SetTop(56))
        assertEquals(Shelfmensa3Stage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
        assertEquals(Shelfmensa3Mark.PLAIN, h.lastMark)
    }

    @Test
    fun `spec snapshot matches dispatched pair`() {
        val h = ShelfMensa3Host()
        h.dispatch(Shelfmensa3Event.SetTables(6))
        h.dispatch(Shelfmensa3Event.SetTop(72))
        assertEquals(Mensa3Spec(tables = 6, topMm = 72), h.state.spec)
    }
}
