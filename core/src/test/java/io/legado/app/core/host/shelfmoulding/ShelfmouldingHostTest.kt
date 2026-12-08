package io.legado.app.core.host.shelfmoulding

import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Assert.assertFalse

/**
 * 线脚状态机单测：逐条对照派单判据，断言均为具体值——改坏行为即变红。
 * 判据编号与 Model KDoc / Host 迁移要点一一对应。
 */
class ShelfmouldingHostTest {

    private fun host(depth: Float = 0.5f, courses: Int = 4): ShelfmouldingHost =
        ShelfmouldingHost(MouldingSpec(profileDepth = depth, courseCount = courses))

    @Test
    fun `judge6 fresh host starts rough with baseline spec`() {
        val h = host()
        assertEquals(MouldingStage.Rough, h.stage)
        assertEquals(0.5f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(4, h.state.spec.courseCount)
        assertEquals(4, h.state.courses)
    }

    @Test
    fun `judge1 depth below zero clamps to zero and counts clamped`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(-0.2f))
        assertEquals(0f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
        assertEquals(MouldingMark.CLAMPED, h.lastMark)
    }

    @Test
    fun `judge1 depth above one clamps to one`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(1.8f))
        assertEquals(1f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(1, h.stats.clampedCount)
    }

    @Test
    fun `judge1 inclusive bounds zero and one are not clamped`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(0f))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(MouldingEvent.SetProfile(1f))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge2 courses below one and above eight clamp`() {
        val h = host()
        h.dispatch(MouldingEvent.SetCourses(0))
        assertEquals(1, h.state.spec.courseCount)
        assertEquals(1, h.stats.clampedCount)
        h.dispatch(MouldingEvent.SetCourses(12))
        assertEquals(8, h.state.spec.courseCount)
        assertEquals(2, h.stats.clampedCount)
    }

    @Test
    fun `judge2 inclusive bounds one and eight are not clamped`() {
        val h = host()
        h.dispatch(MouldingEvent.SetCourses(1))
        assertEquals(0, h.stats.clampedCount)
        h.dispatch(MouldingEvent.SetCourses(8))
        assertEquals(0, h.stats.clampedCount)
    }

    @Test
    fun `judge3 relief follows depth weight plus course unit`() {
        val h = host(depth = 0.5f, courses = 4)
        h.dispatch(MouldingEvent.SetProfile(0.5f))
        h.dispatch(MouldingEvent.SetCourses(4))
        // relief 由 Set 事件触发重算：0.5×0.7 + 4×0.03 = 0.35 + 0.12 = 0.47。
        assertEquals(0.47f, h.state.relief, 1e-6f)
    }

    @Test
    fun `judge3 relief never exceeds one at maximum inputs`() {
        val h = host(depth = 1f, courses = 8)
        h.dispatch(MouldingEvent.SetProfile(1f))
        h.dispatch(MouldingEvent.SetCourses(8))
        // 1×0.7 + 8×0.03 = 0.94，min(1, …) 不越顶。
        assertTrue(h.state.relief <= 1f)
        assertEquals(0.94f, h.state.relief, 1e-6f)
    }

    @Test
    fun `judge4 plane with high relief lands profiled`() {
        val h = host(depth = 1f, courses = 8)
        h.dispatch(MouldingEvent.SetProfile(1f))
        h.dispatch(MouldingEvent.SetCourses(8))
        // relief 0.94 严格大于闸门 0.6，Plane 后判 Profiled。
        h.dispatch(MouldingEvent.Plane)
        assertEquals(MouldingStage.Profiled, h.stage)
        assertEquals(MouldingMark.PROFILED, h.lastMark)
        assertEquals(1, h.stats.profiledCount)
    }

    @Test
    fun `judge4 plane with low relief lands planed`() {
        val h = host(depth = 0.2f, courses = 1)
        h.dispatch(MouldingEvent.Plane)
        assertEquals(MouldingStage.Planed, h.stage)
        assertEquals(MouldingMark.PLANED, h.lastMark)
        assertFalse(h.state.relief > 0.6f)
    }

    @Test
    fun `judge4 gate is strict greater than two sided`() {
        val below = host(depth = 0.7f, courses = 3)
        below.dispatch(MouldingEvent.Plane)
        assertEquals(MouldingStage.Planed, below.stage)
        val above = host(depth = 0.75f, courses = 4)
        above.dispatch(MouldingEvent.SetProfile(0.75f))
        above.dispatch(MouldingEvent.SetCourses(4))
        // relief 0.75×0.7 + 4×0.03 = 0.645，严格大于闸门 0.6，Plane 后 Profiled。
        above.dispatch(MouldingEvent.Plane)
        assertEquals(MouldingStage.Profiled, above.stage)
    }

    @Test
    fun `judge5 same profile repeated leaves relief unchanged and marks idempotent`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(0.5f))
        val reliefAfterFirst = h.state.relief
        h.dispatch(MouldingEvent.SetProfile(0.5f))
        assertEquals(reliefAfterFirst, h.state.relief, 1e-6f)
        assertEquals(MouldingMark.IDEMPOTENT, h.lastMark)
        assertEquals(1, h.stats.idempotentCount)
    }

    @Test
    fun `judge6 reset returns to baseline and lands reset`() {
        val h = host(depth = 1f, courses = 8)
        h.dispatch(MouldingEvent.Plane)
        h.dispatch(MouldingEvent.Reset)
        assertEquals(MouldingStage.Reset, h.stage)
        assertEquals(1f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(8, h.state.spec.courseCount)
    }

    @Test
    fun `boundary non finite profile is rejected and state untouched`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(Float.NaN))
        assertEquals(MouldingMark.INVALID, h.lastMark)
        assertEquals(1, h.stats.rejectedCount)
        assertEquals(MouldingStage.Rough, h.stage)
        h.dispatch(MouldingEvent.SetProfile(Float.POSITIVE_INFINITY))
        assertEquals(2, h.stats.rejectedCount)
    }

    @Test
    fun `reset keeps accumulated stats`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(0.8f))
        h.dispatch(MouldingEvent.Plane)
        h.dispatch(MouldingEvent.Reset)
        assertTrue(h.stats.eventTotal > 0)
        assertTrue(h.stats.successCount > 0)
    }

    @Test
    fun `stats snapshot exposes counters and merge adds fields associatively`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(0.8f))
        h.dispatch(MouldingEvent.SetCourses(6))
        val snap = h.stats.snapshot()
        assertEquals(2, snap["eventTotal"])
        assertEquals(2, snap["successCount"])
        val merged = ShelfmouldingStats.Empty.merge(h.stats).merge(h.stats)
        assertEquals(h.stats.eventTotal * 2, merged.eventTotal)
        assertEquals(h.stats.successCount * 2, merged.successCount)
        assertTrue(ShelfmouldingStats.Empty.snapshot().values.all { it == 0 })
    }

    // 主路径：深度等于下限 0、道数等于下限 1 不钳制，relief = 0×0.7 + 1×0.03 = 0.03。
    @Test
    fun `depth and courses at lower bound do not clamp and relief matches`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(0f))
        h.dispatch(MouldingEvent.SetCourses(1))
        assertEquals(0f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(1, h.state.spec.courseCount)
        assertEquals(0.03f, h.state.relief, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }

    // 边界：深度等于上限 1、道数等于下限 1 不钳制，relief = 1×0.7 + 1×0.03 = 0.73。
    @Test
    fun `depth at upper bound and courses at lower bound do not clamp`() {
        val h = host()
        h.dispatch(MouldingEvent.SetProfile(1f))
        h.dispatch(MouldingEvent.SetCourses(1))
        assertEquals(1f, h.state.spec.profileDepth, 1e-6f)
        assertEquals(0.73f, h.state.relief, 1e-6f)
        assertEquals(0, h.stats.clampedCount)
    }
}
