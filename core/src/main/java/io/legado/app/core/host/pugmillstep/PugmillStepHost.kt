package io.legado.app.core.host.pugmillstep

import kotlin.math.isFinite

/**
 * 装烧密度分阶执行层：把装填率落入五阶之一，并写死边界归属。
 * 判定口径：左闭右开，满阶右端闭；恰在边界值时归上一阶段的起始阶（见各阶注释）。
 * 设计约束：非法密度走错误码对象，不抛异常、不返回 null。
 */
class PugmillStepHost {

    /**
     * 主入口：对单个密度值落阶。
     * 为什么先判有限值：NaN 与任何数比较都为 false，不前置拦截会误落满阶。
     */
    fun classify(density: Double): StepResult {
        if (!density.isFinite()) {
            return invalid(StepCode.NON_FINITE, density, "含非有限值（NaN 或无穷大）")
        }

        // 负密度在窑业上无意义，判 1 号错误码。
        if (density < 0.0) {
            return invalid(StepCode.NEGATIVE, density, "密度为负")
        }

        // 密度大于 1 表示装填率溢出，判 2 号错误码。
        if (density > 1.0) {
            return invalid(StepCode.OVER_ONE, density, "密度大于一")
        }

        // 逐级比较：先疏，再松、匀、密，余下落满。顺序即边界归属顺序，不可调换。
        when {
            density < StepTier.SPARSE.upper -> {
                // [0.00, 0.35)：0.35 本身不归疏阶。
                return valid(density, StepTier.SPARSE, "0.35 归松阶，疏阶不含 0.35")
            }
            density < StepTier.LOOSE.upper -> {
                // [0.35, 0.50)：0.35 含于本阶；0.50 本身不归松阶。
                return valid(density, StepTier.LOOSE, "0.35 归松阶，0.50 归匀阶")
            }
            density < StepTier.EVEN.upper -> {
                // [0.50, 0.65)：0.50 含于本阶；0.65 本身不归匀阶。
                return valid(density, StepTier.EVEN, "0.50 归匀阶，0.65 归密阶")
            }
            density < StepTier.DENSE.upper -> {
                // [0.65, 0.80)：0.65 含于本阶；0.80 本身不归密阶。
                return valid(density, StepTier.DENSE, "0.65 归密阶，0.80 归满阶")
            }
            else -> {
                // [0.80, 1.00]：0.80 与 1.00 均含于满阶。
                return valid(density, StepTier.PACKED, "0.80 归满阶，1.00 亦归满阶")
            }
        }
    }

    /** 批量落阶：保留顺序，非法条目对应结果的 tier 为 null，供统计层分拣。 */
    fun classifyAll(densities: List<Double>): List<StepResult> {
        return densities.map { classify(it) }
    }

    /**
     * 判断密度是否落在某阶闭开区间内；满阶按闭区间处理。
     * 适用条件：供测试或外部回查边界归属，口径与 classify 完全一致。
     */
    fun inTier(density: Double, tier: StepTier): Boolean {
        if (!density.isFinite() || density < 0.0 || density > 1.0) return false
        val lowerHit = density >= tier.lower
        val upperHit = if (tier == StepTier.PACKED) density <= tier.upper else density < tier.upper
        return lowerHit && upperHit
    }

    /** 取某阶的区间上下界；供外部回查边界值，不复制一份边界常量。 */
    fun boundsOf(tier: StepTier): Pair<Double, Double> = tier.lower to tier.upper

    /**
     * 取相邻阶：direction 为 1 取更密一阶，-1 取更疏一阶；越界返回 null。
     * 适用条件：标注批次升降档趋势，阶序由枚举声明顺序决定。
     */
    fun neighbor(tier: StepTier, direction: Int): StepTier? {
        return StepTier.atOrdinal(tier.ordinal + direction)
    }

    /**
     * 密度到上边界的距离：正值表示距出阶还差多少；已在上边界记零。
     * 适用条件：注记某件再密多少会升阶；非法密度返回 NaN 交上层兜底。
     */
    fun gapToUpper(density: Double, tier: StepTier): Double {
        if (!inTier(density, tier)) return Double.NaN
        return (tier.upper - density).coerceAtLeast(0.0)
    }

    /** 有效密度均值：仅统计合法落阶条目；空批或全非法返回零。 */
    fun meanValid(densities: List<Double>): Double {
        val valid = classifyAll(densities).filter { it.tier != null }
        if (valid.isEmpty()) return 0.0
        return valid.sumOf { it.density } / valid.size
    }

    /**
     * 入参体检：返回问题说明列表；空列表表示密度可落阶。
     * 为什么单列体检：供上层批量预检，不改变 classify 的错误码口径。
     */
    fun validate(density: Double): List<String> {
        val issues = mutableListOf<String>()
        if (!density.isFinite()) issues.add("密度非有限")
        if (density < 0.0) issues.add("密度为负")
        if (density > 1.0) issues.add("密度大于一")
        return issues
    }

    /** 公开落阶查询：合法返回阶，非法返回 null；供需要裸阶名的调用方使用。 */
    fun tierOf(density: Double): StepTier? = classify(density).tier

    /** 批量取裸阶序列：非法条目位置留 null，长度与入参一致。 */
    fun tierSequence(densities: List<Double>): List<StepTier?> {
        return classifyAll(densities).map { it.tier }
    }

    /** 查分界值归属阶；非分界值返回 null，口径与边界表一致。 */
    fun boundaryOwner(value: Double): StepTier? = StepBoundaryTable.ownerOf(value)

    /** 批量取阶名标签：非法条目记空串，保留原列表长度便于对齐入参。 */
    fun classifyLabels(densities: List<Double>): List<String> {
        return classifyAll(densities).map { it.label }
    }

    /** 有效密度中位数：先排序再取中间项；偶数件取中间两项均值；全非法返回零。 */
    fun medianValid(densities: List<Double>): Double {
        val valid = classifyAll(densities).filter { it.tier != null }.map { it.density }.sorted()
        if (valid.isEmpty()) return 0.0
        val mid = valid.size / 2
        return if (valid.size % 2 == 1) valid[mid] else (valid[mid - 1] + valid[mid]) / 2.0
    }

    /** 构造有效结果：补全区间边界与中点字段，落阶口径集中在此。 */
    private fun valid(density: Double, tier: StepTier, note: String): StepResult {
        return StepResult(
            code = StepCode.OK,
            density = density,
            tier = tier,
            label = tier.label,
            boundaryNote = note,
            lowerBound = tier.lower,
            upperBound = tier.upper,
            midpoint = tier.midpoint()
        )
    }

    /** 构造非法结果：边界与中点兜底为零，tier 为 null。 */
    private fun invalid(code: Int, density: Double, message: String): StepResult {
        return StepResult(
            code = code,
            density = density,
            tier = null,
            label = message,
            boundaryNote = "非法输入不参与落阶",
            lowerBound = 0.0,
            upperBound = 0.0,
            midpoint = 0.0
        )
    }
}
