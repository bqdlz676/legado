package io.legado.app.core.host.shelfcorbel

import io.legado.app.core.host.shelfcorbel.ShelfcorbelEvent
import io.legado.app.core.host.shelfcorbel.ShelfcorbelHost
import io.legado.app.core.host.shelfcorbel.ShelfcorbelMark
import io.legado.app.core.host.shelfcorbel.ShelfcorbelStage
import io.legado.app.core.host.shelfcorbel.ShelfcorbelStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 挑檐石状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfcorbelHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfcorbelHost()
        assertEquals(ShelfcorbelStage.Empty, h.stage)
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `set projection and load yields ready bearing zero five`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        assertEquals(ShelfcorbelStage.Ready, h.stage)
        assertEquals(0.5f, h.state.bearing, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `bearing floors at zero under heavy deep cantilever`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(600f))
        h.dispatch(ShelfcorbelEvent.SetLoad(800f))
        assertEquals(0f, h.state.bearing, 1e-4f)
        assertFalse(h.state.cracked)
    }

    @Test
    fun `projection below min and above max are clamped and degraded`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(-5f))
        assertEquals(20f, h.state.spec.projectionMm, 1e-4f)
        h.dispatch(ShelfcorbelEvent.SetProjection(601f))
        assertEquals(600f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfcorbelStage.Degraded, h.stage)
    }

    @Test
    fun `load below min and above max are clamped and degraded`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(-1f))
        assertEquals(0f, h.state.spec.loadKg, 1e-4f)
        h.dispatch(ShelfcorbelEvent.SetLoad(801f))
        assertEquals(800f, h.state.spec.loadKg, 1e-4f)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ShelfcorbelStage.Degraded, h.stage)
    }

    @Test
    fun `heavy load cracks and degrades`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(700f))
        assertTrue(h.state.cracked)
        assertEquals(1, h.stats.crackedCount)
        assertEquals(ShelfcorbelMark.CRACKED, h.lastMark)
        assertEquals(ShelfcorbelStage.Degraded, h.stage)
    }

    @Test
    fun `crack boundary excludes exactly six hundred`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(600f))
        assertFalse(h.state.cracked)
        assertEquals(0, h.stats.crackedCount)
    }

    @Test
    fun `repeated identical projection is idempotent`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfcorbelMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical load is idempotent`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfcorbelMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting load before projection stays empty`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        assertEquals(ShelfcorbelStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcorbelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        h.dispatch(ShelfcorbelEvent.Reset)
        assertEquals(ShelfcorbelStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `non finite projection enters failed and later events rejected`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfcorbelStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfcorbelMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite load enters failed`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetLoad(Float.NaN))
        assertEquals(ShelfcorbelStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(601f))
        h.dispatch(ShelfcorbelEvent.SetLoad(400f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfcorbelStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：出挑深度等于下限 20mm 不钳制，标记 PLAIN，不计 clamped。
    @Test
    fun `projection equal lower bound clamps neither`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(20f))
        assertEquals(20f, h.state.spec.projectionMm, 1e-4f)
        assertEquals(ShelfcorbelMark.PLAIN, h.lastMark)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：承重等于上限 800kg 不钳制，不计 clamped。
    @Test
    fun `load equal upper bound clamps neither`() {
        val h = ShelfcorbelHost()
        h.dispatch(ShelfcorbelEvent.SetProjection(300f))
        h.dispatch(ShelfcorbelEvent.SetLoad(800f))
        assertEquals(800f, h.state.spec.loadKg, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }
}
