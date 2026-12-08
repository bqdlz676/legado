package io.legado.app.core.host.fontrule

/**
 * 行距规则状态机迁移器（纯 JVM，可单测）。
 *
 * 迁移要点（对应派单判据）：
 * - 判据①：按字号推算推荐行距倍数（x100），小字号偏松、大字号偏紧；
 * - 判据②：实际行高像素 = 字号 sp × 倍数 / 100，整数截断；
 * - 判据③：字号越界计 sizeOut，倍数越界计 ratioOut，二者皆计入非法；
 * - 判据④：越界组合给 Degraded，并回落默认字号与推荐倍数；
 * - 判据⑤：Recommend 路径只带字号，倍数取推荐值并累计推荐数；
 * - 判据⑥：Ready / Degraded(有越界) / Empty(未拿到规则) / Failed(负值不变量)。
 *
 * 时间口径：本包不读系统时钟；如需时刻序列由事件入参携带。
 */
class FontruleHost {

    /** 当前规则快照（不可变，外部只读）。 */
    var state: FontruleState = FontruleState(
        sizeX10 = FontruleSpec.DEFAULT_SIZE_X10,
        ratioX100 = FontruleSpec.DEFAULT_RATIO_X100,
        lineHeightPx = FontruleSpec.lineHeightPx(FontruleSpec.DEFAULT_SIZE_X10, FontruleSpec.DEFAULT_RATIO_X100),
        recommendedRatioX100 = FontruleSpec.recommendRatio(FontruleSpec.DEFAULT_SIZE_X10),
    )
        private set

    /** 宿主显式四态。 */
    var stage: FontruleStage = FontruleStage.Empty
        private set

    /** Failed 携带的原因；常规态为 null。 */
    var reason: String? = null
        private set

    /** 最近一次事件处置标记。 */
    var lastMark: FontruleMark = FontruleMark.PLAIN
        private set

    /** 最近一次可读提示码（无则 null）。 */
    var lastHint: String? = null
        private set

    /** 只读累计统计，不参与判定。 */
    var stats: FontruleStats = FontruleStats.Empty
        private set

    /** 是否出现过越界（Degraded 口径，一旦落定不被常规事件覆盖）。 */
    private var hasDegraded: Boolean = false

    /** 是否已拿到有效规则。 */
    private var ruleSet: Boolean = false

    /** 事件入口：每条事件先计入事件总数，再按封闭集合分发；下发规则、推荐与复位在此收口，避免旁路直接改态。 */
    fun dispatch(event: FontruleEvent): FontruleState {
        stats = stats.copy(eventTotal = stats.eventTotal + 1)
        return when (event) {
            is FontruleEvent.SetRule -> onSetRule(event.sizeX10, event.ratioX100)
            is FontruleEvent.Recommend -> onRecommend(event.sizeX10)
            FontruleEvent.Reset -> onReset()
        }
    }

    /** 判据③④：下发字号与倍数；任一越界降级并回落推荐值。 */
    private fun onSetRule(sizeX10: Int, ratioX100: Int): FontruleState {
        if (sizeX10 < 0 || ratioX100 < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontruleStage.Failed
            reason = "negative rule value"
            lastMark = FontruleMark.INVALID
            lastHint = "negative-rule"
            return state
        }
        val sizeBad = !FontruleSpec.sizeInRange(sizeX10)
        val ratioBad = !FontruleSpec.ratioInRange(ratioX100)
        if (sizeBad) stats = stats.copy(sizeOutCount = stats.sizeOutCount + 1)
        if (ratioBad) stats = stats.copy(ratioOutCount = stats.ratioOutCount + 1)
        if (sizeBad || ratioBad) {
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            hasDegraded = true
            val fallbackSize = FontruleSpec.DEFAULT_SIZE_X10
            val fallbackRatio = FontruleSpec.recommendRatio(fallbackSize)
            apply(fallbackSize, fallbackRatio)
            lastMark = FontruleMark.FALLBACK
            lastHint = "rule-out-of-range"
            refreshStage()
            return state
        }
        apply(sizeX10, ratioX100)
        lastMark = FontruleMark.PLAIN
        lastHint = null
        refreshStage()
        return state
    }

    /** 判据⑤：按字号求推荐倍数；字号越界同样回落默认档。 */
    private fun onRecommend(sizeX10: Int): FontruleState {
        if (sizeX10 < 0) {
            stats = stats.copy(rejectedCount = stats.rejectedCount + 1)
            stage = FontruleStage.Failed
            reason = "size negative"
            lastMark = FontruleMark.INVALID
            lastHint = "negative-size"
            return state
        }
        stats = stats.copy(recommendCount = stats.recommendCount + 1)
        if (!FontruleSpec.sizeInRange(sizeX10)) {
            stats = stats.copy(sizeOutCount = stats.sizeOutCount + 1)
            stats = stats.copy(invalidCount = stats.invalidCount + 1)
            stats = stats.copy(degradedCount = stats.degradedCount + 1)
            stats = stats.copy(fallbackCount = stats.fallbackCount + 1)
            hasDegraded = true
            val fallbackSize = FontruleSpec.DEFAULT_SIZE_X10
            apply(fallbackSize, FontruleSpec.recommendRatio(fallbackSize))
            lastMark = FontruleMark.FALLBACK
            lastHint = "size-out-of-range"
            refreshStage()
            return state
        }
        apply(sizeX10, FontruleSpec.recommendRatio(sizeX10))
        lastMark = FontruleMark.RECOMMENDED
        lastHint = null
        refreshStage()
        return state
    }

    /** 复位到初始快照；累计统计不清零。 */
    private fun onReset(): FontruleState {
        state = FontruleState(
            sizeX10 = FontruleSpec.DEFAULT_SIZE_X10,
            ratioX100 = FontruleSpec.DEFAULT_RATIO_X100,
            lineHeightPx = FontruleSpec.lineHeightPx(FontruleSpec.DEFAULT_SIZE_X10, FontruleSpec.DEFAULT_RATIO_X100),
            recommendedRatioX100 = FontruleSpec.recommendRatio(FontruleSpec.DEFAULT_SIZE_X10),
        )
        ruleSet = false
        hasDegraded = false
        stage = FontruleStage.Empty
        reason = null
        lastMark = FontruleMark.PLAIN
        lastHint = null
        return state
    }

    /** 落字号与倍数，重算行高与推荐倍数。 */
    private fun apply(sizeX10: Int, ratioX100: Int) {
        ruleSet = true
        state = FontruleState(
            sizeX10 = sizeX10,
            ratioX100 = ratioX100,
            lineHeightPx = FontruleSpec.lineHeightPx(sizeX10, ratioX100),
            recommendedRatioX100 = FontruleSpec.recommendRatio(sizeX10),
        )
    }

    /** 按累计口径刷新宿主状态；Failed 一旦落定不被常规事件覆盖。 */
    private fun refreshStage() {
        if (stage == FontruleStage.Failed) return
        stage = when {
            hasDegraded -> FontruleStage.Degraded
            !ruleSet -> FontruleStage.Empty
            else -> FontruleStage.Ready
        }
    }
}
