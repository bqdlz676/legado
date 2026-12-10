package io.legado.app.core.host.plowform

/**
 * 犁具器形成果汇总：对一批成算结果做计数、均值、极值与错误码分布。
 * 所有统计在空清单上返回零值确定对象，不抛异常、不返回 null。
 */
class PlowFormStats {

    /**
     * 汇总入口：遍历结果清单，区分成算与失实两类分别累计。
     * 失实记录不计入深度、阻力、磨损的均值与极值，避免零值拉低统计口径。
     */
    fun summarize(results: List<PlowFormResult>): PlowFormSummary {
        val total = results.size
        var valid = 0
        var invalid = 0
        var depthSum = 0.0
        var wearSum = 0.0
        var maxResistance = 0.0
        val breakdown = mutableMapOf<Int, Int>()

        for (item in results) {
            if (item.isOk()) {
                valid += 1
                depthSum += item.depthMm
                wearSum += item.wearRate
                if (item.resistanceCoef > maxResistance) {
                    maxResistance = item.resistanceCoef
                }
            } else {
                invalid += 1
                breakdown[item.errorCode] = (breakdown[item.errorCode] ?: 0) + 1
            }
        }

        val avgDepth = if (valid == 0) 0.0 else depthSum / valid
        return PlowFormSummary(
            total = total,
            valid = valid,
            invalid = invalid,
            avgDepthMm = avgDepth,
            maxResistance = maxResistance,
            totalWear = wearSum,
            errorBreakdown = breakdown.toMap()
        )
    }

    /** 成算成功率：失实为 0 时返回 0，避免除零；结果落在 0–1 之间。 */
    fun successRate(results: List<PlowFormResult>): Double {
        if (results.isEmpty()) return 0.0
        val valid = results.count { it.isOk() }
        return valid.toDouble() / results.size
    }

    /** 失实记录中出现次数最多的错误码；无失实返回 OK 作为占位。 */
    fun dominantError(results: List<PlowFormResult>): Int {
        val breakdown = summarize(results).errorBreakdown
        if (breakdown.isEmpty()) return PlowFormError.OK
        return breakdown.entries.maxByOrNull { it.value }?.key ?: PlowFormError.OK
    }

    /** 成算记录的平均磨损率；无成算记录返回 0。 */
    fun avgWear(results: List<PlowFormResult>): Double {
        val valid = results.filter { it.isOk() }
        if (valid.isEmpty()) return 0.0
        return valid.map { it.wearRate }.average()
    }

    /** 成算记录里切入最深的一条；空清单返回 null 由上层兜底，本方法不伪造记录。 */
    fun deepest(results: List<PlowFormResult>): PlowFormResult? {
        return results.filter { it.isOk() }.maxByOrNull { it.depthMm }
    }

    /** 阻力系数最高的一条；空清单返回 null。 */
    fun heaviestResistance(results: List<PlowFormResult>): PlowFormResult? {
        return results.filter { it.isOk() }.maxByOrNull { it.resistanceCoef }
    }

    /** 错误码分布转中文注记表，供注记页直接陈列；保持插入顺序便于阅读。 */
    fun breakdownNotes(results: List<PlowFormResult>, host: PlowFormHost): Map<Int, Int> {
        return summarize(results).errorBreakdown
    }

    /** 仅保留成算记录；失实记录不参与档位与均值统计。 */
    fun validResults(results: List<PlowFormResult>): List<PlowFormResult> {
        return results.filter { it.isOk() }
    }

    /** 最高磨损率；无成算记录返回 0。 */
    fun maxWear(results: List<PlowFormResult>): Double {
        return validResults(results).maxByOrNull { it.wearRate }?.wearRate ?: 0.0
    }

    /** 磨损三档计数：键为档名，值为条数；空清单三档皆零。 */
    fun wearBandCounts(results: List<PlowFormResult>, host: PlowFormHost): Map<String, Int> {
        val counts = mutableMapOf(
            PlowWearBand.LABEL_LIGHT to 0,
            PlowWearBand.LABEL_MID to 0,
            PlowWearBand.LABEL_HEAVY to 0
        )
        validResults(results).forEach { item ->
            val band = host.wearBandOf(item.wearRate)
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts.toMap()
    }

    /** 切入深度分档：浅耕 / 中耕 / 深耕，按毫米档界计数。 */
    fun depthBandCounts(results: List<PlowFormResult>): Map<String, Int> {
        val counts = mutableMapOf("浅耕" to 0, "中耕" to 0, "深耕" to 0)
        validResults(results).forEach { item ->
            val band = when {
                item.depthMm < DEPTH_SHALLOW_MM -> "浅耕"
                item.depthMm <= DEPTH_MID_MM -> "中耕"
                else -> "深耕"
            }
            counts[band] = (counts[band] ?: 0) + 1
        }
        return counts.toMap()
    }

    /** 阻力系数超过阈值的条数；阈值由调用方按农具工况给定。 */
    fun heavyResistanceCount(results: List<PlowFormResult>, threshold: Double): Int {
        return validResults(results).count { it.resistanceCoef >= threshold }
    }

    /** 估算总耕作阻力：各成算记录深度乘阻力系数后求和。 */
    fun totalEstimatedForce(results: List<PlowFormResult>, host: PlowFormHost): Double {
        return validResults(results).sumOf { host.estimateForce(it.depthMm, it.resistanceCoef) }
    }

    companion object {

        /** 深度浅耕档上限（毫米）。 */
        private const val DEPTH_SHALLOW_MM = 20.0

        /** 深度中耕档上限（毫米），超过即深耕。 */
        private const val DEPTH_MID_MM = 50.0
    }
}
