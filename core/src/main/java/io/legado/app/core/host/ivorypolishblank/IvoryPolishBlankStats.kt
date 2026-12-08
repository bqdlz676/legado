package io.legado.app.core.host.ivorypolishblank

import kotlin.math.abs

/**
 * 六种兜底汇总 Stats。
 * 只消费 Host 结果，空批次返回零值快照，不抛异常。
 */
class IvoryPolishBlankStats {

    /**
     * 汇总一批兜底结果。
     * 平均输出尺寸在全部结果上取：兜底件的 out 尺寸已夹紧，纳入平均才反映可用坯料实况。
     */
    fun summarize(results: List<IvoryBlankResult>): IvoryBlankSummary {
        val total = results.size
        val recovered = results.count { it.recovered }
        val clean = results.count { it.isValid }
        val ratio = if (total == 0) 0.0 else recovered.toDouble() / total
        val caseCounts = HashMap<IvoryBlankCode, Int>()
        results.forEach { r ->
            caseCounts[r.status] = (caseCounts[r.status] ?: 0) + 1
        }
        val avgL = if (results.isEmpty()) 0.0 else results.map { it.outLength }.average()
        val avgW = if (results.isEmpty()) 0.0 else results.map { it.outWidth }.average()
        val avgT = if (results.isEmpty()) 0.0 else results.map { it.outWall }.average()
        return IvoryBlankSummary(
            total = total,
            recoveredCount = recovered,
            recoverRatio = ratio,
            cleanCount = clean,
            caseCounts = caseCounts,
            avgOutLength = avgL,
            avgOutWidth = avgW,
            avgOutWall = avgT
        )
    }

    /** 按情形筛选结果：交数据源排查是录入空值多还是越界多。 */
    fun filterByCase(results: List<IvoryBlankResult>, code: IvoryBlankCode): List<IvoryBlankResult> {
        return results.filter { it.status == code }
    }

    /** 各情形件数按枚举全量补零：台账分情形统计时缺情形也要显示零。 */
    fun fullCaseCounts(results: List<IvoryBlankResult>): Map<IvoryBlankCode, Int> {
        val base = HashMap<IvoryBlankCode, Int>()
        IvoryBlankCode.values().forEach { base[it] = 0 }
        results.forEach { r ->
            base[r.status] = (base[r.status] ?: 0) + 1
        }
        return base
    }

    /** 兜底件清单：recovered=true 的全部结果，供复核回补是否合理。 */
    fun recoveredResults(results: List<IvoryBlankResult>): List<IvoryBlankResult> {
        return results.filter { it.recovered }
    }

    /** 正常件清单：未经过修正的原始坯料，可直接进入下游形制计算。 */
    fun cleanResults(results: List<IvoryBlankResult>): List<IvoryBlankResult> {
        return results.filter { it.isValid }
    }

    /** 各情形占比 0..1：看六类边界哪一类最常出现；空批次全零。 */
    fun caseRatio(results: List<IvoryBlankResult>): Map<IvoryBlankCode, Double> {
        if (results.isEmpty()) {
            return emptyMap()
        }
        return fullCaseCounts(results).mapValues { entry ->
            entry.value.toDouble() / results.size
        }
    }

    /** 六种题目边界情形的件数清单：按固定目录顺序输出，不随哈希序变化。 */
    fun fallbackCaseCounts(results: List<IvoryBlankResult>): List<Pair<IvoryBlankCode, Int>> {
        val counts = fullCaseCounts(results)
        return IvoryBlankResult.FALLBACK_CASES.map { it to (counts[it] ?: 0) }
    }

    /** 正常件占比；空批次记零。 */
    fun cleanRatio(results: List<IvoryBlankResult>): Double {
        if (results.isEmpty()) {
            return 0.0
        }
        return results.count { it.isValid }.toDouble() / results.size
    }

    /** 长宽壁厚平均回补幅度：兜底件 out 相对 in 的绝对偏差均值，衡量修正力度。 */
    fun averageCorrection(results: List<IvoryBlankResult>): Map<String, Double> {
        val recovered = results.filter { it.recovered }
        if (recovered.isEmpty()) {
            return mapOf("length" to 0.0, "width" to 0.0, "wall" to 0.0)
        }
        val dl = recovered.map { abs(it.outLength - safeIn(it.inLength)) }.average()
        val dw = recovered.map { abs(it.outWidth - safeIn(it.inWidth)) }.average()
        val dt = recovered.map { abs(it.outWall - safeIn(it.inWall)) }.average()
        return mapOf("length" to dl, "width" to dw, "wall" to dt)
    }

    /** 入参非有限时回零再算偏差：NaN / ±Inf 参与 abs 会污染平均值。 */
    private fun safeIn(value: Double): Double {
        return if (!value.isFinite()) 0.0 else value
    }

    /** 校验兜底输出一致性：所有 out 尺寸必须有限且在合法区间，返回违规件数。 */
    fun countOutOfBounds(results: List<IvoryBlankResult>, host: IvoryPolishBlankHost): Int {
        return results.count {
            host.isOutOfBounds(it.outLength) ||
                host.isOutOfBounds(it.outWidth) ||
                host.isOutOfBounds(it.outWall)
        }
    }
}
