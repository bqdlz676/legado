package io.legado.app.core.host.shelfabacus

import kotlin.math.min

/**
 * 书架柱顶板状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，板宽钳制、
 * 承托余量折算与翘曲判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① plateSpanMm 钳到 [80, 400]，越界计 clamped。
 * - ② eaveMm 钳到 [0, 120]，越界计 clamped。
 * - ③ bearing = min(1, 板宽/400×0.6 + 出檐/120×0.4)，钳到 [0, 1]。
 * - ④ eaveMm > 90 时 warped=true，计 warped。
 * - ⑤ 同板宽同出檐幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / warped）/ Empty（未设板宽）/ Failed。
 */
class ShelfabacusHost {

    private companion object {
        /** 板宽下限（判据①）。 */
        const val SPAN_MIN = 80f

        /** 板宽上限（判据①）。 */
        const val SPAN_MAX = 400f

        /** 出檐下限（判据②）。 */
        const val EAVE_MIN = 0f

        /** 出檐上限（判据②）。 */
        const val EAVE_MAX = 120f

        /** 板宽折算分母：满承托余量对应板宽 400mm（判据③）。 */
        const val SPAN_BASE = 400f

        /** 出檐折算分母：满承托余量对应出檐 120mm（判据③）。 */
        const val EAVE_BASE = 120f

        /** 板宽权重（判据③）。 */
        const val SPAN_WEIGHT = 0.6f

        /** 出檐权重（判据③）。 */
        const val EAVE_WEIGHT = 0.4f

        /** 承托余量归一上限（判据③）。 */
        const val BEARING_MAX = 1f

        /** 翘曲阈值：出檐严格大于该值判翘曲（判据④）。 */
        const val WARP_THRESHOLD = 90f
    }

    /** 当前顶板快照（不可变，外部只读）。 */
    var state: AbacusState = AbacusState(
        spec = AbacusSpec(plateSpanMm = 0f, eaveMm = 0f),
        bearing = 0f,
        warped = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfabacusStage = ShelfabacusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfabacusMark = ShelfabacusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfabacusStats = ShelfabacusStats.Empty
        private set

    /** 当前板宽（已钳制）。 */
    private var spanMm: Float = 0f

    /** 当前出檐（已钳制）。 */
    private var eaveMm: Float = 0f

    /** 是否已设板宽（判据⑥ Empty 口径）。 */
    private var spanKnown: Boolean = false

    /** 当前翘曲标记（快照回读）。 */
    private var warped: Boolean = false

    /** 当前承托余量（快照回读）。 */
    private var bearing: Float = 0f

    /** 上一条原始板宽；用于判据⑤幂等比对。 */
    private var rawSpan: Float? = null

    /** 上一条原始出檐；用于判据⑤幂等比对。 */
    private var rawEave: Float? = null

    /** 降级置位：发生过 clamped / warped 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfabacusEvent): AbacusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfabacusEvent.SetSpan -> onSetSpan(event.s)
            is ShelfabacusEvent.SetEave -> onSetEave(event.e)
            ShelfabacusEvent.Reset -> onReset()
        }
    }

    private fun onSetSpan(s: Float): AbacusState {
        if (stage == ShelfabacusStage.Failed) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("板宽非有限值：$s")
            return state
        }
        spanKnown = true

        // 判据⑤：连续同板宽同出檐幂等，早退不改状态，避免重复累加翘曲 / 钳制计数。
        val idempotent = rawSpan != null && rawSpan == s && rawEave != null && rawEave == eaveMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfabacusMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SPAN_MIN || s > SPAN_MAX
        spanMm = s.coerceIn(SPAN_MIN, SPAN_MAX)
        rawSpan = s
        rawEave = eaveMm

        recomputeBearing()
        warped = eaveMm > WARP_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfabacusMark.CLAMPED
            }
            warped -> {
                degraded = true
                stats = stats.copy(warpedCount = stats.warpedCount + 1)
                lastMark = ShelfabacusMark.WARPED
            }
            else -> lastMark = ShelfabacusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetEave(e: Float): AbacusState {
        if (stage == ShelfabacusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设板宽时出檐上报被拒，快照保持 Empty。
        if (!spanKnown) {
            return reject()
        }

        // 判据⑤：连续同出檐同板宽幂等，早退不改状态。
        val idempotent = rawSpan != null && rawEave != null && rawEave == e
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfabacusMark.IDEMPOTENT
            return publish()
        }

        val clamped = e < EAVE_MIN || e > EAVE_MAX
        eaveMm = e.coerceIn(EAVE_MIN, EAVE_MAX)
        rawEave = e

        recomputeBearing()
        warped = eaveMm > WARP_THRESHOLD
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfabacusMark.CLAMPED
            }
            warped -> {
                degraded = true
                stats = stats.copy(warpedCount = stats.warpedCount + 1)
                lastMark = ShelfabacusMark.WARPED
            }
            else -> lastMark = ShelfabacusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): AbacusState {
        spanMm = 0f
        eaveMm = 0f
        spanKnown = false
        warped = false
        bearing = 0f
        rawSpan = null
        rawEave = null
        degraded = false
        stage = ShelfabacusStage.Empty
        reason = null
        lastMark = ShelfabacusMark.PLAIN
        return publish()
    }

    /** 判据③：承托余量 = min(1, 板宽/400×0.6 + 出檐/120×0.4)，再钳到 [0, 1]。 */
    private fun recomputeBearing() {
        val spanRatio = spanMm / SPAN_BASE
        val eaveRatio = eaveMm / EAVE_BASE
        val raw = spanRatio * SPAN_WEIGHT + eaveRatio * EAVE_WEIGHT
        bearing = min(BEARING_MAX, raw.coerceIn(0f, BEARING_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfabacusStage.Failed) {
            return
        }
        stage = when {
            !spanKnown -> ShelfabacusStage.Empty
            degraded -> ShelfabacusStage.Degraded
            else -> ShelfabacusStage.Ready
        }
    }

    private fun reject(): AbacusState {
        lastMark = ShelfabacusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfabacusStage.Failed
        lastMark = ShelfabacusMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): AbacusState {
        state = AbacusState(
            spec = AbacusSpec(plateSpanMm = spanMm, eaveMm = eaveMm),
            bearing = bearing,
            warped = warped,
        )
        return state
    }
}
