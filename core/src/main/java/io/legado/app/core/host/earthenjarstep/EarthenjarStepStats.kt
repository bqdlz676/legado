package io.legado.app.core.host.earthenjarstep

/** 阶边界行：一档一行，标注上下界与开闭情况，供注记表逐行对照。 */
data class EarthenjarStepBoundaryRow(
    val tier: EarthenjarStepTier,
    val label: String,
    val lowerBound: Double,
    val upperBound: Double,
    val lowerInclusive: Boolean,
    val upperInclusive: Boolean
)

/**
 * 分阶 Stats：边界表生成、阶序强弱对照、样本分布统计。
 * 纯计算无状态；同一批样本重复汇总结果一致。
 */
class EarthenjarStepStats {

    /** 生成五档固定顺序的边界表；上界无穷大以 [Double.POSITIVE_INFINITY] 表示。 */
    fun boundaryTable(): List<EarthenjarStepBoundaryRow> = listOf(
        EarthenjarStepBoundaryRow(
            EarthenjarStepTier.LI, EarthenjarStepTier.LI.label,
            0.0, EarthenjarStepModel.BOUND_LI_JIANG, lowerInclusive = true, upperInclusive = false
        ),
        EarthenjarStepBoundaryRow(
            EarthenjarStepTier.JIANG, EarthenjarStepTier.JIANG.label,
            EarthenjarStepModel.BOUND_LI_JIANG, EarthenjarStepModel.BOUND_JIANG_GU,
            lowerInclusive = true, upperInclusive = false
        ),
        EarthenjarStepBoundaryRow(
            EarthenjarStepTier.GU, EarthenjarStepTier.GU.label,
            EarthenjarStepModel.BOUND_JIANG_GU, EarthenjarStepModel.BOUND_GU_CHUN,
            lowerInclusive = true, upperInclusive = false
        ),
        EarthenjarStepBoundaryRow(
            EarthenjarStepTier.CHUN, EarthenjarStepTier.CHUN.label,
            EarthenjarStepModel.BOUND_GU_CHUN, EarthenjarStepModel.BOUND_CHUN_ZHOU,
            lowerInclusive = true, upperInclusive = false
        ),
        EarthenjarStepBoundaryRow(
            EarthenjarStepTier.ZHOU, EarthenjarStepTier.ZHOU.label,
            EarthenjarStepModel.BOUND_CHUN_ZHOU, Double.POSITIVE_INFINITY,
            lowerInclusive = true, upperInclusive = false
        )
    )

    /**
     * 阶序强弱对照：order 大者为高阶；任一为 INVALID 时不参与强弱判定，返回 0。
     * 为什么非法不参与：负值 / NaN 本就无阶可比，强行排序会把非法样本顶到前面。
     */
    fun strengthCompare(a: EarthenjarStepTier, b: EarthenjarStepTier): Int {
        if (a == EarthenjarStepTier.INVALID || b == EarthenjarStepTier.INVALID) return 0
        return when {
            a.order > b.order -> 1
            a.order < b.order -> -1
            else -> 0
        }
    }

    /** 样本按阶计数：五阶固定顺序各占一项，INVALID 单列；空样本计数全零。 */
    fun distribution(models: List<EarthenjarStepModel>): Map<EarthenjarStepTier, Int> {
        val counter = HashMap<EarthenjarStepTier, Int>()
        for (tier in EarthenjarStepTier.values()) counter[tier] = 0
        for (model in models) {
            counter[model.tier] = (counter[model.tier] ?: 0) + 1
        }
        return counter
    }

    /** 取样本中最高阶；全为非法或空列表时回落 INVALID。 */
    fun highestTier(models: List<EarthenjarStepModel>): EarthenjarStepTier {
        var best = EarthenjarStepTier.INVALID
        for (model in models) {
            if (model.tier.order > best.order) best = model.tier
        }
        return best
    }

    /** 阶名回查；INVALID 返回其占位名，不返回 null。 */
    fun labelOf(tier: EarthenjarStepTier): String = tier.label

    /** 统计有效落阶样本数（排除 INVALID）；空列表回落 0。 */
    fun validCount(models: List<EarthenjarStepModel>): Int {
        var count = 0
        for (model in models) {
            if (model.tier != EarthenjarStepTier.INVALID) count += 1
        }
        return count
    }

    /** 阶序序列：从醴到酎固定顺序，供注记表与坐标轴统一口径。 */
    fun orderSequence(): List<EarthenjarStepTier> = listOf(
        EarthenjarStepTier.LI,
        EarthenjarStepTier.JIANG,
        EarthenjarStepTier.GU,
        EarthenjarStepTier.CHUN,
        EarthenjarStepTier.ZHOU
    )

    /** 各阶占比：以有效样本为分母；全为非法或空列表时各阶占比回落 0。 */
    fun tierRatio(models: List<EarthenjarStepModel>): Map<EarthenjarStepTier, Double> {
        val valid = validCount(models)
        val dist = distribution(models)
        val ratio = HashMap<EarthenjarStepTier, Double>()
        for (tier in EarthenjarStepTier.values()) {
            ratio[tier] = if (valid == 0) 0.0 else (dist[tier] ?: 0).toDouble() / valid
        }
        return ratio
    }

    /** 指定阶的平均度数；该阶无样本回落 0.0。 */
    fun averageDegreeOf(models: List<EarthenjarStepModel>, tier: EarthenjarStepTier): Double {
        var sum = 0.0
        var count = 0
        for (model in models) {
            if (model.tier == tier && model.degree.isFinite()) {
                sum += model.degree
                count += 1
            }
        }
        return if (count == 0) 0.0 else sum / count
    }

    /** 取样本中最低阶；全非法或空列表回落 INVALID。 */
    fun weakestTier(models: List<EarthenjarStepModel>): EarthenjarStepTier {
        var best = EarthenjarStepTier.INVALID
        for (model in models) {
            if (model.tier == EarthenjarStepTier.INVALID) continue
            if (best == EarthenjarStepTier.INVALID || model.tier.order < best.order) best = model.tier
        }
        return best
    }

    /** 有效样本占比：有效数 / 总数；空列表回落 0.0。 */
    fun validRatio(models: List<EarthenjarStepModel>): Double {
        if (models.isEmpty()) return 0.0
        return validCount(models).toDouble() / models.size
    }

    /** 边界值清单：与 Host 边界同源，单独列出供表注引用。 */
    fun boundaryValues(): List<Double> = listOf(
        EarthenjarStepModel.BOUND_LI_JIANG,
        EarthenjarStepModel.BOUND_JIANG_GU,
        EarthenjarStepModel.BOUND_GU_CHUN,
        EarthenjarStepModel.BOUND_CHUN_ZHOU
    )

    /** 两标本阶序是否同阶；任一非法返回 false。 */
    fun sameTier(a: EarthenjarStepModel, b: EarthenjarStepModel): Boolean {
        if (a.tier == EarthenjarStepTier.INVALID || b.tier == EarthenjarStepTier.INVALID) return false
        return a.tier == b.tier
    }
}
