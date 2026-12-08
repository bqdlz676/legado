package io.legado.app.core.host.shelfchamfer

import io.legado.app.core.host.shelfchamfer.ShelfchamferEvent
import io.legado.app.core.host.shelfchamfer.ShelfchamferHost
import io.legado.app.core.host.shelfchamfer.ShelfchamferMark
import io.legado.app.core.host.shelfchamfer.ShelfchamferStage
import io.legado.app.core.host.shelfchamfer.ShelfchamferStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架倒角状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfchamferHostTest {

    @Test
    fun `fresh host starts empty with zero grip and no burr`() {
        val h = ShelfchamferHost()
        assertEquals(ShelfchamferStage.Empty, h.stage)
        assertEquals(0f, h.state.grip, 1e-4f)
        assertFalse(h.state.burred)
    }

    @Test
    fun `set chamfer seeds condition and leaves host non empty`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        assertTrue(h.stage != ShelfchamferStage.Empty)
        assertEquals(12f, h.state.spec.chamferMm, 1e-4f)
    }

    @Test
    fun `full chamfer and full edges reach full grip without burr`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(15f))
        h.dispatch(ShelfchamferEvent.SetEdges(24))
        // 15/15×0.7 + 24/24×0.3 = 0.7 + 0.3 = 1.0，不判割手。
        assertEquals(1f, h.state.grip, 1e-4f)
        assertFalse(h.state.burred)
        assertEquals(ShelfchamferStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `zero chamfer and minimum edges yield low grip and burr`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(0f))
        h.dispatch(ShelfchamferEvent.SetEdges(4))
        // 0×0.7 + 4/24×0.3 = 0.05，倒角 0 < 1 判割手。
        assertEquals(0.05f, h.state.grip, 1e-4f)
        assertTrue(h.state.burred)
        assertEquals(1, h.stats.burredCount)
        // lastMark 记最近一条事件：后到合规 edges 事件覆盖倒角的 BURRED，burred 状态由 state 回读保留。
        assertEquals(ShelfchamferMark.PLAIN, h.lastMark)
        assertEquals(ShelfchamferStage.Degraded, h.stage)
    }

    @Test
    fun `chamfer exactly one does not burr`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(1f))
        h.dispatch(ShelfchamferEvent.SetEdges(24))
        // 1/15×0.7 + 24/24×0.3 ≈ 0.3467，严格小于 1 才割手，闸门等号不成立。
        assertEquals(0.3467f, h.state.grip, 1e-3f)
        assertFalse(h.state.burred)
    }

    @Test
    fun `chamfer just below one burrs`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(0.9f))
        h.dispatch(ShelfchamferEvent.SetEdges(24))
        // 0.9/15×0.7 + 0.3 = 0.342，低于 1mm 判割手。
        assertEquals(0.342f, h.state.grip, 1e-3f)
        assertTrue(h.state.burred)
        assertEquals(1, h.stats.burredCount)
    }

    @Test
    fun `chamfer below zero clamps to zero and counts clamped`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(-5f))
        assertEquals(0f, h.state.spec.chamferMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfchamferMark.CLAMPED, h.lastMark)
        assertEquals(ShelfchamferStage.Degraded, h.stage)
    }

    @Test
    fun `chamfer above fifteen clamps to fifteen`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(20f))
        assertEquals(15f, h.state.spec.chamferMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `edges below four clamp to four`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetEdges(2))
        assertEquals(4, h.state.spec.edgeCount)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfchamferMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `edges above twenty-four clamp to twenty-four`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetEdges(30))
        assertEquals(24, h.state.spec.edgeCount)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same chamfer and edges is idempotent`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetEdges(12))
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetEdges(12))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfchamferMark.IDEMPOTENT, h.lastMark)
        // 12/15×0.7 + 12/24×0.3 = 0.56 + 0.15 = 0.71。
        assertEquals(0.71f, h.state.grip, 1e-3f)
    }

    @Test
    fun `edges before chamfer are rejected and stay empty`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetEdges(12))
        assertEquals(ShelfchamferStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfchamferMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite chamfer enters failed and later events are rejected`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetChamfer(Float.NaN))
        assertEquals(ShelfchamferStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfchamferEvent.SetChamfer(15f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfchamferMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite chamfer enters failed`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(Float.POSITIVE_INFINITY))
        assertEquals(ShelfchamferStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(15f))
        h.dispatch(ShelfchamferEvent.SetEdges(24))
        h.dispatch(ShelfchamferEvent.Reset)
        assertEquals(ShelfchamferStage.Empty, h.stage)
        assertEquals(0f, h.state.grip, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(-5f))
        h.dispatch(ShelfchamferEvent.SetChamfer(15f))
        assertEquals(ShelfchamferStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(-5f))
        h.dispatch(ShelfchamferEvent.SetEdges(12))
        h.dispatch(ShelfchamferEvent.SetEdges(12))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfchamferStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：棱边数等于下限 4 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `edges equal lower bound clamps neither`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(12f))
        h.dispatch(ShelfchamferEvent.SetEdges(4))
        assertEquals(4, h.state.spec.edgeCount)
        assertEquals(ShelfchamferMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：倒角尺寸等于上限 15mm 不钳制，不计 clamped。
    @Test
    fun `chamfer equal upper bound clamps neither`() {
        val h = ShelfchamferHost()
        h.dispatch(ShelfchamferEvent.SetChamfer(15f))
        assertEquals(15f, h.state.spec.chamferMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
