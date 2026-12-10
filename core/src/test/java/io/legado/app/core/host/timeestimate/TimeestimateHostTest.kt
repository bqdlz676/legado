package io.legado.app.core.host.timeestimate

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** 全书剩余时长估算纯 JVM 单测：断言均为具体值——改坏行为即变红。 */
class TimeestimateHostTest {

    private fun estimate(remaining: Int, total: Int, speed: Int): TimeestimateHost {
        val h = TimeestimateHost()
        h.dispatch(EstimateEvent.Estimate(EstimateRule(remaining, total, speed), 1000L))
        return h
    }

    @Test
    fun `plain remaining words yield minute label`() {
        val h = estimate(300, 1000, 60)
        val out = h.state.outcome
        assertEquals(300, out.remainingSeconds)
        assertEquals(RemainUnit.MINUTES, out.unit)
        assertEquals("5 分 0 秒", out.label)
        assertEquals(EstimateStage.Ready, h.stage)
    }

    @Test
    fun `under one minute labels below min`() {
        val h = estimate(5, 1000, 60)
        val out = h.state.outcome
        assertEquals(5, out.remainingSeconds)
        assertEquals("不足 1 分", out.label)
        assertEquals(RemainUnit.MINUTES, out.unit)
    }

    @Test
    fun `one hour above labels hour minute`() {
        val h = estimate(7200, 10000, 60)
        val out = h.state.outcome
        assertEquals(7200, out.remainingSeconds)
        assertEquals(RemainUnit.HOURS, out.unit)
        assertEquals("2 小时 0 分", out.label)
    }

    @Test
    fun `zero remaining lands empty with done label`() {
        val h = estimate(0, 1000, 60)
        assertEquals(EstimateStage.Empty, h.stage)
        assertEquals(RemainUnit.DONE, h.state.outcome.unit)
        assertEquals("已读完", h.state.outcome.label)
    }

    @Test
    fun `negative remaining enters failed`() {
        val h = estimate(-1, 1000, 60)
        assertEquals(EstimateStage.Failed, h.stage)
        assertEquals(EstimateMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
    }

    @Test
    fun `negative total enters failed`() {
        val h = estimate(100, -1, 60)
        assertEquals(EstimateStage.Failed, h.stage)
        assertTrue(h.reason.isNotEmpty())
    }

    @Test
    fun `zero speed enters failed`() {
        val h = estimate(100, 1000, 0)
        assertEquals(EstimateStage.Failed, h.stage)
        assertEquals(EstimateMark.INVALID, h.lastMark)
    }

    @Test
    fun `low speed degrades and confidence low`() {
        val h = estimate(600, 1000, 20)
        assertEquals(EstimateStage.Degraded, h.stage)
        assertEquals(EstimateMark.LOOSE, h.lastMark)
        assertEquals(Confidence.LOW, h.state.outcome.confidence)
    }

    @Test
    fun `steady speed with sample enough yields high confidence`() {
        val h = estimate(1000, 3000, 120)
        assertEquals(Confidence.HIGH, h.state.outcome.confidence)
        assertEquals(EstimateStage.Ready, h.stage)
    }

    @Test
    fun `medium speed yields medium confidence`() {
        val h = estimate(200, 1000, 60)
        assertEquals(Confidence.MEDIUM, h.state.outcome.confidence)
    }

    @Test
    fun `small sample blocks high confidence`() {
        val h = estimate(100, 1000, 120)
        assertEquals(Confidence.MEDIUM, h.state.outcome.confidence)
    }

    @Test
    fun `loose count accumulates degraded batch`() {
        val h = TimeestimateHost()
        h.dispatch(EstimateEvent.Estimate(EstimateRule(600, 1000, 20), 1000L))
        h.dispatch(EstimateEvent.Estimate(EstimateRule(300, 1000, 15), 1000L))
        assertEquals(2, h.stats.looseCount)
    }

    @Test
    fun `reset returns to empty`() {
        val h = estimate(300, 1000, 60)
        h.dispatch(EstimateEvent.Reset)
        assertEquals(EstimateStage.Empty, h.stage)
        assertEquals(0, h.state.outcome.remainingSeconds)
    }

    @Test
    fun `fresh host starts empty`() {
        val h = TimeestimateHost()
        assertEquals(EstimateStage.Empty, h.stage)
        assertEquals(Confidence.MEDIUM, h.state.outcome.confidence)
    }

    @Test
    fun `stats snapshot carries stable keys`() {
        val h = estimate(300, 1000, 60)
        val snap = h.stats.snapshot()
        assertEquals(5, snap.size)
        assertEquals(1, snap["estimateCount"])
        assertEquals(0, snap["rejectedCount"])
    }

    // 主路径：速度恰为下限 1 等号，合法不判失败，落估算结论。
    @Test
    fun `speed equal min accepted lower bound`() {
        val h = estimate(60, 1000, MIN_SPEED)
        assertTrue(h.stage != EstimateStage.Failed)
        assertEquals(60, h.state.outcome.remainingWords)
    }

    // 边界：速度恰为低速阈值 30 等号，仍记粗估降级与 LOW 置信。
    @Test
    fun `low speed equal threshold degrades low`() {
        val h = estimate(600, 1000, LOW_SPEED)
        assertEquals(EstimateStage.Degraded, h.stage)
        assertEquals(Confidence.LOW, h.state.outcome.confidence)
    }
}
