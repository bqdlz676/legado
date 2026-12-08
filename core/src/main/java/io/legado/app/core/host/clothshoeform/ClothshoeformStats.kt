package io.legado.app.core.host.clothshoeform

/**
 * 鞋楦形制统计：对一批形制估算结果做汇总，供工艺排料与返工率复盘使用。
 * 为什么统计独立成类：Host 只算单件，批次汇总口径（跳过错误项、占比分母）需要单独约束。
 * 适用条件：入参列表可为空；空列表返回零值汇总，禁止抛异常、禁止除零。
 */
class ClothshoeformStats {

    /** 批次汇总记录：所有占比在空批次时兜底为 0.0，不出现 NaN。 */
    data class FormSummary(
        val total: Int,
        val okCount: Int,
        val errorCount: Int,
        val errorRate: Double,
        val averageAreaMm2: Double,
        val averageLayers: Double,
        val maxStitchMm: Double,
        val layerDistribution: Map<Int, Int>,
        val errorCodeDistribution: Map<Int, Int>
    )

    /**
     * 汇总一批结果。
     * 为什么错误项不计入面积/层数均值：错误项标量是兜底零值，混进均值会拉低排料估算。
     * 适用条件：列表元素可为 Host 产出的任意结果；空列表返回全零汇总。
     */
    fun summarize(results: List<ClothshoeformResult>): FormSummary {
        val total = results.size
        val okList = results.filter { it.ok }
        val errorList = results.filter { !it.ok }
        val okCount = okList.size
        val errorCount = errorList.size
        // 错误率分母为总批次；空批次兜底 0，避免除零。
        val errorRate = if (total == 0) 0.0 else errorCount.toDouble() / total
        val averageArea = if (okCount == 0) 0.0 else okList.sumOf { it.upperAreaMm2 } / okCount
        val averageLayers = if (okCount == 0) 0.0 else okList.sumOf { it.clothLayers }.toDouble() / okCount
        val maxStitch = okList.maxOfOrNull { it.stitchTotalMm } ?: 0.0
        // 层数分布：按袼褙层数计数，供备料时按档堆料。
        val layerDist = okList.groupingBy { it.clothLayers }.eachCount()
        // 错误码分布：按错误码计数，供定位是量体缺失还是单位误记。
        val errorDist = errorList.groupingBy { it.errorCode }.eachCount()
        return FormSummary(
            total = total,
            okCount = okCount,
            errorCount = errorCount,
            errorRate = errorRate,
            averageAreaMm2 = averageArea,
            averageLayers = averageLayers,
            maxStitchMm = maxStitch,
            layerDistribution = layerDist,
            errorCodeDistribution = errorDist
        )
    }

    /**
     * 备料建议：按平均层数上浮一层估料。
     * 为什么上浮一层：排料需留补做余量，整批按均值备料会在首批返工后缺布。
     * 适用条件：仅对有合法结果的批次生效；空批次返回下限层数。
     */
    fun reserveLayers(summary: FormSummary): Int {
        if (summary.okCount == 0) {
            return ClothshoeformBounds.LAYER_MIN
        }
        val rounded = kotlin.math.ceil(summary.averageLayers).toInt()
        return rounded + 1
    }

    /**
     * 返工风险判定：错误率超过阈值即提示量体环节需复核。
     * 为什么阈值取 0.1：一成以上量体异常说明不是偶发，应回查量体记录流程。
     * 适用条件：空批次不判风险，返回 false。
     */
    fun needsRecheck(summary: FormSummary, threshold: Double = 0.1): Boolean {
        if (summary.total == 0) {
            return false
        }
        return summary.errorRate > threshold
    }

    /**
     * 批次鞋面总面积：合法条目面积求和，供整批排料。
     * 为什么不复用均值乘条数：均值有四舍五入口径，求和直接取条目更准。
     */
    fun totalArea(results: List<ClothshoeformResult>): Double =
        results.filter { it.ok }.sumOf { it.upperAreaMm2 }

    /**
     * 批次纳线总长：合法条目纳线长度求和，供采线量估算。
     */
    fun totalStitch(results: List<ClothshoeformResult>): Double =
        results.filter { it.ok }.sumOf { it.stitchTotalMm }

    /**
     * 批次裁片片数：每双两片，合法条目数乘 2。
     * 为什么单列：发料按片数清点，与面积口径分开记账。
     */
    fun batchPieceCount(results: List<ClothshoeformResult>): Int =
        results.filter { it.ok }.size * ClothshoeformBounds.PAIR_PIECES

    /**
     * 批次平均底厚：按各条目层数折算厚度后取均值。
     * 为什么放统计层：单件厚度在 Host，批次均值属于复核口径。
     */
    fun averageSoleThickness(results: List<ClothshoeformResult>): Double {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return 0.0
        }
        val total = okList.sumOf { it.clothLayers * ClothshoeformBounds.LAYER_THICKNESS_MM }
        return total / okList.size
    }

    /**
     * 排料余量面积：总面积按 8% 估裁剪损耗。
     * 为什么留 8%：布边对花与裁片斜向排布都会出损耗，不留余量首批就缺布。
     */
    fun wasteArea(results: List<ClothshoeformResult>): Double =
        totalArea(results) * ClothshoeformBounds.WASTE_RATIO

    /**
     * 批次用布总克重：各条鞋面布重求和，供采购按重量发布。
     */
    fun totalWeight(results: List<ClothshoeformResult>): Double {
        val host = ClothshoeformHost()
        return results.filter { it.ok }.sumOf { host.upperWeightGram(it.upperAreaMm2) }
    }

    /**
     * 批次平均单层纳线：各条单层针脚长度求均值，供核对针脚密度稳定性。
     */
    fun averageStitchPerLayer(results: List<ClothshoeformResult>): Double {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return 0.0
        }
        val host = ClothshoeformHost()
        val total = okList.sumOf { host.stitchPerLayer(it.stitchTotalMm, it.clothLayers) }
        return total / okList.size
    }

    /**
     * 鞋底厚度区间：返回最薄与最厚条目厚度，供备料分档。
     * 为什么返回区间而非均值：厚薄两端决定料堆上下限，均值会抹掉边界。
     */
    fun thicknessRange(results: List<ClothshoeformResult>): Pair<Double, Double> {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return 0.0 to 0.0
        }
        val host = ClothshoeformHost()
        val thicknesses = okList.map { host.soleThicknessMm(it.clothLayers) }
        return (thicknesses.minOrNull() ?: 0.0) to (thicknesses.maxOrNull() ?: 0.0)
    }

    /**
     * 面积最大条目索引：供排料先排大件，减少大料套小件的空隙。
     */
    fun largestAreaIndex(results: List<ClothshoeformResult>): Int {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) {
            return -1
        }
        val largest = okList.maxByOrNull { it.upperAreaMm2 } ?: return -1
        return results.indexOf(largest)
    }
}
