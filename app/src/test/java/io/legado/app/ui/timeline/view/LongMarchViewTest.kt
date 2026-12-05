package io.legado.app.ui.timeline.view

import io.legado.app.ui.timeline.MarchGap
import io.legado.app.ui.timeline.MarchSegment
import io.legado.app.ui.timeline.MarchState
import io.legado.app.ui.timeline.TimelinePhase
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * FU-247 长征 17 段视觉层纯函数件单测（纯 JVM，无 Android / Compose 运行时）。
 *
 * 覆盖：三态渲染落点；门槛——段间不连续画**虚线**并标「史料缺口」，
 * 禁自行连线成连续；缺口锚定、激活口径、失败态保留段与计划确定性。
 */
class LongMarchViewTest {

    private fun segment(id: String, continuous: Boolean = true) =
        MarchSegment(
            id = id,
            label = "段 $id",
            fromLat = null,
            fromLon = null,
            toLat = null,
            toLon = null,
            continuousWithPrevious = continuous,
        )

    private fun state(
        phase: TimelinePhase,
        segments: List<MarchSegment> = emptyList(),
        active: Int = -1,
        gaps: List<MarchGap> = emptyList(),
        error: String? = null,
    ) = MarchState(phase = phase, segments = segments, active = active, gaps = gaps, error = error)

    @Test
    fun `1 无数据态 段与缺口均为空 重试可见`() {
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(plan.segments.isEmpty())
        assertTrue(plan.gaps.isEmpty())
        assertTrue(plan.showRetry)
    }

    @Test
    fun `2 加载态 骨架可见`() {
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.LOADING))

        assertTrue(plan.showSkeleton)
    }

    @Test
    fun `3 就绪态 段序列透传 段数等于期望`() {
        val segments = listOf(segment("一"), segment("二"), segment("三"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, segments = segments))

        assertEquals(3, plan.segments.size)
        assertEquals("段 二", plan.segments[1].label)
    }

    @Test
    fun `4 门槛 不连续段生成虚线缺口落点`() {
        val gaps = listOf(MarchGap(afterSegmentId = "一"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps))

        assertEquals(1, plan.gaps.size)
        assertTrue(plan.gaps[0].dashed)
    }

    @Test
    fun `5 门槛 缺口标注文案为史料缺口`() {
        val gaps = listOf(MarchGap(afterSegmentId = "一"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps))

        assertEquals("史料缺口", LongMarchVisualPlan.GAP_LABEL)
        assertEquals("史料缺口", plan.gaps[0].label)
    }

    @Test
    fun `6 门槛 不产出合成跨缺口连续实线 禁自行连线`() {
        val gaps = listOf(MarchGap(afterSegmentId = "一"), MarchGap(afterSegmentId = "三"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps))

        assertTrue(plan.gaps.all { !it.synthesizedContinuousLink })
        assertFalse(plan.gaps.any { it.synthesizedContinuousLink })
    }

    @Test
    fun `7 连续段之间不生成缺口落点`() {
        val plan = LongMarchVisualPlan.plan(
            state(TimelinePhase.READY, segments = listOf(segment("一"), segment("二"))),
        )

        assertTrue(plan.gaps.isEmpty())
    }

    @Test
    fun `8 缺口锚定在上一段之后 afterSegmentId 等于上一段 id`() {
        val gaps = listOf(MarchGap(afterSegmentId = "瑞金"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps))

        assertEquals("瑞金", plan.gaps[0].afterSegmentId)
    }

    @Test
    fun `9 激活段下标透传`() {
        val plan = LongMarchVisualPlan.plan(
            state(TimelinePhase.READY, segments = listOf(segment("一"), segment("二")), active = 1),
        )

        assertEquals(1, plan.active)
    }

    @Test
    fun `10 失败态 保留已持有段 重试可见`() {
        val segments = listOf(segment("保留段"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.FAILURE, segments = segments, error = "多边形未交付"))

        assertEquals(1, plan.segments.size)
        assertTrue(plan.showRetry)
    }

    @Test
    fun `11 失败态 错误文案透传`() {
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.FAILURE, error = "前置件缺失：FU-246"))

        assertEquals("前置件缺失：FU-246", plan.errorText)
    }

    @Test
    fun `12 混合三段 连续 不连续 连续 只生成一条缺口`() {
        val gaps = listOf(MarchGap(afterSegmentId = "一"))
        val segments = listOf(segment("一"), segment("二", continuous = false), segment("三"))
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.READY, segments = segments, gaps = gaps))

        assertEquals(1, plan.gaps.size)
        assertEquals("一", plan.gaps[0].afterSegmentId)
    }

    @Test
    fun `13 空段输入不生成缺口落点`() {
        val plan = LongMarchVisualPlan.plan(state(TimelinePhase.EMPTY))

        assertTrue(plan.gaps.isEmpty())
    }

    @Test
    fun `14 同状态两次推导计划结果相等 确定性`() {
        val source = state(
            TimelinePhase.READY,
            segments = listOf(segment("确定性")),
            gaps = listOf(MarchGap(afterSegmentId = "确定性")),
        )

        assertEquals(LongMarchVisualPlan.plan(source), LongMarchVisualPlan.plan(source))
    }

    @Test
    fun `15 缺口列表两次读取内容相等 不可变`() {
        val gaps = listOf(MarchGap(afterSegmentId = "一"), MarchGap(afterSegmentId = "二"))
        val first = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps)).gaps
        val second = LongMarchVisualPlan.plan(state(TimelinePhase.READY, gaps = gaps)).gaps

        assertEquals(first, second)
        assertEquals(2, first.size)
    }
}
