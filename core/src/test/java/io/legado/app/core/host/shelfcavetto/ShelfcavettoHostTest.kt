package io.legado.app.core.host.shelfcavetto

import io.legado.app.core.host.shelfcavetto.ShelfcavettoEvent
import io.legado.app.core.host.shelfcavetto.ShelfcavettoHost
import io.legado.app.core.host.shelfcavetto.ShelfcavettoMark
import io.legado.app.core.host.shelfcavetto.ShelfcavettoStage
import io.legado.app.core.host.shelfcavetto.ShelfcavettoStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 凹弧线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcavettoHostTest {

    @Test
    fun `fresh host starts empty with zero shading and no nick`() {
        val h = ShelfcavettoHost()
        assertEquals(ShelfcavettoStage.Empty, h.stage)
        assertEquals(0f, h.state.shading, 1e-4f)
        assertFalse(h.state.nicked)
    }

    @Test
    fun `set radius seeds condition and leaves host non empty`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        assertTrue(h.stage != ShelfcavettoStage.Empty)
        assertEquals(30f, h.state.spec.radiusMm, 1e-4f)
    }

    @Test
    fun `full radius and full projection reach full shading without nick`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(60f))
        h.dispatch(ShelfcavettoEvent.SetProjection(40f))
        // 60/60×0.5 + 40/40×0.5 = 0.5 + 0.5 = 1.0，出挑 40 不大于半径 60，不啃边。
        assertEquals(1f, h.state.shading, 1e-4f)
        assertFalse(h.state.nicked)
        assertEquals(ShelfcavettoStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `shading blends radius and projection parts`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        // 30/60×0.5 + 20/40×0.5 = 0.25 + 0.25 = 0.5。
        assertEquals(0.5f, h.state.shading, 1e-4f)
        assertFalse(h.state.nicked)
    }

    @Test
    fun `projection beyond radius is flagged nicked`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(10f))
        h.dispatch(ShelfcavettoEvent.SetProjection(30f))
        // 10/60×0.5 + 30/40×0.5 ≈ 0.0833 + 0.375 = 0.4583，出挑 30 > 半径 10 判啃边。
        assertEquals(0.4583f, h.state.shading, 1e-3f)
        assertTrue(h.state.nicked)
        assertEquals(1, h.stats.nickedCount)
        assertEquals(ShelfcavettoMark.NICKED, h.lastMark)
        assertEquals(ShelfcavettoStage.Degraded, h.stage)
    }

    @Test
    fun `re-issuing radius after nick does not double count`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(10f))
        h.dispatch(ShelfcavettoEvent.SetProjection(30f))
        assertEquals(1, h.stats.nickedCount)
        // 同态再发半径：啃边仍成立，半径事件只回读，计数不再增加。
        h.dispatch(ShelfcavettoEvent.SetRadius(8f))
        assertTrue(h.state.nicked)
        assertEquals(1, h.stats.nickedCount)
    }

    @Test
    fun `projection equal radius does not nick`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(20f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        // 严格大于才啃边：20 > 20 不成立。
        assertEquals(0.4167f, h.state.shading, 1e-3f)
        assertFalse(h.state.nicked)
        assertEquals(0, h.stats.nickedCount)
    }

    @Test
    fun `radius below three clamps to three and counts clamped`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(-5f))
        assertEquals(3f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfcavettoMark.CLAMPED, h.lastMark)
        assertEquals(ShelfcavettoStage.Degraded, h.stage)
    }

    @Test
    fun `radius above sixty clamps to sixty`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(80f))
        assertEquals(60f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below two clamps to two`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetProjection(0f))
        assertEquals(2f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection above forty clamps to forty`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetProjection(50f))
        assertEquals(40f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `repeating same radius and projection is idempotent`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ShelfcavettoMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.shading, 1e-4f)
    }

    @Test
    fun `projection before radius is rejected and stays empty`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        assertEquals(ShelfcavettoStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcavettoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite radius enters failed and later events are rejected`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(30f))
        h.dispatch(ShelfcavettoEvent.SetRadius(Float.NaN))
        assertEquals(ShelfcavettoStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcavettoEvent.SetRadius(60f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcavettoMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite radius enters failed`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(Float.POSITIVE_INFINITY))
        assertEquals(ShelfcavettoStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(60f))
        h.dispatch(ShelfcavettoEvent.SetProjection(40f))
        h.dispatch(ShelfcavettoEvent.Reset)
        assertEquals(ShelfcavettoStage.Empty, h.stage)
        assertEquals(0f, h.state.shading, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(-5f))
        h.dispatch(ShelfcavettoEvent.SetRadius(60f))
        assertEquals(ShelfcavettoStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(-5f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        h.dispatch(ShelfcavettoEvent.SetProjection(20f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = ShelfcavettoStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：弧半径等于下限 3mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `radius equal lower bound clamps neither`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(3f))
        assertEquals(3f, h.state.spec.radiusMm, 1e-4f)
        assertEquals(ShelfcavettoMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：出挑深度等于上限 40mm 不钳制，不计 clamped。
    @Test
    fun `projection equal upper bound clamps neither`() {
        val h = ShelfcavettoHost()
        h.dispatch(ShelfcavettoEvent.SetRadius(60f))
        h.dispatch(ShelfcavettoEvent.SetProjection(40f))
        assertEquals(40f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
