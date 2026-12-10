package io.legado.app.core.host.readingcist

import io.legado.app.core.host.readingcist.CistSpec
import io.legado.app.core.host.readingcist.ReadingcistEvent
import io.legado.app.core.host.readingcist.ReadingcistHost
import io.legado.app.core.host.readingcist.ReadingcistMark
import io.legado.app.core.host.readingcist.ReadingcistStage
import io.legado.app.core.host.readingcist.ReadingcistStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石箱状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class ReadingcistHostTest {

    @Test
    fun `fresh host starts empty with zero access and no burying`() {
        val h = ReadingcistHost()
        assertEquals(ReadingcistStage.Empty, h.stage)
        assertEquals(0f, h.state.access, 1e-4f)
        assertFalse(h.state.buried)
        assertEquals(1, h.state.spec.boxSlots)
        assertEquals(0, h.state.spec.sealLayers)
    }

    @Test
    fun `set slots seeds condition and lands ready`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        assertEquals(ReadingcistStage.Ready, h.stage)
        assertEquals(60, h.state.spec.boxSlots)
    }

    @Test
    fun `seals blend into access`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(4))
        assertEquals(0.5f, h.state.access, 1e-4f)
    }

    @Test
    fun `slots out of range clamps to bounds`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(-3))
        assertEquals(1, h.state.spec.boxSlots)
        h.dispatch(ReadingcistEvent.SetSlots(200))
        assertEquals(120, h.state.spec.boxSlots)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(ReadingcistMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `seals out of range clamps to bounds`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(-2))
        assertEquals(0, h.state.spec.sealLayers)
        h.dispatch(ReadingcistEvent.SetSeals(12))
        assertEquals(8, h.state.spec.sealLayers)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `high seals flags buried and degrades`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(7))
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
        assertEquals(ReadingcistMark.BURIED, h.lastMark)
        assertEquals(ReadingcistStage.Degraded, h.stage)
    }

    @Test
    fun `set seals before slots is rejected and stays empty`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSeals(4))
        assertEquals(ReadingcistStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(ReadingcistMark.REJECTED, h.lastMark)
        assertEquals(0, h.state.spec.sealLayers)
    }

    @Test
    fun `repeating same slots and seals is idempotent`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(4))
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(4))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(ReadingcistMark.IDEMPOTENT, h.lastMark)
        assertEquals(60, h.state.spec.boxSlots)
    }

    @Test
    fun `resubmitting a clamped slots still counts clamped not idempotent`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(-3))
        h.dispatch(ReadingcistEvent.SetSlots(-3))
        assertEquals(2, h.stats.clampedCount)
        assertEquals(0, h.stats.idempotentCount)
    }

    @Test
    fun `seals exactly six buries`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(6))
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.buriedCount)
    }

    @Test
    fun `seals five does not bury`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(5))
        assertFalse(h.state.buried)
        assertEquals(0, h.stats.buriedCount)
    }

    @Test
    fun `max terms reach full access without burying`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(120))
        h.dispatch(ReadingcistEvent.SetSeals(0))
        assertEquals(1f, h.state.access, 1e-4f)
        assertFalse(h.state.buried)
    }

    @Test
    fun `min terms keep minimal access and bury`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(1))
        h.dispatch(ReadingcistEvent.SetSeals(8))
        assertEquals(1f / 120f * 0.7f, h.state.access, 1e-4f)
        assertTrue(h.state.buried)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(7))
        h.dispatch(ReadingcistEvent.Reset)
        assertEquals(ReadingcistStage.Empty, h.stage)
        assertFalse(h.state.buried)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(-3))
        h.dispatch(ReadingcistEvent.SetSlots(-3))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["clampedCount"])
        val emptySnap = ReadingcistStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
        assertEquals(CistSpec(1, 0), h.state.spec)
    }

    @Test
    fun `clamped seals to upper bound still bury`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(12))
        assertEquals(8, h.state.spec.sealLayers)
        assertTrue(h.state.buried)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(1, h.stats.buriedCount)
    }

    @Test
    fun `seals lower bound keeps shallow condition`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(30))
        h.dispatch(ReadingcistEvent.SetSeals(0))
        assertFalse(h.state.buried)
        assertEquals(0, h.stats.clampedCount)
        assertEquals(ReadingcistStage.Ready, h.stage)
    }

    // 主路径：两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(60))
        h.dispatch(ReadingcistEvent.SetSeals(4))
        assertEquals(2, h.stats.successCount)
    }

    // 边界：只设箱格、层数取下限 0，可达度 = 120/120×0.7 + 8/8×0.3 = 1.0，不深埋。
    @Test
    fun `slots only blends zero seal layer part`() {
        val h = ReadingcistHost()
        h.dispatch(ReadingcistEvent.SetSlots(120))
        assertEquals(1f, h.state.access, 1e-4f)
        assertFalse(h.state.buried)
    }
}
