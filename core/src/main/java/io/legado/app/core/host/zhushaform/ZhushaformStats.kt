package io.legado.app.core.host.zhushaform

/**
 * 只读统计快照：批量分析后沉淀的汇总量，字段全部不可变。
 * 为什么做成快照而不是 Host 内可变字段：渲染层每帧可能取一次统计，可变状态会在重入时读到中间值。
 */
data class FormStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val validRatio: Double,
    val invalidRatio: Double,
    val avgSharpness: Double,
    val avgHaloRadius: Double,
    val avgCenterDensity: Double,
    val maxSharpness: Double,
    val minCenterDensity: Double,
    val liCount: Int,
    val runCount: Int,
    val yinCount: Int
) {

    companion object {

        /** 空快照：无合法采样时给出确定零值，避免下游再判 null。 */
        fun empty(): FormStats {
            return FormStats(0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, 0, 0, 0)
        }

        /**
         * 从批量结果汇总。
         * 为什么只对合法指标取平均：非法采样的指标为空，纳入平均会把坏数据伪装成纸面形态。
         * 锐度分档在汇总时一次性完成，避免渲染层每帧重复分档。
         */
        fun from(results: List<FormResult>): FormStats {
            val validResults = results.filter { it.issue == RingIssue.OK && it.metrics != null }
            if (validResults.isEmpty()) {
                val ratio = if (results.isEmpty()) 0.0 else 1.0
                return empty().copy(
                    total = results.size,
                    invalid = results.size,
                    invalidRatio = ratio
                )
            }

            val host = ZhushaformHost()
            val validMetrics = validResults.mapNotNull { it.metrics }
            val count = validMetrics.size

            val sharpnessSum = validMetrics.sumOf { it.sharpness }
            val haloSum = validMetrics.sumOf { it.haloRadius }
            val densitySum = validMetrics.sumOf { it.centerDensity }

            var li = 0
            var run = 0
            var yin = 0
            for (metrics in validMetrics) {
                when (host.bandOf(metrics)) {
                    SharpnessBand.LI -> li++
                    SharpnessBand.RUN -> run++
                    SharpnessBand.YIN -> yin++
                }
            }

            return FormStats(
                total = results.size,
                valid = count,
                invalid = results.size - count,
                validRatio = count.toDouble() / results.size,
                invalidRatio = (results.size - count).toDouble() / results.size,
                avgSharpness = sharpnessSum / count,
                avgHaloRadius = haloSum / count,
                avgCenterDensity = densitySum / count,
                maxSharpness = validMetrics.maxOf { it.sharpness },
                minCenterDensity = validMetrics.minOf { it.centerDensity },
                liCount = li,
                runCount = run,
                yinCount = yin
            )
        }
    }
}
