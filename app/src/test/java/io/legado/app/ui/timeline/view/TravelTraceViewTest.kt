package io.legado.app.ui.timeline.view

import io.legado.app.ui.timeline.TimelinePhase
import io.legado.app.ui.timeline.TracePoint
import io.legado.app.ui.timeline.TraceState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-244 全球行迹视觉层纯函数件单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态渲染落点、无坐标跳过与末端汇总「N 条无坐标」、播放态、进度钳制、
 * 失败态保留点位与计划确定性。
 */
class TravelTraceViewTest {

    private fun point(label: String, lat: Double? = 30.0, lon: Double? = 120.0, year: Int? = null) =
        TracePoint(label = label, lat = lat, lon = lon, year = year)

    private fun state(
        phase: TimelinePhase,
        points: List<TracePoint> = emptyList(),
        skipped: Int = 0,
        playing: Boolean = false,
        progress: Float = 0f,
        error: String? = null,
    ) = TraceState(
        phase = phase,
        points = points,
        skippedNoCoordinate = skipped,
        playing = playing,
        progress = progress,
        error = error,
    )

    @Test
    fun `1 无数据态 点位为空 重试可见 骨架隐藏`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(plan.visiblePoints.isEmpty())
        assertTrue(plan.showRetry)
        assertFalse(plan.showSkeleton)
    }

    @Test
    fun `2 加载态 骨架可见`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.LOADING))

        assertTrue(plan.showSkeleton)
    }

    @Test
    fun `3 就绪态 有效点位透传到计划`() {
        val points = listOf(point("伦敦"), point("曼彻斯特"))
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, points = points))

        assertEquals(2, plan.visiblePoints.size)
        assertEquals("曼彻斯特", plan.visiblePoints[1].label)
    }

    @Test
    fun `4 无坐标条目为 0 汇总文案为空串`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, skipped = 0))

        assertEquals("", plan.skippedSummary)
        assertEquals(0, plan.skippedCount)
    }

    @Test
    fun `5 无坐标条目为 N 汇总文案为 N 条无坐标`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, skipped = 3))

        assertEquals(3, plan.skippedCount)
        assertEquals("3 条无坐标", plan.skippedSummary)
    }

    @Test
    fun `6 可见点位列表不含无坐标条目`() {
        val plan = TravelTraceVisualPlan.plan(
            state(TimelinePhase.READY, points = listOf(point("有坐标")), skipped = 1),
        )

        assertTrue(plan.visiblePoints.none { it.lat == null || it.lon == null })
    }

    @Test
    fun `7 播放态为 true 计划透传播放中`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, playing = true))

        assertTrue(plan.playing)
    }

    @Test
    fun `8 进度在界内原样透传`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, progress = 0.5f))

        assertEquals(0.5f, plan.progress, 0.0001f)
    }

    @Test
    fun `9 进度超出上界钳制到 1 点 0`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, progress = 1.6f))

        assertEquals(1f, plan.progress, 0.0001f)
    }

    @Test
    fun `10 进度低于下界钳制到 0 点 0`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, progress = -0.4f))

        assertEquals(0f, plan.progress, 0.0001f)
    }

    @Test
    fun `11 失败态 保留已有点位 重试可见`() {
        val points = listOf(point("保留点位"))
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.FAILURE, points = points, error = "投影接缝未补"))

        assertEquals(1, plan.visiblePoints.size)
        assertTrue(plan.showRetry)
    }

    @Test
    fun `12 空态 空态文案为数据未就绪`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertEquals(TravelTraceVisualPlan.EMPTY_HINT, plan.emptyHint)
    }

    @Test
    fun `13 失败态 错误文案透传`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.FAILURE, error = "前置件缺失：FU-233"))

        assertEquals("前置件缺失：FU-233", plan.errorText)
    }

    @Test
    fun `14 同状态两次推导计划结果相等 确定性`() {
        val source = state(TimelinePhase.READY, points = listOf(point("确定性")), playing = true, progress = 0.25f)

        assertEquals(TravelTraceVisualPlan.plan(source), TravelTraceVisualPlan.plan(source))
    }

    @Test
    fun `15 未播放状态播放标志为 false`() {
        val plan = TravelTraceVisualPlan.plan(state(TimelinePhase.READY, playing = false))

        assertFalse(plan.playing)
    }
}
