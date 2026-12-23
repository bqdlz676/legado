package io.legado.app.core.host.inksoot

import kotlin.math.min

/**
 * 松烟墨状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，纯度 / 次数钳制、
 * 黑度折算与发灰判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① lampblackRatio 钳到 [0, 1]，越界计 clamped。
 * - ② poundCount 钳到 [0, 300]，越界计 clamped。
 * - ③ blackness = min(1, 纯度×0.7 + 次数/300×0.3)，钳到 [0, 1]。
 * - ④ poundCount < 30 时 ashed=true，计 ashed。
 * - ⑤ 同纯度同次数幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / ashed）/ Empty（未设烟料）/ Failed。
 */
class InksootHost {

    private companion object {
        /** 纯度下限（判据①）。 */
        const val RATIO_MIN = 0f

        /** 纯度上限（判据①）。 */
        const val RATIO_MAX = 1f

        /** 纯度项权重（判据③）。 */
        const val RATIO_WEIGHT = 0.7f

        /** 次数下限（判据②）。 */
        const val POUND_MIN = 0

        /** 次数上限（判据②）。 */
        const val POUND_MAX = 300

        /** 次数折算基准：300 次时次数项为 1（判据③）。 */
        const val POUND_BASE = 300f

        /** 次数项权重（判据③）。 */
        const val POUND_WEIGHT = 0.3f

        /** 黑度归一下限（判据③）。 */
        const val BLACKNESS_MIN = 0f

        /** 黑度归一上限（判据③）。 */
        const val BLACKNESS_MAX = 1f

        /** 发灰闸门：次数严格小于 30 判发灰（判据④）。 */
        const val ASHED_GATE = 30
    }

    /** 当前松烟墨快照（不可变，外部只读）。 */
    var state: SootState = SootState(
        spec = SootSpec(lampblackRatio = 0f, poundCount = 0),
        blackness = 0f,
        ashed = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: InksootStage = InksootStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: InksootMark = InksootMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: InksootStats = InksootStats.Empty
        private set

    /** 当前烟料纯度（已钳制）。 */
    private var ratio: Float = 0f

    /** 当前捣练次数（已钳制）。 */
    private var pounds: Int = 0

    /** 是否已设烟料（判据⑥ Empty 口径）。 */
    private var ratioKnown: Boolean = false

    /** 是否已设次数；未设前不触发发灰标记，避免空数据误报。 */
    private var poundsKnown: Boolean = false

    /** 当前发灰标记（快照回读）。 */
    private var ashed: Boolean = false

    /** 当前黑度沉着（快照回读）。 */
    private var blackness: Float = 0f

    /** 上一条原始纯度；用于判据⑤幂等比对。 */
    private var rawRatio: Float? = null

    /** 上一条原始次数；用于判据⑤幂等比对。 */
    private var rawPounds: Int? = null

    /** 降级置位：发生过 clamped / ashed 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: InksootEvent): SootState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is InksootEvent.SetLampblack -> onSetLampblack(event.v)
            is InksootEvent.SetPounds -> onSetPounds(event.n)
            InksootEvent.Reset -> onReset()
        }
    }

    private fun onSetLampblack(v: Float): SootState {
        if (stage == InksootStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("烟料纯度非有限值：$v")
            return state
        }
        ratioKnown = true

        // 判据⑤：连续同纯度同次数幂等，早退不改状态，避免重复累加发灰 / 钳制计数。
        val idempotent = rawRatio != null && rawRatio == v && rawPounds != null && rawPounds == pounds
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksootMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < RATIO_MIN || v > RATIO_MAX
        ratio = v.coerceIn(RATIO_MIN, RATIO_MAX)
        rawRatio = v
        rawPounds = pounds

        recomputeBlackness()
        // 发灰由次数闸门判定：纯度事件只回读快照标记，不重复累计发灰计数，避免同态双计。
        ashed = poundsKnown && pounds < ASHED_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = InksootMark.CLAMPED
        } else {
            lastMark = InksootMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetPounds(n: Int): SootState {
        if (stage == InksootStage.Failed) {
            return reject()
        }
        // 判据⑥：未设烟料时次数上报被拒，快照保持 Empty。
        if (!ratioKnown) {
            return reject()
        }
        poundsKnown = true

        // 判据⑤：连续同次数同纯度幂等，早退不改状态。
        val idempotent = rawRatio != null && rawPounds != null && rawPounds == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = InksootMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < POUND_MIN || n > POUND_MAX
        pounds = n.coerceIn(POUND_MIN, POUND_MAX)
        rawPounds = n

        recomputeBlackness()
        ashed = pounds < ASHED_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = InksootMark.CLAMPED
            }
            ashed -> {
                degraded = true
                stats = stats.copy(ashedCount = stats.ashedCount + 1)
                lastMark = InksootMark.ASHED
            }
            else -> lastMark = InksootMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：黑度 = min(1, 纯度×0.7 + 次数/300×0.3)，再钳到 [0, 1]。 */
    private fun recomputeBlackness() {
        val ratioPart = ratio * RATIO_WEIGHT
        val poundPart = pounds.toFloat() / POUND_BASE * POUND_WEIGHT
        val rawBlackness = ratioPart + poundPart
        blackness = min(BLACKNESS_MAX, rawBlackness.coerceIn(BLACKNESS_MIN, BLACKNESS_MAX))
    }

    private fun onReset(): SootState {
        ratio = 0f
        pounds = 0
        ratioKnown = false
        poundsKnown = false
        ashed = false
        blackness = 0f
        rawRatio = null
        rawPounds = null
        degraded = false
        stage = InksootStage.Empty
        reason = null
        lastMark = InksootMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == InksootStage.Failed) {
            return
        }
        stage = when {
            !ratioKnown -> InksootStage.Empty
            degraded -> InksootStage.Degraded
            else -> InksootStage.Ready
        }
    }

    private fun reject(): SootState {
        lastMark = InksootMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = InksootStage.Failed
        lastMark = InksootMark.INVALID
    }

    private fun publish(): SootState {
        state = SootState(
            spec = SootSpec(lampblackRatio = ratio, poundCount = pounds),
            blackness = blackness,
            ashed = ashed,
        )
        return state
    }
}
