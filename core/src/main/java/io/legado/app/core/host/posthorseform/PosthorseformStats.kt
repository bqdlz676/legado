package io.legado.app.core.host.posthorseform

/**
 * 形制统计件。
 * 口径：samples 为提交条目总数，validSamples 为 code=OK 的条数；
 * 面积与里程只累加有效条目，负荷比取有效条目的算术平均；
 * maxLoadRatio 与 bestRangeKm 取有效条目极值，overloadWarnCount 为重载预警条数。
 * 统计件不手写 copy/equals/hashCode，沿用 data class 默认实现。
 */
data class FormStats(
    val samples: Int,
    val validSamples: Int,
    val totalBearingAreaCm2: Double,
    val avgLoadRatio: Double,
    val totalRangeKm: Double,
    val maxLoadRatio: Double,
    val bestRangeKm: Double,
    val overloadWarnCount: Int
) {

    /** 快照：返回与当前值一致的副本，供上层留存，避免引用被后续推算改动。 */
    fun snapshot(): FormStats = copy()

    companion object {
        /** 空统计：所有计数与累计量归零，极值记零。 */
        val Empty = FormStats(
            samples = 0,
            validSamples = 0,
            totalBearingAreaCm2 = 0.0,
            avgLoadRatio = 0.0,
            totalRangeKm = 0.0,
            maxLoadRatio = 0.0,
            bestRangeKm = 0.0,
            overloadWarnCount = 0
        )

        /**
         * 从一批推算状态汇总统计。
         * 为什么在统计件里做聚合而不是宿主：宿主只管逐条推算，
         * 汇总口径集中在统计件，调整平均口径时只改这一处。
         * 有效条目为零时平均负荷比与极值归零，避免除零与空表取极值异常。
         */
        fun fromStates(states: List<FormState>): FormStats {
            val valid = states.filter { it.code == FormCode.OK }
            val areaSum = valid.sumOf { it.bearingAreaCm2 }
            val rangeSum = valid.sumOf { it.rangeKm }
            val ratioAvg = if (valid.isEmpty()) 0.0 else valid.sumOf { it.loadRatio } / valid.size
            val ratioMax = if (valid.isEmpty()) 0.0 else valid.maxOf { it.loadRatio }
            val rangeBest = if (valid.isEmpty()) 0.0 else valid.maxOf { it.rangeKm }
            // 预警阈值与 Host.assessOf 保持一致：八成五以上计入重载预警。
            val warn = valid.count { it.loadRatio >= 0.85 }
            return FormStats(
                samples = states.size,
                validSamples = valid.size,
                totalBearingAreaCm2 = areaSum,
                avgLoadRatio = ratioAvg,
                totalRangeKm = rangeSum,
                maxLoadRatio = ratioMax,
                bestRangeKm = rangeBest,
                overloadWarnCount = warn
            )
        }
    }
}
