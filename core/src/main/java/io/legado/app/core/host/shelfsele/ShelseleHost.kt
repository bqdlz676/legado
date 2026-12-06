package io.legado.app.core.host.shelfsele

import kotlin.math.min

/**
 * 月牙饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，开口角钳制、
 * 咬合节奏折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① openingAngleDeg 钳到 [20, 180]，越界计 clamped。
 * - ② arcDepthMm 钳到 [2, 40]，越界计 clamped。
 * - ③ bite = min(1, 开口角/180×0.5 + 弧深/40×0.5)，钳到 [0, 1]。
 * - ④ openingAngleDeg > 140 时 lopsided=true，计 lopsided。
 * - ⑤ 同角同深幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / lopsided）/ Empty（未设开口角）/ Failed。
 */
class ShelseleHost {

    private companion object {
        /** 开口角下限（判据①）。 */
        const val ANGLE_MIN = 20

        /** 开口角上限（判据①）。 */
        const val ANGLE_MAX = 180

        /** 开口角折算基准：满咬合对应开口角 180 度（判据③）。 */
        const val ANGLE_BASE = 180f

        /** 弧深下限（判据②）。 */
        const val DEPTH_MIN = 2f

        /** 弧深上限（判据②）。 */
        const val DEPTH_MAX = 40f

        /** 弧深折算基准：满咬合对应弧深 40mm（判据③）。 */
        const val DEPTH_BASE = 40f

        /** 开口角项权重（判据③）。 */
        const val ANGLE_WEIGHT = 0.5f

        /** 弧深项权重（判据③）。 */
        const val DEPTH_WEIGHT = 0.5f

        /** 咬合节奏归一上限（判据③）。 */
        const val BITE_MAX = 1f

        /** 失衡闸门：开口角严格大于 140 度判失衡（判据④）。 */
        const val LOPSIDED_GATE = 140
    }

    /** 当前月牙饰快照（不可变，外部只读）。 */
    var state: SeleState = SeleState(
        spec = SeleSpec(openingAngleDeg = 0, arcDepthMm = 0f),
        bite = 0f,
        lopsided = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelseleStage = ShelseleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelseleMark = ShelseleMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelseleStats = ShelseleStats.Empty
        private set

    /** 当前开口角（已钳制）。 */
    private var angle: Int = 0

    /** 当前弧深（已钳制）。 */
    private var depth: Float = 0f

    /** 是否已设开口角（判据⑥ Empty 口径）。 */
    private var angleKnown: Boolean = false

    /** 是否已设弧深；未设前不触发失衡回读，避免空数据误报。 */
    private var depthKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var lopsided: Boolean = false

    /** 当前咬合节奏（快照回读）。 */
    private var bite: Float = 0f

    /** 上一条原始开口角；用于判据⑤幂等比对。 */
    private var rawAngle: Int? = null

    /** 上一条原始弧深；用于判据⑤幂等比对。 */
    private var rawDepth: Float? = null

    /** 降级置位：发生过 clamped / lopsided 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelseleEvent): SeleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelseleEvent.SetAngle -> onSetAngle(event.n)
            is ShelseleEvent.SetDepth -> onSetDepth(event.v)
            ShelseleEvent.Reset -> onReset()
        }
    }

    private fun onSetAngle(n: Int): SeleState {
        if (stage == ShelseleStage.Failed) {
            return reject()
        }
        angleKnown = true

        // 判据⑤：连续同角同深幂等，早退不改状态，避免重复累加失衡 / 钳制计数。
        val idempotent = rawAngle != null && rawAngle == n && rawDepth != null && rawDepth == depth
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelseleMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < ANGLE_MIN || n > ANGLE_MAX
        angle = n.coerceIn(ANGLE_MIN, ANGLE_MAX)
        rawAngle = n
        rawDepth = depth

        recomputeBite()
        // 失衡由开口角闸门判定：弧深事件只回读快照标记，不重复累计失衡计数，避免同态双计。
        lopsided = angle > LOPSIDED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelseleMark.CLAMPED
            }
            lopsided -> {
                degraded = true
                stats = stats.copy(lopsidedCount = stats.lopsidedCount + 1)
                lastMark = ShelseleMark.LOPSIDED
            }
            else -> lastMark = ShelseleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetDepth(v: Float): SeleState {
        if (stage == ShelseleStage.Failed) {
            return reject()
        }
        // 判据⑥：未设开口角时弧深上报被拒，快照保持 Empty。
        if (!angleKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("弧深非有限值：$v")
            return state
        }
        depthKnown = true

        // 判据⑤：连续同深同角幂等，早退不改状态。
        val idempotent = rawDepth != null && rawDepth == v && rawAngle != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelseleMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DEPTH_MIN || v > DEPTH_MAX
        depth = v.coerceIn(DEPTH_MIN, DEPTH_MAX)
        rawDepth = v

        recomputeBite()
        lopsided = angle > LOPSIDED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelseleMark.CLAMPED
        } else {
            lastMark = ShelseleMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：咬合 = min(1, 开口角/180×0.5 + 弧深/40×0.5)，再钳到 [0, 1]。 */
    private fun recomputeBite() {
        val anglePart = angle.toFloat() / ANGLE_BASE * ANGLE_WEIGHT
        val depthPart = depth / DEPTH_BASE * DEPTH_WEIGHT
        val rawBite = anglePart + depthPart
        bite = min(BITE_MAX, rawBite.coerceIn(0f, BITE_MAX))
    }

    private fun onReset(): SeleState {
        angle = 0
        depth = 0f
        angleKnown = false
        depthKnown = false
        lopsided = false
        bite = 0f
        rawAngle = null
        rawDepth = null
        degraded = false
        stage = ShelseleStage.Empty
        reason = null
        lastMark = ShelseleMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelseleStage.Failed) {
            return
        }
        stage = when {
            !angleKnown -> ShelseleStage.Empty
            degraded -> ShelseleStage.Degraded
            else -> ShelseleStage.Ready
        }
    }

    private fun reject(): SeleState {
        lastMark = ShelseleMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelseleStage.Failed
        lastMark = ShelseleMark.INVALID
    }

    private fun publish(): SeleState {
        state = SeleState(
            spec = SeleSpec(openingAngleDeg = angle, arcDepthMm = depth),
            bite = bite,
            lopsided = lopsided,
        )
        return state
    }
}
