package io.legado.app.core.ink

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [InkStrokeSampler] 落墨轨迹采样状态机单测（纯 JVM，只用 org.junit，不引 Android / ui 类型）。
 *
 * 覆盖：正常采样、间距抽稀、时间间隔抽稀、时间倒退拒绝、NaN / Inf 拒绝、超点数拒绝并保留已采点、
 * 抬笔后追加被拒、重复抬笔幂等、单点抬笔、笔宽随速度下降、零速度钳制、空轨迹、停顿超时、
 * 压感越界、未起笔移动、超时事件、确定性、非法配置。每条用例标注「改坏哪条生产规则会让它红」；
 * 断言均为可失败断言，禁 `assertTrue(true)` 式空转。坐标 / 宽度断言带 delta，不只断点数。
 */
class InkStrokeSamplerTest {

    /** 数值比对容差：Double 笔宽算术推导允许的误差带。 */
    private val delta = 1e-6

    /** 夹具快捷构造移动触点；压感缺省取中位 0.5。 */
    private fun move(x: Float, y: Float, ts: Long, pressure: Float = 0.5f): StrokeEvent.Move =
        StrokeEvent.Move(x = x, y = y, timestampMs = ts, pressure = pressure)

    /** 按事件序列推进状态机；配置可覆写。 */
    private fun run(
        events: List<StrokeEvent>,
        config: StrokeConfig = StrokeConfig.Default,
    ): StrokeState {
        var state: StrokeState = StrokeState.Idle
        for (event in events) {
            state = InkStrokeSampler.transition(state, event, config)
        }
        return state
    }

    /** 取完成态；非 [StrokeState.Completed] 时断言失败，避免空点列继续往下断。 */
    private fun requireCompleted(state: StrokeState): StrokeState.Completed {
        assertTrue("应为 Completed 完成态，实得 $state", state is StrokeState.Completed)
        return state as StrokeState.Completed
    }

    /** 取采样中态；非 [StrokeState.Sampling] 时断言失败。 */
    private fun requireSampling(state: StrokeState): StrokeState.Sampling {
        assertTrue("应为 Sampling 采样中态，实得 $state", state is StrokeState.Sampling)
        return state as StrokeState.Sampling
    }

    /** 取失败态；非 [StrokeState.Failed] 时断言失败。 */
    private fun requireFailed(state: StrokeState): StrokeState.Failed {
        assertTrue("应为 Failed 失败态，实得 $state", state is StrokeState.Failed)
        return state as StrokeState.Failed
    }

    /** 取超点数拒绝态；非 [StrokeState.OverLimit] 时断言失败。 */
    private fun requireOverLimit(state: StrokeState): StrokeState.OverLimit {
        assertTrue("应为 OverLimit 拒绝态，实得 $state", state is StrokeState.OverLimit)
        return state as StrokeState.OverLimit
    }

    /** 取超时结束态；非 [StrokeState.TimedOut] 时断言失败。 */
    private fun requireTimedOut(state: StrokeState): StrokeState.TimedOut {
        assertTrue("应为 TimedOut 超时态，实得 $state", state is StrokeState.TimedOut)
        return state as StrokeState.TimedOut
    }

    /**
     * 正常采样：起笔后三个合格触点（间距 / 间隔均达阈值）全部保留，抬笔收口为完成态。
     * 改坏准入（合格点被抽掉）会让点数不足而红。
     */
    @Test
    fun normalSampling_keepsQualifiedPoints() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(3f, 0f, 16L),
                move(6f, 0f, 32L),
                StrokeEvent.Lift,
            ),
        )
        val completed = requireCompleted(state)
        assertEquals("三个合格点应全保留", 3, completed.points.size)
        assertEquals(0f, completed.points[0].x, delta.toFloat())
        assertEquals(6f, completed.points[2].x, delta.toFloat())
        completed.points.forEach { sample ->
            assertTrue("笔宽应有限为正：${sample.width}", sample.width.isFinite() && sample.width > 0.0)
        }
    }

    /**
     * 间距抽稀：相邻点间距小于最小间距且时间间隔小于最小间隔，重复落点被丢弃；
     * 下一个拉开间距的点保留。改坏双阈值合取（只看一道）会把重复点误留而红。
     */
    @Test
    fun spacingDecimation_dropsTooCloseAndTooSoon() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(1f, 0f, 8L), // 间距 1 < 2，间隔 8 < 16 → 丢弃
                move(3f, 0f, 24L), // 间距 3 ≥ 2 → 保留
                StrokeEvent.Lift,
            ),
        )
        val completed = requireCompleted(state)
        assertEquals("近距重复点应被抽掉，留首末两点", 2, completed.points.size)
        assertEquals(0f, completed.points[0].x, delta.toFloat())
        assertEquals(3f, completed.points[1].x, delta.toFloat())
    }

    /**
     * 时间间隔抽稀：间距已拉开但间隔小于最小间隔，仍按时间闸丢弃；间隔达标后的点保留。
     * 改坏时间闸（只看间距）会把过早触点误留而红。
     */
    @Test
    fun intervalDecimation_dropsTooSoon() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(10f, 0f, 8L), // 间距 10 ≥ 2，间隔 8 < 16 → 丢弃
                move(20f, 0f, 24L), // 间隔 24 ≥ 16 → 保留
                StrokeEvent.Lift,
            ),
        )
        val completed = requireCompleted(state)
        assertEquals("过早触点应被时间闸抽掉，留首末两点", 2, completed.points.size)
        assertEquals(20f, completed.points[1].x, delta.toFloat())
    }

    /**
     * 时间倒退：新触点时间戳早于上一保留点，落 [StrokeFailureReason.TIME_REGRESSED]，
     * 已采点列原样保留。改坏单调校验（允许倒退）会红。
     */
    @Test
    fun timeRegression_rejectedWithRetainedPoints() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 100L),
                move(1f, 0f, 50L),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.TIME_REGRESSED, failed.reason)
        assertEquals("倒退前已采点应保留", 1, failed.retained.size)
        assertEquals(100L, failed.retained[0].timestampMs)
    }

    /** 坐标 NaN：非有限值落 [StrokeFailureReason.NON_FINITE_INPUT]，不进入点列。 */
    @Test
    fun nonFinite_nanCoordinateRejected() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(Float.NaN, 5f, 16L),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.NON_FINITE_INPUT, failed.reason)
        assertEquals(1, failed.retained.size)
    }

    /** 坐标 Inf：非有限值同样落 [StrokeFailureReason.NON_FINITE_INPUT]。 */
    @Test
    fun nonFinite_infiniteCoordinateRejected() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(5f, Float.POSITIVE_INFINITY, 16L),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.NON_FINITE_INPUT, failed.reason)
    }

    /** 压感 NaN：属非有限值，落 [StrokeFailureReason.NON_FINITE_INPUT]，不进压感区间闸。 */
    @Test
    fun nonFinite_nanPressureRejected() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(5f, 0f, 16L, pressure = Float.NaN),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.NON_FINITE_INPUT, failed.reason)
    }

    /**
     * 超点数拒绝：保留点列达上限后再来合格点，落 [StrokeState.OverLimit]，
     * 上限内已采点原样保留，被拒触点计入 attemptedCount。改坏上限闸（继续追加）会红。
     */
    @Test
    fun overLimit_retainsKeptPoints() {
        val capped = StrokeConfig.Default.copy(maxPoints = 2)
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(3f, 0f, 16L),
                move(6f, 0f, 32L),
            ),
            config = capped,
        )
        val overLimit = requireOverLimit(state)
        assertEquals("上限内两点应保留", 2, overLimit.retained.size)
        assertEquals(1, overLimit.attemptedCount)
    }

    /**
     * 抬笔后追加被拒：完成态再收移动触点落 [StrokeFailureReason.AFTER_LIFT]，
     * 已完成点列随失败态回显。改坏收口后禁追加（完成态继续入列）会红。
     */
    @Test
    fun appendAfterLift_rejected() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                StrokeEvent.Lift,
                move(3f, 0f, 16L),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.AFTER_LIFT, failed.reason)
        assertEquals("完成态点列应回显", 1, failed.retained.size)
    }

    /**
     * 重复抬笔幂等：完成态再收抬笔事件，回到同一完成态、点列不被二次包装或清空。
     * 改坏幂等（重复抬笔重置点列）会红。
     */
    @Test
    fun repeatedLift_isIdempotent() {
        val first = run(
            listOf(StrokeEvent.Begin, move(0f, 0f, 0L), StrokeEvent.Lift),
        )
        val completed = requireCompleted(first)
        val second = InkStrokeSampler.transition(completed, StrokeEvent.Lift)
        assertTrue("重复抬笔应仍为 Completed", second is StrokeState.Completed)
        assertEquals(completed.points.size, (second as StrokeState.Completed).points.size)
        assertEquals(completed.points[0].x, second.points[0].x, delta.toFloat())
    }

    /** 单点抬笔：只有一个触点也允许收口，完成态点列为单点，不要求两点成段。 */
    @Test
    fun singlePointLift_completesWithOnePoint() {
        val state = run(
            listOf(StrokeEvent.Begin, move(0f, 0f, 0L, pressure = 0.4f), StrokeEvent.Lift),
        )
        val completed = requireCompleted(state)
        assertEquals(1, completed.points.size)
        assertEquals(0.4f, completed.points[0].pressure, delta.toFloat())
    }

    /**
     * 笔宽随速度下降：慢速段宽度接近基准宽，快速段按速度收窄；快速点宽度小于慢速点。
     * 改坏速度反比（匀速或随速变宽）会红。
     */
    @Test
    fun width_decreasesAsSpeedIncreases() {
        val slow = requireSampling(
            run(
                listOf(
                    StrokeEvent.Begin,
                    move(0f, 0f, 0L),
                    move(3f, 0f, 1_000L), // 慢速：距离 3 / 1000ms
                ),
            ),
        )
        val fast = requireSampling(
            run(
                listOf(
                    StrokeEvent.Begin,
                    move(0f, 0f, 0L),
                    move(300f, 0f, 100L), // 快速：距离 300 / 100ms
                ),
            ),
        )
        val slowWidth = slow.points.last().width
        val fastWidth = fast.points.last().width
        assertTrue("快笔宽 $fastWidth 应小于慢笔宽 $slowWidth", fastWidth < slowWidth)
        assertTrue("慢笔宽应接近基准宽", slowWidth > StrokeConfig.Default.baseWidth * 0.9)
        assertTrue("快笔宽应明显收窄", fastWidth < StrokeConfig.Default.baseWidth * 0.8)
    }

    /**
     * 零速度钳制：首点无前置点、速度为零，钳到最慢档 → 取基准宽，不除零、不出 NaN。
     * 改坏零速度防护（首点宽度塌成 0 或出 NaN）会红。
     */
    @Test
    fun zeroSpeed_clampedToBaseWidth() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
            ),
        )
        val sampling = requireSampling(state)
        assertEquals(1, sampling.points.size)
        val width = sampling.points[0].width
        assertTrue("零速度笔宽应有限", width.isFinite())
        assertTrue("零速度笔宽应为正", width > 0.0)
        assertEquals("零速度钳到基准宽", StrokeConfig.Default.baseWidth, width, delta)
    }

    /** 空轨迹：起笔后立即抬笔，完成态点列为空表，不补默认占位点。 */
    @Test
    fun emptyTrajectory_completesWithEmptyPoints() {
        val state = run(listOf(StrokeEvent.Begin, StrokeEvent.Lift))
        val completed = requireCompleted(state)
        assertTrue("空轨迹点列应为空表", completed.points.isEmpty())
    }

    /** 未起笔即移动：落 [StrokeFailureReason.NOT_STARTED]，无已采点。 */
    @Test
    fun moveBeforeStart_rejected() {
        val state = run(listOf(move(1f, 1f, 0L)))
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.NOT_STARTED, failed.reason)
        assertTrue(failed.retained.isEmpty())
    }

    /** 未起笔即抬笔：落 [StrokeFailureReason.NOT_STARTED]。 */
    @Test
    fun liftBeforeStart_rejected() {
        val state = run(listOf(StrokeEvent.Lift))
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.NOT_STARTED, failed.reason)
    }

    /**
     * 停顿超时：相邻触点间隔超过配置间隙，落 [StrokeState.TimedOut]，超时前已采点保留，
     * 间隙如实回显。改坏超时闸（超间隔仍入列）会红。
     */
    @Test
    fun timeout_gapExceeded_endsStroke() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(3f, 0f, 3_000L), // 间隔 3000ms > 2000ms
            ),
        )
        val timedOut = requireTimedOut(state)
        assertEquals("超时前一点应保留", 1, timedOut.points.size)
        assertEquals(3_000L, timedOut.gapMs)
        assertEquals(0L, timedOut.lastTimestampMs)
    }

    /** 超时事件：采样中态收到 [StrokeEvent.Timeout] 落超时结束态，已采点列保留。 */
    @Test
    fun timeoutEvent_endsSampling() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(3f, 0f, 16L),
                StrokeEvent.Timeout(2_000L),
            ),
        )
        val timedOut = requireTimedOut(state)
        assertEquals(2, timedOut.points.size)
        assertEquals(2_000L, timedOut.lastTimestampMs + timedOut.gapMs)
    }

    /** 压感越界：压力 > 1 落 [StrokeFailureReason.PRESSURE_OUT_OF_RANGE]，不静默钳位。 */
    @Test
    fun pressureOutOfRange_rejected() {
        val state = run(
            listOf(
                StrokeEvent.Begin,
                move(0f, 0f, 0L),
                move(3f, 0f, 16L, pressure = 1.5f),
            ),
        )
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.PRESSURE_OUT_OF_RANGE, failed.reason)
        assertEquals(1, failed.retained.size)
    }

    /**
     * 确定性：同一事件序列两次推进，点列坐标 / 时刻 / 压感 / 笔宽逐点一致。
     * 引入顺序依赖或随机源会让两次结果漂移而红。
     */
    @Test
    fun deterministic_sameScriptSameOutput() {
        val script = listOf(
            StrokeEvent.Begin,
            move(0f, 0f, 0L),
            move(3f, 0f, 16L),
            move(6f, 2f, 32L),
            StrokeEvent.Lift,
        )
        val first = requireCompleted(run(script))
        val second = requireCompleted(run(script))
        assertEquals(first.points.size, second.points.size)
        first.points.forEachIndexed { index, sample ->
            assertEquals(sample.x, second.points[index].x, delta.toFloat())
            assertEquals(sample.y, second.points[index].y, delta.toFloat())
            assertEquals(sample.timestampMs, second.points[index].timestampMs)
            assertEquals(sample.pressure, second.points[index].pressure, delta.toFloat())
            assertEquals(sample.width, second.points[index].width, delta)
        }
    }

    /** 非法配置：上限 < 1 落 [StrokeFailureReason.CONFIG_INVALID]，不采纳触点。 */
    @Test
    fun configInvalid_rejected() {
        val badConfig = StrokeConfig.Default.copy(maxPoints = 0)
        val state = run(listOf(StrokeEvent.Begin, move(0f, 0f, 0L)), config = badConfig)
        val failed = requireFailed(state)
        assertEquals(StrokeFailureReason.CONFIG_INVALID, failed.reason)
    }
}
