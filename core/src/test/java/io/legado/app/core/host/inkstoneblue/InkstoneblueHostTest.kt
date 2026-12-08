package io.legado.app.core.host.inkstoneblue

import io.legado.app.core.host.inkstoneblue.InkstoneblueEvent
import io.legado.app.core.host.inkstoneblue.InkstoneblueHost
import io.legado.app.core.host.inkstoneblue.InkstoneblueMark
import io.legado.app.core.host.inkstoneblue.InkstoneblueStage
import io.legado.app.core.host.inkstoneblue.InkstoneblueStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 石青配色状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkstoneblueHostTest {

    @Test
    fun `fresh host starts empty with zero coolness and not granulating`() {
        val h = InkstoneblueHost()
        assertEquals(InkstoneblueStage.Empty, h.stage)
        assertEquals(0f, h.state.coolness, 1e-6f)
        assertFalse(h.state.granulating)
    }

    @Test
    fun `set azurite lands ready with configured parts`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        assertEquals(InkstoneblueStage.Ready, h.stage)
        assertEquals(7, h.state.spec.azuriteParts)
    }

    @Test
    fun `full azurite and no binder computes full coolness`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(14))
        h.dispatch(InkstoneblueEvent.SetBinder(0f))
        assertEquals(1f, h.state.coolness, 1e-6f)
        // 胶比 0 < 0.18 触发 granulating 并置 degraded，故落 Degraded 而非 Ready。
        assertEquals(InkstoneblueStage.Degraded, h.stage)
    }

    @Test
    fun `zero azurite and full binder computes zero coolness`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(0))
        h.dispatch(InkstoneblueEvent.SetBinder(1f))
        assertEquals(0f, h.state.coolness, 1e-6f)
    }

    @Test
    fun `half azurite and half binder compute half coolness`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        h.dispatch(InkstoneblueEvent.SetBinder(0.5f))
        assertEquals(0.5f, h.state.coolness, 1e-4f)
    }

    @Test
    fun `azurite below zero and above fourteen both clamp`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(-2))
        assertEquals(0, h.state.spec.azuriteParts)
        h.dispatch(InkstoneblueEvent.SetAzurite(18))
        assertEquals(14, h.state.spec.azuriteParts)
        assertEquals(2, h.stats.clampedCount)
        assertEquals(InkstoneblueStage.Degraded, h.stage)
    }

    @Test
    fun `binder below zero and above one both clamp`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        h.dispatch(InkstoneblueEvent.SetBinder(-0.2f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-6f)
        h.dispatch(InkstoneblueEvent.SetBinder(1.2f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-6f)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `thin binder marks granulating and counts`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        h.dispatch(InkstoneblueEvent.SetBinder(0.1f))
        assertTrue(h.state.granulating)
        assertEquals(1, h.stats.granulatingCount)
        assertEquals(InkstoneblueStage.Degraded, h.stage)
        assertEquals(InkstoneblueMark.GRANULATING, h.lastMark)
    }

    @Test
    fun `binder at eighteen hundredths stays not granulating`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        h.dispatch(InkstoneblueEvent.SetBinder(0.18f))
        assertFalse(h.state.granulating)
        assertEquals(0, h.stats.granulatingCount)
    }

    @Test
    fun `repeated same azurite is idempotent and state unchanged`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        val before = h.state.coolness
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(InkstoneblueMark.IDEMPOTENT, h.lastMark)
        assertEquals(before, h.state.coolness, 1e-6f)
        assertEquals(7, h.state.spec.azuriteParts)
    }

    @Test
    fun `repeated same binder is idempotent`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        h.dispatch(InkstoneblueEvent.SetBinder(0.5f))
        h.dispatch(InkstoneblueEvent.SetBinder(0.5f))
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0.5f, h.state.spec.binderRatio, 1e-6f)
    }

    @Test
    fun `binder before azurite is rejected and stays empty`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(0.5f))
        assertEquals(InkstoneblueStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkstoneblueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `nan binder fails the host`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(Float.NaN))
        assertEquals(InkstoneblueStage.Failed, h.stage)
        assertEquals(InkstoneblueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `infinite binder fails the host`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(Float.POSITIVE_INFINITY))
        assertEquals(InkstoneblueStage.Failed, h.stage)
        assertEquals(InkstoneblueMark.INVALID, h.lastMark)
        assertTrue(h.reason != null)
    }

    @Test
    fun `event after failure is rejected and stays failed`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(Float.NaN))
        h.dispatch(InkstoneblueEvent.SetAzurite(7))
        assertEquals(InkstoneblueStage.Failed, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkstoneblueMark.REJECTED, h.lastMark)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(-2))
        h.dispatch(InkstoneblueEvent.SetBinder(1.2f))
        h.dispatch(InkstoneblueEvent.Reset)
        assertEquals(InkstoneblueStage.Empty, h.stage)
        assertEquals(0, h.state.spec.azuriteParts)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.clampedCount > 0)
    }

    @Test
    fun `snapshot carries counters and empty baseline all zero`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetAzurite(-2))
        val snap = h.stats.snapshot()
        assertEquals(1, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        val emptySnap = InkstoneblueStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names binder field`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(Float.NaN))
        assertTrue(h.reason!!.contains("胶比"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = InkstoneblueHost()
        h.dispatch(InkstoneblueEvent.SetBinder(Float.POSITIVE_INFINITY))
        h.dispatch(InkstoneblueEvent.Reset)
        assertEquals(InkstoneblueStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkstoneblueMark.PLAIN, h.lastMark)
    }
}
