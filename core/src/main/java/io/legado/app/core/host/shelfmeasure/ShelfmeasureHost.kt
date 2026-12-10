package io.legado.app.core.host.shelfmeasure

import io.legado.app.core.host.shelfmeasure.MeasureSpec
import io.legado.app.core.host.shelfmeasure.MeasureState
import io.legado.app.core.host.shelfmeasure.ShelfmeasureEvent
import io.legado.app.core.host.shelfmeasure.ShelfmeasureMark
import io.legado.app.core.host.shelfmeasure.ShelfmeasureStage
import io.legado.app.core.host.shelfmeasure.ShelfmeasureStats
import kotlin.math.max

/**
 * 书架侧板刻度量尺状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，层高钳制、
 * 步距折算与拥挤判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① tierHeightDp 钳到 [60, 400]，越界计 clamped。
 * - ② bookCount < 0 钳到 0，越界计 clamped。
 * - ③ tickStep = max(8, tierHeightDp / (bookCount + 1))，再钳到 [8, tierHeightDp]。
 * - ④ tickStep < 14 时 crowded=true，计 crowded。
 * - ⑤ 同 tier+count 幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / crowded）/ Empty（未设层高）/ Failed。
 */
class ShelfmeasureHost {

    private companion object {
        /** 层高下限（判据①）。 */
        const val TIER_MIN = 60f

        /** 层高上限（判据①）。 */
        const val TIER_MAX = 400f

        /** 刻度步距下限（判据③）。 */
        const val STEP_MIN = 8f

        /** 拥挤阈值：步距小于该值判拥挤（判据④）。 */
        const val CROWDED_STEP = 14f
    }

    /** 当前量尺快照（不可变，外部只读）。 */
    var state: MeasureState = MeasureState(
        spec = MeasureSpec(tierHeightDp = 0f, bookCount = 0),
        tickStep = 0f,
        crowded = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfmeasureStage = ShelfmeasureStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfmeasureMark = ShelfmeasureMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfmeasureStats = ShelfmeasureStats.Empty
        private set

    /** 当前层高（已钳制）。 */
    private var tierHeightDp: Float = 0f

    /** 当前书数（已钳制）。 */
    private var bookCount: Int = 0

    /** 是否已设层高（判据⑥ Empty 口径）。 */
    private var tierKnown: Boolean = false

    /** 当前拥挤标记（快照回读）。 */
    private var crowded: Boolean = false

    /** 当前刻度步距（快照回读）。 */
    private var tickStep: Float = 0f

    /** 上一条原始层高；用于判据⑤幂等比对。 */
    private var rawTier: Float? = null

    /** 上一条原始书数；用于判据⑤幂等比对。 */
    private var rawCount: Int? = null

    /** 降级置位：发生过 clamped / crowded 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 拥挤边沿记忆：仅 false→true 新进入拥挤累计 crowdedCount，延续态后续事件只回读不重复累计。 */
    private var wasCrowded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfmeasureEvent): MeasureState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfmeasureEvent.SetTier -> onSetTier(event.h)
            is ShelfmeasureEvent.DataReady -> onDataReady(event.n)
            ShelfmeasureEvent.Reset -> onReset()
        }
    }

    private fun onSetTier(h: Float): MeasureState {
        if (stage == ShelfmeasureStage.Failed) {
            return reject()
        }
        if (h.isNaN() || h.isInfinite()) {
            fail("层高非有限值：$h")
            return state
        }
        tierKnown = true

        // 判据⑤：连续同层高同书数幂等，早退不改状态，避免重复累加拥挤 / 钳制计数。
        val idempotent = rawTier != null && rawTier == h && rawCount != null && rawCount == bookCount
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmeasureMark.IDEMPOTENT
            return publish()
        }

        val clamped = h < TIER_MIN || h > TIER_MAX
        tierHeightDp = h.coerceIn(TIER_MIN, TIER_MAX)
        rawTier = h
        rawCount = bookCount

        recomputeStep()
        crowded = tickStep < CROWDED_STEP
        if (crowded) degraded = true
        if (crowded && !wasCrowded) {
            stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmeasureMark.CLAMPED
            }
            crowded -> lastMark = ShelfmeasureMark.CROWDED
            else -> lastMark = ShelfmeasureMark.PLAIN
        }
        wasCrowded = crowded
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onDataReady(n: Int): MeasureState {
        if (stage == ShelfmeasureStage.Failed) {
            return reject()
        }
        // 判据⑥：未设层高时书数上报被拒，快照保持 Empty。
        if (!tierKnown) {
            return reject()
        }

        // 判据⑤：连续同书数同层高幂等，早退不改状态。
        val idempotent = rawTier != null && rawCount != null && rawCount == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfmeasureMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < 0
        bookCount = n.coerceAtLeast(0)
        rawCount = n

        recomputeStep()
        crowded = tickStep < CROWDED_STEP
        if (crowded) degraded = true
        if (crowded && !wasCrowded) {
            stats = stats.copy(crowdedCount = stats.crowdedCount + 1)
        }
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfmeasureMark.CLAMPED
            }
            crowded -> lastMark = ShelfmeasureMark.CROWDED
            else -> lastMark = ShelfmeasureMark.PLAIN
        }
        wasCrowded = crowded
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): MeasureState {
        tierHeightDp = 0f
        bookCount = 0
        tierKnown = false
        crowded = false
        tickStep = 0f
        rawTier = null
        rawCount = null
        wasCrowded = false
        degraded = false
        stage = ShelfmeasureStage.Empty
        reason = null
        lastMark = ShelfmeasureMark.PLAIN
        return publish()
    }

    /** 判据③：步距 = max(8, 层高 / (书数 + 1))，再钳到 [8, 层高]。 */
    private fun recomputeStep() {
        val denom = (bookCount + 1).toFloat()
        val rawStep = max(STEP_MIN, tierHeightDp / denom)
        tickStep = rawStep.coerceIn(STEP_MIN, tierHeightDp)
    }

    private fun refreshStage() {
        if (stage == ShelfmeasureStage.Failed) {
            return
        }
        stage = when {
            !tierKnown -> ShelfmeasureStage.Empty
            degraded -> ShelfmeasureStage.Degraded
            else -> ShelfmeasureStage.Ready
        }
    }

    private fun reject(): MeasureState {
        lastMark = ShelfmeasureMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfmeasureStage.Failed
        lastMark = ShelfmeasureMark.INVALID
    }

    private fun publish(): MeasureState {
        state = MeasureState(
            spec = MeasureSpec(tierHeightDp = tierHeightDp, bookCount = bookCount),
            tickStep = tickStep,
            crowded = crowded,
        )
        return state
    }
}
