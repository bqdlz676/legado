package io.legado.app.core.host.ringcaststep

/**
 * 铸环分阶统计层。
 * 口径：汇总一批落阶结果，给出阶别分布、平均炉温、贴边计数与工序顺序合规性；
 * 空列表返回零值统计，不抛异常、不出 null。
 * 适用条件：只统计 Host 产出的 Result，不重复做温度分段。
 */

/** 分阶批次统计结果。 */
data class RingcastStepStatsSnapshot(
    val total: Int,
    val validCount: Int,
    val errorCount: Int,
    val stageTally: Map<Int, Int>,
    val avgTempC: Double,
    val avgDeltaToNext: Double,
    val boundaryAdjacent: Int,
    val topStage: Int,
    val validRate: Double
)

object RingcastStepStats {

    /** 汇总主入口：空列表直接给零值统计。 */
    fun summarize(results: List<RingcastStepResult>): RingcastStepStatsSnapshot {
        if (results.isEmpty()) {
            return zero()
        }
        val valid = results.filter { RingcastStepHost.isValid(it) }
        val errors = results.filter { !RingcastStepHost.isValid(it) }

        // 阶别分布：按阶码归桶，未出现的阶不进表，供工序节拍分析。
        val tally = valid.groupingBy { it.stageCode }.eachCount()
        val avgTemp = average(valid.map { it.tempC })
        val avgDelta = average(valid.map { it.deltaToNext })
        val adjacent = valid.count { RingcastStepHost.isAtBoundary(it.tempC) }
        val top = tally.maxByOrNull { it.value }?.key ?: -1
        val rate = if (results.isEmpty()) 0.0 else valid.size.toDouble() / results.size

        return RingcastStepStatsSnapshot(
            total = results.size,
            validCount = valid.size,
            errorCount = errors.size,
            stageTally = tally,
            avgTempC = avgTemp,
            avgDeltaToNext = avgDelta,
            boundaryAdjacent = adjacent,
            topStage = top,
            validRate = rate
        )
    }

    /** 指定阶别出现次数；表中缺该阶时记 0。 */
    fun countOf(stats: RingcastStepStatsSnapshot, stageCode: Int): Int {
        return stats.stageTally[stageCode] ?: 0
    }

    /**
     * 工序顺序合规：阶码须按制范→化铜→浇铸→錾纹→上环非递减排列。
     * 理由：铸环工序不可逆，回炉跳阶需单独留档；空记录判不合规，避免空单误过。
     */
    fun sequenceCompliant(codes: List<Int>): Boolean {
        if (codes.isEmpty()) {
            return false
        }
        for (i in 1 until codes.size) {
            if (codes[i] < codes[i - 1]) {
                return false
            }
        }
        return true
    }

    /** 回跳次数：后一阶码小于前一阶码的处数；供定位工序倒流的炉次。 */
    fun backJumpCount(codes: List<Int>): Int {
        var jumps = 0
        for (i in 1 until codes.size) {
            if (codes[i] < codes[i - 1]) {
                jumps += 1
            }
        }
        return jumps
    }

    /** 批次是否全部合法：无错误且非空；空批次不算全合法。 */
    fun allValid(stats: RingcastStepStatsSnapshot): Boolean {
        return stats.total > 0 && stats.errorCount == 0
    }

    /** 贴边率：贴边条数 / 合法条数；合法条数为 0 时回 0。 */
    fun adjacentRate(stats: RingcastStepStatsSnapshot): Double {
        if (stats.validCount == 0) {
            return 0.0
        }
        return stats.boundaryAdjacent.toDouble() / stats.validCount
    }

    /** 平均距下一边界温差：数值越小表示批次整体贴近换阶点，需盯紧炉温。 */
    fun avgDeltaToNext(stats: RingcastStepStatsSnapshot): Double {
        return stats.avgDeltaToNext
    }

    /** 空批次零值统计。 */
    private fun zero(): RingcastStepStatsSnapshot {
        return RingcastStepStatsSnapshot(
            total = 0,
            validCount = 0,
            errorCount = 0,
            stageTally = emptyMap(),
            avgTempC = 0.0,
            avgDeltaToNext = 0.0,
            boundaryAdjacent = 0,
            topStage = -1,
            validRate = 0.0
        )
    }

    /** 列表均值：空列表回 0，禁止除零。 */
    private fun average(values: List<Double>): Double {
        if (values.isEmpty()) {
            return 0.0
        }
        var sum = 0.0
        for (v in values) {
            sum += v
        }
        return sum / values.size
    }
}
