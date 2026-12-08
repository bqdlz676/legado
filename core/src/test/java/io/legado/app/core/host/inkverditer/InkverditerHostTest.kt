package io.legado.app.core.host.inkverditer

import io.legado.app.core.host.inkverditer.InkverditerEvent
import io.legado.app.core.host.inkverditer.InkverditerHost
import io.legado.app.core.host.inkverditer.InkverditerMark
import io.legado.app.core.host.inkverditer.InkverditerStage
import io.legado.app.core.host.inkverditer.InkverditerStats
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 铜绿墨状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 */
class InkverditerHostTest {

    private fun host(): InkverditerHost = InkverditerHost()

    @Test
    fun `fresh host starts empty with zero depth and no bloom`() {
        val h = host()
        assertEquals(InkverditerStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertFalse(h.state.bloomed)
    }

    @Test
    fun `set carbonate seeds condition and leaves host non empty`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        assertTrue(h.stage != InkverditerStage.Empty)
        assertEquals(0.5f, h.state.spec.carbonateRatio, 1e-4f)
    }

    @Test
    fun `ready compliant spec yields half depth without bloom`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        // 0.5×0.6 + 0.5×0.4 = 0.5，胶量 0.5 不判起霜。
        assertEquals(0.5f, h.state.depth, 1e-4f)
        assertFalse(h.state.bloomed)
        assertEquals(InkverditerStage.Ready, h.stage)
        assertEquals(2, h.stats.successCount)
    }

    @Test
    fun `carbonate below zero clamps to zero`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(-0.2f))
        assertEquals(0f, h.state.spec.carbonateRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InkverditerMark.CLAMPED, h.lastMark)
        assertEquals(InkverditerStage.Degraded, h.stage)
    }

    @Test
    fun `carbonate above one clamps to one`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1.5f))
        assertEquals(1f, h.state.spec.carbonateRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `binder below zero clamps to zero`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(-0.1f))
        assertEquals(0f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `binder above one clamps to one`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(1.4f))
        assertEquals(1f, h.state.spec.binderRatio, 1e-4f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `thin binder blooms and counts bloomed`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.1f))
        assertTrue(h.state.bloomed)
        assertEquals(0.34f, h.state.depth, 1e-3f)
        assertEquals(1, h.stats.bloomedCount)
        assertEquals(InkverditerMark.BLOOMED, h.lastMark)
        assertEquals(InkverditerStage.Degraded, h.stage)
    }

    @Test
    fun `binder equal quarter gate does not bloom`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1f))
        h.dispatch(InkverditerEvent.SetBinder(0.25f))
        // 严格小于 0.25 才起霜，闸门等号不成立。
        assertFalse(h.state.bloomed)
        assertEquals(0.7f, h.state.depth, 1e-4f)
        assertEquals(0, h.stats.bloomedCount)
    }

    @Test
    fun `full ratios reach depth one`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1f))
        h.dispatch(InkverditerEvent.SetBinder(1f))
        assertEquals(1f, h.state.depth, 1e-4f)
    }

    @Test
    fun `zero ratios stay at zero depth`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0f))
        h.dispatch(InkverditerEvent.SetBinder(0f))
        assertEquals(0f, h.state.depth, 1e-4f)
        // 胶量 0 < 0.25 触发 bloomed（InkverditerHost.kt L178），应为真。
        assertTrue(h.state.bloomed)
    }

    @Test
    fun `repeating same carbonate and binder is idempotent`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        assertEquals(2, h.stats.idempotentCount)
        assertEquals(2, h.stats.successCount)
        assertEquals(InkverditerMark.IDEMPOTENT, h.lastMark)
    }

    @Test
    fun `changed carbonate is not idempotent`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        h.dispatch(InkverditerEvent.SetCarbonate(0.8f))
        assertEquals(0, h.stats.idempotentCount)
        assertEquals(3, h.stats.successCount)
    }

    @Test
    fun `binder before carbonate is rejected and stays empty`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        assertEquals(InkverditerStage.Empty, h.stage)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkverditerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `non finite carbonate enters failed and later events are rejected`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetCarbonate(Float.NaN))
        assertEquals(InkverditerStage.Failed, h.stage)
        assertNotNull(h.reason)
        h.dispatch(InkverditerEvent.SetCarbonate(0.7f))
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InkverditerMark.REJECTED, h.lastMark)
    }

    @Test
    fun `infinite binder enters failed`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(Float.POSITIVE_INFINITY))
        assertEquals(InkverditerStage.Failed, h.stage)
        assertNotNull(h.reason)
    }

    @Test
    fun `reset returns to empty but keeps accumulated stats`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1f))
        h.dispatch(InkverditerEvent.SetBinder(0.1f))
        h.dispatch(InkverditerEvent.Reset)
        assertEquals(InkverditerStage.Empty, h.stage)
        assertEquals(0f, h.state.depth, 1e-4f)
        assertTrue(h.stats.eventTotal > 0)
    }

    @Test
    fun `degraded persists after later compliant input`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1.5f))
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        assertEquals(InkverditerStage.Degraded, h.stage)
    }

    @Test
    fun `stats snapshot carries counters and empty baseline all zero`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(1.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(0.5f))
        val snap = h.stats.snapshot()
        assertEquals(3, snap["eventTotal"])
        assertEquals(1, snap["clampedCount"])
        assertEquals(1, snap["idempotentCount"])
        val emptySnap = InkverditerStats.Empty.snapshot()
        assertTrue(emptySnap.values.all { it == 0 })
    }

    @Test
    fun `failed reason names carbonate field`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(Float.NaN))
        assertTrue(h.reason!!.contains("碳酸铜比例"))
    }

    @Test
    fun `failed reason names binder field`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(0.5f))
        h.dispatch(InkverditerEvent.SetBinder(Float.NaN))
        assertTrue(h.reason!!.contains("胶量比例"))
    }

    @Test
    fun `reset after failed clears reason and mark`() {
        val h = host()
        h.dispatch(InkverditerEvent.SetCarbonate(Float.POSITIVE_INFINITY))
        h.dispatch(InkverditerEvent.Reset)
        assertEquals(InkverditerStage.Empty, h.stage)
        assertEquals(null, h.reason)
        assertEquals(InkverditerMark.PLAIN, h.lastMark)
    }
}
