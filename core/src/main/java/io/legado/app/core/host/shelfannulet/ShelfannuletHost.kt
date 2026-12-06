package io.legado.app.core.host.shelfannulet

import kotlin.math.min

/**
 * 书架小圆环饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，环数钳制、
 * 匀净折算与缺环判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ringCount 钳到 [2, 40]，越界计 clamped。
 * - ② spacingMm 钳到 [1, 24]，越界计 clamped。
 * - ③ evenness = min(1, 环数/40×0.5 + (1-间距/24)×0.5)，钳到 [0, 1]。
 * - ④ evenness < 0.25f 时 missing=true，计 missing。
 * - ⑤ 同环数同间距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / missing）/ Empty（未设环数）/ Failed。
 */
class ShelfannuletHost {

    private companion object {
        /** 环数下限（判据①）。 */
        const val RING_MIN = 2

        /** 环数上限（判据①）。 */
        const val RING_MAX = 40

        /** 间距下限（判据②）。 */
        const val SPACING_MIN = 1f

        /** 间距上限（判据②）。 */
        const val SPACING_MAX = 24f

        /** 环数折算分母：满匀净对应环数 40（判据③）。 */
        const val RING_BASE = 40f

        /** 间距折算分母：满间距对应 24mm（判据③）。 */
        const val SPACING_BASE = 24f

        /** 环数权重（判据③）。 */
        const val RING_WEIGHT = 0.5f

        /** 间距权重（判据③）。 */
        const val SPACING_WEIGHT = 0.5f

        /** 匀净归一上限（判据③）。 */
        const val EVENNESS_MAX = 1f

        /** 缺环闸门：匀净严格低于该值判缺环（判据④）。 */
        const val MISSING_GATE = 0.25f
    }

    /** 当前环饰快照（不可变，外部只读）。 */
    var state: AnnuletState = AnnuletState(
        spec = AnnuletSpec(ringCount = 0, spacingMm = 0f),
        evenness = 0f,
        missing = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfannuletStage = ShelfannuletStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfannuletMark = ShelfannuletMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfannuletStats = ShelfannuletStats.Empty
        private set

    /** 当前环数（已钳制）。 */
    private var rings: Int = 0

    /** 当前间距（已钳制）。 */
    private var spacingMm: Float = 0f

    /** 是否已设环数（判据⑥ Empty 口径）。 */
    private var ringsKnown: Boolean = false

    /** 当前缺环标记（快照回读）。 */
    private var missing: Boolean = false

    /** 当前匀净（快照回读）。 */
    private var evenness: Float = 0f

    /** 上一条原始环数；用于判据⑤幂等比对。 */
    private var rawRings: Int? = null

    /** 上一条原始间距；用于判据⑤幂等比对。 */
    private var rawSpacing: Float? = null

    /** 降级置位：发生过 clamped / missing 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfannuletEvent): AnnuletState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfannuletEvent.SetRings -> onSetRings(event.n)
            is ShelfannuletEvent.SetSpacing -> onSetSpacing(event.s)
            ShelfannuletEvent.Reset -> onReset()
        }
    }

    private fun onSetRings(n: Int): AnnuletState {
        if (stage == ShelfannuletStage.Failed) {
            return reject()
        }
        ringsKnown = true

        // 判据⑤：连续同环数同间距幂等，早退不改状态，避免重复累加缺环 / 钳制计数。
        val idempotent = rawRings != null && rawRings == n && rawSpacing != null && rawSpacing == spacingMm
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfannuletMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < RING_MIN || n > RING_MAX
        rings = n.coerceIn(RING_MIN, RING_MAX)
        rawRings = n
        rawSpacing = spacingMm

        recomputeEvenness()
        missing = evenness < MISSING_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfannuletMark.CLAMPED
            }
            missing -> {
                degraded = true
                stats = stats.copy(missingCount = stats.missingCount + 1)
                lastMark = ShelfannuletMark.MISSING
            }
            else -> lastMark = ShelfannuletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpacing(s: Float): AnnuletState {
        if (stage == ShelfannuletStage.Failed) {
            return reject()
        }
        // 判据⑥：未设环数时间距上报被拒，快照保持 Empty。
        if (!ringsKnown) {
            return reject()
        }
        if (s.isNaN() || s.isInfinite()) {
            fail("间距非有限值：$s")
            return state
        }

        // 判据⑤：连续同间距同环数幂等，早退不改状态。
        val idempotent = rawRings != null && rawSpacing != null && rawSpacing == s
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfannuletMark.IDEMPOTENT
            return publish()
        }

        val clamped = s < SPACING_MIN || s > SPACING_MAX
        spacingMm = s.coerceIn(SPACING_MIN, SPACING_MAX)
        rawSpacing = s

        recomputeEvenness()
        missing = evenness < MISSING_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfannuletMark.CLAMPED
            }
            missing -> {
                degraded = true
                stats = stats.copy(missingCount = stats.missingCount + 1)
                lastMark = ShelfannuletMark.MISSING
            }
            else -> lastMark = ShelfannuletMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onReset(): AnnuletState {
        rings = 0
        spacingMm = 0f
        ringsKnown = false
        missing = false
        evenness = 0f
        rawRings = null
        rawSpacing = null
        degraded = false
        stage = ShelfannuletStage.Empty
        reason = null
        lastMark = ShelfannuletMark.PLAIN
        return publish()
    }

    /** 判据③：匀净 = min(1, 环数/40×0.5 + (1-间距/24)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeEvenness() {
        val ringRatio = rings.toFloat() / RING_BASE
        val spacingRatio = 1f - spacingMm / SPACING_BASE
        val raw = ringRatio * RING_WEIGHT + spacingRatio * SPACING_WEIGHT
        evenness = min(EVENNESS_MAX, raw.coerceIn(0f, EVENNESS_MAX))
    }

    private fun refreshStage() {
        if (stage == ShelfannuletStage.Failed) {
            return
        }
        stage = when {
            !ringsKnown -> ShelfannuletStage.Empty
            degraded -> ShelfannuletStage.Degraded
            else -> ShelfannuletStage.Ready
        }
    }

    private fun reject(): AnnuletState {
        lastMark = ShelfannuletMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelfannuletStage.Failed
        lastMark = ShelfannuletMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): AnnuletState {
        state = AnnuletState(
            spec = AnnuletSpec(ringCount = rings, spacingMm = spacingMm),
            evenness = evenness,
            missing = missing,
        )
        return state
    }
}
