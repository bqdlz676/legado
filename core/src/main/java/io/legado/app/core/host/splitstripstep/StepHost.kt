package io.legado.app.core.host.splitstripstep

/**
 * 劈篾分阶宿主：按篾宽把单根篾料判到五档之一。
 *
 * 边界归属写死：8.0 / 4.0 / 2.0 / 0.8 四个边界值一律归更细一档。
 * 理由：下料以篾片实际可劈到的最细状态为准，边界样品再劈一刀即入细阶；
 * 若把边界归粗阶，同一宽度会在粗档重复占量，排产与计价双算。
 * 适用条件：宽度单位统一毫米；超过工程可信范围的宽度仍按档位判，只在统计层标注。
 */
object StepHost {

    /** 主入口：校验有限性与正值，再按边界阶梯落阶。 */
    fun classify(input: StepInput): StepResult {
        val width = input.widthMm

        if (!width.isFinite()) {
            return invalid(width, StepErrorCode.NON_FINITE)
        }
        if (width <= 0.0) {
            return invalid(width, StepErrorCode.NON_POSITIVE)
        }

        val tier = tierOf(width)
        return StepResult(
            tier = tier,
            order = tier.order,
            widthMm = width,
            boundaryNote = noteOf(tier),
            errorCode = StepErrorCode.OK.code,
            nearestBoundaryGap = nearestGap(width),
            tierUsage = tier.usage
        )
    }

    /** 四条分阶边界，供距离计算统一取用。 */
    private val boundaries = listOf(
        StepBoundaries.ROUGH_MEDIUM,
        StepBoundaries.MEDIUM_FINE,
        StepBoundaries.FINE_SILK,
        StepBoundaries.SILK_HAIR
    )

    /**
     * 距最近边界的距离：判断一根篾料是否踩线。
     * 距离越小越接近跨档临界值，排产时要预留复劈余量。
     */
    private fun nearestGap(width: Double): Double =
        boundaries.minOf { kotlin.math.abs(it - width) }

    /**
     * 各档代表宽度：取档内区间中值（粗篾无上界，取参考值 10.0 毫米）。
     * 用于估算原竹可劈根数，不代表档内所有篾宽都等于该值。
     */
    fun representativeWidth(tier: StepTier): Double = when (tier) {
        StepTier.ROUGH -> 10.0
        StepTier.MEDIUM -> (StepBoundaries.ROUGH_MEDIUM + StepBoundaries.MEDIUM_FINE) / 2.0
        StepTier.FINE -> (StepBoundaries.MEDIUM_FINE + StepBoundaries.FINE_SILK) / 2.0
        StepTier.SILK -> (StepBoundaries.FINE_SILK + StepBoundaries.SILK_HAIR) / 2.0
        StepTier.HAIR -> StepBoundaries.SILK_HAIR / 2.0
        StepTier.INVALID -> 0.0
    }

    /**
     * 出材估算：原竹宽度按目标档代表宽度可劈的篾根数，向下取整。
     * 原宽非正或目标档非法时返回零；分母被代表宽度护住为正。
     */
    fun estimateSplits(originalWidthMm: Double, targetTier: StepTier): Int {
        if (!originalWidthMm.isFinite() || originalWidthMm <= 0.0) return 0
        val target = representativeWidth(targetTier)
        if (target <= 0.0) return 0
        return kotlin.math.floor(originalWidthMm / target).toInt()
    }

    /** 能否复劈到目标档：可劈根数不少于一根即成立。 */
    fun canSplitDown(originalWidthMm: Double, targetTier: StepTier): Boolean =
        estimateSplits(originalWidthMm, targetTier) >= 1

    /** 档位粗细比较：order 大者更粗；非法档不参与比较，返回 false。 */
    fun isCoarser(a: StepTier, b: StepTier): Boolean =
        a != StepTier.INVALID && b != StepTier.INVALID && a.order > b.order

    /** 档位次序比较：供排序与对账直接调用，避免散落裸 order 比较。 */
    fun compareOrder(a: StepTier, b: StepTier): Int = a.order.compareTo(b.order)

    /** 档位用途注记对外取用入口。 */
    fun usageOf(tier: StepTier): String = tier.usage

    /**
     * 按序号取边界值：0 为粗/中界，依次到 3 为丝/发界。
     * 序号越界回退最近一条边界，防止报表取空。
     */
    fun boundaryAt(index: Int): Double {
        val list = boundaries
        if (index < 0) return list.first()
        if (index >= list.size) return list.last()
        return list[index]
    }

    /** 边界条数：固定四条，供报表表头对齐。 */
    fun boundaryCount(): Int = boundaries.size

    /** 档位中文名对外取用入口。 */
    fun labelOf(tier: StepTier): String = tier.label

    /** 校验单条结果是否落有效档；非法档与错误码非 S000 均算无效。 */
    fun isValid(result: StepResult): Boolean =
        result.tier != StepTier.INVALID && result.errorCode == StepErrorCode.OK.code

    /** 档位次序对外取用入口：order 越小越细。 */
    fun orderOf(tier: StepTier): Int = tier.order

    /** 全部正式档位清单：供下拉选项与报表表头复用。 */
    fun formalTiers(): List<StepTier> =
        listOf(StepTier.HAIR, StepTier.SILK, StepTier.FINE, StepTier.MEDIUM, StepTier.ROUGH)

    /** 正式档位数量：固定五档，供分阶表头校验。 */
    fun tierCount(): Int = formalTiers().size

    /**
     * 阶梯判定：自上而下逐层收窄。
     * 每层用「大于上边界」判入本档，因此恰好等于边界值时落进下一档（更细）。
     */
    private fun tierOf(width: Double): StepTier = when {
        width > StepBoundaries.ROUGH_MEDIUM -> StepTier.ROUGH
        width > StepBoundaries.MEDIUM_FINE -> StepTier.MEDIUM
        width > StepBoundaries.FINE_SILK -> StepTier.FINE
        width > StepBoundaries.SILK_HAIR -> StepTier.SILK
        else -> StepTier.HAIR
    }

    /** 各档区间注记：随结果带出，方便工艺单直接印刷。 */
    private fun noteOf(tier: StepTier): String = when (tier) {
        StepTier.ROUGH -> "宽于 8.0 毫米，入粗篾档"
        StepTier.MEDIUM -> "4.0 < 宽 ≤ 8.0 毫米，边界 8.0 归本档"
        StepTier.FINE -> "2.0 < 宽 ≤ 4.0 毫米，边界 4.0 归本档"
        StepTier.SILK -> "0.8 < 宽 ≤ 2.0 毫米，边界 2.0 归本档"
        StepTier.HAIR -> "宽 ≤ 0.8 毫米，边界 0.8 归本档"
        StepTier.INVALID -> "宽度不可信，未分阶"
    }

    /** 非法结果工厂：档位置 INVALID，错误码与原始宽度原样保留。 */
    private fun invalid(width: Double, error: StepErrorCode): StepResult = StepResult(
        tier = StepTier.INVALID,
        order = StepTier.INVALID.order,
        widthMm = width,
        boundaryNote = error.reason,
        errorCode = error.code
    )

    /** 批量分阶入口：逐条判定，单条非法不影响其余条目。 */
    fun classifyAll(inputs: List<StepInput>): List<StepResult> =
        inputs.map { classify(it) }

    /**
     * 边界归属复核：给定宽度是否与预期档位一致。
     * 适用条件：测试与排产对账时调用；返回 true 表示落阶结果与预期相符。
     */
    fun matchesTier(width: Double, expected: StepTier): Boolean =
        classify(StepInput(width)).tier == expected

    /** 取某一档的宽度区间文字，供工艺说明复用。 */
    fun rangeLabel(tier: StepTier): String = noteOf(tier)
}
