package io.legado.app.core.host.sidehallstep

import kotlin.math.abs
import kotlin.math.isFinite
import kotlin.math.isNaN

/**
 * 台基层阶判定宿主：纯函数，落档规则与边界口径固定在本类内，不依赖外部配置。
 * 适用条件：边界值归入上一档；非标准层级（负高、非数）写死归素土并在结果中标记。
 */
class SidehallStepHost {

    /**
     * 主入口：按高度落档，人工指定优先于高度判定。
     * 判定顺序先排非数，再排负高，再看强制层级，最后走标准区间落档。
     */
    fun classify(input: StepInput): StepResult {
        // 非数排查：NaN 与无穷大无法比较边界，兜底归素土并标记非法
        if (input.height.isNaN() || !input.height.isFinite()) {
            return fallback(StepTier.SOIL, StepCode.ERR_NAN, "台基高非有限值，按残损数据兜底归素土")
        }
        // 非标准层级归属写死：负高不成形制，兜底归素土，同时保留异常标记供排查
        if (input.height < 0.0) {
            return fallback(StepTier.SOIL, StepCode.WARN_NEGATIVE, "负台基高属非标准层级，写死归素土")
        }
        // 人工指定层级优先：考证后可强制归档，边界取该档区间，不随高度重判
        val forced = input.forced
        if (forced != null) {
            return StepResult(
                tier = forced,
                lower = forced.lower,
                upper = forced.upper,
                normalized = false,
                code = StepCode.OK_FORCED,
                note = "人工指定为${forced.label}，边界不随高度判定"
            )
        }
        // 标准落档：按五档区间依次匹配，边界值归入上一档
        val tier = bandOf(input.height)
        return StepResult(
            tier = tier,
            lower = tier.lower,
            upper = tier.upper,
            normalized = true,
            code = StepCode.OK,
            note = "高度 ${input.height} 米落入${tier.label}档"
        )
    }

    /** 便捷重载：只传高度，按标准区间落档 */
    fun classifyRaw(height: Double): StepResult = classify(StepInput(height))

    /** 标准落档：五档顺序匹配，素土兜底所有未被上层覆盖的非负小值 */
    internal fun bandOf(height: Double): StepTier = when {
        height < EDGE_SINGLE -> StepTier.SOIL
        height < EDGE_DOUBLE -> StepTier.SINGLE
        height < EDGE_TRIPLE -> StepTier.DOUBLE
        height < EDGE_SUMERU -> StepTier.TRIPLE
        else -> StepTier.SUMERU
    }

    /** 取某档上下界：供注记展示与边界核对使用 */
    fun boundsOf(tier: StepTier): Pair<Double, Double> = tier.lower to tier.upper

    /**
     * 距最近阶边界的距离：取高度到四条阶边的绝对差最小值。
     * 适用条件：仅对有限非负高度计算；非有限值返回 0.0 兜底，不抛异常。
     */
    fun nearestEdgeDistance(height: Double): Double {
        if (height.isNaN() || !height.isFinite() || height < 0.0) return 0.0
        val edges = listOf(EDGE_SINGLE, EDGE_DOUBLE, EDGE_TRIPLE, EDGE_SUMERU)
        return edges.minOf { abs(height - it) }
    }

    /** 是否贴在阶边界上：与四条阶边任一差值小于一厘米视为边界值，供等值归属核对 */
    fun isBoundaryHeight(height: Double): Boolean {
        if (height.isNaN() || !height.isFinite() || height < 0.0) return false
        val edges = listOf(EDGE_SINGLE, EDGE_DOUBLE, EDGE_TRIPLE, EDGE_SUMERU)
        return edges.any { abs(height - it) <= BOUNDARY_EPSILON }
    }

    /**
     * 层级进阶链：由素土逐级升到当前档，含两端。
     * 适用条件：兜底与强制层级也按其档序出链，便于对照抬升路径。
     */
    fun tierChain(result: StepResult): StepChain {
        val all = StepTier.values()
        val chain = all.take(result.tier.ordinalIndex + 1)
        return StepChain(result.tier, chain)
    }

    /** 档间跨度：上下界之差；开区间端为无穷大时返回无穷大，不做截断 */
    fun tierSpan(tier: StepTier): Double = tier.upper - tier.lower

    /** 上一档：须弥座之上无档，返回 null；供层级递进提示使用 */
    fun nextTier(tier: StepTier): StepTier? {
        val index = tier.ordinalIndex + 1
        return StepTier.values().getOrNull(index)
    }

    /** 档序标签：按序数返回层级中文名，序数越界兜底素土 */
    fun labelOfOrdinal(ordinal: Int): String {
        val tier = StepTier.values().getOrNull(ordinal) ?: StepTier.SOIL
        return tier.label
    }

    /** 全部档位：按由低到高顺序返回，供遍历与对照表使用 */
    fun allTiers(): List<StepTier> = StepTier.values().toList()

    /** 阶边界一览：四条阶边各自连接的下档与上档，边界值归入上档 */
    fun edges(): List<TierEdge> = listOf(
        TierEdge(EDGE_SINGLE, StepTier.SOIL, StepTier.SINGLE),
        TierEdge(EDGE_DOUBLE, StepTier.SINGLE, StepTier.DOUBLE),
        TierEdge(EDGE_TRIPLE, StepTier.DOUBLE, StepTier.TRIPLE),
        TierEdge(EDGE_SUMERU, StepTier.TRIPLE, StepTier.SUMERU)
    )

    /** 层级比较：按档序高低比较，供批次排序使用 */
    fun compareTier(a: StepTier, b: StepTier): Int =
        a.ordinalIndex.compareTo(b.ordinalIndex)

    /** 人工强制结果：直接按指定档构造落档结果，口径与主入口强制分支一致 */
    fun forcedResult(tier: StepTier): StepResult = StepResult(
        tier = tier,
        lower = tier.lower,
        upper = tier.upper,
        normalized = false,
        code = StepCode.OK_FORCED,
        note = "人工指定为${tier.label}，边界不随高度判定"
    )

    /** 层级序数：越界序数夹持到素土或须弥座，供归一化与排序使用 */
    fun ordinalOf(tier: StepTier): Int = tier.ordinalIndex

    /** 归一化序数：档序除以最高档序，落到零到一区间，供权重计算复用 */
    fun normalizedOrdinal(tier: StepTier): Double =
        tier.ordinalIndex.toDouble() / StepTier.values().last().ordinalIndex

    /** 不低于某档：按档序判断层级是否达到指定档，供等级筛选使用 */
    fun isAtLeast(tier: StepTier, threshold: StepTier): Boolean =
        tier.ordinalIndex >= threshold.ordinalIndex

    /** 高度人读描述：按落档结果拼出区间与归属说明 */
    fun heightDescription(result: StepResult): String =
        "${result.tier.label}（${result.lower}–${result.upper} 米）：${result.note}"

    /** 阶边数量：固定四条内部分界，供边界完整性核对 */
    fun edgeCount(): Int = edges().size

    /** 兜底档位：非标准层级统一归入素土，口径与主入口兜底分支一致 */
    fun fallbackTier(): StepTier = StepTier.SOIL

    /** 阶边人读描述：输出边界高度与上下相邻档位 */
    fun describeEdge(edge: TierEdge): String =
        "${edge.edge} 米：${edge.lowerTier.label} → ${edge.upperTier.label}"

    /** 按档序排序档位：由低到高返回，供对照表与图例使用 */
    fun sortedTiers(): List<StepTier> = allTiers().sortedBy { it.ordinalIndex }

    /** 结论码人读标签：供统计列表与排查界面统一展示 */
    fun codeLabel(code: StepCode): String = when (code) {
        StepCode.OK -> "标准落档"
        StepCode.OK_FORCED -> "人工强制"
        StepCode.ERR_NAN -> "非数兜底"
        StepCode.WARN_NEGATIVE -> "负高兜底"
    }

    /** 全部结论码标签：供遍历展示结论口径 */
    fun codeLabels(): List<StepCodeLabel> = StepCode.values().map { StepCodeLabel(it, codeLabel(it)) }

    /**
     * 诊断：逐条列出高度字段的异常原因；标准落档返回空列表。
     * 适用条件：诊断只描述问题，不修改原始高度，供排查界面逐条展示。
     */
    fun diagnose(input: StepInput): List<StepDiagnosis> {
        val issues = mutableListOf<StepDiagnosis>()
        when {
            input.height.isNaN() || !input.height.isFinite() ->
                issues.add(StepDiagnosis("台基高", "高度非有限值", StepCode.ERR_NAN))
            input.height < 0.0 ->
                issues.add(StepDiagnosis("台基高", "负高属非标准层级", StepCode.WARN_NEGATIVE))
            input.forced != null ->
                issues.add(StepDiagnosis("强制层级", "人工指定覆盖高度判定", StepCode.OK_FORCED))
        }
        return issues
    }

    /** 兜底结果：层级固定，区间取该档，normalized 记为 false */
    private fun fallback(tier: StepTier, code: StepCode, note: String): StepResult =
        StepResult(tier, tier.lower, tier.upper, normalized = false, code = code, note = note)

    /** 判读是否为标准层级：仅 OK 码下落档可被形制统计直接采信 */
    fun isStandard(result: StepResult): Boolean = result.code == StepCode.OK

    /** 人读摘要：输出档位标签与边界区间 */
    fun describe(result: StepResult): String =
        "${result.tier.label}档，区间 [${result.lower}, ${result.upper})：${result.note}"

    /** 边界判定容差（米）：一厘米以内视为贴边，吸收浮点比较误差 */
    private companion object {
        const val BOUNDARY_EPSILON = 0.01
    }
}
