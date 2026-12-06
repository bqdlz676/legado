package io.legado.app.core.host.shelftorus

import kotlin.math.min

/**
 * 圆凸线脚状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，直径钳制、
 * 体量节奏折算与错缝判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① diameterMm 钳到 [4, 80]，越界计 clamped。
 * - ② segmentCount 钳到 [3, 64]，越界计 clamped。
 * - ③ rhythm = min(1, 直径/80×0.5 + 分段数/64×0.5)，钳到 [0, 1]。
 * - ④ segmentCount > 40 时 misaligned=true，计 misaligned。
 * - ⑤ 同直径同分段幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / misaligned）/ Empty（未设直径）/ Failed。
 */
class ShelftorusHost {

    private companion object {
        /** 直径下限（判据①）。 */
        const val DIAM_MIN = 4f

        /** 直径上限（判据①）。 */
        const val DIAM_MAX = 80f

        /** 分段数下限（判据②）。 */
        const val SEG_MIN = 3

        /** 分段数上限（判据②）。 */
        const val SEG_MAX = 64

        /** 直径折算分母：满节奏对应直径 80mm（判据③）。 */
        const val DIAM_BASE = 80f

        /** 分段数折算分母：满节奏对应分段 64（判据③）。 */
        const val SEG_BASE = 64f

        /** 直径项权重（判据③）。 */
        const val DIAM_WEIGHT = 0.5f

        /** 分段数项权重（判据③）。 */
        const val SEG_WEIGHT = 0.5f

        /** 节奏归一上限（判据③）。 */
        const val RHYTHM_MAX = 1f

        /** 错缝闸门：分段数严格大于该值判错缝（判据④）。 */
        const val MISALIGN_GATE = 40
    }

    /** 当前线脚快照（不可变，外部只读）。 */
    var state: TorusState = TorusState(
        spec = TorusSpec(diameterMm = 0f, segmentCount = 0),
        rhythm = 0f,
        misaligned = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelftorusStage = ShelftorusStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelftorusMark = ShelftorusMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelftorusStats = ShelftorusStats.Empty
        private set

    /** 当前直径（已钳制）。 */
    private var diameter: Float = 0f

    /** 当前分段数（已钳制）。 */
    private var segments: Int = 0

    /** 是否已设直径（判据⑥ Empty 口径）。 */
    private var diamKnown: Boolean = false

    /** 当前错缝标记（快照回读）。 */
    private var misaligned: Boolean = false

    /** 当前体量节奏（快照回读）。 */
    private var rhythm: Float = 0f

    /** 上一条原始直径；用于判据⑤幂等比对。 */
    private var rawDiam: Float? = null

    /** 上一条原始分段数；用于判据⑤幂等比对。 */
    private var rawSeg: Int? = null

    /** 降级置位：发生过 clamped / misaligned 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelftorusEvent): TorusState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelftorusEvent.SetDiameter -> onSetDiameter(event.v)
            is ShelftorusEvent.SetSegments -> onSetSegments(event.n)
            ShelftorusEvent.Reset -> onReset()
        }
    }

    private fun onSetDiameter(v: Float): TorusState {
        if (stage == ShelftorusStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("直径非有限值：$v")
            return state
        }
        diamKnown = true

        // 判据⑤：连续同直径同分段幂等，早退不改状态，避免重复累加错缝 / 钳制计数。
        val idempotent = rawDiam != null && rawDiam == v && rawSeg != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftorusMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < DIAM_MIN || v > DIAM_MAX
        diameter = v.coerceIn(DIAM_MIN, DIAM_MAX)
        rawDiam = v
        rawSeg = segments

        recomputeRhythm()
        misaligned = segments > MISALIGN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftorusMark.CLAMPED
            }
            misaligned -> {
                degraded = true
                stats = stats.copy(misalignedCount = stats.misalignedCount + 1)
                lastMark = ShelftorusMark.MISALIGNED
            }
            else -> lastMark = ShelftorusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSegments(n: Int): TorusState {
        if (stage == ShelftorusStage.Failed) {
            return reject()
        }
        // 判据⑥：未设直径时分段上报被拒，快照保持 Empty。
        if (!diamKnown) {
            return reject()
        }

        // 判据⑤：连续同分段同直径幂等，早退不改状态。
        val idempotent = rawDiam != null && rawSeg != null && rawSeg == n
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelftorusMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < SEG_MIN || n > SEG_MAX
        segments = n.coerceIn(SEG_MIN, SEG_MAX)
        rawSeg = n

        recomputeRhythm()
        misaligned = segments > MISALIGN_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelftorusMark.CLAMPED
            }
            misaligned -> {
                degraded = true
                stats = stats.copy(misalignedCount = stats.misalignedCount + 1)
                lastMark = ShelftorusMark.MISALIGNED
            }
            else -> lastMark = ShelftorusMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：体量节奏 = min(1, 直径/80×0.5 + 分段数/64×0.5)，再钳到 [0, 1]。 */
    private fun recomputeRhythm() {
        val diamPart = diameter / DIAM_BASE * DIAM_WEIGHT
        val segPart = segments.toFloat() / SEG_BASE * SEG_WEIGHT
        val rawRhythm = diamPart + segPart
        rhythm = min(RHYTHM_MAX, rawRhythm.coerceIn(0f, RHYTHM_MAX))
    }

    private fun onReset(): TorusState {
        diameter = 0f
        segments = 0
        diamKnown = false
        misaligned = false
        rhythm = 0f
        rawDiam = null
        rawSeg = null
        degraded = false
        stage = ShelftorusStage.Empty
        reason = null
        lastMark = ShelftorusMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelftorusStage.Failed) {
            return
        }
        stage = when {
            !diamKnown -> ShelftorusStage.Empty
            degraded -> ShelftorusStage.Degraded
            else -> ShelftorusStage.Ready
        }
    }

    private fun reject(): TorusState {
        lastMark = ShelftorusMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        reason = reasonText
        stage = ShelftorusStage.Failed
        lastMark = ShelftorusMark.INVALID
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
    }

    private fun publish(): TorusState {
        state = TorusState(
            spec = TorusSpec(diameterMm = diameter, segmentCount = segments),
            rhythm = rhythm,
            misaligned = misaligned,
        )
        return state
    }
}
