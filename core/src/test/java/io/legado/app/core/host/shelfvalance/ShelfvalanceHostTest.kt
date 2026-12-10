package io.legado.app.core.host.shelfvalance

import io.legado.app.core.host.shelfvalance.ShelfvalanceEvent
import io.legado.app.core.host.shelfvalance.ShelfvalanceHost
import io.legado.app.core.host.shelfvalance.ShelfvalanceMark
import io.legado.app.core.host.shelfvalance.ShelfvalanceStage
import io.legado.app.core.host.shelfvalance.ShelfvalanceStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 书架挡帘状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfvalanceHostTest {

    @Test
    fun `fresh host starts empty with zero shield and no dragging`() {
        val h = ShelfvalanceHost()
        assertEquals(ShelfvalanceStage.Empty, h.stage)
        assertEquals(0f, h.state.dustShield, 1e-4f)
        assertFalse(h.state.dragging)
    }

    @Test
    fun `set length seeds condition and leaves host non empty`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        assertTrue(h.stage != ShelfvalanceStage.Empty)
        assertEquals(200f, h.state.spec.curtainLengthMm, 1e-4f)
    }

    @Test
    fun `medium length and half weight compute point five shield without dragging`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        // 200/400×0.6 + 300/600×0.4 = 0.3 + 0.2 = 0.5，不判拖地。
        assertEquals(0.5f, h.state.dustShield, 1e-4f)
        assertFalse(h.state.dragging)
        assertEquals(ShelfvalanceStage.Ready, h.stage)
    }

    @Test
    fun `long heavy curtain yields dragging and degrades`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(380f))
        h.dispatch(ShelfvalanceEvent.SetWeight(500f))
        // 380 > 350 且 500 > 400，双条件成立判拖地。
        assertTrue(h.state.dragging)
        assertEquals(1, h.stats.draggingCount)
        assertEquals(ShelfvalanceMark.DRAGGING, h.lastMark)
        assertEquals(ShelfvalanceStage.Degraded, h.stage)
        assertEquals(0.9033f, h.state.dustShield, 1e-3f)
    }

    @Test
    fun `length event keeps dragging without double count`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(380f))
        h.dispatch(ShelfvalanceEvent.SetWeight(500f))
        assertTrue(h.state.dragging)
        h.dispatch(ShelfvalanceEvent.SetLength(370f))
        assertTrue(h.state.dragging)
        assertEquals(1, h.stats.draggingCount)
    }

    @Test
    fun `dragging clears then re-enters counts second time`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(380f))
        h.dispatch(ShelfvalanceEvent.SetWeight(500f))
        assertEquals(1, h.stats.draggingCount)
        h.dispatch(ShelfvalanceEvent.SetWeight(200f))
        assertFalse(h.state.dragging)
        h.dispatch(ShelfvalanceEvent.SetWeight(500f))
        assertTrue(h.state.dragging)
        assertEquals(2, h.stats.draggingCount)
    }

    @Test
    fun `length three fifty and weight four hundred do not drag`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(350f))
        h.dispatch(ShelfvalanceEvent.SetWeight(400f))
        // 严格大于才判拖地，闸门等号不成立。
        assertFalse(h.state.dragging)
        assertEquals(ShelfvalanceStage.Ready, h.stage)
    }

    @Test
    fun `length below fifty clamps to fifty and counts clamped`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(-10f))
        assertEquals(50f, h.state.spec.curtainLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvalanceMark.CLAMPED, h.lastMark)
        assertEquals(ShelfvalanceStage.Degraded, h.stage)
    }

    @Test
    fun `length above four hundred clamps to four hundred`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(500f))
        assertEquals(400f, h.state.spec.curtainLengthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `weight below twenty clamps to twenty`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(-5f))
        assertEquals(20f, h.state.spec.curtainWeightG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfvalanceMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `weight above six hundred clamps to six hundred`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(800f))
        assertEquals(600f, h.state.spec.curtainWeightG, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same length and weight is idempotent`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfvalanceMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.dustShield, 1e-4f)
    }

    @Test
    fun `weight before length is rejected and stays empty`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        assertEquals(ShelfvalanceStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvalanceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite length enters failed and later events are rejected`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(Float.POSITIVE_INFINITY))
        assertEquals(ShelfvalanceStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfvalanceMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(300f))
        h.dispatch(ShelfvalanceEvent.Reset)
        assertEquals(ShelfvalanceStage.Empty, h.stage)
        assertEquals(0f, h.state.dustShield, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(-10f))
        h.dispatch(ShelfvalanceEvent.SetLength(-10f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfvalanceStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：帘长等于下限 50mm 不钳制，回读帘长，不计 clamped。
    @Test
    fun `length equal lower bound clamps neither`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(50f))
        assertEquals(50f, h.state.spec.curtainLengthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：帘重等于上限 600g 不钳制，回读帘重，不计 clamped。
    @Test
    fun `weight equal upper bound clamps neither`() {
        val h = ShelfvalanceHost()
        h.dispatch(ShelfvalanceEvent.SetLength(200f))
        h.dispatch(ShelfvalanceEvent.SetWeight(600f))
        assertEquals(600f, h.state.spec.curtainWeightG, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
