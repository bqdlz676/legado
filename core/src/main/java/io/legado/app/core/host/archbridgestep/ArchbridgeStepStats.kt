package io.legado.app.core.host.archbridgestep

/**
 * 分阶批次汇总：统计各阶分布、跨度区间与主导阶。
 *
 * 为什么错误记录不计入分布：阶位 -1 不属于任何一阶，混入分布会把区间计数顶偏；
 * 错误条数单独列出，由上层决定是否补录。
 */
data class ArchbridgeStepStatsSummary(
    val total: Int,
    val okCount: Int,
    val errorCount: Int,
    val counts: List<Int>,
    val largestSpan: Double,
    val smallestSpan: Double,
    val averageSpan: Double,
    val dominantStep: Int,
    val shareByLabel: Map<String, Double>,
    val emptySteps: List<Int>,
    val averageSpanPerStep: List<Double?>
)

object ArchbridgeStepStats {

    /** 筛出成功落阶记录。 */
    fun okResults(results: List<ArchbridgeStepResult>): List<ArchbridgeStepResult> =
        results.filter { it.isOk() }

    /** 各阶计数；非法记录跳过，保证五阶之和等于成功条数。 */
    fun countByStep(results: List<ArchbridgeStepResult>): List<Int> {
        val counts = MutableList(ArchbridgeStepResult.LABELS.size) { 0 }
        for (item in results) {
            if (item.isOk()) {
                counts[item.stepIndex] += 1
            }
        }
        return counts
    }

    /** 标签到计数的映射，便于直接渲染分布图例。 */
    fun distribution(results: List<ArchbridgeStepResult>): Map<String, Int> {
        val counts = countByStep(results)
        val mapped = HashMap<String, Int>()
        for (i in ArchbridgeStepResult.LABELS.indices) {
            mapped[ArchbridgeStepResult.LABELS[i]] = counts[i]
        }
        return mapped
    }

    /** 成功记录中的最大跨径；空表回退 0.0。 */
    fun largestSpan(results: List<ArchbridgeStepResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.spanM }.maxOrNull() ?: 0.0
    }

    /** 成功记录中的最小跨径；空表回退 0.0。 */
    fun smallestSpan(results: List<ArchbridgeStepResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.spanM }.minOrNull() ?: 0.0
    }

    /** 成功记录平均跨径；空表回退 0.0。 */
    fun averageSpan(results: List<ArchbridgeStepResult>): Double {
        val ok = okResults(results)
        if (ok.isEmpty()) return 0.0
        return ok.map { it.spanM }.average()
    }

    /** 成功记录跨径区间；空表回退 (0.0, 0.0)。 */
    fun spanRange(results: List<ArchbridgeStepResult>): Pair<Double, Double> =
        smallestSpan(results) to largestSpan(results)

    /** 每阶最大跨径；该阶无记录时回退 null，展示层可渲染空缺刻度。 */
    fun largestPerStep(results: List<ArchbridgeStepResult>): List<Double?> {
        val byStep = ArchbridgeStepResult.LABELS.indices.map { index ->
            okResults(results).filter { it.stepIndex == index }.map { it.spanM }
        }
        return byStep.map { list -> if (list.isEmpty()) null else list.maxOrNull() ?: 0.0 }
    }

    /** 主导阶：计数最多的阶位；并列取阶位靠前者，空表回退 -1。 */
    fun dominantStep(results: List<ArchbridgeStepResult>): Int {
        val counts = countByStep(results)
        if (counts.all { it == 0 }) return -1
        return counts.indexOf(counts.maxOrNull() ?: 0)
    }

    /** 各阶占比：成功条数为分母，空表回退全零映射。 */
    fun shareByStep(results: List<ArchbridgeStepResult>): Map<String, Double> {
        val ok = okResults(results)
        val total = ok.size
        val shares = HashMap<String, Double>()
        for (i in ArchbridgeStepResult.LABELS.indices) {
            val part = ok.count { it.stepIndex == i }
            shares[ArchbridgeStepResult.LABELS[i]] = if (total == 0) 0.0 else part.toDouble() / total
        }
        return shares
    }

    /** 无记录的阶位列表；用于提示哪些刻度在本批缺失。 */
    fun emptySteps(results: List<ArchbridgeStepResult>): List<Int> {
        val counts = countByStep(results)
        return counts.indices.filter { counts[it] == 0 }
    }

    /** 单阶最高计数；空表回退 0。 */
    fun maxCountPerStep(results: List<ArchbridgeStepResult>): Int {
        val counts = countByStep(results)
        if (counts.isEmpty()) return 0
        return counts.maxOrNull() ?: 0
    }

    /** 每阶平均跨径；该阶无记录回退 null，展示层渲染空缺刻度。 */
    fun averageSpanPerStep(results: List<ArchbridgeStepResult>): List<Double?> {
        val ok = okResults(results)
        return ArchbridgeStepResult.LABELS.indices.map { index ->
            val part = ok.filter { it.stepIndex == index }
            if (part.isEmpty()) null else part.map { it.spanM }.average()
        }
    }

    /** 成功记录跨径清单；供外部按自身口径二次排序或导出。 */
    fun okSpanList(results: List<ArchbridgeStepResult>): List<Double> =
        okResults(results).map { it.spanM }

    /** 错误记录条数；等于总数减成功条数。 */
    fun errorCount(results: List<ArchbridgeStepResult>): Int =
        results.size - okResults(results).size

    /** 去重后的错误信息清单；便于空态页归类展示校验失败原因。 */
    fun distinctErrorMessages(results: List<ArchbridgeStepResult>): List<String> =
        results.filter { !it.isOk() }.map { it.message }.distinct()

    /** 一次性汇总：总数、成败拆分、五阶计数、跨度区间、主导阶与占比。 */
    fun summarize(results: List<ArchbridgeStepResult>): ArchbridgeStepStatsSummary {
        val ok = okResults(results)
        return ArchbridgeStepStatsSummary(
            total = results.size,
            okCount = ok.size,
            errorCount = results.size - ok.size,
            counts = countByStep(results),
            largestSpan = largestSpan(results),
            smallestSpan = smallestSpan(results),
            averageSpan = averageSpan(results),
            dominantStep = dominantStep(results),
            shareByLabel = shareByStep(results),
            emptySteps = emptySteps(results),
            averageSpanPerStep = averageSpanPerStep(results)
        )
    }
}
