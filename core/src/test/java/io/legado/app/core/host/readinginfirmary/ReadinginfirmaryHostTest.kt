package io.legado.app.core.host.readinginfirmary

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 阅览室医务所状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应。
 */
class ReadinginfirmaryHostTest {

    private fun host(cap: Int = 3, ratio: Float = 0.5f): ReadinginfirmaryHost =
        ReadinginfirmaryHost(InfirmarySpec(restRatio = ratio, complaintCap = cap))

    @Test
    fun `judge6 fresh host starts fresh with baseline spec`() {
        val h = host()
        assertEquals(InfirmaryStage.Fresh, h.stage)
        assertEquals(0f, h.state.strain, 1e-6f)
        assertEquals(0, h.state.complaints)
        assertEquals(3, h.state.spec.complaintCap)
    }

    @Test
    fun `judge1 ratio below zero clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(-0.2f))
        assertEquals(0f, h.state.spec.restRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(InfirmaryMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge1 ratio above one clamps to one`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(1.8f))
        assertEquals(1f, h.state.spec.restRatio, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge1 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0f))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(InfirmaryEvent.Rest(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge2 complaint cap below one and above sixteen clamp at construction`() {
        val low = ReadinginfirmaryHost(InfirmarySpec(restRatio = 0.5f, complaintCap = 0))
        assertEquals(1, low.state.spec.complaintCap)
        val high = ReadinginfirmaryHost(InfirmarySpec(restRatio = 0.5f, complaintCap = 20))
        assertEquals(16, high.state.spec.complaintCap)
    }

    @Test
    fun `judge3 strain follows step minus ratio offset`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        // 0 + 0.25 − 0.4×0.5 = 0.25 − 0.20 = 0.05
        assertEquals(0.05f, h.state.strain, 1e-6f)
    }

    @Test
    fun `judge3 strain floor is zero`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(1f))
        // max(0, 0.25 − 1×0.5) = max(0, −0.25) = 0
        assertEquals(0f, h.state.strain, 1e-6f)
    }

    @Test
    fun `judge4 complaints equal cap are not strained but above cap are`() {
        val h = host(cap = 3)
        repeat(3) { h.dispatch(InfirmaryEvent.Complain) }
        assertEquals(3, h.state.complaints)
        assertFalse(h.state.complaints > h.state.spec.complaintCap)
        assertEquals(InfirmaryStage.Fresh, h.stage)
        h.dispatch(InfirmaryEvent.Complain)
        assertEquals(4, h.state.complaints)
        assertEquals(InfirmaryStage.Strained, h.stage)
        assertEquals(InfirmaryMark.STRAINED, h.lastMark)
        assertEquals(1, h.stats.strainedCount)
    }

    @Test
    fun `judge5 same rest ratio repeated leaves strain unchanged and complaints only grow on complain`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        val strainAfterFirst = h.state.strain
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        assertEquals(strainAfterFirst, h.state.strain, 1e-6f)
        assertEquals(InfirmaryMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
        assertEquals(0, h.state.complaints)
        h.dispatch(InfirmaryEvent.Complain)
        assertEquals(1, h.state.complaints)
    }

    @Test
    fun `judge6 healthy marks treated and reset lands closed`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        h.dispatch(InfirmaryEvent.markHealthy)
        assertEquals(InfirmaryStage.Treated, h.stage)
        assertEquals(InfirmaryMark.TREATED, h.lastMark)
        assertEquals(0f, h.state.strain, 1e-6f)
        h.dispatch(InfirmaryEvent.Reset)
        assertEquals(InfirmaryStage.Closed, h.stage)
        assertEquals(0, h.state.complaints)
    }

    @Test
    fun `boundary non finite ratio is rejected and state untouched`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(Float.NaN))
        assertEquals(InfirmaryMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(InfirmaryStage.Fresh, h.stage)
        h.dispatch(InfirmaryEvent.Rest(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        h.dispatch(InfirmaryEvent.Complain)
        h.dispatch(InfirmaryEvent.Reset)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `complain increments one per event`() {
        val h = host(cap = 16)
        h.dispatch(InfirmaryEvent.Complain)
        h.dispatch(InfirmaryEvent.Complain)
        assertEquals(2, h.state.complaints)
        assertEquals(InfirmaryStage.Fresh, h.stage)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        h.dispatch(InfirmaryEvent.Complain)
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = ReadinginfirmaryStats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(ReadinginfirmaryStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：休养 + 投诉两条合规事件各计一次成功，successCount=2。
    @Test
    fun `success count accumulates on accepted events`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        h.dispatch(InfirmaryEvent.Complain)
        assertEquals(2, h.stats.successCount)
    }

    // 事件总数随每条事件累加。
    @Test
    fun `event total accumulates across events`() {
        val h = host()
        h.dispatch(InfirmaryEvent.Rest(0.4f))
        h.dispatch(InfirmaryEvent.Complain)
        h.dispatch(InfirmaryEvent.markHealthy)
        assertEquals(3, h.stats.eventTotal)
    }
}
