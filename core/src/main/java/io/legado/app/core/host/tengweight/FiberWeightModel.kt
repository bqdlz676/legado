package io.legado.app.core.host.tengweight

/**
 * 纤维双权重排序 · 数据层。
 * 条目字段校验、两套权重方案、单条贡献分解都在本层定型；排序与 TopK 由 Host 完成。
 */

/** 条目校验错误码：逐字段成码，重复 id 单独成码保证排名键唯一。 */
enum class WeightErrorCode {
    /** 校验通过。 */
    OK,
    /** 条目标识为空：排名结果无法引用。 */
    ID_EMPTY,
    /** 密度是 NaN。 */
    DENSITY_NAN,
    /** 密度为负：纤维占比不允许反向。 */
    DENSITY_NEGATIVE,
    /** 吸墨率是 NaN。 */
    ABSORBENCY_NAN,
    /** 吸墨率为负。 */
    ABSORBENCY_NEGATIVE,
    /** 标识重复：同名列两条会让 TopK 归属歧义。 */
    DUPLICATE_ID
}

/**
 * 纤维条目。
 * @param id 唯一标识，非空。
 * @param density 纤维密度，[0,1]，单位体积纤维占比。
 * @param absorbency 吸墨率，[0,1]，纸面留存墨量比例。
 */
data class FiberEntry(
    val id: String,
    val density: Double,
    val absorbency: Double
) {

    /** 字段校验：先拦空 id，再按非有限 → 负数顺序逐字段拦截。 */
    fun validate(): WeightErrorCode {
        if (id.isBlank()) return WeightErrorCode.ID_EMPTY
        if (!density.isFinite()) return WeightErrorCode.DENSITY_NAN
        if (density < 0.0) return WeightErrorCode.DENSITY_NEGATIVE
        if (!absorbency.isFinite()) return WeightErrorCode.ABSORBENCY_NAN
        if (absorbency < 0.0) return WeightErrorCode.ABSORBENCY_NEGATIVE
        return WeightErrorCode.OK
    }

    /** 原始性状合计：密度加吸墨率，未加权的横向对照量。 */
    fun rawSum(): Double = density + absorbency

    /** 性状是否均衡：两侧差 ≤ 0.2 视为均衡，否则偏科。 */
    fun balancedTrait(): Boolean = Math.abs(density - absorbency) <= 0.2

    /** 密度占原始性状的比例；两侧合计为 0 时退 0.5 兜底，避免除零。 */
    fun traitRatio(): Double {
        val sum = density + absorbency
        if (sum <= 0.0) return 0.5
        return density / sum
    }
}

/**
 * 两套可切权重。
 * @param densityWeight 密度侧权重。
 * @param absorbencyWeight 吸墨侧权重。
 */
enum class WeightScheme(val densityWeight: Double, val absorbencyWeight: Double) {
    /** 均衡：两侧各半，不偏向单一纤维性状。 */
    BALANCED(0.5, 0.5),
    /** 纤维偏重：密度占七成，吸墨占三成，适合看纤维骨架的场景。 */
    FIBER_HEAVY(0.7, 0.3);

    /** 权重和恒为 1：贡献分解可直接解释为两侧占比，不再运行时归一。 */
    fun totalWeight(): Double = densityWeight + absorbencyWeight

    /** 另一套方案：界面切换按钮的对照口径。 */
    fun opposite(): WeightScheme = when (this) {
        BALANCED -> FIBER_HEAVY
        FIBER_HEAVY -> BALANCED
    }

    /** 方案中文名：供快照与界面标注权重口径。 */
    fun label(): String = when (this) {
        BALANCED -> "均衡"
        FIBER_HEAVY -> "纤维偏重"
    }
}

/** 得分主导侧：密度侧、吸墨侧或两侧持平。 */
enum class DominantSide {
    /** 密度侧占优。 */
    DENSITY,
    /** 吸墨侧占优。 */
    ABSORBENCY,
    /** 两侧持平。 */
    BALANCED
}

/** 名次档位：按排名位置在全量中的比例分头 / 中 / 尾三档。 */
enum class ScoreTier {
    /** 头部：排名位于前 1/3。 */
    TOP,
    /** 中部：排名位于中 1/3。 */
    MID,
    /** 尾部：排名位于后 1/3。 */
    TAIL
}

/**
 * 单条贡献分解。
 * @param id 条目标识。
 * @param densityScore 密度侧得分 = 密度 × 密度权重。
 * @param absorbencyScore 吸墨侧得分 = 吸墨率 × 吸墨权重。
 * @param total 两侧合计，排序键。
 */
data class FiberScore(
    val id: String,
    val densityScore: Double,
    val absorbencyScore: Double,
    val total: Double
) {

    /** 密度侧占比：密度得分 / 合计；合计为 0 时退 0.5 兜底，避免除零。 */
    fun densityShare(): Double {
        if (total <= 0.0) return 0.5
        return densityScore / total
    }

    /** 吸墨侧占比：与密度侧互补。 */
    fun absorbencyShare(): Double = 1.0 - densityShare()

    /**
     * 与上一名的分差：上一名总分减本条；本条为榜首时返回 0。
     * 为什么记分差：头部紧凑程度要看分差，单看总分看不出差距。
     */
    fun gapToPrev(prev: FiberScore?): Double = if (prev == null) 0.0 else prev.total - total

    /** 名次百分位：0 起名次 / 总数；总数为 0 退 0。 */
    fun percentile(rankIndex: Int, totalCount: Int): Double {
        if (totalCount <= 1) return 0.0
        return rankIndex.toDouble() / (totalCount - 1)
    }

    /** 按百分位落档：前三分之一头部，后三分之一尾部，其余中部。 */
    fun tier(rankIndex: Int, totalCount: Int): ScoreTier {
        val p = percentile(rankIndex, totalCount)
        return when {
            p < 1.0 / 3.0 -> ScoreTier.TOP
            p < 2.0 / 3.0 -> ScoreTier.MID
            else -> ScoreTier.TAIL
        }
    }

    /** 得分主导侧：两侧差 0.05 以内记持平，否则按较高一侧判。 */
    fun dominantSide(): DominantSide {
        val diff = densityScore - absorbencyScore
        return when {
            diff > 0.05 -> DominantSide.DENSITY
            diff < -0.05 -> DominantSide.ABSORBENCY
            else -> DominantSide.BALANCED
        }
    }
}
