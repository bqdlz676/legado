package io.legado.app.core.host.threshfloorform

/**
 * 场圃摊晒阶 Stats：对一批 YardResult 做均值、总量、极值与有效性拆分。
 * 空列表返回全零确定对象，不返回 null；统计口径与 Host 的折算口径保持一致。
 */
class ThreshfloorFormStats {

    /** 有效条目判定：错误码为 0 才算入均值；带错误位的条目只计入总量兜底，不抬高水平均值。 */
    fun isValid(result: YardResult): Boolean {
        return result.errorCode == 0
    }

    /** 有效列表拆分：返回 (有效, 兜底) 两组，便于外层分别呈现榜单与告警。 */
    fun split(results: List<YardResult>): Pair<List<YardResult>, List<YardResult>> {
        val valid = mutableListOf<YardResult>()
        val fallback = mutableListOf<YardResult>()
        for (r in results) {
            if (isValid(r)) valid.add(r) else fallback.add(r)
        }
        return valid to fallback
    }

    /**
     * 汇总：干燥速率与损失率只在有效条目上取算术平均；
     * 可摊谷量取全批总量与极值，因为兜底条目截断后的可摊量仍是真实场地容量的下界。
     * 为什么均值排除兜底：越界条目被截断过，参与均值会人为压低或抬高场院水平。
     */
    fun summarize(results: List<YardResult>): YardSummary {
        val (valid, _) = split(results)
        val count = results.size
        val validCount = valid.size
        if (count == 0) {
            return YardSummary(0, 0, 0.0, 0.0, 0.0, 0.0, 0.0)
        }
        val avgRate = if (validCount == 0) 0.0 else valid.map { it.dryingRatePerHour }.average()
        val avgLoss = if (validCount == 0) 0.0 else valid.map { it.lossRatePct }.average()
        val totalTon = results.map { it.spreadableGrainTon }.sum()
        val maxTon = results.map { it.spreadableGrainTon }.maxOrNull() ?: 0.0
        val minTon = results.map { it.spreadableGrainTon }.minOrNull() ?: 0.0
        return YardSummary(
            count = count,
            validCount = validCount,
            avgDryingRate = avgRate,
            avgLossRate = avgLoss,
            totalSpreadableTon = totalTon,
            maxSpreadableTon = maxTon,
            minSpreadableTon = minTon
        )
    }

    /** 便捷汇总：先经 Host 折算再统计，供外层一次调用完成批次归档。 */
    fun summarizeInputs(host: ThreshfloorFormHost, inputs: List<YardInput>): YardSummary {
        return summarize(host.computeAll(inputs))
    }

    /** 损失率升序榜：损失越小越靠前；并列时保持原顺序，保证结果可复现。 */
    fun rankByLoss(results: List<YardResult>): List<YardResult> {
        return results.sortedBy { it.lossRatePct }
    }

    /** 可摊谷量降序榜：容量越大越靠前；并列同样保持原顺序。 */
    fun rankByCapacity(results: List<YardResult>): List<YardResult> {
        return results.sortedByDescending { it.spreadableGrainTon }
    }

    /** 有效率：有效条目占全批比例，0 到 1 之间；空批记 0，避免除零。 */
    fun validRatio(results: List<YardResult>): Double {
        if (results.isEmpty()) return 0.0
        return isValidCount(results).toDouble() / results.size.toDouble()
    }

    /** 有效条目计数：供报表单独引用，避免重复遍历。 */
    fun isValidCount(results: List<YardResult>): Int {
        return results.count { isValid(it) }
    }

    /** 总损失量估算：可摊谷量乘损失率折算损失吨数；逐段相加，不做跨条目的平均损失率。 */
    fun estimatedLossTon(results: List<YardResult>): Double {
        return results.sumOf { it.spreadableGrainTon * it.lossRatePct / 100.0 }
    }

    /** 中位干燥速率：取有效条目速率中位数，避免单条极端值拉高平均；空批记 0。 */
    fun medianDryingRate(results: List<YardResult>): Double {
        val (valid, _) = split(results)
        if (valid.isEmpty()) return 0.0
        val sorted = valid.map { it.dryingRatePerHour }.sorted()
        val mid = sorted.size / 2
        return if (sorted.size % 2 == 1) sorted[mid] else (sorted[mid - 1] + sorted[mid]) / 2.0
    }

    /** 容量利用率：本批可摊总量相对参考满场容量的比例；参考容量为 0 时记 0，避免除零。 */
    fun capacityUtilization(results: List<YardResult>, referenceTon: Double): Double {
        if (referenceTon <= 0.0) return 0.0
        return (results.map { it.spreadableGrainTon }.sum() / referenceTon).coerceIn(0.0, 1.0)
    }

    /** 可行批次计数：按干燥时长估算，落在最长摊晒窗口内的条目数；空批记 0。 */
    fun feasibleCount(host: ThreshfloorFormHost, inputs: List<YardInput>, currentMoisturePct: Double): Int {
        return inputs.count { host.estimateDryHours(it, currentMoisturePct).feasible }
    }

    /** 最优批次：损失率最低、并列取可摊量最大；空批返回 null。 */
    fun bestByLoss(results: List<YardResult>): YardResult? {
        return results.minByOrNull { it.lossRatePct }
    }

    /** 最差批次：损失率最高；空批返回 null，外层按空态兜底。 */
    fun worstByLoss(results: List<YardResult>): YardResult? {
        return results.maxByOrNull { it.lossRatePct }
    }

    /** 平均损失吨数：总损失吨数除以条目数；与总损失量分别提供，报表按需取用。 */
    fun avgLossTon(results: List<YardResult>): Double {
        if (results.isEmpty()) return 0.0
        return estimatedLossTon(results) / results.size.toDouble()
    }
}
