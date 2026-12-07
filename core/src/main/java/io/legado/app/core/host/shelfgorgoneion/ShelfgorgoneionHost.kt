package io.legado.app.core.host.shelfgorgoneion

import kotlin.math.min

/**
 * 兽面饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，目距钳制、
 * 威吓力度折算与失序判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① eyeSpanMm 钳到 [10, 200]，越界计 clamped。
 * - ② fangLengthMm 钳到 [0, 120]，越界计 clamped。
 * - ③ ferocity = min(1, 目距/200×0.45 + 獠牙/120×0.55)，钳到 [0, 1]。
 * - ④ fangLengthMm < 12 时 disordered=true，计 disordered。
 * - ⑤ 同目距同獠牙幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / disordered）/ Empty（未设目距）/ Failed。
 */
class ShelfgorgoneionHost {

    private companion object {
        /** 目距下限（mm，判据①）。 */
        const val EYE_MIN = 10f

        /** 目距上限（mm，判据①）。 */
        const val EYE_MAX = 200f

        /** 目距折算基准：满威吓对应目距 200mm（判据③）。 */
        const val EYE_BASE = 200f

        /** 獠牙长度下限（mm，判据②）。 */
        const val FANG_MIN = 0f

        /** 獠牙长度上限（mm，判据②）。 */
        const val FANG_MAX = 120f

        /** 獠牙折算基准：满威吓对应獠牙 120mm（判据③）。 */
        const val FANG_BASE = 120f

        /** 目距项权重（判据③）。 */
        const val EYE_WEIGHT = 0.45f

        /** 獠牙项权重（判据③）。 */
        const val FANG_WEIGHT = 0.55f

        /** 威吓归一上限（判据③）。 */
        const val FEROCITY_MAX = 1f

        /** 失序闸门：獠牙严格小于 12mm 判失序（判据④）。 */
        const val DISORDER_GATE = 12f
    }

    /** 当前兽面饰快照（不可变，外部只读）。 */
    var state: GorgoneionState = GorgoneionState(
        spec = GorgoneionSpec(eyeSpanMm = 0f, fangLengthMm = 0f),
        ferocity = 0f,
        disordered = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfgorgoneionStage = ShelfgorgoneionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfgorgoneionMark = ShelfgorgoneionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfgorgoneionStats = ShelfgorgoneionStats.Empty
        private set

    /** 当前目距（已钳制）。 */
    private var eyeSpan: Float = 0f

    /** 当前獠牙长度（已钳制）。 */
    private var fang: Float = 0f

    /** 是否已设目距（判据⑥ Empty 口径）。 */
    private var eyeKnown: Boolean = false

    /** 是否已设獠牙；未设前不触发失序标记，避免空数据误报。 */
    private var fangKnown: Boolean = false

    /** 当前失序标记（快照回读）。 */
    private var disordered: Boolean = false

    /** 当前威吓张力度（快照回读）。 */
    private var ferocity: Float = 0f

    /** 上一条原始目距；用于判据⑤幂等比对。 */
    private var rawEye: Float? = null

    /** 上一条原始獠牙；用于判据⑤幂等比对。 */
    private var rawFang: Float? = null

    /** 降级置位：发生过 clamped / disordered 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfgorgoneionEvent): GorgoneionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfgorgoneionEvent.SetEyeSpan -> onSetEyeSpan(event.v)
            is ShelfgorgoneionEvent.SetFang -> onSetFang(event.v)
            ShelfgorgoneionEvent.Reset -> onReset()
        }
    }

    private fun onSetEyeSpan(v: Float): GorgoneionState {
        if (stage == ShelfgorgoneionStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("目距非有限值：$v")
            return state
        }
        eyeKnown = true

        // 判据⑤：连续同目距同獠牙幂等，早退不改状态，避免重复累加失序 / 钳制计数。
        val idempotent = rawEye != null && rawEye == v && rawFang != null && rawFang == fang
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfgorgoneionMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < EYE_MIN || v > EYE_MAX
        eyeSpan = v.coerceIn(EYE_MIN, EYE_MAX)
        rawEye = v
        rawFang = fang

        recomputeFerocity()
        // 失序由獠牙闸门判定：目距事件只回读快照标记，不重复累计失序计数，也不发失序标记，避免同态双计；
        // 獠牙未设前不触发失序，避免空数据误报。
        disordered = fangKnown && fang < DISORDER_GATE
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfgorgoneionMark.CLAMPED
        } else {
            lastMark = ShelfgorgoneionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetFang(v: Float): GorgoneionState {
        if (stage == ShelfgorgoneionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设目距时獠牙上报被拒，快照保持 Empty。
        if (!eyeKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("獠牙非有限值：$v")
            return state
        }
        fangKnown = true

        // 判据⑤：连续同獠牙同目距幂等，早退不改状态。
        val idempotent = rawEye != null && rawFang != null && rawFang == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfgorgoneionMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < FANG_MIN || v > FANG_MAX
        fang = v.coerceIn(FANG_MIN, FANG_MAX)
        rawFang = v

        recomputeFerocity()
        disordered = fang < DISORDER_GATE
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfgorgoneionMark.CLAMPED
            }
            disordered -> {
                degraded = true
                stats = stats.copy(disorderedCount = stats.disorderedCount + 1)
                lastMark = ShelfgorgoneionMark.DISORDERED
            }
            else -> lastMark = ShelfgorgoneionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：威吓 = min(1, 目距/200×0.45 + 獠牙/120×0.55)，再钳到 [0, 1]。 */
    private fun recomputeFerocity() {
        val eyePart = eyeSpan / EYE_BASE * EYE_WEIGHT
        val fangPart = fang / FANG_BASE * FANG_WEIGHT
        val rawFerocity = eyePart + fangPart
        ferocity = min(FEROCITY_MAX, rawFerocity.coerceIn(0f, FEROCITY_MAX))
    }

    private fun onReset(): GorgoneionState {
        eyeSpan = 0f
        fang = 0f
        eyeKnown = false
        fangKnown = false
        disordered = false
        ferocity = 0f
        rawEye = null
        rawFang = null
        degraded = false
        stage = ShelfgorgoneionStage.Empty
        reason = null
        lastMark = ShelfgorgoneionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfgorgoneionStage.Failed) {
            return
        }
        stage = when {
            !eyeKnown -> ShelfgorgoneionStage.Empty
            degraded -> ShelfgorgoneionStage.Degraded
            else -> ShelfgorgoneionStage.Ready
        }
    }

    private fun reject(): GorgoneionState {
        lastMark = ShelfgorgoneionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfgorgoneionStage.Failed
        lastMark = ShelfgorgoneionMark.INVALID
    }

    private fun publish(): GorgoneionState {
        state = GorgoneionState(
            spec = GorgoneionSpec(eyeSpanMm = eyeSpan, fangLengthMm = fang),
            ferocity = ferocity,
            disordered = disordered,
        )
        return state
    }
}
