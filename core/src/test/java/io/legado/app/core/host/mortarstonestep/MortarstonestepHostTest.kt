package io.legado.app.core.host.mortarstonestep

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 压榨阶段宿主测试：覆盖五阶正常落阶、四档边界归属（归高阶）、
 * 紧邻边界、非法读数、幂等与空态。时间戳统一取 2000L。
 */
class MortarstonestepHostTest {

    private val host = MortarstonestepHost()
    private val nowMs = 2000L

    @Test
    fun `零压强归入装料阶`() {
        val state = host.classify(0.0, nowMs)
        assertEquals(PressStage.LOADING, state.stage)
    }

    @Test
    fun `低压归入装料阶`() {
        val state = host.classify(15.0, nowMs)
        assertEquals(PressStage.LOADING, state.stage)
    }

    @Test
    fun `边界三十归入高阶初压`() {
        val state = host.classify(30.0, nowMs)
        assertEquals(PressStage.PRELIMINARY, state.stage)
    }

    @Test
    fun `中段压强归入初压阶`() {
        val state = host.classify(60.0, nowMs)
        assertEquals(PressStage.PRELIMINARY, state.stage)
    }

    @Test
    fun `边界九十归入高阶紧楔`() {
        val state = host.classify(90.0, nowMs)
        assertEquals(PressStage.WEDGING, state.stage)
    }

    @Test
    fun `中段压强归入紧楔阶`() {
        val state = host.classify(150.0, nowMs)
        assertEquals(PressStage.WEDGING, state.stage)
    }

    @Test
    fun `边界二百归入高阶重压`() {
        val state = host.classify(200.0, nowMs)
        assertEquals(PressStage.HEAVY_PRESS, state.stage)
    }

    @Test
    fun `中段压强归入重压阶`() {
        val state = host.classify(300.0, nowMs)
        assertEquals(PressStage.HEAVY_PRESS, state.stage)
    }

    @Test
    fun `边界三百八十归入高阶滴尽`() {
        val state = host.classify(380.0, nowMs)
        assertEquals(PressStage.DRAINING, state.stage)
    }

    @Test
    fun `高压归入滴尽阶`() {
        val state = host.classify(500.0, nowMs)
        assertEquals(PressStage.DRAINING, state.stage)
    }

    @Test
    fun `紧邻边界八十九点九九九仍在初压`() {
        val state = host.classify(89.999, nowMs)
        assertEquals(PressStage.PRELIMINARY, state.stage)
    }

    @Test
    fun `紧邻边界一百九十九点九九九仍在紧楔`() {
        val state = host.classify(199.999, nowMs)
        assertEquals(PressStage.WEDGING, state.stage)
    }

    @Test
    fun `紧邻边界三百七十九点九九九仍在重压`() {
        val state = host.classify(379.999, nowMs)
        assertEquals(PressStage.HEAVY_PRESS, state.stage)
    }

    @Test
    fun `压强为 NaN 返回错误状态不抛异常`() {
        val state = host.classify(Double.NaN, nowMs)
        assertNull(state.stage)
        assertEquals(StepError.InvalidPressure, state.error)
    }

    @Test
    fun `负压强返回错误状态`() {
        val state = host.classify(-12.0, nowMs)
        assertNull(state.stage)
        assertEquals(StepError.InvalidPressure, state.error)
    }

    @Test
    fun `相同压强两次判定等值幂等`() {
        val first = host.classify(150.0, nowMs)
        val second = host.classify(150.0, nowMs)
        assertEquals(first.stage, second.stage)
        assertEquals(first.pressureKpa, second.pressureKpa, 1.0e-9)
    }

    @Test
    fun `复位后回到空态`() {
        host.classify(150.0, nowMs)
        val empty = host.reset(nowMs)
        assertNull(empty.stage)
        assertNull(empty.error)
    }

    @Test
    fun `统计件按阶累计命中次数`() {
        host.classify(10.0, nowMs)
        host.classify(60.0, nowMs)
        host.classify(150.0, nowMs)
        host.classify(300.0, nowMs)
        host.classify(500.0, nowMs)
        val stats = host.stats()
        assertEquals(5, stats.submissions)
        assertEquals(1, stats.loadingCount)
        assertEquals(1, stats.preliminaryCount)
        assertEquals(1, stats.wedgingCount)
        assertEquals(1, stats.heavyPressCount)
        assertEquals(1, stats.drainingCount)
    }

    @Test
    fun `连续加压记录推进方向`() {
        host.classify(10.0, nowMs)
        val second = host.classify(150.0, nowMs)
        assertEquals(Transition.FORWARD, second.transition)
    }

    @Test
    fun `泄压回退记录回退方向`() {
        host.classify(300.0, nowMs)
        val second = host.classify(60.0, nowMs)
        assertEquals(Transition.BACKWARD, second.transition)
    }

    @Test
    fun `同阶停留记录保持方向`() {
        host.classify(150.0, nowMs)
        val second = host.classify(160.0, nowMs)
        assertEquals(Transition.HOLD, second.transition)
    }

    @Test
    fun `区间注记边界口径与落阶一致`() {
        val range = host.describe(PressStage.WEDGING)
        assertEquals(90.0, range.lowerKpa, 1.0e-9)
        assertEquals(200.0, range.upperKpa, 1.0e-9)
        assertTrue(range.lowerClosed)
        assertFalse(range.upperClosed)
    }

    @Test
    fun `工序注记表覆盖五阶`() {
        val notes = host.notes()
        assertEquals(5, notes.size)
        assertEquals(PressStage.LOADING, notes.first().stage)
        assertEquals(PressStage.DRAINING, notes.last().stage)
    }

    @Test
    fun `统计空态计数全零`() {
        val stats = MortarstonestepStats.Empty
        assertEquals(0, stats.submissions)
        assertEquals(0, stats.classifiedCount())
        assertEquals(0.0, stats.validRatio(), 0.0)
    }

    @Test
    fun `first classification has invalid transition`() {
        val first = host.classify(60.0, nowMs)
        assertEquals(Transition.INVALID, first.transition)
    }

    @Test
    fun `infinite pressure returns invalid state`() {
        val state = host.classify(Double.POSITIVE_INFINITY, nowMs)
        assertNull(state.stage)
        assertEquals(StepError.InvalidPressure, state.error)
    }

    @Test
    fun `forward order checks stage sequence`() {
        assertTrue(host.isForwardOrder(PressStage.LOADING, PressStage.DRAINING))
        assertFalse(host.isForwardOrder(PressStage.WEDGING, PressStage.PRELIMINARY))
    }

    @Test
    fun `direction counters accumulate forward and backward`() {
        host.classify(10.0, nowMs)
        host.classify(150.0, nowMs)
        host.classify(60.0, nowMs)
        val stats = host.stats()
        assertEquals(1, stats.forwardCount)
        assertEquals(1, stats.backwardCount)
        assertEquals(0, stats.holdCount)
        assertEquals(2, stats.transitionCount())
    }

    @Test
    fun `valid and stage ratio on mixed batch`() {
        host.classify(10.0, nowMs)
        host.classify(60.0, nowMs)
        host.classify(150.0, nowMs)
        host.classify(Double.NaN, nowMs)
        val stats = host.stats()
        assertEquals(4, stats.submissions)
        assertEquals(3, stats.classifiedCount())
        assertEquals(0.75, stats.validRatio(), 1.0e-9)
        assertEquals(1.0 / 3.0, stats.ratioOf(PressStage.LOADING), 1.0e-9)
    }

    @Test
    fun `reset clears counters back to empty`() {
        host.classify(150.0, nowMs)
        host.reset(nowMs)
        val stats = host.stats()
        assertEquals(0, stats.submissions)
        assertEquals(0, stats.classifiedCount())
        assertNull(host.current().stage)
    }

    @Test
    fun `custom spec boundary injects tier branch`() {
        val custom = MortarstonestepHost(StepSpec(50.0, 100.0, 150.0, 200.0))
        assertEquals(PressStage.LOADING, custom.classify(40.0, nowMs).stage)
        assertEquals(PressStage.PRELIMINARY, custom.classify(50.0, nowMs).stage)
    }
}
