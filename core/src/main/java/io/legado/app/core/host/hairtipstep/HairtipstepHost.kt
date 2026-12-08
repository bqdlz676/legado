package io.legado.app.core.host.hairtipstep

/**
 * 齐毫分阶状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：笔头长非负且非 NaN 才落阶；零值落 TIP_ZERO；超过超长上限落 TOO_LONG；
 * 四道边界 15/30/45/60 把正常区间切成五阶。边界归属写死为「左闭右开、边界值归高阶」：
 * 笔毫长度一旦达到本档下限，即按本档工序处置，避免临界件在两阶间反复横跳，也让排单单向推进。
 * nowMs 仅入参透传，不取系统时钟。
 */
class HairtipstepHost {

    /** 当前落阶结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.READY,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        tipLength = 0.0,
        tier = StepTier.SELECT,
        tierIndex = 0,
        lowerBound = 0.0,
        upperBound = 0.0,
        boundaryRule = "",
        reasonCode = 0,
    )
        private set

    /** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
    var stage: StepStage = StepStage.Empty
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.READY
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: HairtipstepStats = HairtipstepStats.Empty
        private set

    private var configured: Boolean = false

    /** 事件入口：Inspect 落阶、Reset 回空态；每条事件先累计 eventTotal 再分流，保证待修队列计数不漏。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        if (e.tipLength.isNaN()) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return fail(
                mark = StepMark.INVALID,
                hint = "hairtipstep-invalid-nan",
                code = CODE_INVALID_NAN,
                tip = e.tipLength,
            )
        }
        if (e.tipLength < 0.0) {
            stats = stats.copy(failedCount = stats.failedCount + 1)
            return fail(
                mark = StepMark.INVALID,
                hint = "hairtipstep-invalid-negative",
                code = CODE_INVALID_NEG,
                tip = e.tipLength,
            )
        }
        if (e.tipLength == 0.0) {
            stats = stats.copy(emptyCount = stats.emptyCount + 1)
            lastMark = StepMark.TIP_ZERO
            lastHint = "hairtipstep-tip-zero"
            reasonCode = CODE_TIP_ZERO
            state = StepResolution(
                reason = StepReason.TIP_ZERO,
                messageKey = "hairtipstep-tip-zero",
                adviceKey = "hairtipstep-advice-set-tip",
                resolved = false,
                tipLength = e.tipLength,
                tier = StepTier.SELECT,
                tierIndex = 0,
                lowerBound = 0.0,
                upperBound = BOUND_1,
                boundaryRule = RULE_LEFT_CLOSED,
                reasonCode = CODE_TIP_ZERO,
            )
            configured = true
            stage = StepStage.Empty
            return state
        }
        if (e.tipLength > TIP_MAX) {
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            lastMark = StepMark.TOO_LONG
            lastHint = "hairtipstep-too-long"
            reasonCode = CODE_TOO_LONG
            state = StepResolution(
                reason = StepReason.TOO_LONG,
                messageKey = "hairtipstep-too-long",
                adviceKey = "hairtipstep-advice-shorten",
                resolved = false,
                tipLength = e.tipLength,
                tier = StepTier.MOUNT,
                tierIndex = TIER_MOUNT,
                lowerBound = BOUND_4,
                upperBound = TIP_MAX,
                boundaryRule = RULE_LEFT_CLOSED,
                reasonCode = CODE_TOO_LONG,
            )
            configured = true
            stage = StepStage.Degraded
            return state
        }
        val meta = tierOf(e.tipLength)
        stats = stats.copy(readyCount = stats.readyCount + 1)
        stats = recordTier(meta.tier)
        lastMark = StepMark.READY
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "hairtipstep-ready",
            adviceKey = "hairtipstep-advice-none",
            resolved = true,
            tipLength = e.tipLength,
            tier = meta.tier,
            tierIndex = meta.index,
            lowerBound = meta.lower,
            upperBound = meta.upper,
            boundaryRule = RULE_LEFT_CLOSED,
            reasonCode = 0,
        )
        configured = true
        stage = StepStage.Ready
        return state
    }

    /** 按阶别累加对应计数器；五阶互斥，故一次落阶只加一档。 */
    private fun recordTier(tier: StepTier): HairtipstepStats {
        return when (tier) {
            StepTier.SELECT -> stats.copy(selectCount = stats.selectCount + 1)
            StepTier.COMB -> stats.copy(combCount = stats.combCount + 1)
            StepTier.ALIGN -> stats.copy(alignCount = stats.alignCount + 1)
            StepTier.TIE -> stats.copy(tieCount = stats.tieCount + 1)
            StepTier.MOUNT -> stats.copy(mountCount = stats.mountCount + 1)
        }
    }

    /** 落阶元数据：左闭右开；边界 15/30/45/60 分别归入第二/三/四/五阶。 */
    private fun tierOf(tip: Double): TierMeta {
        return when {
            tip < BOUND_1 -> TierMeta(StepTier.SELECT, TIER_SELECT, 0.0, BOUND_1)
            tip < BOUND_2 -> TierMeta(StepTier.COMB, TIER_COMB, BOUND_1, BOUND_2)
            tip < BOUND_3 -> TierMeta(StepTier.ALIGN, TIER_ALIGN, BOUND_2, BOUND_3)
            tip < BOUND_4 -> TierMeta(StepTier.TIE, TIER_TIE, BOUND_3, BOUND_4)
            else -> TierMeta(StepTier.MOUNT, TIER_MOUNT, BOUND_4, TIP_MAX)
        }
    }

    /** 非法入参统一收口：回显原值，阶序记 0，落 Failed，不抛异常。 */
    private fun fail(mark: StepMark, hint: String, code: Int, tip: Double): StepResolution {
        lastMark = mark
        lastHint = hint
        reasonCode = code
        state = StepResolution(
            reason = StepReason.INVALID,
            messageKey = hint,
            adviceKey = "hairtipstep-advice-check-input",
            resolved = false,
            tipLength = tip,
            tier = StepTier.SELECT,
            tierIndex = 0,
            lowerBound = 0.0,
            upperBound = 0.0,
            boundaryRule = RULE_LEFT_CLOSED,
            reasonCode = code,
        )
        configured = true
        stage = StepStage.Failed
        return state
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.READY,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            tipLength = 0.0,
            tier = StepTier.SELECT,
            tierIndex = 0,
            lowerBound = 0.0,
            upperBound = 0.0,
            boundaryRule = "",
            reasonCode = 0,
        )
        configured = false
        stage = StepStage.Empty
        reasonCode = 0
        lastMark = StepMark.READY
        lastHint = ""
        return state
    }

    private data class TierMeta(val tier: StepTier, val index: Int, val lower: Double, val upper: Double)

    companion object {
        const val CODE_INVALID_NAN = 4
        const val CODE_INVALID_NEG = 3
        const val CODE_TIP_ZERO = 1
        const val CODE_TOO_LONG = 5

        const val TIER_SELECT = 1
        const val TIER_COMB = 2
        const val TIER_ALIGN = 3
        const val TIER_TIE = 4
        const val TIER_MOUNT = 5

        /** 四档边界：选毫/梳毛 15，梳毛/齐锋 30，齐锋/扎头 45，扎头/装杆 60（毫米）。 */
        const val BOUND_1 = 15.0
        const val BOUND_2 = 30.0
        const val BOUND_3 = 45.0
        const val BOUND_4 = 60.0
        const val TIP_MAX = 120.0

        /** 边界归属规则键：左闭右开，边界值归高阶（本档）。 */
        const val RULE_LEFT_CLOSED = "left-closed-right-open-boundary-to-higher-tier"
    }
}
