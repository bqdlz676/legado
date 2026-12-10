package io.legado.app.core.host.lanternform

/**
 * 灯筐形制汇总 Stats：只对 Host 产出的结果做聚合，不再二次推算几何量。
 * 聚合口径与 Host 解耦：即使 Host 换几何模型，本层仍按结果字段汇总。
 */
data class LanternFormSummary(
    val total: Int,
    val okCount: Int,
    val invalidCount: Int,
    val avgBamboo: Double,
    val avgPaper: Double,
    val avgFlux: Double,
    val maxBamboo: Double,
    val minPaper: Double,
    val errorBreakdown: Map<Int, Int>
)

/**
 * 形制汇总器：纯函数实现，重复调用得到同一对象，满足幂等要求。
 */
class LanternFormStats {

    /**
     * 汇总一组推算结果。
     *
     * 平均值只统计合法结果：非法结果派生量回落为零，
     * 混进平均会把用料口径拉低，属于口径污染，因此先按 ok 分组。
     * 合法集合为空时各均值回落零、极值回落零，不抛异常。
     */
    fun summarize(results: List<LanternFormResult>): LanternFormSummary {
        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }

        val avgBamboo = avgOf(valid.map { it.bambooLength })
        val avgPaper = avgOf(valid.map { it.paperArea })
        val avgFlux = avgOf(valid.map { it.fluxEstimate })
        val maxBamboo = valid.map { it.bambooLength }.maxOrNull() ?: 0.0
        val minPaper = valid.map { it.paperArea }.minOrNull() ?: 0.0

        val breakdown = invalid.groupingBy { it.errorCode }.eachCount()

        return LanternFormSummary(
            total = results.size,
            okCount = valid.size,
            invalidCount = invalid.size,
            avgBamboo = avgBamboo,
            avgPaper = avgPaper,
            avgFlux = avgFlux,
            maxBamboo = maxBamboo,
            minPaper = minPaper,
            errorBreakdown = breakdown
        )
    }

    /**
     * 取合法结果里用料最省（竹篾总长最短）的一盏。
     * 用于版式对比：同口径下选篾料最克制的形制；无合法结果回落 null 由调用方兜。
     */
    fun leanest(results: List<LanternFormResult>): LanternFormResult? {
        return results.filter { it.ok }.minByOrNull { it.bambooLength }
    }

    /**
     * 透光通量最高的一盏：通量面积乘透光率，面积大者通常通量高。
     * 同样只在合法结果里挑选，避免零值兜底对象占榜。
     */
    fun brightest(results: List<LanternFormResult>): LanternFormResult? {
        return results.filter { it.ok }.maxByOrNull { it.fluxEstimate }
    }

    /** 平均值工具：空集合回落零，分母先判零，禁止除零。 */
    private fun avgOf(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        return values.sum() / values.size
    }

    /**
     * 错误码出现次数是否都被归类：非法结果每条必须落到某个 FORM_CODE_*。
     * 校验用：汇总后非法条数应等于各错误码计数之和，防止漏统计。
     */
    fun breakdownMatches(summary: LanternFormSummary): Boolean {
        val counted = summary.errorBreakdown.values.sum()
        return counted == summary.invalidCount
    }

    private val host = LanternFormHost()

    /** 体量分级分布：按高径比把合法灯筐分入三档，便于选型归类。 */
    fun gradeDistribution(results: List<LanternFormResult>): Map<FormGrade, Int> {
        return results.filter { it.ok }
            .groupingBy { host.geometryOf(it).grade }
            .eachCount()
    }

    /**
     * 用料强度：单位糊纸面积耗用的竹篾长度（cm/cm²）。
     * 比值越小说明篾料越克制；面积为零（非法结果）不参与，回落零。
     */
    fun materialIntensity(result: LanternFormResult): Double {
        if (!result.ok || result.paperArea <= 0.0) {
            return 0.0
        }
        return result.bambooLength / result.paperArea
    }

    /**
     * 两盏灯筐用料对比：返回竹篾更短的一盏。
     * 只在合法结果间比较；任一非法返回另一盏，两者都非法回落 null。
     */
    fun leaner(a: LanternFormResult, b: LanternFormResult): LanternFormResult? {
        if (!a.ok) return if (b.ok) b else null
        if (!b.ok) return a
        return if (a.bambooLength <= b.bambooLength) a else b
    }

    /**
     * 合法结果平均用料强度：批量评估一批形制的篾料克制程度。
     * 空集合回落零，分母先判零。
     */
    fun avgIntensity(results: List<LanternFormResult>): Double {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0.0
        }
        return valid.sumOf { materialIntensity(it) } / valid.size
    }

    /** 几何拆解汇总：平均面宽、平均单瓣面积，供排版下料参考。 */
    fun geometryAverages(results: List<LanternFormResult>): Pair<Double, Double> {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) {
            return 0.0 to 0.0
        }
        val faces = valid.map { host.geometryOf(it) }
        val avgWidth = faces.sumOf { it.faceWidth } / faces.size
        val avgArea = faces.sumOf { it.faceArea } / faces.size
        return avgWidth to avgArea
    }
}
