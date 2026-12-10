package io.legado.app.core.host.inkashen

import io.legado.app.core.host.inkashen.InkashenEvent
import io.legado.app.core.host.inkashen.InkashenHost
import io.legado.app.core.host.inkashen.InkashenMark
import io.legado.app.core.host.inkashen.InkashenStage
import io.legado.app.core.host.inkashen.InkashenStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 墨灰状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkashenHostTest {

    @Test
    fun `fresh host starts empty with zero desolation and no dead gray`() {
        val h = InkashenHost()
        assertEquals(InkashenStage.Empty, h.stage)
        assertEquals(0f, h.state.desolation, 1e-4f)
        assertFalse(h.state.deadGray)
    }

    @Test
    fun `set cover seeds condition and leaves host non empty`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        assertTrue(h.stage != InkashenStage.Empty)
        assertEquals(0.6f, h.state.spec.ashCoverRatio, 1e-4f)
    }

    @Test
    fun `balanced cover and coldness reach mid desolation without dead gray`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.5f))
        h.dispatch(InkashenEvent.SetColdness(0.5f))
        // 0.5×0.5 + 0.5×0.5 = 0.5，不判死灰。
        assertEquals(0.5f, h.state.desolation, 1e-3f)
        assertFalse(h.state.deadGray)
        assertEquals(InkashenStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `cover below zero clamps to zero and counts clamped`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(-0.2f))
        assertEquals(0f, h.state.spec.ashCoverRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkashenMark.CLAMPED, h.lastMark)
        assertEquals(InkashenStage.Degraded, h.stage)
    }

    @Test
    fun `cover above one clamps to one`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(1.4f))
        assertEquals(1f, h.state.spec.ashCoverRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `coldness below zero clamps to zero`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetColdness(-0.3f))
        assertEquals(0f, h.state.spec.inkColdness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkashenMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `coldness above one clamps to one`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetColdness(1.2f))
        assertEquals(1f, h.state.spec.inkColdness, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `high cover and coldness dead gray and count dead gray`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.9f))
        h.dispatch(InkashenEvent.SetColdness(0.9f))
        // 0.9×0.5 + 0.9×0.5 = 0.9 > 0.85，判死灰。
        assertTrue(h.state.deadGray)
        assertEquals(1, h.stats.deadGrayCount)
        assertEquals(InkashenMark.DEAD_GRAY, h.lastMark)
        assertEquals(InkashenStage.Degraded, h.stage)
    }

    @Test
    fun `desolation exactly eighty five hundredths does not dead gray`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.85f))
        h.dispatch(InkashenEvent.SetColdness(0.85f))
        // 严格大于 0.85 才死灰，闸门等号不成立。
        assertEquals(0.85f, h.state.desolation, 1e-4f)
        assertFalse(h.state.deadGray)
    }

    @Test
    fun `desolation just above gate dead grays`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.86f))
        h.dispatch(InkashenEvent.SetColdness(0.86f))
        assertTrue(h.state.deadGray)
        assertEquals(1, h.stats.deadGrayCount)
    }

    @Test
    fun `repeating same cover and coldness is idempotent`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(InkashenMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed cover is not idempotent`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        h.dispatch(InkashenEvent.SetCover(0.8f))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `coldness before cover is rejected and stays empty`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        assertEquals(InkashenStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkashenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite cover enters failed and later events are rejected`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.6f))
        h.dispatch(InkashenEvent.SetCover(Float.NaN))
        assertEquals(InkashenStage.Failed, h.stage)
        assertTrue(h.reason != null)
        h.dispatch(InkashenEvent.SetCover(0.7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkashenMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite cover enters failed`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(Float.POSITIVE_INFINITY))
        assertEquals(InkashenStage.Failed, h.stage)
        assertTrue(h.reason != null)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(0.9f))
        h.dispatch(InkashenEvent.SetColdness(0.9f))
        h.dispatch(InkashenEvent.Reset)
        assertEquals(InkashenStage.Empty, h.stage)
        assertEquals(0f, h.state.desolation, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(-0.2f))
        h.dispatch(InkashenEvent.SetCover(0.8f))
        assertEquals(InkashenStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(-0.2f))
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        h.dispatch(InkashenEvent.SetColdness(0.4f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkashenStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names cover field`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(Float.NaN))
        assertTrue(h.reason!!.contains("覆盖比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkashenHost()
        h.dispatch(InkashenEvent.SetCover(Float.POSITIVE_INFINITY))
        h.dispatch(InkashenEvent.Reset)
        assertEquals(InkashenStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkashenMark.PLAIN, h.lastMark)
    }
}
