package io.legado.app.core.host.strawmatform

/**
 * 席面形制的统计派生（Stats 层）。
 *
 * 只对已通过校验的结果做二次折算；失败条目跳过，统计口径不被错误数据污染。
 */
data class StrawmatFormStats(
    val areaM2: Double,
    val stemPerM2: Double,
    val rowDensityPerCm: Double,
    val matsPerBundle: Double,
    val validCount: Int,
    val invalidCount: Int
)

/**
 * 单捆草茎用料折算：一捆按 1000 厘米草茎计。
 * 为什么抽成常量：捆扎长度是地方习俗，集中在一处便于按实际捆长改。
 */
const val BUNDLE_LENGTH_CM = 1000.0

class StrawmatFormStatsHost {

    /**
     * 由单条结果派生密度与用料折算。
     *
     * 适用条件：result.valid 为 true；无效结果返回全零统计，不做除法冒险。
     */
    fun summarize(result: StrawmatFormResult): StrawmatFormStats {
        if (!result.valid) {
            return StrawmatFormStats(0.0, 0.0, 0.0, 0.0, 0, 1)
        }
        val areaM2 = result.areaCm2 / 10000.0

        // 每平方米用茎量（厘米）：整席用料 ÷ 席面平方米；面积为正才除，禁除零。
        val stemPerM2 = if (areaM2 > 0.0) result.totalStemLengthCm / areaM2 else 0.0

        // 行密度：行数 ÷ 席宽（厘米），宽为正才除。
        val rowDensity = if (result.areaCm2 > 0.0) {
            result.rowCount / sideFromArea(result)
        } else {
            0.0
        }

        // 一捆可铺席数：捆长 ÷ 单席用料；用料为正才除，不足一席记 0。
        val matsPerBundle = if (result.totalStemLengthCm > 0.0) {
            BUNDLE_LENGTH_CM / result.totalStemLengthCm
        } else {
            0.0
        }

        return StrawmatFormStats(
            areaM2 = areaM2,
            stemPerM2 = stemPerM2,
            rowDensityPerCm = rowDensity,
            matsPerBundle = matsPerBundle,
            validCount = 1,
            invalidCount = 0
        )
    }

    /**
     * 批量汇总：成席总面积、总用料、平均行数与有效/无效条数。
     * 为什么单独汇总：采购备料只看总量，单条密度交给单条统计。
     */
    fun summarizeBatch(results: List<StrawmatFormResult>): BatchFormStats {
        var valid = 0
        var invalid = 0
        var totalArea = 0.0
        var totalStem = 0.0
        var totalRows = 0
        for (item in results) {
            if (item.valid) {
                valid += 1
                totalArea += item.areaCm2
                totalStem += item.totalStemLengthCm
                totalRows += item.rowCount
            } else {
                invalid += 1
            }
        }
        val avgRows = if (valid > 0) totalRows.toDouble() / valid else 0.0
        val avgArea = if (valid > 0) totalArea / valid else 0.0
        val avgStem = if (valid > 0) totalStem / valid else 0.0
        return BatchFormStats(
            validCount = valid,
            invalidCount = invalid,
            totalAreaCm2 = totalArea,
            totalStemLengthCm = totalStem,
            avgRowCount = avgRows,
            avgAreaCm2 = avgArea,
            avgStemLengthCm = avgStem
        )
    }

    /**
     * 等级分布统计：只数有效席面；占比按全部条目计，无效条目摊在分母里。
     * 为什么按全部条目作分母：备料看的是整批来料的结构，不是合格料的内部结构。
     */
    fun gradeTally(results: List<StrawmatFormResult>): List<GradeStat> {
        val total = results.size
        return FormGrade.entries.map { grade ->
            val count = results.count { it.valid && FormGrade.gradeOf(it.areaCm2) == grade }
            val share = if (total > 0) count.toDouble() / total else 0.0
            GradeStat(grade, count, share)
        }
    }

    /** 由面积反推代表性边长（取平方根），仅用于行密度折算，不改变原始入参。 */
    private fun sideFromArea(result: StrawmatFormResult): Double {
        val area = result.areaCm2
        return if (area > 0.0) kotlin.math.sqrt(area) else 1.0
    }
}

/** 批量汇总结果对象。 */
data class BatchFormStats(
    val validCount: Int,
    val invalidCount: Int,
    val totalAreaCm2: Double,
    val totalStemLengthCm: Double,
    val avgRowCount: Double,
    val avgAreaCm2: Double,
    val avgStemLengthCm: Double
)

/** 等级分布条目：某一档席面的条数与占比。 */
data class GradeStat(val grade: FormGrade, val count: Int, val share: Double)
