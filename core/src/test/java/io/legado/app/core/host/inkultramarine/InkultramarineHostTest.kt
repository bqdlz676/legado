package io.legado.app.core.host.inkultramarine

import io.legado.app.core.host.inkultramarine.InkultramarineEvent
import io.legado.app.core.host.inkultramarine.InkultramarineHost
import io.legado.app.core.host.inkultramarine.InkultramarineMark
import io.legado.app.core.host.inkultramarine.InkultramarineStage
import io.legado.app.core.host.inkultramarine.InkultramarineStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 群青墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkultramarineHostTest {

    @Test
    fun `fresh host starts empty with zero depth and no efflorescence`() {
        val h = InkultramarineHost()
        assertEquals(InkultramarineStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.effloresced)
    }

    @Test
    fun `set purity seeds condition and leaves host non empty`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        assertTrue(h.stage != InkultramarineStage.Empty)
        assertEquals(0.5f, h.state.spec.purity, 1e-4f)
    }

    @Test
    fun `half purity and twelve hours land ready without efflorescence`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        // 0.5×0.7 + 12/24×0.3 = 0.35 + 0.15 = 0.5；时长 12 不判返碱。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.effloresced)
        assertEquals(InkultramarineStage.Ready, h.stage)
    }

    @Test
    fun `depth blends purity and hour parts`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `purity below zero clamps to zero and counts clamped`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(-0.2f))
        assertEquals(0f, h.state.spec.purity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkultramarineMark.CLAMPED, h.lastMark)
        assertEquals(InkultramarineStage.Degraded, h.stage)
    }

    @Test
    fun `purity above one clamps to one`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(1.3f))
        assertEquals(1f, h.state.spec.purity, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `hours below zero clamps to zero`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(-3f))
        assertEquals(0f, h.state.spec.grindHours, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkultramarineMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `hours above twenty four clamps to twenty four`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(30f))
        assertEquals(24f, h.state.spec.grindHours, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `long grinding hours are flagged effloresced`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(18f))
        // 时长 18 > 12，判返碱；0.35 + 18/24×0.3 = 0.575。
        assertTrue(h.state.effloresced)
        assertEquals(0.575f, h.state.depth, 1e-4f)
        assertEquals(1, h.stats.efflorescedCount)
        assertEquals(InkultramarineMark.EFFLORESCED, h.lastMark)
        assertEquals(InkultramarineStage.Degraded, h.stage)
    }

    @Test
    fun `twelve hours does not effloresce even with decent purity`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        // 时长 12 不满足 > 12，不判返碱。
        assertFalse(h.state.effloresced)
        assertEquals(0, h.stats.efflorescedCount)
    }

    @Test
    fun `repeating same purity and hours is idempotent`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(InkultramarineMark.IDEMPOTENT, h.lastMark)
        assertEquals(0.5f, h.state.depth, 1e-4f)
    }

    @Test
    fun `hours before purity is rejected and stays empty`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetHours(12f))
        assertEquals(InkultramarineStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkultramarineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite purity enters failed and later events are rejected`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(Float.NaN))
        assertEquals(InkultramarineStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkultramarineMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite hours enters failed`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(Float.POSITIVE_INFINITY))
        assertEquals(InkultramarineStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(12f))
        h.dispatch(InkultramarineEvent.Reset)
        assertEquals(InkultramarineStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(1.3f))
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        assertEquals(InkultramarineStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(18f))
        h.dispatch(InkultramarineEvent.SetHours(18f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["efflorescedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkultramarineStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names purity field`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(Float.NaN))
        assertTrue(h.reason!!.contains("纯度"))
    }

    @Test
    fun `failed reason names hours field`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(Float.NaN))
        assertTrue(h.reason!!.contains("研磨时长"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(Float.POSITIVE_INFINITY))
        h.dispatch(InkultramarineEvent.Reset)
        assertEquals(InkultramarineStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkultramarineMark.PLAIN, h.lastMark)
    }

    @Test
    fun `second purity dispatch does not double count effloresced`() {
        val h = InkultramarineHost()
        h.dispatch(InkultramarineEvent.SetPurity(0.5f))
        h.dispatch(InkultramarineEvent.SetHours(18f))
        assertEquals(1, h.stats.efflorescedCount)
        h.dispatch(InkultramarineEvent.SetPurity(0.7f))
        assertEquals(1, h.stats.efflorescedCount)
    }
}
