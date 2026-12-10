package io.legado.app.core.host.shelfplumb

import io.legado.app.core.host.shelfplumb.PlumbSpec
import io.legado.app.core.host.shelfplumb.PlumbState
import io.legado.app.core.host.shelfplumb.ShelfplumbEvent
import io.legado.app.core.host.shelfplumb.ShelfplumbMark
import io.legado.app.core.host.shelfplumb.ShelfplumbStage
import io.legado.app.core.host.shelfplumb.ShelfplumbStats

/**
 * 书架铅垂状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，偏差 / 柱高钳制、
 * 垂直度折算与校正判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① deviationMm 钳到 [0, 30]，越界计 clamped。
 * - ② columnHeightMm 钳到 [600, 2400]，越界计 clamped。
 * - ③ verticality = min(1, (1 - deviationMm / 30) × 0.7 + columnHeightMm / 2400 × 0.3)，钳到 [0, 1]。
 * - ④ verticality < 0.5 时 needsCorrection=true，计 needsCorrection。
 * - ⑤ 同 deviation+height 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needsCorrection）/ Empty（未设偏差）/ Failed。
 */
class ShelfplumbHost {

    private companion object {
        /** 偏差下限（判据①）。 */
        const val DEVIATION_MIN = 0f

        /** 偏差上限（判据①）。 */
        const val DEVIATION_MAX = 30f

        /** 柱高下限（判据②）。 */
        const val HEIGHT_MIN = 600f

        /** 柱高上限（判据②）。 */
        const val HEIGHT_MAX = 2400f

        /** 偏差折算权重（判据③）。 */
        const val DEVIATION_WEIGHT = 0.7f

        /** 柱高折算权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.3f

        /** 柱高基准：2400mm 时柱高比为 1（判据③）。 */
        const val HEIGHT_BASE = 2400f

        /** 垂直度下限（判据③）。 */
        const val VERTICALITY_MIN = 0f

        /** 垂直度上限（判据③）。 */
        const val VERTICALITY_MAX = 1f

        /** 校正阈值：垂直度严格小于该值判需校正（判据④）。 */
        const val CORRECTION_THRESHOLD = 0.5f
    }

    /** 当前铅垂快照（不可变，外部只读）。 */
    var state: PlumbState = PlumbState(
        spec = PlumbSpec(deviationMm = 0f, columnHeightMm = 0f),
        verticality = 0f,
        needsCorrection = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfplumbStage = ShelfplumbStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfplumbMark = ShelfplumbMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfplumbStats = ShelfplumbStats.Empty
        private set

    /** 当前偏差（已钳制）。 */
    private var deviationMm: Float = 0f

    /** 当前柱高（已钳制）。 */
    private var columnHeightMm: Float = 0f

    /** 是否已设偏差（判据⑥ Empty 口径）。 */
    private var deviationKnown: Boolean = false

    /** 当前需校正标记（快照回读）。 */
    private var needsCorrection: Boolean = false

    /** 当前垂直度（快照回读）。 */
    private var verticality: Float = 0f

    /** 上一条原始偏差；用于判据⑤幂等比对。 */
    private var rawDeviation: Float? = null

    /** 上一条原始柱高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 降级置位：发生过 clamped / needsCorrection 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfplumbEvent): PlumbState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfplumbEvent.SetDeviation -> onSetDeviation(event.d)
            is ShelfplumbEvent.SetHeight -> onSetHeight(event.h)
            ShelfplumbEvent.Reset -> onReset()
        }
    }

    private fun onSetDeviation(d: Float): PlumbState {
        if (stage == ShelfplumbStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("偏差非有限值：$d")
            return state
        }
        deviationKnown = true

        // 判据⑤：连续同偏差同柱高幂等，早退不改状态，避免重复累加校正 / 钳制计数。
        val idempotent = rawDeviation != null && rawDeviation == d && rawHeight != null && rawHeight == columnHeightMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplumbMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DEVIATION_MIN || d > DEVIATION_MAX
        deviationMm = d.coerceIn(DEVIATION_MIN, DEVIATION_MAX)
        rawDeviation = d
        rawHeight = columnHeightMm

        val wasCorrection = needsCorrection
        recomputeVerticality()
        needsCorrection = verticality < CORRECTION_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfplumbMark.CLAMPED
            }
            needsCorrection && !wasCorrection -> {
                degraded = true
                stats = stats.copy(needsCorrectionCount = stats.needsCorrectionCount + 1)
                lastMark = ShelfplumbMark.NEEDS_CORRECTION
            }
            needsCorrection -> lastMark = ShelfplumbMark.NEEDS_CORRECTION
            else -> lastMark = ShelfplumbMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetHeight(h: Float): PlumbState {
        if (stage == ShelfplumbStage.Failed) {
            return reject()
        }
        // 判据⑥：未设偏差时柱高上报被拒，快照保持 Empty。
        if (!deviationKnown) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("柱高非有限值：$h")
            return state
        }

        // 判据⑤：连续同柱高同偏差幂等，早退不改状态。
        val idempotent = rawDeviation != null && rawDeviation == deviationMm && rawHeight != null && rawHeight == h
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfplumbMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < HEIGHT_MIN || h > HEIGHT_MAX
        columnHeightMm = h.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = h

        val wasCorrection = needsCorrection
        recomputeVerticality()
        needsCorrection = verticality < CORRECTION_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfplumbMark.CLAMPED
            }
            needsCorrection && !wasCorrection -> {
                degraded = true
                stats = stats.copy(needsCorrectionCount = stats.needsCorrectionCount + 1)
                lastMark = ShelfplumbMark.NEEDS_CORRECTION
            }
            needsCorrection -> lastMark = ShelfplumbMark.NEEDS_CORRECTION
            else -> lastMark = ShelfplumbMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): PlumbState {
        deviationMm = 0f
        columnHeightMm = 0f
        deviationKnown = false
        needsCorrection = false
        verticality = 0f
        rawDeviation = null
        rawHeight = null
        degraded = false
        stage = ShelfplumbStage.Empty
        reason = null
        lastMark = ShelfplumbMark.PLAIN
        return publish()
    }

    /** 判据③：垂直度 = min(1, (1 - 偏差/30)×0.7 + 柱高/2400×0.3)，再钳到 [0, 1]。 */
    private fun recomputeVerticality() {
        val deviationPart = (1f - deviationMm / DEVIATION_MAX) * DEVIATION_WEIGHT
        val heightPart = columnHeightMm / HEIGHT_BASE * HEIGHT_WEIGHT
        val rawValue = deviationPart + heightPart
        verticality = rawValue.coerceIn(VERTICALITY_MIN, VERTICALITY_MAX)
    }

    private fun refreshStage() {
        if (stage == ShelfplumbStage.Failed) {
            return
        }
        stage = when {
            !deviationKnown -> ShelfplumbStage.Empty
            degraded -> ShelfplumbStage.Degraded
            else -> ShelfplumbStage.Ready
        }
    }

    private fun reject(): PlumbState {
        lastMark = ShelfplumbMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfplumbStage.Failed
        lastMark = ShelfplumbMark.INVALID
    }

    private fun publish(): PlumbState {
        state = PlumbState(
            spec = PlumbSpec(deviationMm = deviationMm, columnHeightMm = columnHeightMm),
            verticality = verticality,
            needsCorrection = needsCorrection,
        )
        return state
    }
}
