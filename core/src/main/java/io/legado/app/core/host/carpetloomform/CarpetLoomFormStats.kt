package io.legado.app.core.host.carpetloomform

import io.legado.app.core.host.carpetloomform.CarpetLoomFormCode.OK

/**
 * Stats：批量汇总多条形制样本。
 * 纯函数，不持有可变状态；同一批输入反复调用结果一致（幂等）。
 * 错误条只计入 errorCount，不参与均值、极值与总量，避免越界值拉偏统计口径。
 */
class CarpetLoomFormStats {

    /**
     * 汇总入口：逐条调用 [CarpetLoomFormHost.analyze] 后聚合。
     * 空列表返回全零汇总对象，不抛异常；这是空态下的确定兜底。
     */
    fun summarize(inputs: List<CarpetLoomFormInput>): CarpetLoomFormBatch {
        if (inputs.isEmpty()) {
            return emptyBatch()
        }

        val host = CarpetLoomFormHost()
        val valid = mutableListOf<CarpetLoomFormResult>()
        var errorCount = 0

        for (input in inputs) {
            val result = host.analyze(input)
            if (result.errorCode == OK) {
                valid.add(result)
            } else {
                errorCount++
            }
        }

        if (valid.isEmpty()) {
            return CarpetLoomFormBatch(
                sampleCount = inputs.size,
                validCount = 0,
                errorCount = errorCount,
                meanYieldSqm = 0.0,
                totalYieldSqm = 0.0,
                totalYarnWeightG = 0.0,
                meanYarnPerSqmG = 0.0,
                meanWarpCount = 0.0,
                meanTotalLengthM = 0.0,
                meanPileYarnLengthM = 0.0,
                warpShareRatio = 0.0,
                meanCoverageAreaSqm = 0.0,
                maxYieldSqm = 0.0,
                minYieldSqm = 0.0,
                maxYarnWeightG = 0.0,
                minYarnWeightG = 0.0,
                validRatio = 0.0
            )
        }

        val meanYield = valid.map { it.yieldSqm }.average()
        val totalYield = valid.map { it.yieldSqm }.sum()
        val totalWeight = valid.map { it.yarnWeightG }.sum()
        val meanPerSqm = valid.map { it.yarnPerSqmG }.average()
        val meanWarp = valid.map { it.warpCount }.average()
        val meanTotalLength = valid.map { it.yarnTotalLengthM }.average()
        val meanPileLength = valid.map { it.pileYarnLengthM }.average()
        // 经纱长度占比：经纱总长除以用线总长；总长为零时占比取 0，避免除零。
        val totalWarp = valid.map { it.yarnWarpLengthM }.sum()
        val totalLengthAll = valid.map { it.yarnTotalLengthM }.sum()
        val warpShare = if (totalLengthAll > 0.0) totalWarp / totalLengthAll else 0.0
        val meanCoverage = valid.map { it.coverageAreaSqm }.average()
        val maxYield = valid.map { it.yieldSqm }.maxOrNull() ?: 0.0
        val minYield = valid.map { it.yieldSqm }.minOrNull() ?: 0.0
        val maxWeight = valid.map { it.yarnWeightG }.maxOrNull() ?: 0.0
        val minWeight = valid.map { it.yarnWeightG }.minOrNull() ?: 0.0
        // 有效占比：有效条数除以总条数；总条数非零（空态已提前返回），此处不除零。
        val validRatio = valid.size.toDouble() / inputs.size

        return CarpetLoomFormBatch(
            sampleCount = inputs.size,
            validCount = valid.size,
            errorCount = errorCount,
            meanYieldSqm = meanYield,
            totalYieldSqm = totalYield,
            totalYarnWeightG = totalWeight,
            meanYarnPerSqmG = meanPerSqm,
            meanWarpCount = meanWarp,
            meanTotalLengthM = meanTotalLength,
            meanPileYarnLengthM = meanPileLength,
            warpShareRatio = warpShare,
            meanCoverageAreaSqm = meanCoverage,
            maxYieldSqm = maxYield,
            minYieldSqm = minYield,
            maxYarnWeightG = maxWeight,
            minYarnWeightG = minWeight,
            validRatio = validRatio
        )
    }

    /** 空态兜底：全部计数与指标为零，字段类型确定，调用方可直接取用。 */
    private fun emptyBatch(): CarpetLoomFormBatch {
        return CarpetLoomFormBatch(
            sampleCount = 0,
            validCount = 0,
            errorCount = 0,
            meanYieldSqm = 0.0,
            totalYieldSqm = 0.0,
            totalYarnWeightG = 0.0,
            meanYarnPerSqmG = 0.0,
            meanWarpCount = 0.0,
            meanTotalLengthM = 0.0,
            meanPileYarnLengthM = 0.0,
            warpShareRatio = 0.0,
            meanCoverageAreaSqm = 0.0,
            maxYieldSqm = 0.0,
            minYieldSqm = 0.0,
            maxYarnWeightG = 0.0,
            minYarnWeightG = 0.0,
            validRatio = 0.0
        )
    }
}
