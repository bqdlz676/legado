package io.legado.app.core.host.shelfhip

import io.legado.app.core.host.shelfhip.HipSpec
import io.legado.app.core.host.shelfhip.HipState
import io.legado.app.core.host.shelfhip.ShelfhipEvent
import io.legado.app.core.host.shelfhip.ShelfhipMark
import io.legado.app.core.host.shelfhip.ShelfhipStage
import io.legado.app.core.host.shelfhip.ShelfhipStats
import kotlin.math.min

/**
 * 书架脊木状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，厚 / 长钳制、
 * 抗弯折算与分段判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① hipThicknessMm 钳到 [8, 50]，越界计 clamped。
 * - ② totalLengthMm 钳到 [600, 3600]，越界计 clamped。
 * - ③ bendResist = min(1, hipThicknessMm/50 × 0.6 + (1 − totalLengthMm/3600) × 0.4)，钳到 [0, 1]。
 * - ④ bendResist < 0.35 时 needsSegment=true，计 needsSegment。
 * - ⑤ 同厚同长幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / needsSegment）/ Empty（未设脊木厚）/ Failed。
 */
class ShelfhipHost {

    private companion object {
        /** 厚度下限（判据①）。 */
        const val THICK_MIN = 8f

        /** 厚度上限（判据①）。 */
        const val THICK_MAX = 50f

        /** 全长下限（判据②）。 */
        val LENGTH_MIN = 600f

        /** 全长上限（判据②）。 */
        val LENGTH_MAX = 3600f

        /** 厚度满档除数（判据③）。 */
        const val THICK_DIV = 50f

        /** 全长满档除数（判据③）。 */
        val LENGTH_DIV = 3600f

        /** 厚度项权重（判据③）。 */
        const val THICK_WEIGHT = 0.6f

        /** 全长项权重（判据③）。 */
        const val LENGTH_WEIGHT = 0.4f

        /** 抗弯度下限（判据③）。 */
        const val RESIST_MIN = 0f

        /** 抗弯度上限（判据③）。 */
        const val RESIST_MAX = 1f

        /** 分段闸门：严格小于才需分段（判据④）。 */
        const val SEGMENT_GATE = 0.35f
    }

    /** 当前脊木快照（不可变，外部只读）。 */
    var state: HipState = HipState(
        spec = HipSpec(hipThicknessMm = 0f, totalLengthMm = 0f),
        bendResist = 0f,
        needsSegment = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfhipStage = ShelfhipStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfhipMark = ShelfhipMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfhipStats = ShelfhipStats.Empty
        private set

    /** 当前厚度（已钳制）。 */
    private var thickness: Float = 0f

    /** 当前全长（已钳制）。 */
    private var length: Float = 0f

    /** 是否已设脊木厚（判据⑥ Empty 口径）。 */
    private var thickKnown: Boolean = false

    /** 当前分段标记（快照回读）。 */
    private var needsSegment: Boolean = false

    /** 当前抗弯度（快照回读）。 */
    private var bendResist: Float = 0f

    /** 上一条原始厚度；用于判据⑤幂等比对。 */
    private var rawThick: Float? = null

    /** 上一条原始全长；用于判据⑤幂等比对。 */
    private var rawLen: Float? = null

    /** 降级置位：发生过 clamped / needsSegment 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 分段边沿记忆：仅 false→true 新进入分段累计 segmentCount，延续态后续事件只回读不重复累计。 */
    private var wasSegment: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfhipEvent): HipState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfhipEvent.SetThickness -> onSetThickness(event.t)
            is ShelfhipEvent.SetLength -> onSetLength(event.l)
            ShelfhipEvent.Reset -> onReset()
        }
    }

    private fun onSetThickness(t: Float): HipState {
        if (stage == ShelfhipStage.Failed) {
            return reject()
        }
        if (t.isNaN() || t.isInfinite()) {
            fail("脊木厚非有限值：$t")
            return state
        }
        thickKnown = true

        // 判据⑤：连续同厚同长幂等，早退不改状态，避免重复累加分段 / 钳制计数。
        val idempotent = rawThick != null && rawThick == t && rawLen != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhipMark.IDEMPOTENT
            return publish()
        }

        val clamped = t < THICK_MIN || t > THICK_MAX
        thickness = t.coerceIn(THICK_MIN, THICK_MAX)
        rawThick = t

        recomputeResist()
        needsSegment = bendResist < SEGMENT_GATE
        if (needsSegment) degraded = true
        if (needsSegment && !wasSegment) {
            stats = stats.copy(segmentCount = stats.segmentCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfhipMark.CLAMPED
            }
            needsSegment -> lastMark = ShelfhipMark.NEEDS_SEGMENT
            else -> lastMark = ShelfhipMark.PLAIN
        }
        wasSegment = needsSegment
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetLength(l: Float): HipState {
        if (stage == ShelfhipStage.Failed) {
            return reject()
        }
        // 判据⑥：未设脊木厚时全长上报被拒，快照保持 Empty。
        if (!thickKnown) {
            return reject()
        }
        if (l.isNaN() || l.isInfinite()) {
            fail("全长非有限值：$l")
            return state
        }

        // 判据⑤：连续同长同厚幂等，早退不改状态。
        val idempotent = rawThick != null && rawLen != null && rawLen == l
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfhipMark.IDEMPOTENT
            return publish()
        }

        val clamped = l < LENGTH_MIN || l > LENGTH_MAX
        length = l.coerceIn(LENGTH_MIN, LENGTH_MAX)
        rawLen = l

        recomputeResist()
        needsSegment = bendResist < SEGMENT_GATE
        if (needsSegment) degraded = true
        if (needsSegment && !wasSegment) {
            stats = stats.copy(segmentCount = stats.segmentCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfhipMark.CLAMPED
            }
            needsSegment -> lastMark = ShelfhipMark.NEEDS_SEGMENT
            else -> lastMark = ShelfhipMark.PLAIN
        }
        wasSegment = needsSegment
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): HipState {
        thickness = 0f
        length = 0f
        thickKnown = false
        needsSegment = false
        bendResist = 0f
        rawThick = null
        rawLen = null
        wasSegment = false
        degraded = false
        stage = ShelfhipStage.Empty
        reason = null
        lastMark = ShelfhipMark.PLAIN
        return publish()
    }

    /** 判据③：厚度项 ×0.6 + 全长项 ×0.4，再 min(1, …) 并钳到 [0, 1]。 */
    private fun recomputeResist() {
        val thickPart = thickness / THICK_DIV * THICK_WEIGHT
        val lenPart = (1f - length / LENGTH_DIV) * LENGTH_WEIGHT
        val rawResist = thickPart + lenPart
        bendResist = min(RESIST_MAX, rawResist.coerceIn(RESIST_MIN, RESIST_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfhipStage.Failed) {
            return
        }
        stage = when {
            !thickKnown -> ShelfhipStage.Empty
            degraded -> ShelfhipStage.Degraded
            else -> ShelfhipStage.Ready
        }
    }

    private fun reject(): HipState {
        lastMark = ShelfhipMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfhipStage.Failed
        lastMark = ShelfhipMark.INVALID
    }

    private fun publish(): HipState {
        state = HipState(
            spec = HipSpec(hipThicknessMm = thickness, totalLengthMm = length),
            bendResist = bendResist,
            needsSegment = needsSegment,
        )
        return state
    }
}
