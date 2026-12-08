package io.legado.app.core.host.shelfapron

import io.legado.app.core.host.shelfapron.ShelfapronEvent
import io.legado.app.core.host.shelfapron.ShelfapronHost
import io.legado.app.core.host.shelfapron.ShelfapronMark
import io.legado.app.core.host.shelfapron.ShelfapronStage
import io.legado.app.core.host.shelfapron.ShelfapronStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架裙板状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfapronHostTest {

    @Test
    fun `fresh host starts empty with zero dust guard and no toe stub`() {
        val h = ShelfapronHost()
        assertEquals(ShelfapronStage.Empty, h.stage)
        assertEquals(0f, h.state.dustGuard, 1e-4f)
        assertFalse(h.state.toeStub)
    }

    @Test
    fun `set height seeds condition and leaves host non empty without stub`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        assertTrue(h.stage != ShelfapronStage.Empty)
        assertEquals(120f, h.state.spec.apronHeightMm, 1e-4f)
        assertFalse(h.state.toeStub)
    }

    @Test
    fun `full height and full clearance reach full guard without stub`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(200f))
        h.dispatch(ShelfapronEvent.SetClearance(100f))
        // 200/200×0.7 + 100/100×0.3 = 0.7 + 0.3 = 1.0，不判碍脚。
        assertEquals(1f, h.state.dustGuard, 1e-4f)
        assertFalse(h.state.toeStub)
        assertEquals(ShelfapronStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `low height and zero clearance yield zero guard and stub`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(0f))
        h.dispatch(ShelfapronEvent.SetClearance(0f))
        // 0×0.7 + 0×0.3 = 0.0，离地隙 0 < 20 判碍脚。
        assertEquals(0f, h.state.dustGuard, 1e-4f)
        assertTrue(h.state.toeStub)
        assertEquals(1, h.stats.toeStubCount)
        assertEquals(ShelfapronMark.TOE_STUB, h.lastMark)
        assertEquals(ShelfapronStage.Degraded, h.stage)
    }

    @Test
    fun `clearance exactly twenty does not stub`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(200f))
        h.dispatch(ShelfapronEvent.SetClearance(20f))
        // 0.7 + 20/100×0.3 = 0.76，严格小于 20 才碍脚，闸门等号不成立。
        assertEquals(0.76f, h.state.dustGuard, 1e-4f)
        assertFalse(h.state.toeStub)
    }

    @Test
    fun `clearance just below twenty stubs`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(200f))
        h.dispatch(ShelfapronEvent.SetClearance(19f))
        // 0.7 + 19/100×0.3 = 0.757，低于 20mm 判碍脚。
        assertEquals(0.757f, h.state.dustGuard, 1e-3f)
        assertTrue(h.state.toeStub)
        assertEquals(1, h.stats.toeStubCount)
    }

    @Test
    fun `height below zero clamps to zero and counts clamped`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(-5f))
        assertEquals(0f, h.state.spec.apronHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfapronMark.CLAMPED, h.lastMark)
        assertEquals(ShelfapronStage.Degraded, h.stage)
    }

    @Test
    fun `height above two hundred clamps to two hundred`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(260f))
        assertEquals(200f, h.state.spec.apronHeightMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `clearance below zero clamps to zero`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(-4f))
        assertEquals(0f, h.state.spec.floorClearanceMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfapronMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `clearance above one hundred clamps to one hundred`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(130f))
        assertEquals(100f, h.state.spec.floorClearanceMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same height and clearance is idempotent`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(60f))
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(60f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfapronMark.IDEMPOTENT, h.lastMark)
        // 120/200×0.7 + 60/100×0.3 = 0.42 + 0.18 = 0.6。
        assertEquals(0.6f, h.state.dustGuard, 1e-3f)
    }

    @Test
    fun `clearance before height is rejected and stays empty`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetClearance(60f))
        assertEquals(ShelfapronStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfapronMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite clearance enters failed and later events are rejected`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(Float.NaN))
        assertEquals(ShelfapronStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfapronEvent.SetHeight(150f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfapronMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite height enters failed`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(Float.POSITIVE_INFINITY))
        assertEquals(ShelfapronStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(200f))
        h.dispatch(ShelfapronEvent.SetClearance(100f))
        h.dispatch(ShelfapronEvent.Reset)
        assertEquals(ShelfapronStage.Empty, h.stage)
        assertEquals(0f, h.state.dustGuard, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(-5f))
        h.dispatch(ShelfapronEvent.SetHeight(200f))
        assertEquals(ShelfapronStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(-5f))
        h.dispatch(ShelfapronEvent.SetClearance(60f))
        h.dispatch(ShelfapronEvent.SetClearance(60f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfapronStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：裙板高等于下限 0 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `height equal lower bound clamps neither`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(0f))
        assertEquals(0f, h.state.spec.apronHeightMm, 1e-4f)
        assertEquals(ShelfapronMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：离地隙等于上限 100mm 不钳制，不计 clamped。
    @Test
    fun `clearance equal upper bound clamps neither`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(100f))
        assertEquals(100f, h.state.spec.floorClearanceMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `remaining stub on height event does not increment count again`() {
        val h = ShelfapronHost()
        h.dispatch(ShelfapronEvent.SetHeight(120f))
        h.dispatch(ShelfapronEvent.SetClearance(10f))
        assertEquals(1, h.stats.toeStubCount)
        h.dispatch(ShelfapronEvent.SetHeight(150f))
        assertEquals(1, h.stats.toeStubCount)
        assertTrue(h.state.toeStub)
    }
}
