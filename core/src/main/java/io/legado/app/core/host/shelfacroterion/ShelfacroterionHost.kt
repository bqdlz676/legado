package io.legado.app.core.host.shelfacroterion

import kotlin.math.min

/**
 * 山花顶饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，高度 / 宽度钳制、
 * 檐口收束力折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖
 * 系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① heightMm 钳到 [20, 600]，越界计 clamped。
 * - ② baseWidthMm 钳到 [10, 300]，越界计 clamped。
 * - ③ closure = min(1, 高度/600×0.45 + 宽度/300×0.55)，钳到 [0, 1]。
 * - ④ heightMm > baseWidthMm×2f 时 unbalanced=true，计 unbalanced。
 * - ⑤ 同高同宽幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / unbalanced）/ Empty（未设高度）/ Failed。
 */
class ShelfacroterionHost {

    private companion object {
        /** 高度下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 20

        /** 高度上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 600

        /** 高度折算基准：600mm 时高度项为 1（判据③）。 */
        const val HEIGHT_BASE = 600f

        /** 高度项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.45f

        /** 基座宽度下限（毫米，判据②）。 */
        const val BASE_MIN = 10f

        /** 基座宽度上限（毫米，判据②）。 */
        const val BASE_MAX = 300f

        /** 宽度折算基准：300mm 时宽度项为 1（判据③）。 */
        const val BASE_BASE = 300f

        /** 宽度项权重（判据③）。 */
        const val BASE_WEIGHT = 0.55f

        /** 收束力归一上限（判据③）。 */
        const val CLOSURE_MAX = 1f

        /** 失衡闸门倍数：宽度×2 严格小于高度才计入失衡（判据④）。 */
        const val UNBALANCE_BASE_MULT = 2f
    }

    /** 当前山花顶饰快照（不可变，外部只读）。 */
    var state: AcroterionState = AcroterionState(
        spec = AcroterionSpec(heightMm = HEIGHT_MIN, baseWidthMm = BASE_MIN),
        closure = 0f,
        unbalanced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfacroterionStage = ShelfacroterionStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfacroterionMark = ShelfacroterionMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfacroterionStats = ShelfacroterionStats.Empty
        private set

    /** 当前高度（已钳制）。 */
    private var height: Int = HEIGHT_MIN

    /** 当前基座宽度（已钳制）。 */
    private var base: Float = BASE_MIN

    /** 是否已设高度（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设宽度；未设前不触发失衡标记，避免空数据误报。 */
    private var baseKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var unbalanced: Boolean = false

    /** 当前檐口收束力（快照回读）。 */
    private var closure: Float = 0f

    /** 上一条原始高度；用于判据⑤幂等比对。 */
    private var rawHeight: Int? = null

    /** 上一条原始宽度；用于判据⑤幂等比对。 */
    private var rawBase: Float? = null

    /** 降级置位：发生过 clamped / unbalanced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfacroterionEvent): AcroterionState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfacroterionEvent.SetHeight -> onSetHeight(event.n)
            is ShelfacroterionEvent.SetBase -> onSetBase(event.v)
            ShelfacroterionEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(n: Int): AcroterionState {
        if (stage == ShelfacroterionStage.Failed) {
            return reject()
        }
        heightKnown = true

        // 判据⑤：连续同高同宽幂等，早退不改状态，避免重复累加失衡 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == n && rawBase != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacroterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = n < HEIGHT_MIN || n > HEIGHT_MAX
        height = n.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = n

        recomputeClosure()
        // 失衡由宽度与高度双闸门判定：高度事件只回读快照标记，不重复累计失衡计数，避免同态双计。
        unbalanced = baseKnown && height.toFloat() > base * UNBALANCE_BASE_MULT
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfacroterionMark.CLAMPED
        } else {
            lastMark = ShelfacroterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetBase(v: Float): AcroterionState {
        if (stage == ShelfacroterionStage.Failed) {
            return reject()
        }
        // 判据⑥：未设高度时宽度上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("基座宽度非有限值：$v")
            return state
        }
        baseKnown = true

        // 判据⑤：连续同宽同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawBase != null && rawBase == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacroterionMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < BASE_MIN || v > BASE_MAX
        base = v.coerceIn(BASE_MIN, BASE_MAX)
        rawBase = v

        recomputeClosure()
        unbalanced = height.toFloat() > base * UNBALANCE_BASE_MULT
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfacroterionMark.CLAMPED
            }
            unbalanced -> {
                degraded = true
                stats = stats.copy(unbalancedCount = stats.unbalancedCount + 1)
                lastMark = ShelfacroterionMark.UNBALANCED
            }
            else -> lastMark = ShelfacroterionMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：收束力 = min(1, 高度/600×0.45 + 宽度/300×0.55)，再钳到 [0, 1]。 */
    private fun recomputeClosure() {
        val heightPart = height.toFloat() / HEIGHT_BASE * HEIGHT_WEIGHT
        val basePart = base / BASE_BASE * BASE_WEIGHT
        val rawClosure = heightPart + basePart
        closure = min(CLOSURE_MAX, rawClosure.coerceIn(0f, CLOSURE_MAX))
    }

    private fun onReset(): AcroterionState {
        height = HEIGHT_MIN
        base = BASE_MIN
        heightKnown = false
        baseKnown = false
        unbalanced = false
        closure = 0f
        rawHeight = null
        rawBase = null
        degraded = false
        stage = ShelfacroterionStage.Empty
        reason = null
        lastMark = ShelfacroterionMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfacroterionStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfacroterionStage.Empty
            degraded -> ShelfacroterionStage.Degraded
            else -> ShelfacroterionStage.Ready
        }
    }

    private fun reject(): AcroterionState {
        lastMark = ShelfacroterionMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfacroterionStage.Failed
        lastMark = ShelfacroterionMark.INVALID
    }

    private fun publish(): AcroterionState {
        state = AcroterionState(
            spec = AcroterionSpec(heightMm = height, baseWidthMm = base),
            closure = closure,
            unbalanced = unbalanced,
        )
        return state
    }
}
