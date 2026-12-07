package io.legado.app.core.host.lacquerform

/**
 * 胎体估算结果的批量统计：汇总面积、道数、耗漆量，并给出道数与难度分布。
 *
 * 为什么单独成类：Host 负责单件折算，Stats 负责整批回看；两层拆开后 Host 不夹带集合遍历逻辑。
 * 空批处理：所有合计回落 0，占比回落 0.0，不抛越界异常。
 */
data class LacquerformStats(
    val totalCoatedAreaCm2: Double,
    val totalPaintVolumeMl: Double,
    val totalPasses: Int,
    /** 单位面积平均用漆量，ml/cm²；仅按 OK 条目统计，坏数据不摊薄均值。 */
    val averagePaintPerCm2: Double,
    /** 平均道数；仅按 OK 条目统计。 */
    val averagePasses: Double,
    val maxVolumeMl: Double,
    val minVolumeMl: Double,
    val maxPasses: Int,
    val minPasses: Int,
    /** 边角补漆合计，ml。 */
    val totalCornerLossMl: Double,
    /** 每道平均耗漆量，ml/道；道数合计为 0 时回落 0.0。 */
    val volumePerPass: Double,
    val okCount: Int,
    val invalidCount: Int,
    /** 道数直方图：key 为遍数，value 为件数。 */
    val passHistogram: Map<Int, Int>,
    /** 难度直方图：key 为难度级，value 为件数。 */
    val difficultyHistogram: Map<LacquerformDifficulty, Int>,
    /** 简易件数。 */
    val easyCount: Int,
    /** 中等件数。 */
    val normalCount: Int,
    /** 繁难件数。 */
    val hardCount: Int,
    /** 状态码直方图：key 为状态，value 为件数。 */
    val statusHistogram: Map<LacquerformStatus, Int>
) {
    /** 整批是否全部可用：无 OK 条目时为 false，避免空批被当成合格批。 */
    val allUsable: Boolean
        get() = okCount > 0 && invalidCount == 0

    companion object {
        /** 空批兜底对象：字段全 0，供空清单调用方直接取用。 */
        val EMPTY: LacquerformStats = LacquerformStats(
            totalCoatedAreaCm2 = 0.0,
            totalPaintVolumeMl = 0.0,
            totalPasses = 0,
            averagePaintPerCm2 = 0.0,
            averagePasses = 0.0,
            maxVolumeMl = 0.0,
            minVolumeMl = 0.0,
            maxPasses = 0,
            minPasses = 0,
            totalCornerLossMl = 0.0,
            volumePerPass = 0.0,
            okCount = 0,
            invalidCount = 0,
            passHistogram = emptyMap(),
            difficultyHistogram = emptyMap(),
            easyCount = 0,
            normalCount = 0,
            hardCount = 0,
            statusHistogram = emptyMap()
        )
    }
}

/**
 * 对一批估算结果做汇总。
 *
 * 适用条件：条目顺序不影响结果；同一批次重复汇总得到同一统计对象（幂等）。
 * 防除零：均值分母为 OK 条目数或总面积，为 0 时回落 0.0。
 */
fun List<LacquerformOutput>.summarizeLacquerform(): LacquerformStats {
    if (isEmpty()) return LacquerformStats.EMPTY

    val okList = filter { it.usable }
    val invalidCount = size - okList.size

    val totalArea = okList.sumOf { it.coatedAreaCm2 }
    val totalVolume = okList.sumOf { it.paintVolumeMl }
    val totalPasses = okList.sumOf { it.passes }
    val totalCornerLoss = okList.sumOf { it.breakdown.cornerLossMl }

    val averagePerCm2 = if (totalArea > 0.0) totalVolume / totalArea else 0.0
    val averagePasses = if (okList.isNotEmpty()) totalPasses.toDouble() / okList.size else 0.0
    val volumePerPass = if (totalPasses > 0) totalVolume / totalPasses.toDouble() else 0.0

    val maxVolume = okList.maxOfOrNull { it.paintVolumeMl } ?: 0.0
    val minVolume = okList.minOfOrNull { it.paintVolumeMl } ?: 0.0
    val maxPasses = okList.maxOfOrNull { it.passes } ?: 0
    val minPasses = okList.minOfOrNull { it.passes } ?: 0

    val passHistogram = okList.groupingBy { it.passes }.eachCount().toSortedMap()
    val difficultyHistogram = okList.groupingBy { it.difficulty }.eachCount()
    val statusHistogram = groupingBy { it.status }.eachCount()

    return LacquerformStats(
        totalCoatedAreaCm2 = round2(totalArea),
        totalPaintVolumeMl = round2(totalVolume),
        totalPasses = totalPasses,
        averagePaintPerCm2 = round2(averagePerCm2),
        averagePasses = round2(averagePasses),
        maxVolumeMl = round2(maxVolume),
        minVolumeMl = round2(minVolume),
        maxPasses = maxPasses,
        minPasses = minPasses,
        totalCornerLossMl = round2(totalCornerLoss),
        volumePerPass = round2(volumePerPass),
        okCount = okList.size,
        invalidCount = invalidCount,
        passHistogram = passHistogram,
        difficultyHistogram = difficultyHistogram,
        easyCount = difficultyHistogram[LacquerformDifficulty.EASY] ?: 0,
        normalCount = difficultyHistogram[LacquerformDifficulty.NORMAL] ?: 0,
        hardCount = difficultyHistogram[LacquerformDifficulty.HARD] ?: 0,
        statusHistogram = statusHistogram
    )
}

/** 两位小数收口，与 Host 口径保持一致。 */
private fun round2(value: Double): Double = Math.round(value * 100.0) / 100.0
