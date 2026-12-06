package io.legado.app.core.host.readingpavement

import io.legado.app.core.host.readingpavement.PavementSpec
import io.legado.app.core.host.readingpavement.PavementState
import io.legado.app.core.host.readingpavement.ReadingpavementEvent
import io.legado.app.core.host.readingpavement.ReadingpavementMark
import io.legado.app.core.host.readingpavement.ReadingpavementStage
import io.legado.app.core.host.readingpavement.ReadingpavementStats
import kotlin.math.min

/**
 * 阅读铺地状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，缝宽 / 摩擦钳制、
 * 安稳度折算与打滑判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① jointWidthMm 钳到 [0, 20]，越界计 clamped。
 * - ② frictionCoef 钳到 [0.1, 1]，越界计 clamped。
 * - ③ steadiness = min(1, frictionCoef × 0.8 + (1 − jointWidthMm/20) × 0.2)，钳到 [0, 1]。
 * - ④ frictionCoef < 0.35 时 slippery=true，计 slippery。
 * - ⑤ 同缝宽同摩擦幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / slippery）/ Empty（未设缝宽）/ Failed。
 */
class ReadingpavementHost {

    private companion object {
        /** 缝宽下限（判据①）。 */
        const val JOINT_MIN = 0f

        /** 缝宽上限（判据①）。 */
        const val JOINT_MAX = 20f

        /** 摩擦下限（判据②）。 */
        const val FRICTION_MIN = 0.1f

        /** 摩擦上限（判据②）。 */
        const val FRICTION_MAX = 1f

        /** 缝宽项满档基准（判据③）。 */
        const val JOINT_BASE = 20f

        /** 摩擦项权重（判据③）。 */
        const val FRICTION_WEIGHT = 0.8f

        /** 缝宽项权重（判据③）。 */
        const val JOINT_WEIGHT = 0.2f

        /** 安稳度下限（判据③）。 */
        const val STEADINESS_MIN = 0f

        /** 安稳度上限（判据③）。 */
        const val STEADINESS_MAX = 1f

        /** 打滑摩擦闸门：严格小于才打滑（判据④）。 */
        const val SLIP_FRICTION_MAX = 0.35f
    }

    /** 当前铺地快照（不可变，外部只读）。 */
    var state: PavementState = PavementState(
        spec = PavementSpec(jointWidthMm = 0f, frictionCoef = 0f),
        steadiness = 0f,
        slippery = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ReadingpavementStage = ReadingpavementStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ReadingpavementMark = ReadingpavementMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ReadingpavementStats = ReadingpavementStats.Empty
        private set

    /** 当前缝宽（已钳制）。 */
    private var joint: Float = 0f

    /** 当前摩擦（已钳制）。 */
    private var friction: Float = 0f

    /** 是否已设缝宽（判据⑥ Empty 口径）。 */
    private var jointKnown: Boolean = false

    /** 是否已设摩擦；摩擦未设前不按低摩擦误判打滑。 */
    private var frictionKnown: Boolean = false

    /** 当前打滑标记（快照回读）。 */
    private var slippery: Boolean = false

    /** 当前安稳度（快照回读）。 */
    private var steadiness: Float = 0f

    /** 上一条原始缝宽；用于判据⑤幂等比对。 */
    private var rawJoint: Float? = null

    /** 上一条原始摩擦；用于判据⑤幂等比对。 */
    private var rawFriction: Float? = null

    /** 降级置位：发生过 clamped / slippery 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ReadingpavementEvent): PavementState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ReadingpavementEvent.SetJoint -> onSetJoint(event.w)
            is ReadingpavementEvent.SetFriction -> onSetFriction(event.f)
            ReadingpavementEvent.Reset -> onReset()
        }
    }

    private fun onSetJoint(a: Float): PavementState {
        if (stage == ReadingpavementStage.Failed) {
            return reject()
        }
        if (a.isNaN() || a.isInfinite()) {
            fail("缝宽非有限值：$a")
            return state
        }
        jointKnown = true

        // 判据⑤：连续同缝宽同摩擦幂等，早退不改状态，避免重复累加打滑 / 钳制计数。
        val idempotent = rawJoint != null && rawJoint == a &&
            rawFriction != null && rawFriction == friction
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpavementMark.IDEMPOTENT
            return publish()
        }

        val clamped = a < JOINT_MIN || a > JOINT_MAX
        joint = a.coerceIn(JOINT_MIN, JOINT_MAX)
        rawJoint = a
        rawFriction = friction

        recomputeSteadiness()
        slippery = frictionKnown && friction < SLIP_FRICTION_MAX
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpavementMark.CLAMPED
            }
            slippery -> {
                degraded = true
                stats = stats.copy(slipperyCount = stats.slipperyCount + 1)
                lastMark = ReadingpavementMark.SLIPPERY
            }
            else -> lastMark = ReadingpavementMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFriction(f: Float): PavementState {
        if (stage == ReadingpavementStage.Failed) {
            return reject()
        }
        // 判据⑥：未设缝宽时摩擦上报被拒，快照保持 Empty。
        if (!jointKnown) {
            return reject()
        }
        if (f.isNaN() || f.isInfinite()) {
            fail("摩擦非有限值：$f")
            return state
        }

        // 判据⑤：连续同摩擦同缝宽幂等，早退不改状态。
        val idempotent = rawJoint != null && rawFriction != null && rawFriction == f
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ReadingpavementMark.IDEMPOTENT
            return publish()
        }

        val clamped = f < FRICTION_MIN || f > FRICTION_MAX
        friction = f.coerceIn(FRICTION_MIN, FRICTION_MAX)
        frictionKnown = true
        rawFriction = f

        recomputeSteadiness()
        slippery = friction < SLIP_FRICTION_MAX
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ReadingpavementMark.CLAMPED
            }
            slippery -> {
                degraded = true
                stats = stats.copy(slipperyCount = stats.slipperyCount + 1)
                lastMark = ReadingpavementMark.SLIPPERY
            }
            else -> lastMark = ReadingpavementMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PavementState {
        joint = 0f
        friction = 0f
        jointKnown = false
        frictionKnown = false
        slippery = false
        steadiness = 0f
        rawJoint = null
        rawFriction = null
        degraded = false
        stage = ReadingpavementStage.Empty
        reason = null
        lastMark = ReadingpavementMark.PLAIN
        return publish()
    }

    /** 判据③：摩擦项 ×0.8 + 缝宽项 ×0.2，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeSteadiness() {
        val frictionPart = friction * FRICTION_WEIGHT
        val jointPart = (1f - joint / JOINT_BASE) * JOINT_WEIGHT
        val rawSteadiness = frictionPart + jointPart
        steadiness = min(STEADINESS_MAX, rawSteadiness.coerceIn(STEADINESS_MIN, STEADINESS_MAX))
    }

    private fun refreshStage() {
        if (stage == ReadingpavementStage.Failed) {
            return
        }
        stage = when {
            !jointKnown -> ReadingpavementStage.Empty
            degraded -> ReadingpavementStage.Degraded
            else -> ReadingpavementStage.Ready
        }
    }

    private fun reject(): PavementState {
        lastMark = ReadingpavementMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ReadingpavementStage.Failed
        lastMark = ReadingpavementMark.INVALID
    }

    private fun publish(): PavementState {
        state = PavementState(
            spec = PavementSpec(jointWidthMm = joint, frictionCoef = friction),
            steadiness = steadiness,
            slippery = slippery,
        )
        return state
    }
}
