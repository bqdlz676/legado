package io.legado.app.core.host.shelfsima

import io.legado.app.core.host.shelfsima.ShelfsimaEvent
import io.legado.app.core.host.shelfsima.ShelfsimaHost
import io.legado.app.core.host.shelfsima.ShelfsimaMark
import io.legado.app.core.host.shelfsima.ShelfsimaStage
import io.legado.app.core.host.shelfsima.ShelfsimaStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 反曲线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ShelfsimaHostTest {

    @Test
    fun `fresh host starts empty`() {
        val h = ShelfsimaHost()
        assertEquals(ShelfsimaStage.Empty, h.stage)
        assertEquals(0f, h.state.crowning, 1e-4f)
        assertFalse(h.state.chipped)
    }

    @Test
    fun `normal pair thirty depth fifteen transition keeps ready at sixty crowning`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        assertEquals(ShelfsimaStage.Ready, h.stage)
        assertEquals(0.6f, h.state.crowning, 1e-4f)
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `depth below minimum clamps to three`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(1f))
        assertEquals(3f, h.state.spec.concaveDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(ShelfsimaMark.CLAMPED, h.lastMark)
        assertEquals(ShelfsimaStage.Degraded, h.stage)
    }

    @Test
    fun `depth above maximum clamps to forty five`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(60f))
        assertEquals(45f, h.state.spec.concaveDepthMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `transition below minimum clamps to two`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(0f))
        assertEquals(2f, h.state.spec.transitionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `transition above maximum clamps to thirty`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(40f))
        assertEquals(30f, h.state.spec.transitionMm, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `depth three times transition triggers chipped and degrades`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(5f))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        assertEquals(ShelfsimaMark.CHIPPED, h.lastMark)
        assertEquals(ShelfsimaStage.Degraded, h.stage)
    }

    @Test
    fun `depth within ratio keeps chipped false`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(12f))
        assertFalse(h.state.chipped)
        assertEquals(0, h.stats.chippedCount)
    }

    @Test
    fun `repeated identical depth is idempotent`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsimaMark.IDEMPOTENT, h.lastMark)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `repeated identical transition is idempotent`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(ShelfsimaMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `setting transition before depth stays empty and rejected`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        assertEquals(ShelfsimaStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsimaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite depth enters failed and later events are rejected`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(Float.NEGATIVE_INFINITY))
        assertEquals(ShelfsimaStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ShelfsimaMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite transition enters failed`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(Float.NaN))
        assertEquals(ShelfsimaStage.Failed, h.stage)
        assertEquals(1, h.stats.failedCount)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        h.dispatch(ShelfsimaEvent.Reset)
        assertEquals(ShelfsimaStage.Empty, h.stage)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `crowning saturates at one for maximum pair`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(45f))
        h.dispatch(ShelfsimaEvent.SetTransition(30f))
        assertEquals(1f, h.state.crowning, 1e-4f)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(60f))
        h.dispatch(ShelfsimaEvent.SetTransition(15f))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = ShelfsimaStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    // 主路径：弧深等于下限 3mm 不钳制，回读弧深，不计 clamped。
    @Test
    fun `depth equal lower bound clamps neither`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(3f))
        assertEquals(3f, h.state.spec.concaveDepthMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：过渡厚度等于上限 30mm 不钳制，回读厚度，不计 clamped。
    @Test
    fun `transition equal upper bound clamps neither`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(30f))
        assertEquals(30f, h.state.spec.transitionMm, 1e-4f)
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `repeated depth event does not re-count chipped`() {
        val h = ShelfsimaHost()
        h.dispatch(ShelfsimaEvent.SetDepth(30f))
        h.dispatch(ShelfsimaEvent.SetTransition(5f))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
        h.dispatch(ShelfsimaEvent.SetDepth(31f))
        assertTrue(h.state.chipped)
        assertEquals(1, h.stats.chippedCount)
    }
}
