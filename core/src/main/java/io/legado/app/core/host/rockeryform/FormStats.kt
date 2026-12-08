package io.legado.app.core.host.rockeryform

import kotlin.math.isFinite

/**
 * 园景形态汇总统计：对一批 FormResult 做有效/无效计数、疏密比均值与极值、容量合计、档位分布。
 * 空列表必须返回全零的确定对象，不抛异常、不返回 null；这是批量统计的兜底口径。
 */
data class FormStatsSummary(
    val validCount: Int,
    val invalidCount: Int,
    val avgDensity: Double,
    val totalCapacity: Long,
    val maxDensity: Double,
    val minDensity: Double
) {
    /** 总条数：有效加无效，供界面核对样本量。 */
    val totalCount: Int
        get() = validCount + invalidCount

    /** 密度极差：最大减最小，反映样本疏密跨度；单样本时为 0。 */
    val densitySpread: Double
        get() = maxDensity - minDensity
}

/** 错误码分布：键为错误码，值为命中条数；有效结果不计入此表。 */
data class FormErrorBreakdown(
    val map: Map<Int, Int>
) {
    /** 某错误码命中条数，未命中返回 0，调用方不必再判空。 */
    fun countOf(code: Int): Int = map[code] ?: 0
}

/** 两期汇总对比：差值以新一期减旧一期，供界面展示疏密与容量走向。 */
data class FormTrend(
    val densityDelta: Double,
    val capacityDelta: Long,
    val validDelta: Int
)

/** 汇总门面：纯函数，重复调用同一份列表得到同一结果。 */
class FormStats {

    /**
     * 汇总一批测算结果。
     * 为什么均值与极值只取有效结果：越界结果的字段被回落到 0，混进去会把密度均值拉低、把最小值压假。
     * 适用条件：入参列表可为空；列表内元素可为无效结果，无效项只计入 invalidCount。
     */
    fun summarize(results: List<FormResult>): FormStatsSummary {
        val valid = validOnly(results)
        if (valid.isEmpty()) {
            return FormStatsSummary(0, results.size, 0.0, 0L, 0.0, 0.0)
        }
        val densities = valid.map { it.densityRatio }
        val avg = densities.sum() / valid.size
        val max = densities.maxOrNull() ?: 0.0
        val min = densities.minOrNull() ?: 0.0
        val capacity = valid.sumOf { it.stayCapacity }
        return FormStatsSummary(valid.size, results.size - valid.size, avg, capacity, max, min)
    }

    /** 筛出有效结果：汇总与分布共用，口径一致，避免两处各写一遍过滤条件。 */
    internal fun validOnly(results: List<FormResult>): List<FormResult> {
        return results.filter { it.isValid }
    }

    /** 统计各错误码命中条数；有效结果与空列表都得到空表，空表查询回 0。 */
    fun breakdown(results: List<FormResult>): FormErrorBreakdown {
        val acc = HashMap<Int, Int>()
        for (r in results) {
            if (!r.isValid) {
                acc[r.errorCode] = (acc[r.errorCode] ?: 0) + 1
            }
        }
        return FormErrorBreakdown(acc.toMap())
    }

    /**
     * 档位分布：按疏密比落档计数；无效结果不计入任何档位。
     * 适用条件：界面层据此判断样本偏拥塞还是偏疏朗；空表查询回 0。
     */
    fun bandTally(results: List<FormResult>, host: FormHost): Map<DensityBand, Int> {
        val acc = HashMap<DensityBand, Int>()
        for (r in validOnly(results)) {
            val band = host.bandOf(r) ?: continue
            acc[band] = (acc[band] ?: 0) + 1
        }
        return acc.toMap()
    }

    /**
     * 两期对比：新期减旧期。
     * 为什么单独算趋势：均值与容量的变化方向比单期绝对值更能说明园景调整走向；样本不足时差值仍可计算。
     */
    fun trend(older: FormStatsSummary, newer: FormStatsSummary): FormTrend {
        return FormTrend(
            densityDelta = newer.avgDensity - older.avgDensity,
            capacityDelta = newer.totalCapacity - older.totalCapacity,
            validDelta = newer.validCount - older.validCount
        )
    }

    /**
     * 有效样本是否达到可下结论的最小条数。
     * 适用条件：界面层据此决定是展示均值还是提示“样本不足”；阈值集中在此便于调整。
     */
    fun isSignificant(summary: FormStatsSummary, minValid: Int = 2): Boolean {
        return summary.validCount >= minValid
    }

    /** 单条有效结果的人均容量：总容量除以有效条数，样本为 0 时回 0。 */
    fun capacityPerSpot(summary: FormStatsSummary): Double {
        if (summary.validCount == 0) {
            return 0.0
        }
        return summary.totalCapacity.toDouble() / summary.validCount
    }

    /**
     * 汇总结果是否全部安全：有效结果容量非负、密度有限、界面非负。
     * 适用条件：批量入库前的兜底核对；空列表视为安全，不把无样本判成有风险。
     */
    fun allSafe(results: List<FormResult>): Boolean {
        return validOnly(results).all {
            it.stayCapacity >= 0L && it.densityRatio.isFinite() && it.visibleFacets >= 0.0
        }
    }

    /** 容量粗分档：0 人记空置，1–4 人记小规模，5 人及以上记充裕；只按有效结果统计。 */
    fun capacityTally(results: List<FormResult>): Map<String, Int> {
        val acc = HashMap<String, Int>()
        for (r in validOnly(results)) {
            val tag = when {
                r.stayCapacity <= 0L -> "空置"
                r.stayCapacity <= 4L -> "小规模"
                else -> "充裕"
            }
            acc[tag] = (acc[tag] ?: 0) + 1
        }
        return acc.toMap()
    }
}
