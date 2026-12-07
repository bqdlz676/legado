package io.legado.app.core.host.bowlimbform

/**
 * 弓臂形制台账统计层（form 包）。
 * 只聚合 [FormResult]，不重新核算；空台账返回零值对象，不抛、不 null。
 */
class FormStats {

    /**
     * 台账汇总结果。
     * @param successCount 核算成功（码为 [FormCode.OK]）的条目数
     * @param failureCount 越界或脏数据条目数
     * @param avgTensionKgf 成功条目的平均张力；无成功条目时为 0.0
     * @param maxRangeM 成功条目中的最大射程；无成功条目时为 0.0
     * @param medianEnergyJ 成功条目蓄能中位数；偶数条目取中间两值平均
     * @param successRate 成功率，0.0–1.0；空台账记 0.0
     */
    data class FormSummary(
        val successCount: Int,
        val failureCount: Int,
        val avgTensionKgf: Double,
        val maxRangeM: Double,
        val medianEnergyJ: Double,
        val successRate: Double
    )

    /**
     * 汇总整批台账。成功率分母取全部条目，失败条目也计入分母，避免用成功子集自抬比例。
     */
    fun summarize(results: List<FormResult>): FormSummary {
        val successes = results.filter { it.code == FormCode.OK }
        val failures = results.size - successes.size
        val avgTension = averageOf(successes.map { it.tensionKgf })
        val maxRange = successes.maxOfOrNull { it.effectiveRangeM } ?: 0.0
        val medianEnergy = medianOf(successes.map { it.storedEnergyJ })
        val rate = if (results.isEmpty()) 0.0 else successes.size.toDouble() / results.size
        return FormSummary(
            successCount = successes.size,
            failureCount = failures,
            avgTensionKgf = round3(avgTension),
            maxRangeM = round3(maxRange),
            medianEnergyJ = round3(medianEnergy),
            successRate = round3(rate)
        )
    }

    /**
     * 按张力从高到低排序，仅含成功条目；失败条目数值回零，不混入榜单以免虚高。
     */
    fun tensionRanking(results: List<FormResult>): List<FormResult> {
        return results
            .filter { it.code == FormCode.OK }
            .sortedByDescending { it.tensionKgf }
    }

    /**
     * 错误码分布：按码归类计数，供台账定位是弓臂问题多还是弦长问题多。
     */
    fun failureBreakdown(results: List<FormResult>): Map<FormCode, Int> {
        val broken = results.filter { it.code != FormCode.OK }
        return FormCode.values()
            .filter { it != FormCode.OK }
            .associateWith { code -> broken.count { it.code == code } }
    }

    /** 平均：空列表返回 0.0，避免除零；调用方先判空也可，这里兜住更稳 */
    private fun averageOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        return values.sum() / values.size
    }

    /**
     * 中位数：先排序再取中；偶数条取中间两值平均。
     * 蓄能分布常有长尾，中位数比均值更能代表典型器物，故台账同时保留两者。
     */
    private fun medianOf(values: List<Double>): Double {
        if (values.isEmpty()) return 0.0
        val sorted = values.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) {
            sorted[mid]
        } else {
            (sorted[mid - 1] + sorted[mid]) / 2.0
        }
    }

    /**
     * 蓄能榜单：成功条目按蓄能降序。蓄能反映弓的储能量级，
     * 与张力榜单对照可看出长臂低张力与短臂高张力的结构差异。
     */
    fun energyRanking(results: List<FormResult>): List<FormResult> {
        return results
            .filter { it.code == FormCode.OK }
            .sortedByDescending { it.storedEnergyJ }
    }

    /**
     * 射程榜单：成功条目按有效射程降序，供远射复盘抽档。
     */
    fun rangeRanking(results: List<FormResult>): List<FormResult> {
        return results
            .filter { it.code == FormCode.OK }
            .sortedByDescending { it.effectiveRangeM }
    }

    /**
     * 失败条目注记文案计数。按 note 归类，定位台账里最常见的录入失真来源。
     */
    fun failureReasons(results: List<FormResult>): Map<String, Int> {
        return results
            .filter { it.code != FormCode.OK }
            .groupingBy { it.note }
            .eachCount()
    }

    /**
     * 成功条目平均蓄能。无成功条目记 0.0；与中位数并列保留，防长尾抬高均值。
     */
    fun averageEnergy(results: List<FormResult>): Double {
        val successes = results.filter { it.code == FormCode.OK }
        if (successes.isEmpty()) return 0.0
        return round3(successes.sumOf { it.storedEnergyJ } / successes.size)
    }

    /** 三位修约，与执行层口径一致，避免统计层多出碎小数 */
    private fun round3(value: Double): Double {
        return Math.round(value * 1000.0) / 1000.0
    }
}
