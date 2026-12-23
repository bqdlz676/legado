package io.legado.app.core.host.shelfbeading

import kotlin.math.min

/**
 * 书架串珠线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，珠径钳制、
 * 匀珠节奏折算与断线判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① beadDiameterMm 钳到 [2, 20]，越界计 clamped。
 * - ② beadGapMm 钳到 [1, 20]，越界计 clamped。
 * - ③ cadence = min(1, 珠径/20×0.5 + (1 - 珠距/20)×0.5)，钳到 [0, 1]。
 * - ④ beadGapMm > 15 时 broken=true，计 broken。
 * - ⑤ 同珠径同珠距幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / broken）/ Empty（未设珠径）/ Failed。
 */
class ShelfbeadingHost {

    private companion object {
        /** 珠径下限（判据①）。 */
        const val DIAM_MIN = 2f

        /** 珠径上限（判据①）。 */
        const val DIAM_MAX = 20f

        /** 珠径折算基准：满节奏对应珠径 20mm（判据③）。 */
        const val DIAM_BASE = 20f

        /** 珠距下限（判据②）。 */
        const val GAP_MIN = 1f

        /** 珠距上限（判据②）。 */
        const val GAP_MAX = 20f

        /** 珠距折算基准：满节奏对应珠距 20mm（判据③）。 */
        const val GAP_BASE = 20f

        /** 珠径项权重（判据③）。 */
        const val DIAM_WEIGHT = 0.5f

        /** 珠距项权重（判据③）。 */
        const val GAP_WEIGHT = 0.5f

        /** 节奏归一上限（判据③）。 */
        const val CADENCE_MAX = 1f

        /** 断线闸门：珠距严格大于 15mm 判断线（判据④）。 */
        const val BROKEN_GATE = 15f
    }

    /** 当前串珠快照（不可变，外部只读）。 */
    var state: BeadingState = BeadingState(
        spec = BeadingSpec(beadDiameterMm = 0f, beadGapMm = 0f),
        cadence = 0f,
        broken = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfbeadingStage = ShelfbeadingStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfbeadingMark = ShelfbeadingMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfbeadingStats = ShelfbeadingStats.Empty
        private set

    /** 当前珠径（已钳制）。 */
    private var diameter: Float = 0f

    /** 当前珠距（已钳制）。 */
    private var gap: Float = 0f

    /** 是否已设珠径（判据⑥ Empty 口径）。 */
    private var diamKnown: Boolean = false

    /** 是否已设珠距；未设前不触发断线标记，避免空数据误报。 */
    private var gapKnown: Boolean = false

    /** 当前断线标记（快照回读）。 */
    private var broken: Boolean = false

    /** 当前匀珠节奏（快照回读）。 */
    private var cadence: Float = 0f

    /** 上一条原始珠径；用于判据⑤幂等比对。 */
    private var rawDiam: Float? = null

    /** 上一条原始珠距；用于判据⑤幂等比对。 */
    private var rawGap: Float? = null

    /** 降级置位：发生过 clamped / broken 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfbeadingEvent): BeadingState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfbeadingEvent.SetDiameter -> onSetDiameter(event.d)
            is ShelfbeadingEvent.SetGap -> onSetGap(event.g)
            ShelfbeadingEvent.Reset -> onReset()
        }
    }

    private fun onSetDiameter(d: Float): BeadingState {
        if (stage == ShelfbeadingStage.Failed) {
            return reject()
        }
        if (d.isNaN() || d.isInfinite()) {
            fail("珠径非有限值：$d")
            return state
        }
        diamKnown = true

        // 判据⑤：连续同珠径同珠距幂等，早退不改状态，避免重复累加断线 / 钳制计数。
        val idempotent = rawDiam != null && rawDiam == d && rawGap != null && rawGap == gap
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbeadingMark.IDEMPOTENT
            return publish()
        }

        val clamped = d < DIAM_MIN || d > DIAM_MAX
        diameter = d.coerceIn(DIAM_MIN, DIAM_MAX)
        rawDiam = d
        rawGap = gap

        recomputeCadence()
        // 断线由珠距闸门判定：珠径事件只回读快照标记，不重复累计断线计数，避免同态双计。
        broken = gapKnown && gap > BROKEN_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfbeadingMark.CLAMPED
        } else {
            lastMark = ShelfbeadingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetGap(g: Float): BeadingState {
        if (stage == ShelfbeadingStage.Failed) {
            return reject()
        }
        if (g.isNaN() || g.isInfinite()) {
            fail("珠距非有限值：$g")
            return state
        }
        // 判据⑥：未设珠径时珠距上报被拒，快照保持 Empty。
        if (!diamKnown) {
            return reject()
        }
        // 判据 R02：本维首次投递（gapWasKnown=false）不得因默认珠距 0 与入参同值被误判幂等早退。
        val gapWasKnown = gapKnown
        gapKnown = true

        // 判据⑤：连续同珠距同珠径幂等，早退不改状态。
        val idempotent = gapWasKnown && rawDiam != null && rawGap != null && rawGap == g
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfbeadingMark.IDEMPOTENT
            return publish()
        }

        val clamped = g < GAP_MIN || g > GAP_MAX
        gap = g.coerceIn(GAP_MIN, GAP_MAX)
        rawGap = g

        recomputeCadence()
        broken = gap > BROKEN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfbeadingMark.CLAMPED
            }
            broken -> {
                degraded = true
                stats = stats.copy(brokenCount = stats.brokenCount + 1)
                lastMark = ShelfbeadingMark.BROKEN
            }
            else -> lastMark = ShelfbeadingMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：节奏 = min(1, 珠径/20×0.5 + (1 - 珠距/20)×0.5)，再钳到 [0, 1]。 */
    private fun recomputeCadence() {
        val diamPart = diameter / DIAM_BASE * DIAM_WEIGHT
        val gapPart = (1f - gap / GAP_BASE) * GAP_WEIGHT
        val rawCadence = diamPart + gapPart
        cadence = min(CADENCE_MAX, rawCadence.coerceIn(0f, CADENCE_MAX))
    }

    private fun onReset(): BeadingState {
        diameter = 0f
        gap = 0f
        diamKnown = false
        gapKnown = false
        broken = false
        cadence = 0f
        rawDiam = null
        rawGap = null
        degraded = false
        stage = ShelfbeadingStage.Empty
        reason = null
        lastMark = ShelfbeadingMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfbeadingStage.Failed) {
            return
        }
        stage = when {
            !diamKnown -> ShelfbeadingStage.Empty
            degraded -> ShelfbeadingStage.Degraded
            else -> ShelfbeadingStage.Ready
        }
    }

    private fun reject(): BeadingState {
        lastMark = ShelfbeadingMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfbeadingStage.Failed
        lastMark = ShelfbeadingMark.INVALID
    }

    private fun publish(): BeadingState {
        state = BeadingState(
            spec = BeadingSpec(beadDiameterMm = diameter, beadGapMm = gap),
            cadence = cadence,
            broken = broken,
        )
        return state
    }
}
