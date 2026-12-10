package io.legado.app.core.host.shelfprothyrum

import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumEvent
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumHost
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumMark
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumStage
import io.legado.app.core.host.shelfprothyrum.ShelfprothyrumStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 门廊前柱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfprothyrumHostTest {

    @Test
    fun `fresh host starts empty with zero openness and not cramped`() {
        val h = ShelfprothyrumHost()
        assertEquals(ShelfprothyrumStage.Empty, h.stage)
        assertEquals(0f, h.state.openness, 1e-6f)
        assertFalse(h.state.cramped)
    }

    @Test
    fun `set spacing lands ready with configured spacing`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(1200f))
        assertEquals(ShelfprothyrumStage.Ready, h.stage)
        assertEquals(1200f, h.state.spec.columnSpacingMm, 1e-6f)
    }

    @Test
    fun `full range spacing and projection computes full openness`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(4000f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(2500f))
        assertEquals(1f, h.state.openness, 1e-6f)
        assertEquals(ShelfprothyrumStage.Ready, h.stage)
    }

    @Test
    fun `mid values compute half openness`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(2000f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(1250f))
        assertEquals(0.5f, h.state.openness, 1e-6f)
    }

    @Test
    fun `spacing below three hundred clamps and counts clamped degraded`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(120f))
        assertEquals(300f, h.state.spec.columnSpacingMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfprothyrumStage.Degraded, h.stage)
        // 钳到 300 仍 < 600，cramped 与 clamped 同时成立；mark 判定 cramped 优先。
        assertEquals(ShelfprothyrumMark.CRAMPED, h.lastMark)
    }

    @Test
    fun `spacing above four thousand clamps to four thousand`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(9000f))
        assertEquals(4000f, h.state.spec.columnSpacingMm, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `projection below one hundred and above twenty five hundred both clamp`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(1200f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(40f))
        assertEquals(100f, h.state.spec.projectionMm, 1e-6f)
        h.dispatch(ShelfprothyrumEvent.SetProjection(4000f))
        assertEquals(2500f, h.state.spec.projectionMm, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `narrow spacing marks cramped and counts`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(500f))
        assertTrue(h.state.cramped)
        assertEquals(1, h.stats.crampedCount)
        assertEquals(ShelfprothyrumStage.Degraded, h.stage)
        assertEquals(ShelfprothyrumMark.CRAMPED, h.lastMark)
    }

    @Test
    fun `spacing at six hundred stays not cramped`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(600f))
        assertFalse(h.state.cramped)
        assertEquals(0, h.stats.crampedCount)
    }

    @Test
    fun `repeated same spacing is idempotent and state unchanged`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(1200f))
        val before = h.state.openness
        h.dispatch(ShelfprothyrumEvent.SetSpacing(1200f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfprothyrumMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.openness, 1e-6f)
        assertEquals(1200f, h.state.spec.columnSpacingMm, 1e-6f)
    }

    @Test
    fun `repeated same projection is idempotent`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(1200f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(800f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(800f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(800f, h.state.spec.projectionMm, 1e-6f)
    }

    @Test
    fun `non finite spacing fails the host`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(Float.NaN))
        assertEquals(ShelfprothyrumStage.Failed, h.stage)
        assertEquals(ShelfprothyrumMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(Float.NaN))
        h.dispatch(ShelfprothyrumEvent.SetProjection(500f))
        assertEquals(ShelfprothyrumStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfprothyrumMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(120f))
        h.dispatch(ShelfprothyrumEvent.SetProjection(40f))
        h.dispatch(ShelfprothyrumEvent.Reset)
        assertEquals(ShelfprothyrumStage.Empty, h.stage)
        assertEquals(0f, h.state.spec.columnSpacingMm, 1e-6f)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = ShelfprothyrumHost()
        h.dispatch(ShelfprothyrumEvent.SetSpacing(120f))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfprothyrumStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }
}
