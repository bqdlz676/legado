package io.legado.app.core.host.patterncardform

/**
 * 形制汇总层：对一批花板结果做聚合统计与档位分布。
 * 空列表返回零值汇总，不抛异常；非法结果单独计数，不混入有效值均值。
 */
data class PatterncardFormSummary(
    val totalCount: Int,
    val validCount: Int,
    val errorCount: Int,
    val avgPatterns: Double,
    val minPatterns: Int,
    val maxPatterns: Int,
    val avgDensity: Double,
    val maxStiffness: Double,
    val minStiffness: Double,
    val totalSwapSeconds: Double,
    val avgSwapSeconds: Double,
    val minSwapSeconds: Double,
    val maxSwapSeconds: Double,
    val errorByCode: Map<Int, Int>,
    val softCount: Int,
    val mediumCount: Int,
    val rigidCount: Int,
    val veryRigidCount: Int
)

/** 形制统计宿主：所有均值分母为 0 时回退 0.0，极值在空集合上回退零值，避免除零。 */
class PatterncardFormStats {

    /**
     * 汇总一批形制结果。
     * 为什么分开统计 valid 与 error：非法板的数值是回退 0，若混入均值会拉低成品板表现，
     * 导致选型结论失真；错误按码归集，供外层判断输入质量集中在哪一类越界。
     */
    fun summarize(results: List<PatterncardFormResult>): PatterncardFormSummary {
        val total = results.size
        if (total == 0) {
            return emptySummary()
        }
        val valid = results.filter { it.errorCode == FORM_OK }
        val errors = total - valid.size
        val avgPatterns = safeAverage(valid.map { it.patternCount.toDouble() })
        val minPatterns = valid.minOfOrNull { it.patternCount } ?: 0
        val maxPatterns = valid.maxOfOrNull { it.patternCount } ?: 0
        val avgDensity = safeAverage(valid.map { it.holeDensity })
        val maxStiffness = valid.maxOfOrNull { it.stiffness } ?: 0.0
        val minStiffness = valid.minOfOrNull { it.stiffness } ?: 0.0
        val totalSwap = valid.sumOf { it.swapSeconds }
        val avgSwap = if (valid.isEmpty()) 0.0 else totalSwap / valid.size
        val minSwap = valid.minOfOrNull { it.swapSeconds } ?: 0.0
        val maxSwap = valid.maxOfOrNull { it.swapSeconds } ?: 0.0
        val errorByCode = results.filter { it.errorCode != FORM_OK }
            .groupingBy { it.errorCode }
            .eachCount()
        val soft = valid.count { it.stiffnessGrade == StiffnessGrade.SOFT }
        val medium = valid.count { it.stiffnessGrade == StiffnessGrade.MEDIUM }
        val rigid = valid.count { it.stiffnessGrade == StiffnessGrade.RIGID }
        val veryRigid = valid.count { it.stiffnessGrade == StiffnessGrade.VERY_RIGID }
        return PatterncardFormSummary(
            totalCount = total,
            validCount = valid.size,
            errorCount = errors,
            avgPatterns = avgPatterns,
            minPatterns = minPatterns,
            maxPatterns = maxPatterns,
            avgDensity = avgDensity,
            maxStiffness = maxStiffness,
            minStiffness = minStiffness,
            totalSwapSeconds = totalSwap,
            avgSwapSeconds = avgSwap,
            minSwapSeconds = minSwap,
            maxSwapSeconds = maxSwap,
            errorByCode = errorByCode,
            softCount = soft,
            mediumCount = medium,
            rigidCount = rigid,
            veryRigidCount = veryRigid
        )
    }

    /** 空态汇总：全零量纲与空映射，保证上层图表与报告拿到确定结构。 */
    private fun emptySummary(): PatterncardFormSummary {
        return PatterncardFormSummary(
            0, 0, 0, 0.0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0,
            emptyMap(), 0, 0, 0, 0
        )
    }

    /**
     * 取刚度最高的前 n 块成品板。
     * 只排有效板，非法板回退刚度 0 不会混入前列；n 越界自动夹到列表长度。
     */
    fun topStiffest(results: List<PatterncardFormResult>, n: Int): List<PatterncardFormResult> {
        val valid = results.filter { it.errorCode == FORM_OK }
        val safeN = n.coerceIn(0, valid.size)
        return valid.sortedByDescending { it.stiffness }.take(safeN)
    }

    /** 取换板最慢的前 n 块成品板，用于排查工序瓶颈板。 */
    fun slowestSwap(results: List<PatterncardFormResult>, n: Int): List<PatterncardFormResult> {
        val valid = results.filter { it.errorCode == FORM_OK }
        val safeN = n.coerceIn(0, valid.size)
        return valid.sortedByDescending { it.swapSeconds }.take(safeN)
    }

    /** 刚度档位计数表：按档位归集有效板，供档位分布图直接读取。 */
    fun stiffnessGradeTable(results: List<PatterncardFormResult>): Map<String, Int> {
        return results.filter { it.errorCode == FORM_OK }
            .groupingBy { it.stiffnessGrade }
            .eachCount()
    }

    /** 错误率：非法板占比，空列表记 0.0，供输入质量看板直接读取。 */
    fun errorRatio(results: List<PatterncardFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val errors = results.count { it.errorCode != FORM_OK }
        return errors.toDouble() / results.size
    }

    /** 通用安全均值：空序列返回 0.0，避免除零与空集合异常。 */
    private fun safeAverage(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }
}
