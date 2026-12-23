package io.legado.app.core.host.shelfbalteus

import io.legado.app.core.host.shelfbalteus.ShelfbalteusEvent
import io.legado.app.core.host.shelfbalteus.ShelfbalteusMark
import io.legado.app.core.host.shelfbalteus.ShelfbalteusStage
import io.legado.app.core.host.shelfbalteus.ShelfbalteusStats
import io.legado.app.core.host.shelfbalteus.BalteusSpec
import io.legado.app.core.host.shelfbalteus.BalteusState
import kotlin.math.min

/**
 * 腰线状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，腰高与接缝数钳制、
 * 束腰折算与错台判定收口在本类，接线侧只能发事件不能就地改状态；
 * 适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① waistHeightMm 钳到 [8, 160]，越界计 clamped。
 * - ② jointCount 钳到 [1, 20]，越界计 clamped。
 * - ③ cinch = min(1, 腰高/160×0.6 + 接缝数/20×0.4)，钳到 [0, 1]。
 * - ④ jointCount % 3 == 0 时 stepped = true，计 stepped。
 * - ⑤ 同腰高同接缝重复提交幂等，计 idempotent。
 * - ⑥ 四态 Ready / Degraded（clamped / stepped）/ Empty（未设腰高）/ Failed。
 */
class ShelfbalteusHost {

    private companion object {
        /** 腰高下限（毫米，判据①）。 */
        const val WAIST_MIN = 8f

        /** 腰高上限（毫米，判据①）。 */
        const val WAIST_MAX = 160f

        /** 接缝数下限（判据②）。 */
        const val JOINT_MIN = 1

        /** 接缝数上限（判据②）。 */
        const val JOINT_MAX = 20

        /** 腰高折算分母：满束腰对应腰高 160mm（判据③）。 */
        const val WAIST_BASE = 160f

        /** 腰高项权重（判据③）。 */
        const val WAIST_WEIGHT = 0.6f

        /** 接缝数折算分母：满束腰对应 20 缝（判据③）。 */
        const val JOINT_BASE = 20f

        /** 接缝数项权重（判据③）。 */
        const val JOINT_WEIGHT = 0.4f

        /** 束腰度归一上限（判据③）。 */
        const val CINCH_MAX = 1f

        /** 错台取模除数：接缝数为 3 的倍数即错台（判据④）。 */
        const val STEP_MOD = 3
    }

    /** 当前腰线快照（不可变，外部只读）。 */
    var state: BalteusState = BalteusState(
        spec = BalteusSpec(waistHeightMm = WAIST_MIN, jointCount = JOINT_MIN),
        cinch = 0f,
        stepped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbalteusStage = ShelfbalteusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbalteusMark = ShelfbalteusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbalteusStats = ShelfbalteusStats.Empty
        private set

    /** 当前腰高（已钳制）。 */
    private var waist: Float = WAIST_MIN

    /** 当前接缝数（已钳制）。 */
    private var joints: Int = JOINT_MIN

    /** 是否已设腰高（判据⑥ Empty 口径）。 */
    private var waistKnown: Boolean = false

    /** 当前错台标记（快照回读）。 */
    private var stepped: Boolean = false

    /** 当前束腰度（快照回读）。 */
    private var cinch: Float = 0f

    /** 上一条原始腰高；用于判据⑤幂等比对。 */
    private var rawWaist: Float? = null

    /** 上一条原始接缝数；用于判据⑤幂等比对。 */
    private var rawJoints: Int? = null

    /** 降级置位：发生过 clamped / stepped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbalteusEvent): BalteusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbalteusEvent.SetWaist -> onSetWaist(event.v)
            is ShelfbalteusEvent.SetJoints -> onSetJoints(event.n)
            ShelfbalteusEvent.Reset -> onReset()
        }
    }

    private fun onSetWaist(v: Float): BalteusState {
        if (stage == ShelfbalteusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("腰高非有限值：$v")
            return state
        }

        // 判据⑤：连续同腰高同接缝幂等，早退不改状态，避免重复累加钳制 / 错台计数。
        val idempotent = rawWaist != null && rawJoints != null && rawWaist == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbalteusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < WAIST_MIN || v > WAIST_MAX
        waist = v.coerceIn(WAIST_MIN, WAIST_MAX)
        rawWaist = v
        waistKnown = true

        recompute()
        stepped = isStepped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbalteusMark.CLAMPED
            }
            stepped -> {
                // 错台归属接缝数维度：腰高事件只回读标记，不重复累计 steppedCount。
                degraded = true
                lastMark = ShelfbalteusMark.STEPPED
            }
            else -> lastMark = ShelfbalteusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetJoints(n: Int): BalteusState {
        if (stage == ShelfbalteusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设腰高时接缝数上报被拒，快照保持 Empty。
        if (!waistKnown) {
            return reject()
        }

        val idempotent = rawWaist != null && rawJoints != null && rawJoints == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbalteusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < JOINT_MIN || n > JOINT_MAX
        joints = n.coerceIn(JOINT_MIN, JOINT_MAX)
        rawJoints = n

        recompute()
        stepped = isStepped()
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbalteusMark.CLAMPED
            }
            stepped -> {
                degraded = true
                stats = stats.copy(steppedCount = stats.steppedCount + 1)
                lastMark = ShelfbalteusMark.STEPPED
            }
            else -> lastMark = ShelfbalteusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): BalteusState {
        waist = WAIST_MIN
        joints = JOINT_MIN
        waistKnown = false
        stepped = false
        cinch = 0f
        rawWaist = null
        rawJoints = null
        degraded = false
        stage = ShelfbalteusStage.Empty
        reason = null
        lastMark = ShelfbalteusMark.PLAIN
        return publish()
    }

    /** 判据③：腰高项 ×0.6 + 接缝数项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recompute() {
        val waistTerm = waist / WAIST_BASE * WAIST_WEIGHT
        val jointTerm = joints.toFloat() / JOINT_BASE * JOINT_WEIGHT
        cinch = min(CINCH_MAX, (waistTerm + jointTerm).coerceIn(0f, CINCH_MAX))
    }

    /** 判据④：接缝数为 3 的倍数判错台。 */
    private fun isStepped(): Boolean {
        return joints % STEP_MOD == 0
    }

    private fun refreshStage() {
        if (stage == ShelfbalteusStage.Failed) {
            return
        }
        stage = when {
            !waistKnown -> ShelfbalteusStage.Empty
            degraded -> ShelfbalteusStage.Degraded
            else -> ShelfbalteusStage.Ready
        }
    }

    private fun reject(): BalteusState {
        lastMark = ShelfbalteusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfbalteusStage.Failed
        lastMark = ShelfbalteusMark.INVALID
        stats = stats.copy(failedCount = stats.failedCount + 1)
    }

    private fun publish(): BalteusState {
        state = BalteusState(
            spec = BalteusSpec(waistHeightMm = waist, jointCount = joints),
            cinch = cinch,
            stepped = stepped,
        )
        return state
    }
}
