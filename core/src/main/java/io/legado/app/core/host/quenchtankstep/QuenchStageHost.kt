package io.legado.app.core.host.quenchtankstep

/**
 * 锻淬分阶判定宿主。
 * 边界归属写死规则：等于上界值时归入高阶（上一档）。
 * 为什么这样定：碳含量到达某档工艺的阈值，就意味着已经按该档工艺处理，
 * 若边界归低阶，统计时同一档工艺会被两段阈值各算一次，台账重复。
 * 适用条件：碳含量以重量百分比计；非有限值、负值、超上限都回退到确定阶段，不抛异常。
 */
class QuenchStageHost {

    /** 落阶主入口：按样本碳含量返回阶段结果；不抛异常，永远返回确定对象。 */
    fun classify(sample: CarbonSample): StageResult {
        val carbon = sample.carbonPct

        // 非有限值兜底：NaN/无穷不参与比较，统一回冶炼档，备注里写清是兜底而非判定。
        if (!carbon.isFinite()) {
            return StageResult(
                stage = QuenchStage.SMELT,
                boundary = null,
                side = BoundarySide.BELOW,
                reason = "碳含量非有限值，按初始冶炼档兜底，待补录后重新判定"
            )
        }

        // 负值兜底：碳含量不可能为负，归入冶炼档并提示录入异常。
        if (carbon < StageBounds.MIN_CARBON) {
            return StageResult(
                stage = QuenchStage.SMELT,
                boundary = null,
                side = BoundarySide.BELOW,
                reason = "碳含量为负，属录入异常，回退冶炼档"
            )
        }

        // 超上限兜底：超过常见钢种区间，仍按回火档收口，备注提示需核验成分。
        if (carbon > StageBounds.MAX_CARBON) {
            return StageResult(
                stage = QuenchStage.TEMPER,
                boundary = StageBounds.UPPER_QUENCH,
                side = BoundarySide.ABOVE,
                reason = "碳含量超出常见区间，按回火档收口并提示核验成分"
            )
        }

        // 逐阶比较：边界用 >= 归入高阶；恰等于边界时 side 记 ON_BOUNDARY。
        when {
            carbon >= StageBounds.UPPER_QUENCH -> return stageResult(
                QuenchStage.TEMPER, StageBounds.UPPER_QUENCH, carbon, "达到或超过淬火上界，进入回火档"
            )
            carbon >= StageBounds.UPPER_SHAPE -> return stageResult(
                QuenchStage.QUENCH, StageBounds.UPPER_SHAPE, carbon, "达到或超过成型上界，进入淬火档"
            )
            carbon >= StageBounds.UPPER_FOLD_FORGE -> return stageResult(
                QuenchStage.SHAPE, StageBounds.UPPER_FOLD_FORGE, carbon, "达到或超过锻打上界，进入成型档"
            )
            carbon >= StageBounds.UPPER_SMELT -> return stageResult(
                QuenchStage.FOLD_FORGE, StageBounds.UPPER_SMELT, carbon, "达到或超过冶炼上界，进入反复锻打档"
            )
            else -> return StageResult(
                stage = QuenchStage.SMELT,
                boundary = StageBounds.UPPER_SMELT,
                side = BoundarySide.BELOW,
                reason = "低于冶炼上界，仍处原料冶炼档"
            )
        }
    }

    /** 批量判定：顺序保留，不静默丢项。 */
    fun classifyAll(samples: List<CarbonSample>): List<StageResult> =
        samples.map { classify(it) }

    /** 边界侧判定：与阈值相等记 ON_BOUNDARY，低于记 BELOW，高于记 ABOVE。 */
    private fun sideOf(value: Double, boundary: Double): BoundarySide = when {
        value == boundary -> BoundarySide.ON_BOUNDARY
        value > boundary -> BoundarySide.ABOVE
        else -> BoundarySide.BELOW
    }

    /** 组装阶段结果，统一补齐归属侧与判因。 */
    private fun stageResult(
        stage: QuenchStage,
        boundary: Double,
        carbon: Double,
        reason: String
    ): StageResult = StageResult(
        stage = stage,
        boundary = boundary,
        side = sideOf(carbon, boundary),
        reason = reason
    )

    /** 相邻阶递进：给定当前阶，返回下一阶；回火已是末阶，原地返回。 */
    fun nextStage(stage: QuenchStage): QuenchStage {
        val all = enumValues<QuenchStage>()
        val next = stage.ordinal + 1
        return if (next < all.size) all[next] else stage
    }

    /** 是否可回炉：低阶（冶炼、锻打）允许回炉重炼，高阶工艺不回退。 */
    fun canReforge(stage: QuenchStage): Boolean =
        stage == QuenchStage.SMELT || stage == QuenchStage.FOLD_FORGE

    /** 阶工艺画像：按阶段返回温度、工时与说明；画像表写死，便于排产对照。 */
    fun profileFor(stage: QuenchStage): StageProfile = when (stage) {
        QuenchStage.SMELT -> StageProfile(
            stage = stage,
            lowerBound = StageBounds.MIN_CARBON,
            upperBound = StageBounds.UPPER_SMELT,
            minTempC = 1200,
            maxTempC = 1400,
            referenceHours = 4.0,
            description = "熔化原料、排渣去气，成分尚在调配"
        )
        QuenchStage.FOLD_FORGE -> StageProfile(
            stage = stage,
            lowerBound = StageBounds.UPPER_SMELT,
            upperBound = StageBounds.UPPER_FOLD_FORGE,
            minTempC = 900,
            maxTempC = 1100,
            referenceHours = 6.0,
            description = "反复折叠锻打，挤出夹杂、致密组织"
        )
        QuenchStage.SHAPE -> StageProfile(
            stage = stage,
            lowerBound = StageBounds.UPPER_FOLD_FORGE,
            upperBound = StageBounds.UPPER_SHAPE,
            minTempC = 800,
            maxTempC = 1000,
            referenceHours = 3.0,
            description = "开坯修形，定剑身轮廓与脊线"
        )
        QuenchStage.QUENCH -> StageProfile(
            stage = stage,
            lowerBound = StageBounds.UPPER_SHAPE,
            upperBound = StageBounds.UPPER_QUENCH,
            minTempC = 780,
            maxTempC = 850,
            referenceHours = 1.5,
            description = "加热至临界温度后淬水，硬化刃口"
        )
        QuenchStage.TEMPER -> StageProfile(
            stage = stage,
            lowerBound = StageBounds.UPPER_QUENCH,
            upperBound = StageBounds.MAX_CARBON,
            minTempC = 150,
            maxTempC = 250,
            referenceHours = 2.0,
            description = "低温回火，消除淬火内应力、保留韧性"
        )
    }

    /** 全部画像：按阶序排列，供工艺表整批渲染。 */
    fun allProfiles(): List<StageProfile> =
        enumValues<QuenchStage>().map { profileFor(it) }

    /** 阶间交接边：四条边界把五阶串成一条工艺链。 */
    fun transitions(): List<StageTransition> = listOf(
        StageTransition(QuenchStage.SMELT, QuenchStage.FOLD_FORGE, StageBounds.UPPER_SMELT, "成分达标后转入折叠锻打"),
        StageTransition(QuenchStage.FOLD_FORGE, QuenchStage.SHAPE, StageBounds.UPPER_FOLD_FORGE, "组织致密后转入成型"),
        StageTransition(QuenchStage.SHAPE, QuenchStage.QUENCH, StageBounds.UPPER_SHAPE, "轮廓定形后转入淬火"),
        StageTransition(QuenchStage.QUENCH, QuenchStage.TEMPER, StageBounds.UPPER_QUENCH, "淬火成型后转入回火")
    )

    /** 碳含量粗分档：低碳/中碳/高碳，阈值与落阶边界对齐。 */
    fun tierOf(carbon: Double): CarbonTier {
        if (!carbon.isFinite() || carbon < 0.0) return CarbonTier.LOW
        return when {
            carbon < StageBounds.UPPER_FOLD_FORGE -> CarbonTier.LOW
            carbon < StageBounds.UPPER_SHAPE -> CarbonTier.MEDIUM
            else -> CarbonTier.HIGH
        }
    }

    /** 两阶间距：阶序差绝对值，用于评估回炉跨阶成本。 */
    fun stageDistance(a: QuenchStage, b: QuenchStage): Int =
        kotlin.math.abs(a.ordinal - b.ordinal)

    /** 是否末阶：回火之后不再递进。 */
    fun isFinalStage(stage: QuenchStage): Boolean = stage == QuenchStage.TEMPER

    /** 结果一句话描述：拼上阶名与判因，供列表行直接展示。 */
    fun describe(result: StageResult): String =
        "${result.stage.label}：${result.reason}"
}
