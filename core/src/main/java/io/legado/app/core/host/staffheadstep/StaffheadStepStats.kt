package io.legado.app.core.host.staffheadstep

/**
 * 分阶批次汇总：五阶各自落件数、主导工序、工序覆盖度、各阶平均杖径与在制工序队列。
 * 空批次返回全零确定对象；计数按阶号 1..5 固定下标，便于注记表格直接对齐。
 */
object StaffheadStepStats {

    private const val STAGE_COUNT = 5

    /** 汇总结果：stageCounts 下标 0 对应一阶；stageAvgMm 为各阶平均杖径，空阶回 0；
     *  occupiedQueue 为有落件的阶号升序列表，排产按此顺序推进。 */
    data class StaffheadStepStatsReport(
        val total: Int,
        val okCount: Int,
        val errorCount: Int,
        val stageCounts: List<Int>,
        val stageAvgMm: List<Double>,
        val stageMinutes: List<Double>,
        val totalMinutes: Double,
        val avgMinutesPerPiece: Double,
        val dominantStage: Int,
        val occupiedStages: Int,
        val errorRate: Double,
        val occupiedQueue: List<Int>
    )

    fun summarize(results: List<StaffheadStepResult>): StaffheadStepStatsReport {
        val counts = MutableList(STAGE_COUNT) { 0 }
        val diameterSum = MutableList(STAGE_COUNT) { 0.0 }
        val minuteSum = MutableList(STAGE_COUNT) { 0.0 }
        var errorCount = 0
        for (r in results) {
            if (r.code == StaffheadStepCodes.OK) {
                // 阶号 1..5 转下标 0..4；越界阶号不计入，防止脏数据污染台账。
                val idx = r.stageIndex - 1
                if (idx in 0 until STAGE_COUNT) {
                    counts[idx] += 1
                    diameterSum[idx] += r.diameterMm
                    minuteSum[idx] += r.standardMinutes
                }
            } else {
                errorCount += 1
            }
        }
        val okCount = results.size - errorCount
        // 各阶平均杖径：件数为零的阶回 0，避免除零；均值只对本阶落件取。
        val avgMm = List(STAGE_COUNT) { idx ->
            if (counts[idx] == 0) 0.0 else diameterSum[idx] / counts[idx]
        }
        // 主导阶：先找最大计数，再在并列项里取阶号最小者；空批次回 0。
        var dominant = 0
        var max = -1
        for (i in 0 until STAGE_COUNT) {
            if (counts[i] > max) {
                max = counts[i]
                dominant = i + 1
            }
        }
        if (okCount == 0) dominant = 0
        val totalMinutes = minuteSum.sum()
        val avgMinutesPerPiece = if (okCount == 0) 0.0 else totalMinutes / okCount
        val occupied = counts.count { it > 0 }
        val errorRate = if (results.isEmpty()) 0.0 else errorCount.toDouble() / results.size
        // 在制队列：阶号升序，便于排产从料首到线尾顺次推进。
        val queue = (1..STAGE_COUNT).filter { counts[it - 1] > 0 }
        return StaffheadStepStatsReport(
            total = results.size,
            okCount = okCount,
            errorCount = errorCount,
            stageCounts = counts.toList(),
            stageAvgMm = avgMm,
            stageMinutes = minuteSum.toList(),
            totalMinutes = totalMinutes,
            avgMinutesPerPiece = avgMinutesPerPiece,
            dominantStage = dominant,
            occupiedStages = occupied,
            occupiedQueue = queue,
            errorRate = errorRate
        )
    }
}
