package io.legado.app.core.host.joinerystep

/**
 * 榫接阶—分阶汇总 Stats。
 * 职责：统计各阶落阶条数、平均余量、错误码分布；空列表返回零值口径，不抛异常。
 */
object JoineryStepStats {

    /** 汇总主入口：合法样本按阶序计数，非法样本按错误码计数。 */
    fun summarize(results: List<JoineryStepResult>): JoineryStepSummary {
        if (results.isEmpty()) {
            return JoineryStepSummary(
                sampleCount = 0,
                validCount = 0,
                invalidCount = 0,
                avgMargin = 0.0,
                stageCounts = emptyMap(),
                errorCodeCounts = emptyMap()
            )
        }

        val valid = results.filter { it.ok }
        val invalid = results.filter { !it.ok }
        val avgMargin = if (valid.isEmpty()) 0.0 else valid.sumOf { it.margin } / valid.size
        val stageCounts = valid.groupingBy { it.stageIndex }.eachCount()
        val codeCounts = invalid.groupingBy { it.errorCode }.eachCount()

        return JoineryStepSummary(
            sampleCount = results.size,
            validCount = valid.size,
            invalidCount = invalid.size,
            avgMargin = avgMargin,
            stageCounts = stageCounts,
            errorCodeCounts = codeCounts
        )
    }

    /** 指定阶序的落阶条数；未出现返回 0。 */
    fun countOfStage(results: List<JoineryStepResult>, stageIndex: Int): Int =
        results.count { it.ok && it.stageIndex == stageIndex }

    /** 指定阶序占比：该阶条数占全部样本比例；空列表返回 0.0。 */
    fun stageRatio(results: List<JoineryStepResult>, stageIndex: Int): Double {
        if (results.isEmpty()) return 0.0
        return countOfStage(results, stageIndex).toDouble() / results.size.toDouble()
    }

    /** 最早工序（开料）占比：批次还停在毛料段的比例；空列表返回 0.0。 */
    fun rawRatio(results: List<JoineryStepResult>): Double =
        stageRatio(results, JoineryStepCatalog.STAGE_RAW)

    /** 已到最后一阶（上漆）的条数：交活前的完工口径。 */
    fun finishedCount(results: List<JoineryStepResult>): Int =
        countOfStage(results, JoineryStepCatalog.STAGE_LACQUER)

    /** 完工率：上漆条数占全部样本比例；空列表返回 0.0。 */
    fun finishedRatio(results: List<JoineryStepResult>): Double {
        if (results.isEmpty()) return 0.0
        return finishedCount(results).toDouble() / results.size.toDouble()
    }

    /** 余量最大值：挑余量最厚的一件，供排料顺序参考；空列表返回 0.0。 */
    fun maxMargin(results: List<JoineryStepResult>): Double =
        results.filter { it.ok }.maxByOrNull { it.margin }?.margin ?: 0.0

    /** 余量最小值：挑余量最薄的一件，临近上漆的口径；空列表返回 0.0。 */
    fun minMargin(results: List<JoineryStepResult>): Double =
        results.filter { it.ok }.minByOrNull { it.margin }?.margin ?: 0.0

    /** 最早落阶序：合法样本里工序最靠前的阶序；空列表返回 -1。 */
    fun earliestStage(results: List<JoineryStepResult>): Int =
        results.filter { it.ok }.minByOrNull { it.stageIndex }?.stageIndex ?: -1

    /** 最晚落阶序：合法样本里工序最靠后的阶序；空列表返回 -1。 */
    fun latestStage(results: List<JoineryStepResult>): Int =
        results.filter { it.ok }.maxByOrNull { it.stageIndex }?.stageIndex ?: -1

    /** 是否全部落在同一阶：判断整批木料是否工序同步；空列表返回 false。 */
    fun allSameStage(results: List<JoineryStepResult>): Boolean {
        val valid = results.filter { it.ok }
        if (valid.isEmpty()) return false
        return valid.map { it.stageIndex }.distinct().size == 1
    }

    /** 工序跨度：最晚阶减最早阶，看批次散开程度；不足两件返回 0。 */
    fun stageSpan(results: List<JoineryStepResult>): Int {
        val earliest = earliestStage(results)
        val latest = latestStage(results)
        return if (earliest < 0 || latest < 0) 0 else latest - earliest
    }

    /** 非法率：越界样本占比；空列表返回 0.0。 */
    fun invalidRatio(results: List<JoineryStepResult>): Double {
        if (results.isEmpty()) return 0.0
        return results.count { !it.ok }.toDouble() / results.size.toDouble()
    }

    /** 指定阶序的平均余量：该阶合法样本余量均值；空阶返回 0.0。 */
    fun avgMarginByStage(results: List<JoineryStepResult>, stageIndex: Int): Double {
        val stageResults = results.filter { it.ok && it.stageIndex == stageIndex }
        if (stageResults.isEmpty()) return 0.0
        return stageResults.sumOf { it.margin } / stageResults.size
    }

    /** 落阶条目总数：合法样本条数，与汇总 validCount 对齐。 */
    fun validCount(results: List<JoineryStepResult>): Int =
        results.count { it.ok }
}
