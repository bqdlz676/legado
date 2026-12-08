package io.legado.app.core.host.springmotion

import io.legado.app.core.host.springmotion.SpringMotionEvent
import io.legado.app.core.host.springmotion.SpringMotionMark
import io.legado.app.core.host.springmotion.SpringMotionStage
import io.legado.app.core.host.springmotion.SpringMotionStats
import io.legado.app.core.host.springmotion.SpringState
import kotlin.math.abs

/**
 * 弹簧动效状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 默认参数为绸缎落下手感 180 / 22 / 1.0；未配置前停在 Empty（判据①）；
 * - [SpringMotionEvent.Configure] 对刚度 / 阻尼 / 质量双向钳制，任一越界计 clamped（判据②）；
 * - [SpringMotionEvent.Step] 半隐式欧拉：v += (-k·(x-to) - c·v)/m·dt；x += v·dt，
 *   dt 以秒计，dtMs ≤0 拒绝不积分（判据③）；
 * - |x-to|<0.5 且 |v|<2 判 settled，归位到 to、v=0，计 settled（判据④）；
 * - [SpringMotionEvent.To] 改目标时保留当前 x 与 v，不归零、不跳变，中途改向计 retarget（判据⑤）；
 * - 四态 Ready / Degraded(有 clamped) / Empty(未配置) / Failed(非法非有限输入)（判据⑥）。
 *
 * 边界兜底：帧间隔非法、目标非有限、积分溢出非有限值一律进拒绝 / Failed 支路，不抛异常、不留空白态。
 */
class SpringMotionHost {

    /** 当前状态快照（不可变，外部只读）。 */
    var state: SpringState = SpringState.Empty
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: SpringMotionStage = SpringMotionStage.Empty
        private set

    /** Failed / Degraded 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: SpringMotionMark = SpringMotionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: SpringMotionStats = SpringMotionStats.Empty
        private set

    private var spec: SpringSpec = SpringSpec.Default
    private var from: Float = 0f
    private var to: Float = 0f
    private var position: Float = 0f
    private var velocity: Float = 0f
    private var settled: Boolean = false
    private var configured: Boolean = false
    private var hasTarget: Boolean = false

    /** 收口位置容差：与目标偏差小于此值视为到位（判据④）。 */
    private val settleEpsilon: Float = 0.5f

    /** 收口速度容差：速度绝对值小于此值视为停稳（判据④）。 */
    private val settleVelocity: Float = 2f

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: SpringMotionEvent): SpringState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        lastMark = SpringMotionMark.PLAIN
        return when (event) {
            is SpringMotionEvent.Configure -> onConfigure(event.spec)
            is SpringMotionEvent.To -> onTo(event.target)
            is SpringMotionEvent.Step -> onStep(event.dtMs)
            SpringMotionEvent.Snap -> onSnap()
            SpringMotionEvent.Reset -> onReset()
        }
    }

    private fun onConfigure(raw: SpringSpec): SpringState {
        if (!raw.stiffness.isFinite() || !raw.damping.isFinite() || !raw.mass.isFinite()) {
            stage = SpringMotionStage.Failed
            reason = "弹簧参数非有限：$raw"
            lastMark = SpringMotionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        var clamped = false
        val k = raw.stiffness.coerceIn(SpringSpec.STIFFNESS_MIN, SpringSpec.STIFFNESS_MAX)
        if (k != raw.stiffness) clamped = true
        val c = raw.damping.coerceIn(SpringSpec.DAMPING_MIN, SpringSpec.DAMPING_MAX)
        if (c != raw.damping) clamped = true
        val m = raw.mass.coerceIn(SpringSpec.MASS_MIN, SpringSpec.MASS_MAX)
        if (m != raw.mass) clamped = true
        spec = SpringSpec(stiffness = k, damping = c, mass = m)
        configured = true
        if (clamped) {
            lastMark = SpringMotionMark.CLAMPED
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
        } else {
            lastMark = SpringMotionMark.PLAIN
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onTo(target: Float): SpringState {
        if (!target.isFinite()) {
            stage = SpringMotionStage.Failed
            reason = "目标位置非有限：$target"
            lastMark = SpringMotionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        from = position
        if (hasTarget) {
            lastMark = SpringMotionMark.RETARGET
            stats = stats.copy(retargetCount = stats.retargetCount + 1)
        } else {
            lastMark = SpringMotionMark.PLAIN
        }
        to = target
        hasTarget = true
        settled = false
        stage = deriveStage()
        return snapshot()
    }

    private fun onStep(dtMs: Float): SpringState {
        // 非有限帧间隔先于积分拒回：NaN / ±∞ 进入半隐式欧拉会把位移与速度染成非有限，
        // 即使下游积分溢出分支截住，Failed 快照仍会回写脏值；对齐 onTo 非有限目标的 Failed 写法。
        if (!dtMs.isFinite()) {
            stage = SpringMotionStage.Failed
            reason = "帧间隔非有限：$dtMs"
            lastMark = SpringMotionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (dtMs <= 0f) {
            lastMark = SpringMotionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        val dtSec = dtMs / 1000f
        val k = spec.stiffness
        val c = spec.damping
        val m = spec.mass
        val acceleration = (-k * (position - to) - c * velocity) / m
        velocity += acceleration * dtSec
        position += velocity * dtSec
        if (!position.isFinite() || !velocity.isFinite()) {
            stage = SpringMotionStage.Failed
            reason = "积分溢出非有限值"
            lastMark = SpringMotionMark.REJECTED
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            return snapshot()
        }
        if (abs(position - to) < settleEpsilon && abs(velocity) < settleVelocity) {
            position = to
            velocity = 0f
            settled = true
            lastMark = SpringMotionMark.SETTLED
            stats = stats.copy(settledCount = stats.settledCount + 1)
        } else {
            lastMark = SpringMotionMark.PLAIN
        }
        stage = deriveStage()
        return snapshot()
    }

    private fun onSnap(): SpringState {
        position = to
        velocity = 0f
        settled = true
        lastMark = SpringMotionMark.PLAIN
        stage = deriveStage()
        return snapshot()
    }

    private fun onReset(): SpringState {
        spec = SpringSpec.Default
        from = 0f
        to = 0f
        position = 0f
        velocity = 0f
        settled = false
        configured = false
        hasTarget = false
        reason = null
        stage = SpringMotionStage.Empty
        return snapshot()
    }

    private fun deriveStage(): SpringMotionStage {
        if (reason != null) {
            return SpringMotionStage.Failed
        }
        if (stats.clampedCount > 0) {
            return SpringMotionStage.Degraded
        }
        if (!configured) {
            return SpringMotionStage.Empty
        }
        return SpringMotionStage.Ready
    }

    private fun snapshot(): SpringState {
        state = SpringState(
            spec = spec,
            from = from,
            to = to,
            position = position,
            velocity = velocity,
            settled = settled,
        )
        return state
    }
}
