package io.legado.app.ui.rss

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [RssFoldTimingPlanner] 与 [RssFoldTimingState] / [RssFoldTimingSample] 纯状态机单测。
 *
 * 覆盖：起新展开 / 折叠、零与负时长拒绝、目标进度越界（>1 / <0 / NaN）拒绝、同组重复触发拒绝、
 * 打断空闲拒绝、区间内采样、区间外采样（早于起始 / 晚于结束）、未登记组采样、非法曲线名拒绝、
 * 回弹系数越界拒绝、打断从当前进度反向重定向、落位邻域收口、快速甩动强制重定向、已落位组采样、
 * 外缓动中段系数、双组独立、空白组键拒绝、拒绝态留前快照、区间外打断拒绝。
 * 每个 sealed 分支与每条拒绝码至少一条断言；本件不跑编译，红绿只认云端 CI；断言均为可失败断言。
 */
class RssFoldTimingPlannerTest {

    private fun idle(settled: Map<String, Float> = emptyMap()): RssFoldTimingState =
        RssFoldTimingState.Idle(settled)

    private fun linearConfig(durationMs: Long = 200L) =
        RssFoldTimingConfig(durationMs = durationMs, easing = RssFoldTimingEasing.LINEAR, overshoot = 0f)

    private fun runningOf(state: RssFoldTimingState): RssFoldTimingState.Running =
        state as RssFoldTimingState.Running

    private fun rejectedOf(state: RssFoldTimingState): RssFoldTimingState.Rejected =
        state as RssFoldTimingState.Rejected

    @Test
    fun `start expand schedules running record from zero to expanded`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val running = runningOf(result)
        val record = running.active["tech"]
        assertNotNull(record)
        assertEquals(0f, record!!.fromProgress, 0f)
        assertEquals(1f, record.toProgress, 0f)
        assertEquals(200L, record.durationMs)
        assertTrue(running.settled.isEmpty())
    }

    @Test
    fun `start collapse schedules record from expanded to collapsed`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(mapOf("tech" to 1f)),
            groupKey = "tech",
            targetProgress = 0f,
            startMs = 0L,
            config = linearConfig(),
        )

        val record = runningOf(result).active["tech"]
        assertNotNull(record)
        assertEquals(1f, record!!.fromProgress, 0f)
        assertEquals(0f, record.toProgress, 0f)
        assertFalse(runningOf(result).settled.containsKey("tech"))
    }

    @Test
    fun `zero duration rejected as nonPositive`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(durationMs = 0L),
        )

        val rejected = rejectedOf(result)
        assertEquals(RssFoldTimingRejectReason.DURATION_NON_POSITIVE, rejected.reason)
    }

    @Test
    fun `negative duration rejected as nonPositive`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(durationMs = -50L),
        )

        assertEquals(
            RssFoldTimingRejectReason.DURATION_NON_POSITIVE,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `target above one rejected outOfRange`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1.2f,
            startMs = 0L,
            config = linearConfig(),
        )

        assertEquals(
            RssFoldTimingRejectReason.TARGET_OUT_OF_RANGE,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `target below zero rejected outOfRange`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = -0.2f,
            startMs = 0L,
            config = linearConfig(),
        )

        assertEquals(
            RssFoldTimingRejectReason.TARGET_OUT_OF_RANGE,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `nan target rejected outOfRange`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = Float.NaN,
            startMs = 0L,
            config = linearConfig(),
        )

        assertEquals(
            RssFoldTimingRejectReason.TARGET_OUT_OF_RANGE,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `repeated trigger on same group rejected`() {
        val first = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val second = RssFoldTimingPlanner.start(
            state = first,
            groupKey = "tech",
            targetProgress = 0f,
            startMs = 10L,
            config = linearConfig(),
        )

        assertEquals(
            RssFoldTimingRejectReason.REPEATED_TRIGGER,
            rejectedOf(second).reason,
        )
    }

    @Test
    fun `interrupt idle group rejected`() {
        val result = RssFoldTimingPlanner.interrupt(
            state = idle(),
            groupKey = "tech",
            redirectToProgress = 0f,
            atMs = 10L,
            velocityPxPerSec = 0f,
        )

        assertEquals(
            RssFoldTimingRejectReason.INTERRUPT_WHEN_IDLE,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `sample inside interval returns eased progress`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val sample = RssFoldTimingPlanner.sample(started, "tech", 100L)

        assertTrue(sample is RssFoldTimingSample.Sampled)
        val sampled = sample as RssFoldTimingSample.Sampled
        assertEquals(0.5f, sampled.progress, 1e-6f)
        assertEquals(0.5f, sampled.fraction, 1e-6f)
    }

    @Test
    fun `sample before start lands BeforeStart`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 100L,
            config = linearConfig(),
        )

        val sample = RssFoldTimingPlanner.sample(started, "tech", 40L)

        assertTrue(sample is RssFoldTimingSample.BeforeStart)
        assertEquals(100L, (sample as RssFoldTimingSample.BeforeStart).startMs)
    }

    @Test
    fun `sample after end lands AfterEnd`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val sample = RssFoldTimingPlanner.sample(started, "tech", 260L)

        assertTrue(sample is RssFoldTimingSample.AfterEnd)
        assertEquals(200L, (sample as RssFoldTimingSample.AfterEnd).endMs)
    }

    @Test
    fun `sample unknown group lands UnknownGroup`() {
        val sample = RssFoldTimingPlanner.sample(idle(), "missing", 10L)

        assertTrue(sample is RssFoldTimingSample.UnknownGroup)
        assertEquals("missing", (sample as RssFoldTimingSample.UnknownGroup).groupKey)
    }

    @Test
    fun `unknown easing name rejected invalidEasing`() {
        val result = RssFoldTimingPlanner.startWithName(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            easingName = "spring-bounce",
            durationMs = 200L,
            overshoot = 0f,
        )

        assertEquals(
            RssFoldTimingRejectReason.INVALID_EASING,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `overshoot above one rejected invalidEasing`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = RssFoldTimingConfig(200L, RssFoldTimingEasing.OVERSHOOT, 1.5f),
        )

        assertEquals(
            RssFoldTimingRejectReason.INVALID_EASING,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `negative overshoot rejected invalidEasing`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = RssFoldTimingConfig(200L, RssFoldTimingEasing.OVERSHOOT, -0.1f),
        )

        assertEquals(
            RssFoldTimingRejectReason.INVALID_EASING,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `interrupt redirects from current progress toward new target`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val redirected = RssFoldTimingPlanner.interrupt(
            state = started,
            groupKey = "tech",
            redirectToProgress = 0f,
            atMs = 100L,
            velocityPxPerSec = 0f,
        )

        val record = runningOf(redirected).active["tech"]
        assertNotNull(record)
        assertEquals(0.5f, record!!.fromProgress, 1e-6f)
        assertEquals(0f, record.toProgress, 0f)
        assertEquals(100L, record.startMs)
    }

    @Test
    fun `near target interrupt snaps to settled without new record`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val settled = RssFoldTimingPlanner.interrupt(
            state = started,
            groupKey = "tech",
            redirectToProgress = 0.9f,
            atMs = 190L,
            velocityPxPerSec = 0f,
        )

        val running = runningOf(settled)
        assertTrue(running.active.isEmpty())
        assertEquals(0.9f, running.settled["tech"]!!, 1e-6f)
    }

    @Test
    fun `fast fling forces redirect despite near target`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val redirected = RssFoldTimingPlanner.interrupt(
            state = started,
            groupKey = "tech",
            redirectToProgress = 0.9f,
            atMs = 190L,
            velocityPxPerSec = RssFoldTimingLimits.FLING_VELOCITY_PX_PER_SEC,
        )

        val record = runningOf(redirected).active["tech"]
        assertNotNull(record)
        assertEquals(0.9f, record!!.toProgress, 1e-6f)
        assertTrue(record.fromProgress > 0.9f)
    }

    @Test
    fun `sample settled group returns settled progress`() {
        val state = idle(mapOf("tech" to 0.4f))

        val sample = RssFoldTimingPlanner.sample(state, "tech", 10L)

        assertTrue(sample is RssFoldTimingSample.Sampled)
        assertEquals(0.4f, (sample as RssFoldTimingSample.Sampled).progress, 1e-6f)
    }

    @Test
    fun `ease out midpoint coefficient sits above linear midpoint`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = RssFoldTimingConfig(200L, RssFoldTimingEasing.EASE_OUT, 0f),
        )

        val sample = RssFoldTimingPlanner.sample(started, "tech", 100L)

        val sampled = sample as RssFoldTimingSample.Sampled
        assertEquals(0.75f, sampled.progress, 1e-6f)
        assertTrue(sampled.progress > 0.5f)
    }

    @Test
    fun `two groups schedule independently`() {
        val first = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )
        val second = RssFoldTimingPlanner.start(
            state = first,
            groupKey = "news",
            targetProgress = 0f,
            startMs = 0L,
            config = linearConfig(),
        )

        val running = runningOf(second)
        assertEquals(2, running.active.size)
        assertNotNull(running.active["tech"])
        assertNotNull(running.active["news"])
    }

    @Test
    fun `blank group key rejected`() {
        val result = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "   ",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        assertEquals(
            RssFoldTimingRejectReason.BLANK_GROUP_KEY,
            rejectedOf(result).reason,
        )
    }

    @Test
    fun `rejected state keeps previous snapshot`() {
        val previous = idle(mapOf("tech" to 0.3f))
        val result = RssFoldTimingPlanner.start(
            state = previous,
            groupKey = "tech",
            targetProgress = 2f,
            startMs = 0L,
            config = linearConfig(),
        )

        val rejected = rejectedOf(result)
        assertNotNull(rejected.previous)
        assertEquals(previous, rejected.previous)
    }

    @Test
    fun `interrupt outside interval rejected as idle`() {
        val started = RssFoldTimingPlanner.start(
            state = idle(),
            groupKey = "tech",
            targetProgress = 1f,
            startMs = 0L,
            config = linearConfig(),
        )

        val result = RssFoldTimingPlanner.interrupt(
            state = started,
            groupKey = "tech",
            redirectToProgress = 0f,
            atMs = 300L,
            velocityPxPerSec = 0f,
        )

        assertEquals(
            RssFoldTimingRejectReason.INTERRUPT_WHEN_IDLE,
            rejectedOf(result).reason,
        )
    }
}
