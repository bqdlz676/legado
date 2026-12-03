package io.legado.app.ui.gesture

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * [SwipeTurnJudger] 纯 JVM 单测：方向分发、距离 / 速度双阈值、纵向拖拽、六类边界与留痕。
 *
 * 只用 org.junit，不触 Android / Compose 运行时；断言落到结论类型、留痕字段与速度 / 位移
 * 数值，均可失败，禁空断言。位移 / 速度一律用 delta 断言，不断字符串包含自造常量名。
 */
class SwipeTurnJudgerTest {

    /** 默认阈值：距离 64px / 速度 0.35 px/ms，与 core 序列分类器兜底口径对齐。 */
    private val threshold = SwipeTurnJudger.DEFAULT_THRESHOLD

    /** 拼端点。 */
    private fun point(x: Double, y: Double): SwipePoint = SwipePoint(x = x, y = y)

    /** 一次裁决：起终点 + 时长 + 阈值显式传入，不读系统时钟。 */
    private fun judge(
        startX: Double,
        startY: Double,
        endX: Double,
        endY: Double,
        durationMillis: Long,
        thr: SwipeThreshold = threshold,
    ): SwipeTurnOutcome = SwipeTurnJudger.judge(
        start = point(startX, startY),
        end = point(endX, endY),
        durationMillis = durationMillis,
        threshold = thr,
    )

    /** 取前向结论留痕；非前向态直接抛 ClassCastException，假绿即被打断。 */
    private fun forwardResidue(outcome: SwipeTurnOutcome): SwipeResidue =
        (outcome as SwipeTurnOutcome.ForwardTurn).residue

    /** 取后向结论留痕；非后向态直接抛 ClassCastException。 */
    private fun backwardResidue(outcome: SwipeTurnOutcome): SwipeResidue =
        (outcome as SwipeTurnOutcome.BackwardTurn).residue

    /** 左滑达距离阈值 → 前向翻页；改坏横向方向口径（左右对调）或距离阈值即红。 */
    @Test
    fun forward_leftSwipeBeyondDistance() {
        val outcome = judge(100.0, 50.0, 30.0, 50.0, 80L)
        assertTrue(outcome is SwipeTurnOutcome.ForwardTurn)
        val residue = forwardResidue(outcome)
        assertEquals(-70.0, residue.displacementX, 0.01)
        assertEquals(0.0, residue.displacementY, 0.01)
        assertEquals(70.0, residue.distance, 0.01)
        assertEquals(70.0 / 80.0, residue.velocityPerMs, 0.01)
        assertEquals(SwipeAxis.HORIZONTAL, residue.axis)
        assertEquals(SwipeTurnDirection.FORWARD, residue.direction)
    }

    /** 右滑达距离阈值 → 后向翻页；改坏方向符号即红。 */
    @Test
    fun backward_rightSwipeBeyondDistance() {
        val outcome = judge(30.0, 50.0, 100.0, 50.0, 80L)
        assertTrue(outcome is SwipeTurnOutcome.BackwardTurn)
        val residue = backwardResidue(outcome)
        assertEquals(70.0, residue.displacementX, 0.01)
        assertEquals(70.0, residue.distance, 0.01)
        assertEquals(SwipeAxis.HORIZONTAL, residue.axis)
        assertEquals(SwipeTurnDirection.BACKWARD, residue.direction)
    }

    /** 距离不足阈值但速度够快 → 仍判前向滑动；改坏速度阈值口径会误判未过阈。 */
    @Test
    fun forward_reachedByVelocityOnly() {
        val outcome = judge(100.0, 50.0, 60.0, 50.0, 20L)
        assertTrue(outcome is SwipeTurnOutcome.ForwardTurn)
        val residue = forwardResidue(outcome)
        assertEquals(40.0, residue.distance, 0.01)
        assertEquals(40.0 / 20.0, residue.velocityPerMs, 0.01)
        assertTrue(residue.distance < threshold.distancePx)
        assertTrue(residue.velocityPerMs >= threshold.velocityPerMs)
    }

    /** 位移为负（左滑）走确定序前向，不作拒绝；符号口径改反即红。 */
    @Test
    fun negativeDisplacement_resolvesForwardDeterministically() {
        val outcome = judge(120.0, 60.0, 40.0, 60.0, 60L)
        assertTrue(outcome is SwipeTurnOutcome.ForwardTurn)
        assertTrue(forwardResidue(outcome).displacementX < 0.0)
    }

    /** 位移为正（右滑）走确定序后向；符号口径改反即红。 */
    @Test
    fun positiveDisplacement_resolvesBackwardDeterministically() {
        val outcome = judge(40.0, 60.0, 120.0, 60.0, 60L)
        assertTrue(outcome is SwipeTurnOutcome.BackwardTurn)
        assertTrue(backwardResidue(outcome).displacementX > 0.0)
    }

    /** 短拖拽：距离与速度均未达阈值 → 未过阈停留；改坏阈值口径会误判翻页。 */
    @Test
    fun belowThreshold_shortHorizontalDrag() {
        val outcome = judge(100.0, 100.0, 125.0, 100.0, 200L)
        assertTrue(outcome is SwipeTurnOutcome.BelowThreshold)
        val residue = (outcome as SwipeTurnOutcome.BelowThreshold).residue
        assertEquals(25.0, residue.distance, 0.01)
        assertTrue(residue.distance < threshold.distancePx)
        assertTrue(residue.velocityPerMs < threshold.velocityPerMs)
    }

    /** 距离与速度双不足 → 未过阈；任一达标即翻页的互斥口径改坏即红。 */
    @Test
    fun belowThreshold_bothDistanceAndVelocityUnder() {
        val outcome = judge(100.0, 100.0, 118.0, 100.0, 200L)
        assertTrue(outcome is SwipeTurnOutcome.BelowThreshold)
        val residue = (outcome as SwipeTurnOutcome.BelowThreshold).residue
        assertEquals(18.0, residue.distance, 0.01)
        assertEquals(18.0 / 200.0, residue.velocityPerMs, 0.01)
    }

    /** 纵向滑达距离阈值 → 纵向拖拽，本件不翻页；把纵向滑判成翻页即红。 */
    @Test
    fun verticalSwipe_fallsBackToVerticalDrag() {
        val outcome = judge(100.0, 50.0, 100.0, 120.0, 80L)
        assertTrue(outcome is SwipeTurnOutcome.VerticalDrag)
        val residue = (outcome as SwipeTurnOutcome.VerticalDrag).residue
        assertEquals(SwipeAxis.VERTICAL, residue.axis)
        assertEquals(0.0, residue.displacementX, 0.01)
        assertEquals(70.0, residue.displacementY, 0.01)
    }

    /** 距离阈值为 0 → 阈值非法拒绝，原值带回；静默改默认阈值即红。 */
    @Test
    fun invalidThreshold_zeroDistance() {
        val bad = SwipeThreshold(distancePx = 0.0, velocityPerMs = 0.35)
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 80L, thr = bad)
        assertTrue(outcome is SwipeTurnOutcome.InvalidThreshold)
        val rejected = outcome as SwipeTurnOutcome.InvalidThreshold
        assertEquals(0.0, rejected.threshold.distancePx, 0.01)
        assertTrue(rejected.reason.contains("距离阈值"))
    }

    /** 距离阈值为负 → 阈值非法拒绝。 */
    @Test
    fun invalidThreshold_negativeDistance() {
        val bad = SwipeThreshold(distancePx = -8.0, velocityPerMs = 0.35)
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 80L, thr = bad)
        assertTrue(outcome is SwipeTurnOutcome.InvalidThreshold)
    }

    /** 速度阈值为负 → 阈值非法拒绝。 */
    @Test
    fun invalidThreshold_negativeVelocity() {
        val bad = SwipeThreshold(distancePx = 64.0, velocityPerMs = -0.1)
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 80L, thr = bad)
        assertTrue(outcome is SwipeTurnOutcome.InvalidThreshold)
        val rejected = outcome as SwipeTurnOutcome.InvalidThreshold
        assertTrue(rejected.reason.contains("速度阈值"))
    }

    /** 距离阈值非有限（NaN）→ 阈值非法拒绝；放行进比较会产出 NaN 位移。 */
    @Test
    fun invalidThreshold_nonFiniteDistance() {
        val bad = SwipeThreshold(distancePx = Double.NaN, velocityPerMs = 0.35)
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 80L, thr = bad)
        assertTrue(outcome is SwipeTurnOutcome.InvalidThreshold)
    }

    /** 持续时间为 0 → 零时长态，不除零；把零时长当正常速度折算即红。 */
    @Test
    fun zeroDuration_rejected() {
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 0L)
        assertTrue(outcome is SwipeTurnOutcome.ZeroDuration)
        val zero = outcome as SwipeTurnOutcome.ZeroDuration
        assertEquals(0L, zero.durationMillis)
        assertTrue(zero.reason.contains("时长"))
    }

    /** 时长为负（时序倒流）→ 速度不可算；留痕速度标记不可算，不参与比较。 */
    @Test
    fun negativeDuration_velocityUnavailable() {
        val outcome = judge(100.0, 100.0, 30.0, 100.0, -10L)
        assertTrue(outcome is SwipeTurnOutcome.VelocityUnavailable)
        val unavailable = outcome as SwipeTurnOutcome.VelocityUnavailable
        assertFalse(unavailable.residue.velocityComputable)
        assertEquals(0.0, unavailable.residue.velocityPerMs, 0.01)
    }

    /** 端点坐标 NaN → 速度不可算；坐标非有限不进几何计算。 */
    @Test
    fun nonFiniteCoordinate_velocityUnavailable() {
        val outcome = judge(100.0, 100.0, Double.NaN, 100.0, 80L)
        assertTrue(outcome is SwipeTurnOutcome.VelocityUnavailable)
        val unavailable = outcome as SwipeTurnOutcome.VelocityUnavailable
        assertFalse(unavailable.residue.velocityComputable)
        assertTrue(unavailable.reason.contains("非有限"))
    }

    /** 起终点相同（位移为 0）→ 静止态，不定向、不构成滑动。 */
    @Test
    fun coincidentEndpoints_noTurn() {
        val outcome = judge(50.0, 60.0, 50.0, 60.0, 50L)
        assertTrue(outcome is SwipeTurnOutcome.CoincidentEndpoints)
        val residue = (outcome as SwipeTurnOutcome.CoincidentEndpoints).residue
        assertEquals(0.0, residue.distance, 0.01)
        assertEquals(SwipeAxis.NONE, residue.axis)
        assertEquals(SwipeTurnDirection.NEUTRAL, residue.direction)
    }

    /** 留痕回显起终点：接线层回放轨迹与单测定位都靠它；起终点被改写即红。 */
    @Test
    fun residue_echoesStartAndEnd() {
        val outcome = judge(100.0, 20.0, 40.0, 20.0, 70L)
        val residue = forwardResidue(outcome)
        assertEquals(100.0, residue.start.x, 0.01)
        assertEquals(20.0, residue.start.y, 0.01)
        assertEquals(40.0, residue.end.x, 0.01)
        assertEquals(20.0, residue.end.y, 0.01)
    }

    /** 确定性：同输入两次调用结论与留痕逐字段相等；引入时钟 / 随机数即红。 */
    @Test
    fun determinism_sameInputSameOutcome() {
        val first = judge(60.0, 80.0, 10.0, 80.0, 80L)
        val second = judge(60.0, 80.0, 10.0, 80.0, 80L)
        assertEquals(first, second)
    }

    /** 阈值非法态整体带回入参阈值，不置 `null`；静默丢弃脏阈值即红。 */
    @Test
    fun invalidThreshold_carriesOriginalThreshold() {
        val bad = SwipeThreshold(distancePx = Double.POSITIVE_INFINITY, velocityPerMs = 0.35)
        val outcome = judge(100.0, 100.0, 30.0, 100.0, 80L, thr = bad)
        assertTrue(outcome is SwipeTurnOutcome.InvalidThreshold)
        val rejected = outcome as SwipeTurnOutcome.InvalidThreshold
        assertTrue(rejected.threshold.distancePx.isInfinite())
    }
}
