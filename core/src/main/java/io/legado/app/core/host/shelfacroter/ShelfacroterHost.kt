package io.legado.app.core.host.shelfacroter

import kotlin.math.min

/**
 * 山花角饰状态机迁移器（纯 JVM，可单测；为什么这样做：事件进、快照出，饰高 / 翼展钳制、
 * 收顶尖势折算与失衡判定收口在本类，接线侧只能发事件不能就地改状态；适用条件：不依赖系统时钟、不碰平台类型）。
 *
 * 迁移要点（对应派单判据）：
 * - ① ornamentHeightMm 钳到 [20, 320]，越界计 clamped。
 * - ② spreadMm 钳到 [20, 260]，越界计 clamped。
 * - ③ apex = min(1, 饰高/320×0.6 + 翼展/260×0.4)，钳到 [0, 1]。
 * - ④ ornamentHeightMm > spreadMm×2f 时 unbalanced=true，计 unbalanced。
 * - ⑤ 同高同展幂等，计 idempotent。
 * - ⑥ Ready / Degraded（clamped / unbalanced）/ Empty（未设饰高）/ Failed。
 */
class ShelfacroterHost {

    private companion object {
        /** 饰高下限（毫米，判据①）。 */
        const val HEIGHT_MIN = 20f

        /** 饰高上限（毫米，判据①）。 */
        const val HEIGHT_MAX = 320f

        /** 饰高折算基准：320mm 时饰高项为 1（判据③）。 */
        const val HEIGHT_BASE = 320f

        /** 饰高项权重（判据③）。 */
        const val HEIGHT_WEIGHT = 0.6f

        /** 翼展下限（毫米，判据②）。 */
        const val SPREAD_MIN = 20f

        /** 翼展上限（毫米，判据②）。 */
        const val SPREAD_MAX = 260f

        /** 翼展折算基准：260mm 时翼展项为 1（判据③）。 */
        const val SPREAD_BASE = 260f

        /** 翼展项权重（判据③）。 */
        const val SPREAD_WEIGHT = 0.4f

        /** 收顶尖势下限（判据③）。 */
        const val APEX_MIN = 0f

        /** 收顶尖势上限（判据③）。 */
        const val APEX_MAX = 1f

        /** 失衡闸门倍数：翼展×2 严格小于饰高才计入失衡（判据④）。 */
        const val UNBALANCE_SPREAD_MULT = 2f
    }

    /** 当前山花角饰快照（不可变，外部只读）。 */
    var state: AcroterState = AcroterState(
        spec = AcroterSpec(ornamentHeightMm = HEIGHT_MIN, spreadMm = SPREAD_MIN),
        apex = 0f,
        unbalanced = false,
    )
        private set

    /** 宿主显式状态：Ready / Degraded / Empty / Failed。 */
    var stage: ShelfacroterStage = ShelfacroterStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: ShelfacroterMark = ShelfacroterMark.PLAIN
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: ShelfacroterStats = ShelfacroterStats.Empty
        private set

    /** 当前饰高（已钳制）。 */
    private var height: Float = HEIGHT_MIN

    /** 当前翼展（已钳制）。 */
    private var spread: Float = SPREAD_MIN

    /** 是否已设饰高（判据⑥ Empty 口径）。 */
    private var heightKnown: Boolean = false

    /** 是否已设翼展；未设前不触发失衡标记，避免空数据误报。 */
    private var spreadKnown: Boolean = false

    /** 当前失衡标记（快照回读）。 */
    private var unbalanced: Boolean = false

    /** 当前收顶尖势（快照回读）。 */
    private var apex: Float = 0f

    /** 上一条原始饰高；用于判据⑤幂等比对。 */
    private var rawHeight: Float? = null

    /** 上一条原始翼展；用于判据⑤幂等比对。 */
    private var rawSpread: Float? = null

    /** 降级置位：发生过 clamped / unbalanced 即保持，Reset 才清。 */
    private var degraded: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发。 */
    fun dispatch(event: ShelfacroterEvent): AcroterState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is ShelfacroterEvent.SetHeight -> onSetHeight(event.v)
            is ShelfacroterEvent.SetSpread -> onSetSpread(event.v)
            ShelfacroterEvent.Reset -> onReset()
        }
    }

    private fun onSetHeight(v: Float): AcroterState {
        if (stage == ShelfacroterStage.Failed) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("饰高非有限值：$v")
            return state
        }
        heightKnown = true

        // 判据⑤：连续同高同展幂等，早退不改状态，避免重复累加失衡 / 钳制计数。
        val idempotent = rawHeight != null && rawHeight == v && rawSpread != null
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacroterMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < HEIGHT_MIN || v > HEIGHT_MAX
        height = v.coerceIn(HEIGHT_MIN, HEIGHT_MAX)
        rawHeight = v

        recomputeApex()
        // 失衡由翼展与饰高双闸门判定：饰高事件只回读快照标记，不重复累计失衡计数，避免同态双计。
        unbalanced = spreadKnown && height > spread * UNBALANCE_SPREAD_MULT
        if (clamped) {
            degraded = true
            stats = stats.copy(clampedCount = stats.clampedCount + 1)
            lastMark = ShelfacroterMark.CLAMPED
        } else {
            lastMark = ShelfacroterMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    private fun onSetSpread(v: Float): AcroterState {
        if (stage == ShelfacroterStage.Failed) {
            return reject()
        }
        // 判据⑥：未设饰高时翼展上报被拒，快照保持 Empty。
        if (!heightKnown) {
            return reject()
        }
        if (v.isNaN() || v.isInfinite()) {
            fail("翼展非有限值：$v")
            return state
        }
        spreadKnown = true

        // 判据⑤：连续同展同高幂等，早退不改状态。
        val idempotent = rawHeight != null && rawSpread != null && rawSpread == v
        if (idempotent) {
            stats = stats.copy(idempotentCount = stats.idempotentCount + 1)
            lastMark = ShelfacroterMark.IDEMPOTENT
            return publish()
        }

        val clamped = v < SPREAD_MIN || v > SPREAD_MAX
        spread = v.coerceIn(SPREAD_MIN, SPREAD_MAX)
        rawSpread = v

        recomputeApex()
        unbalanced = height > spread * UNBALANCE_SPREAD_MULT
        when {
            clamped -> {
                degraded = true
                stats = stats.copy(clampedCount = stats.clampedCount + 1)
                lastMark = ShelfacroterMark.CLAMPED
            }
            unbalanced -> {
                degraded = true
                stats = stats.copy(unbalancedCount = stats.unbalancedCount + 1)
                lastMark = ShelfacroterMark.UNBALANCED
            }
            else -> lastMark = ShelfacroterMark.PLAIN
        }
        stats = stats.copy(successCount = stats.successCount + 1)
        refreshStage()
        return publish()
    }

    /** 判据③：顶势 = min(1, 饰高/320×0.6 + 翼展/260×0.4)，再钳到 [0, 1]。 */
    private fun recomputeApex() {
        val heightPart = height / HEIGHT_BASE * HEIGHT_WEIGHT
        val spreadPart = spread / SPREAD_BASE * SPREAD_WEIGHT
        val rawApex = heightPart + spreadPart
        apex = min(APEX_MAX, rawApex.coerceIn(APEX_MIN, APEX_MAX))
    }

    private fun onReset(): AcroterState {
        height = HEIGHT_MIN
        spread = SPREAD_MIN
        heightKnown = false
        spreadKnown = false
        unbalanced = false
        apex = 0f
        rawHeight = null
        rawSpread = null
        degraded = false
        stage = ShelfacroterStage.Empty
        reason = null
        lastMark = ShelfacroterMark.PLAIN
        return publish()
    }

    private fun refreshStage() {
        if (stage == ShelfacroterStage.Failed) {
            return
        }
        stage = when {
            !heightKnown -> ShelfacroterStage.Empty
            degraded -> ShelfacroterStage.Degraded
            else -> ShelfacroterStage.Ready
        }
    }

    private fun reject(): AcroterState {
        lastMark = ShelfacroterMark.REJECTED
        stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
        return publish()
    }

    private fun fail(reasonText: String) {
        // 非有限输入进 Failed 属 INVALID 收口，不计 rejectedCount；拒数只记空态 / Failed 下被挡回的动作。
        reason = reasonText
        stage = ShelfacroterStage.Failed
        lastMark = ShelfacroterMark.INVALID
    }

    private fun publish(): AcroterState {
        state = AcroterState(
            spec = AcroterSpec(ornamentHeightMm = height, spreadMm = spread),
            apex = apex,
            unbalanced = unbalanced,
        )
        return state
    }
}
