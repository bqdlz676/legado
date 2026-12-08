package io.legado.app.core.host.boltstep

/**
 * 防护强度落阶状态机迁移器（纯 JVM，可单测；不读系统钟、不做 IO）。
 *
 * 判定口径：簧片数、匙齿数、力矩 ≥0 合法，负值落 Failed；
 * 合成强度分 = 簧片 ×10 + 匙齿 ×5 + 力矩。权重上簧片最重，因为分层咬合是防护主结构，
 * 匙齿与力矩依次为辅。
 *
 * 五阶边界（下界含、上界不含，归属写死）：
 *   score < 20            → 木闩 WOOD_BAR
 *   20 ≤ score < 45       → 铜簧 BRASS_SPRING（恰 20 归铜簧）
 *   45 ≤ score < 75       → 铁簧 IRON_SPRING（恰 45 归铁簧）
 *   75 ≤ score < 110      → 暗簧 HIDDEN_SPRING（恰 75 归暗簧）
 *   score ≥ 110           → 多重 MULTI_LAYER（恰 110 归多重）
 * nowMs 仅入参透传，不取系统时钟。
 */
class BoltstepHost {

    /** 当前落阶结论（不可变，外部只读）。 */
    var state: StepResolution = StepResolution(
        reason = StepReason.WOOD_BAR,
        messageKey = "",
        adviceKey = "",
        resolved = false,
        springCount = 0,
        toothCount = 0,
        torque = 0,
        score = 0,
        springPart = 0,
        toothPart = 0,
        torquePart = 0,
        tier = StepTier.WOOD_BAR,
        tierLevel = 1,
        lowerGap = 0,
        upperGap = 0,
        boundaryNote = "",
    )
        private set

    /** 宿主显式两态：Ready / Failed。 */
    var stage: StepStage = StepStage.Failed
        private set

    /** Failed 原因码；常规态为 0。 */
    var reasonCode: Int = 0
        private set

    /** 最近一次事件的处置标记。 */
    var lastMark: StepMark = StepMark.INVALID
        private set

    /** 最近一次可读提示码；无提示为空串。 */
    var lastHint: String = ""
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: BoltstepStats = BoltstepStats.Empty
        private set

    /** 事件入口：每条事件先计入总数，再按封闭集合分发；统一收口分派，外部不直接改内部状态，落阶口径只此一处。 */
    fun dispatch(event: StepEvent): StepResolution {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is StepEvent.Inspect -> onInspect(event)
            StepEvent.Reset -> onReset()
        }
    }

    private fun onInspect(e: StepEvent.Inspect): StepResolution {
        // 负值先判：任一参数为负即非法形制，落 Failed 给错误码，不参与合成分。
        if (e.springCount < 0 || e.toothCount < 0 || e.torque < 0) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            lastMark = StepMark.INVALID
            lastHint = "boltstep-invalid-input"
            reasonCode = CODE_INVALID_INPUT
            stage = StepStage.Failed
            return state
        }
        val springPart = e.springCount * WEIGHT_SPRING
        val toothPart = e.toothCount * WEIGHT_TOOTH
        val torquePart = e.torque
        val score = springPart + toothPart + torquePart
        val tier = tierOf(score)
        val lowerGap = lowerGapOf(tier, score)
        val upperGap = upperGapOf(tier, score)
        stats = stats.copy(
            readyCount = stats.readyCount + 1,
            woodCount = if (tier == StepTier.WOOD_BAR) stats.woodCount + 1 else stats.woodCount,
            brassCount = if (tier == StepTier.BRASS_SPRING) stats.brassCount + 1 else stats.brassCount,
            ironCount = if (tier == StepTier.IRON_SPRING) stats.ironCount + 1 else stats.ironCount,
            hiddenCount = if (tier == StepTier.HIDDEN_SPRING) stats.hiddenCount + 1 else stats.hiddenCount,
            multiCount = if (tier == StepTier.MULTI_LAYER) stats.multiCount + 1 else stats.multiCount,
        )
        lastMark = markOf(tier)
        lastHint = ""
        reasonCode = 0
        state = StepResolution(
            reason = reasonOf(tier),
            messageKey = "boltstep-${messageSuffix(tier)}",
            adviceKey = "boltstep-advice-none",
            resolved = true,
            springCount = e.springCount,
            toothCount = e.toothCount,
            torque = e.torque,
            score = score,
            springPart = springPart,
            toothPart = toothPart,
            torquePart = torquePart,
            tier = tier,
            tierLevel = tier.level,
            lowerGap = lowerGap,
            upperGap = upperGap,
            boundaryNote = noteOf(tier),
        )
        stage = StepStage.Ready
        return state
    }

    /** 按合成分切阶；区间下界含、上界不含，边界值归属见类注释写死口径。 */
    private fun tierOf(score: Int): StepTier = when {
        score < BOUND_BRASS -> StepTier.WOOD_BAR
        score < BOUND_IRON -> StepTier.BRASS_SPRING
        score < BOUND_HIDDEN -> StepTier.IRON_SPRING
        score < BOUND_MULTI -> StepTier.HIDDEN_SPRING
        else -> StepTier.MULTI_LAYER
    }

    /** 距本阶下界超出多少：下界含，恰在边界时为 0；木闩是最低阶，记 0。 */
    private fun lowerGapOf(tier: StepTier, score: Int): Int = when (tier) {
        StepTier.WOOD_BAR -> 0
        StepTier.BRASS_SPRING -> score - BOUND_BRASS
        StepTier.IRON_SPRING -> score - BOUND_IRON
        StepTier.HIDDEN_SPRING -> score - BOUND_HIDDEN
        StepTier.MULTI_LAYER -> score - BOUND_MULTI
    }

    /** 距上一阶还差多少：上界不含，差 1 即触界；多重是最高阶，记 0。 */
    private fun upperGapOf(tier: StepTier, score: Int): Int = when (tier) {
        StepTier.WOOD_BAR -> BOUND_BRASS - score
        StepTier.BRASS_SPRING -> BOUND_IRON - score
        StepTier.IRON_SPRING -> BOUND_HIDDEN - score
        StepTier.HIDDEN_SPRING -> BOUND_MULTI - score
        StepTier.MULTI_LAYER -> 0
    }

    private fun markOf(tier: StepTier): StepMark = when (tier) {
        StepTier.WOOD_BAR -> StepMark.WOOD_BAR
        StepTier.BRASS_SPRING -> StepMark.BRASS_SPRING
        StepTier.IRON_SPRING -> StepMark.IRON_SPRING
        StepTier.HIDDEN_SPRING -> StepMark.HIDDEN_SPRING
        StepTier.MULTI_LAYER -> StepMark.MULTI_LAYER
    }

    private fun reasonOf(tier: StepTier): StepReason = when (tier) {
        StepTier.WOOD_BAR -> StepReason.WOOD_BAR
        StepTier.BRASS_SPRING -> StepReason.BRASS_SPRING
        StepTier.IRON_SPRING -> StepReason.IRON_SPRING
        StepTier.HIDDEN_SPRING -> StepReason.HIDDEN_SPRING
        StepTier.MULTI_LAYER -> StepReason.MULTI_LAYER
    }

    private fun messageSuffix(tier: StepTier): String = when (tier) {
        StepTier.WOOD_BAR -> "wood"
        StepTier.BRASS_SPRING -> "brass"
        StepTier.IRON_SPRING -> "iron"
        StepTier.HIDDEN_SPRING -> "hidden"
        StepTier.MULTI_LAYER -> "multi"
    }

    /** 边界归属注记：恰在边界值落哪一阶，逐阶写死，防止后续改区间时把归属改含糊。 */
    private fun noteOf(tier: StepTier): String = when (tier) {
        StepTier.WOOD_BAR -> "低于 20 归木闩"
        StepTier.BRASS_SPRING -> "20 含、45 不含：恰 20 归铜簧"
        StepTier.IRON_SPRING -> "45 含、75 不含：恰 45 归铁簧"
        StepTier.HIDDEN_SPRING -> "75 含、110 不含：恰 75 归暗簧"
        StepTier.MULTI_LAYER -> "110 及以上归多重"
    }

    private fun onReset(): StepResolution {
        state = StepResolution(
            reason = StepReason.WOOD_BAR,
            messageKey = "",
            adviceKey = "",
            resolved = false,
            springCount = 0,
            toothCount = 0,
            torque = 0,
            score = 0,
            springPart = 0,
            toothPart = 0,
            torquePart = 0,
            tier = StepTier.WOOD_BAR,
            tierLevel = 1,
            lowerGap = 0,
            upperGap = 0,
            boundaryNote = "",
        )
        stage = StepStage.Failed
        reasonCode = 0
        lastMark = StepMark.INVALID
        lastHint = ""
        return state
    }

    companion object {
        const val CODE_INVALID_INPUT = 1
        /** 簧片权重：分层咬合是防护主结构，给最高权重。 */
        const val WEIGHT_SPRING = 10
        /** 匙齿权重：齿位多少次之。 */
        const val WEIGHT_TOOTH = 5
        /** 铜簧下界（含）。 */
        const val BOUND_BRASS = 20
        /** 铁簧下界（含）。 */
        const val BOUND_IRON = 45
        /** 暗簧下界（含）。 */
        const val BOUND_HIDDEN = 75
        /** 多重下界（含）。 */
        const val BOUND_MULTI = 110
    }
}
