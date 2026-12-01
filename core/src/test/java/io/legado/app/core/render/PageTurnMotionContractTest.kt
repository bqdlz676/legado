package io.legado.app.core.render

import io.legado.app.core.render.PageTurnMotionContract.MotionFrame
import io.legado.app.core.render.PageTurnMotionContract.MotionOutcome
import io.legado.app.core.render.PageTurnMotionContract.Phase
import io.legado.app.core.render.PageTurnMotionContract.SpringParams
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * 竖排翻页动画相位与曲线契约单测（纯 JVM，不依赖 Android / Compose 运行时）。
 *
 * 锁定口径：REST → PRESSING → DRAGGING → SETTLING → COMPLETED / CANCELLED 状态机；
 * 松手按 0.5 阈值吸附完成或回弹；弹簧四支闭式求解；时间倒流、初速非有限、刚度 ≤ 0、
 * 阻尼比 < 0、非法相位转移各有独立 Rejected 分支；位移超页夹取 [0,1]；同输入两次求解
 * 逐位相等；静止帧不产生推进。
 */
class PageTurnMotionContractTest {

    private fun frame(phase: Phase, progress: Double, velocity: Double = 0.0): MotionFrame =
        MotionFrame(
            phase = phase,
            direction = PageTurnMotionContract.Contract.directionOf(velocity),
            progress = progress,
            velocity = velocity,
        )

    private fun spring(
        stiffness: Double = 220.0,
        dampingRatio: Double = 0.75,
        initialVelocity: Double = 0.0,
    ) = SpringParams(stiffness, dampingRatio, initialVelocity)

    private fun requireAdvanced(outcome: MotionOutcome): MotionOutcome.Advanced {
        assertTrue("应逐帧推进成功，实得 $outcome", outcome is MotionOutcome.Advanced)
        return outcome as MotionOutcome.Advanced
    }

    private fun requireRejected(outcome: MotionOutcome): MotionOutcome.Rejected {
        assertTrue("应落 Rejected，实得 $outcome", outcome is MotionOutcome.Rejected)
        return outcome as MotionOutcome.Rejected
    }

    @Test
    fun `press from rest enters pressing phase`() {
        // 按下主路径：REST 是唯一可按下的起点，迁入 PRESSING，进度 / 速度保持零。
        val advanced = requireAdvanced(
            PageTurnMotionContract.Contract.press(PageTurnMotionContract.Contract.initialFrame()),
        )
        assertEquals("按下后相位为 PRESSING", Phase.PRESSING, advanced.phase)
        assertEquals("按下进度仍为 0", 0.0, advanced.progress, 1e-9)
        assertEquals("按下速度为 0", 0.0, advanced.velocity, 1e-9)
    }

    @Test
    fun `drag advances progress and stays in dragging phase`() {
        // 拖拽主路径：PRESSING 叠加正增量进入 DRAGGING，进度累加、速度透传。
        val advanced = requireAdvanced(
            PageTurnMotionContract.Contract.drag(
                frame(Phase.PRESSING, 0.1), deltaProgress = 0.2, velocity = 1.4,
            ),
        )
        assertEquals("拖拽后相位为 DRAGGING", Phase.DRAGGING, advanced.phase)
        assertEquals("进度累加为 0.3", 0.3, advanced.progress, 1e-9)
        assertEquals("速度透传为 1.4", 1.4, advanced.velocity, 1e-9)
    }

    @Test
    fun `release past snap threshold settles completed`() {
        // 吸附完成：进度 0.6 ≥ 0.5 阈值，松手裁决 Settled(COMPLETED)。
        val outcome = PageTurnMotionContract.Contract.release(frame(Phase.DRAGGING, 0.6, 0.2))
        assertTrue("过半应吸附完成", outcome is MotionOutcome.Settled)
        assertEquals("吸附目标为 COMPLETED", Phase.COMPLETED, (outcome as MotionOutcome.Settled).to)
    }

    @Test
    fun `release below threshold rebounds cancelled`() {
        // 回弹回退：进度 0.3 < 0.5 阈值，松手裁决 Rebounded(CANCELLED)。
        val outcome = PageTurnMotionContract.Contract.release(frame(Phase.DRAGGING, 0.3, -0.2))
        assertTrue("不足半应回弹", outcome is MotionOutcome.Rebounded)
        assertEquals("回弹目标为 CANCELLED",
            Phase.CANCELLED, (outcome as MotionOutcome.Rebounded).back)
    }

    @Test
    fun `cancel from dragging yields rebounded cancelled`() {
        // 中途取消：DRAGGING 被打断，同样回 CANCELLED，但来源是取消而非阈值裁决。
        val outcome = PageTurnMotionContract.Contract.cancel(frame(Phase.DRAGGING, 0.45, 0.1))
        assertTrue("取消应回退到原页", outcome is MotionOutcome.Rebounded)
        assertEquals("取消回退目标为 CANCELLED",
            Phase.CANCELLED, (outcome as MotionOutcome.Rebounded).back)
    }

    @Test
    fun `direction follows velocity sign forward backward neutral`() {
        // 方向只认速度符号：正 → FORWARD，负 → BACKWARD，零 → NEUTRAL；不绑定左右手势。
        val contract = PageTurnMotionContract.Contract
        assertEquals("正速度为下翻", PageTurnMotionContract.TurnDirection.FORWARD,
            contract.directionOf(2.0))
        assertEquals("负速度为上翻", PageTurnMotionContract.TurnDirection.BACKWARD,
            contract.directionOf(-1.5))
        assertEquals("零速为中性", PageTurnMotionContract.TurnDirection.NEUTRAL,
            contract.directionOf(0.0))
        val advanced = requireAdvanced(
            PageTurnMotionContract.Contract.drag(
                frame(Phase.PRESSING, 0.2), deltaProgress = 0.1, velocity = 2.0,
            ),
        )
        assertTrue("拖拽正速度方向为 FORWARD",
            contract.directionOf(advanced.velocity) == PageTurnMotionContract.TurnDirection.FORWARD)
    }

    @Test
    fun `spring converges to completed target at large time`() {
        // 弹簧收敛：整定段 1 秒后余量与速度均低于 epsilon，落 Settled(COMPLETED)。
        val outcome = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.6), spring(), Phase.COMPLETED, t = 1.0,
        )
        assertTrue("长时整定应收敛到完成", outcome is MotionOutcome.Settled)
        assertEquals("收敛目标 COMPLETED", Phase.COMPLETED,
            (outcome as MotionOutcome.Settled).to)
    }

    @Test
    fun `rebound spring converges back to zero`() {
        // 回弹收敛：从 0.3 向 0 整定，长时后落 Rebounded(CANCELLED)。
        val outcome = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(), Phase.CANCELLED, t = 1.0,
        )
        assertTrue("回弹长时应收敛到原页", outcome is MotionOutcome.Rebounded)
        assertEquals("回弹目标 CANCELLED", Phase.CANCELLED,
            (outcome as MotionOutcome.Rebounded).back)
    }

    @Test
    fun `early settle moves offset toward target`() {
        // 整定初期：偏移朝目标减小（不反弹、不发散），进度仍落在 [0,1]。
        val advanced = requireAdvanced(
            PageTurnMotionContract.Contract.settle(
                frame(Phase.SETTLING, 0.3), spring(), Phase.CANCELLED, t = 0.05,
            ),
        )
        assertTrue("初期进度朝 0 回落", advanced.progress < 0.3)
        assertTrue("进度未越下界", advanced.progress >= 0.0)
        assertTrue("进度未越上界", advanced.progress <= 1.0)
    }

    @Test
    fun `negative or non finite time is rejected`() {
        // 时间闸：t < 0 轨迹无解；t 为 NaN / ±Infinity 在非有限时间上无解，均落 Rejected。
        val negative = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(), Phase.CANCELLED, t = -0.01,
        )
        val nan = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(), Phase.CANCELLED, t = Double.NaN,
        )
        val inf = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(), Phase.CANCELLED, t = Double.POSITIVE_INFINITY,
        )
        assertTrue("负时间应拒绝", negative is MotionOutcome.Rejected)
        assertTrue("NaN 时刻应拒绝", nan is MotionOutcome.Rejected)
        assertTrue("Inf 时刻应拒绝", inf is MotionOutcome.Rejected)
        assertTrue("理由须说明时间倒流",
            (negative as MotionOutcome.Rejected).reason.contains("时间倒流"))
    }

    @Test
    fun `non finite initial velocity is rejected`() {
        // 初速非有限：NaN / ±Infinity 参与弹簧求解无意义，落 Rejected，不兜底为 0。
        val nan = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3),
            spring(initialVelocity = Double.NaN), Phase.CANCELLED, t = 0.1,
        )
        val inf = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3),
            spring(initialVelocity = Double.NEGATIVE_INFINITY), Phase.CANCELLED, t = 0.1,
        )
        assertTrue("NaN 初速应拒绝", nan is MotionOutcome.Rejected)
        assertTrue("Inf 初速应拒绝", inf is MotionOutcome.Rejected)
        assertTrue("理由须点明初速",
            (nan as MotionOutcome.Rejected).reason.contains("初速"))
    }

    @Test
    fun `zero or negative stiffness is rejected`() {
        // 刚度闸：k = 0 无回复力，k < 0 弹簧反向推斥，方程发散；均落 Rejected。
        val zero = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(stiffness = 0.0), Phase.CANCELLED, t = 0.1,
        )
        val negative = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.3), spring(stiffness = -5.0), Phase.CANCELLED, t = 0.1,
        )
        assertTrue("零刚度应拒绝", zero is MotionOutcome.Rejected)
        assertTrue("负刚度应拒绝", negative is MotionOutcome.Rejected)
        assertTrue("理由须点明刚度",
            (zero as MotionOutcome.Rejected).reason.contains("刚度"))
    }

    @Test
    fun `negative damping ratio is rejected`() {
        // 阻尼比闸：ζ < 0 向系统注能，轨迹发散；落 Rejected，不就近夹紧到 0。
        val rejected = requireRejected(
            PageTurnMotionContract.Contract.settle(
                frame(Phase.SETTLING, 0.3), spring(dampingRatio = -0.1),
                Phase.CANCELLED, t = 0.1,
            ),
        )
        assertTrue("理由须点明阻尼比", rejected.reason.contains("阻尼比"))
    }

    @Test
    fun `displacement beyond page is clamped to bounds`() {
        // 位移超页：越过 1 夹到 1，越过 0 夹到 0；夹取即边界处置，不判越界拒绝。
        val over = requireAdvanced(
            PageTurnMotionContract.Contract.drag(
                frame(Phase.PRESSING, 0.9), deltaProgress = 0.5, velocity = 1.0,
            ),
        )
        val under = requireAdvanced(
            PageTurnMotionContract.Contract.drag(
                frame(Phase.PRESSING, 0.1), deltaProgress = -0.5, velocity = -1.0,
            ),
        )
        assertEquals("越过页缘夹到 1", 1.0, over.progress, 1e-9)
        assertEquals("退过页缘夹到 0", 0.0, under.progress, 1e-9)
    }

    @Test
    fun `illegal phase transition is rejected`() {
        // 非法转移：终态再按下、静止态松手、活动相位复位，均落 Rejected，不静默回退。
        requireRejected(PageTurnMotionContract.Contract.press(frame(Phase.COMPLETED, 1.0)))
        requireRejected(
            PageTurnMotionContract.Contract.release(PageTurnMotionContract.Contract.initialFrame()),
        )
        requireRejected(PageTurnMotionContract.Contract.dismiss(frame(Phase.DRAGGING, 0.4)))
    }

    @Test
    fun `repeated calls with same input are deterministic`() {
        // 确定性：纯函数同输入两次求解，相位 / 进度 / 速度逐项相等，不夹带随机 / 时序因素。
        val first = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.55), spring(), Phase.COMPLETED, t = 0.25,
        )
        val second = PageTurnMotionContract.Contract.settle(
            frame(Phase.SETTLING, 0.55), spring(), Phase.COMPLETED, t = 0.25,
        )
        assertEquals("两次求解结果相等", first, second)
    }

    @Test
    fun `rest frame holds zero progress and velocity`() {
        // 静止态无推进：初始帧进度 / 速度为零、方向中性；对 REST 发起整定属非法转移，
        // 不会产出任何非零进度。
        val rest = PageTurnMotionContract.Contract.initialFrame()
        assertEquals("静止相位", Phase.REST, rest.phase)
        assertEquals("静止进度 0", 0.0, rest.progress, 1e-9)
        assertEquals("静止速度 0", 0.0, rest.velocity, 1e-9)
        assertEquals("静止方向中性", PageTurnMotionContract.TurnDirection.NEUTRAL, rest.direction)
        requireRejected(
            PageTurnMotionContract.Contract.settle(rest, spring(), Phase.COMPLETED, t = 0.1),
        )
    }
}
