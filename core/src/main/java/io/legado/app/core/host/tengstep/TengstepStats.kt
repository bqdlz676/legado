package io.legado.app.core.host.tengstep

/**
 * 切阶统计快照：各阶样本数、合法占比、主阶与浓墨占比，字段不可变。
 * 为什么按阶计数而不是只给均值：墨爆粒子需要知道每一阶各有多少颗粒，才能按阶分配墨色深度。
 */
data class StepStats(
    val total: Int,
    val valid: Int,
    val invalid: Int,
    val validRatio: Double,
    val jiaoCount: Int,
    val nongCount: Int,
    val zhongCount: Int,
    val danCount: Int,
    val qingCount: Int,
    val jiaoRatio: Double,
    val nongRatio: Double,
    val zhongRatio: Double,
    val danRatio: Double,
    val qingRatio: Double,
    val darkShare: Double,
    val dominantTier: InkTier?,
    val meanConcentration: Double
) {

    companion object {

        /** 空快照：无合法采样时各阶为 0、均值为 0、主阶为空，下游无需判 null。 */
        fun empty(): StepStats {
            return StepStats(0, 0, 0, 0.0, 0, 0, 0, 0, 0, 0.0, 0.0, 0.0, 0.0, 0.0, 0.0, null, 0.0)
        }

        /**
         * 从批量落阶结果汇总。
         * 为什么均值只取合法浓度：非法值为 NaN 或越界值，纳入平均会把均值拉偏且产生 NaN 扩散。
         * 浓墨占比取焦与浓两阶之和，对应画面上真正吃重墨的颗粒份额。
         */
        fun from(results: List<StepResult>, samples: List<ConcentrationSample>): StepStats {
            val validResults = results.filter { it.issue == StepIssue.OK && it.tier != null }
            if (validResults.isEmpty()) {
                val ratio = if (results.isEmpty()) 0.0 else 1.0
                return empty().copy(total = results.size, invalid = results.size, validRatio = 1.0 - ratio)
            }

            var jiao = 0
            var nong = 0
            var zhong = 0
            var dan = 0
            var qing = 0
            for (result in validResults) {
                when (result.tier) {
                    InkTier.JIAO -> jiao++
                    InkTier.NONG -> nong++
                    InkTier.ZHONG -> zhong++
                    InkTier.DAN -> dan++
                    InkTier.QING -> qing++
                    else -> Unit
                }
            }

            val validValues = samples.filter { StepValidator.validate(it) == StepIssue.OK }
            val mean = if (validValues.isEmpty()) 0.0 else validValues.sumOf { it.value } / validValues.size
            val count = validResults.size
            val darkCount = jiao + nong

            val dominant = listOf(
                InkTier.JIAO to jiao,
                InkTier.NONG to nong,
                InkTier.ZHONG to zhong,
                InkTier.DAN to dan,
                InkTier.QING to qing
            ).maxByOrNull { it.second }?.first

            return StepStats(
                total = results.size,
                valid = count,
                invalid = results.size - count,
                validRatio = count.toDouble() / results.size,
                jiaoCount = jiao,
                nongCount = nong,
                zhongCount = zhong,
                danCount = dan,
                qingCount = qing,
                jiaoRatio = jiao.toDouble() / count,
                nongRatio = nong.toDouble() / count,
                zhongRatio = zhong.toDouble() / count,
                danRatio = dan.toDouble() / count,
                qingRatio = qing.toDouble() / count,
                darkShare = darkCount.toDouble() / count,
                dominantTier = dominant,
                meanConcentration = mean
            )
        }
    }
}
