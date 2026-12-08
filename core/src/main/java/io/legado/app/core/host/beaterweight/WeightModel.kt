package io.legado.app.core.host.beaterweight

/**
 * 织物规格候选：经密与纬密双密度，单位根/10cm。
 *
 * 口径说明：经密（warp）是纵向纱线密度，纬密（weft）是横向纱线密度；
 * 排序时两套密度按权重方案合成一个综合分，不在模型层算分。
 */
data class WeightSpec(
    val id: String,
    val warpDensity: Double,
    val weftDensity: Double
) {

    /** 权重方案：经、纬两套权重可切，权重之和恒为 1。 */
    enum class WeightScheme(
        val warpWeight: Double,
        val weftWeight: Double,
        val label: String
    ) {
        /** 均衡：经纬各占一半，用于常规规格横比。 */
        BALANCED(0.5, 0.5, "均衡"),

        /** 经重：经密占七成，适用于经向挺括类规格排序。 */
        WARP_LEAN(0.7, 0.3, "经重"),

        /** 纬重：纬密占七成，适用于纬向厚实类规格排序。 */
        WEFT_LEAN(0.3, 0.7, "纬重")
    }

    /** 排序校验码：非法候选或非法 TopK 都返回码，不抛异常。 */
    enum class WeightCode {
        /** 候选合法，排序结果可用。 */
        OK,

        /** 候选清单为空：返回空榜单而非 null。 */
        EMPTY_SPECS,

        /** TopK 非法：要求 K 为正整数。 */
        INVALID_K,

        /** 密度为负：密度不可能小于零。 */
        INVALID_DENSITY,

        /** 密度含 NaN：无法参与加权求和。 */
        NAN_DENSITY
    }

    companion object {
        /** 密度非负阈值：<0 判非法，0 是合法的稀疏边界。 */
        const val MIN_DENSITY: Double = 0.0

        /** 稠密阈值：双密合计 ≥200 根/10cm 判稠密。 */
        const val DENSE_SUM: Double = 200.0

        /** 稀疏阈值：双密合计 ≤60 根/10cm 判稀疏，介于两者之间为常规。 */
        const val SPARSE_SUM: Double = 60.0
    }

    /**
     * 校验单条候选密度。
     *
     * 先判非有限（NaN/±Inf）再判负值：NaN 与 Inf 比较不可靠，排在前面拦住脏值。
     */
    fun validate(): WeightCode {
        if (!warpDensity.isFinite() || !weftDensity.isFinite()) {
            return WeightCode.NAN_DENSITY
        }
        if (warpDensity < MIN_DENSITY || weftDensity < MIN_DENSITY) {
            return WeightCode.INVALID_DENSITY
        }
        return WeightCode.OK
    }

    /** 全量诊断：返回所有命中的校验码，供清单逐项标注。 */
    fun diagnostics(): List<WeightCode> {
        val hits = mutableListOf<WeightCode>()
        if (!warpDensity.isFinite() || !weftDensity.isFinite()) {
            hits.add(WeightCode.NAN_DENSITY)
        }
        if (!warpDensity.isNaN() && warpDensity < MIN_DENSITY) {
            hits.add(WeightCode.INVALID_DENSITY)
        }
        if (!weftDensity.isNaN() && weftDensity < MIN_DENSITY) {
            hits.add(WeightCode.INVALID_DENSITY)
        }
        return hits
    }

    /** 双密合计：用于判断规格整体疏密。 */
    fun densitySum(): Double = warpDensity + weftDensity

    /**
     * 经密占比：经密 / 双密合计；合计为零时返回 0，避免除零。
     * 用于识别经向型与纬向型规格。
     */
    fun warpShareOfDensity(): Double {
        val sum = densitySum()
        return if (sum > 0.0 && warpDensity.isFinite()) warpDensity / sum else 0.0
    }

    /** 标识是否为空串：空标识在同分排序时无法稳定定序。 */
    fun hasEmptyId(): Boolean = id.isBlank()

    /**
     * 疏密分类：按双密合计分稠密/常规/稀疏三档。
     *
     * 适用条件：密度已通过非负校验；非有限（NaN/±Inf）合计会落到稀疏档之外的兜底分支。
     */
    fun densityCategory(): String {
        val sum = densitySum()
        if (!sum.isFinite()) return "未知"
        return when {
            sum >= DENSE_SUM -> "稠密"
            sum <= SPARSE_SUM -> "稀疏"
            else -> "常规"
        }
    }

    /** 权重方案自检：经纬权重之和应为 1，防止权重配错导致分值漂移。 */
    fun schemeWeightsValid(scheme: WeightScheme): Boolean =
        kotlin.math.abs(scheme.warpWeight + scheme.weftWeight - 1.0) <= 1.0E-9

    /** 是否经向型规格：原始经密占比过半。 */
    fun isWarpLeanDensity(): Boolean = warpShareOfDensity() > 0.5

    /** 是否纬向型规格：原始纬密占比过半。 */
    fun isWeftLeanDensity(): Boolean = warpShareOfDensity() < 0.5

    /** 经纬密度差：经密减纬密，正值偏经向，负值偏纬向。 */
    fun densitySpread(): Double = warpDensity - weftDensity

    /** 双密中的较大值：识别规格最密的一维。 */
    fun densityMax(): Double = kotlin.math.max(warpDensity, weftDensity)
}
