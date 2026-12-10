package io.legado.app.core.host.rodplacestep

/** 分阶批次台账：各阶落位次数、取向分布、边界命中、跨档数与平均进度。 */
data class StepStats(
    val validCount: Int,
    val invalidCount: Int,
    val stageCounts: Map<Int, Int>,
    val orientationCounts: Map<String, Int>,
    val boundaryHits: Int,
    val switchPlaceCount: Int,
    val averageCrossed: Double,
    val averageProgress: Double
)

/** 汇总主机：空批返回零值台账；只累加 ok 记录，不抛异常、不给 null。 */
class RodplacestepStats {

    private val host = RodplacestepHost()

    /** 汇总入口：先按 ok 分流，合法记录再逐项计次。 */
    fun summarize(results: List<StepResult>): StepStats {
        val valid = results.filter { it.ok }
        val invalid = results.size - valid.size
        if (valid.isEmpty()) {
            return StepStats(
                validCount = 0,
                invalidCount = invalid,
                stageCounts = emptyMap(),
                orientationCounts = emptyMap(),
                boundaryHits = 0,
                switchPlaceCount = 0,
                averageCrossed = 0.0,
                averageProgress = 0.0
            )
        }
        val stageCounts = valid.groupingBy { it.stage.code }.eachCount()
        val orientationCounts = valid.groupingBy { it.orientation.label }.eachCount()
        val hits = valid.count { it.boundaryMatched != null }
        val switches = valid.count { host.isSwitchPlace(it.stageIndex + 1) }
        val averageCrossed = valid.map { it.crossedBoundaries.size.toDouble() }.average()
        val averageProgress = valid.map { stageProgressAnchor(it.stage) }.average()
        return StepStats(
            validCount = valid.size,
            invalidCount = invalid,
            stageCounts = stageCounts,
            orientationCounts = orientationCounts,
            boundaryHits = hits,
            switchPlaceCount = switches,
            averageCrossed = averageCrossed,
            averageProgress = averageProgress
        )
    }

    /** 各阶中位锚点：取阶段区间中点，供平均进度的口径稳定可比。 */
    private fun stageProgressAnchor(stage: Stage): Double {
        val b = StepLimits.BOUNDARIES
        return when (stage) {
            Stage.ZHENG_ZHI -> b[0] / 2.0
            Stage.XIE_ZHI -> (b[0] + b[1]) / 2.0
            Stage.MAN_WU -> (b[1] + b[2]) / 2.0
            Stage.JIN_WEI -> (b[2] + b[3]) / 2.0
            Stage.QING_PAN -> (b[3] + StepLimits.MAX_PROGRESS) / 2.0
        }
    }

    /** 某阶落位次数：未出现记零，避免调用方取空键。 */
    fun stageCount(stats: StepStats, stage: Stage): Int =
        stats.stageCounts[stage.code] ?: 0

    /** 某取向出现次数：未出现记零。 */
    fun orientationCount(stats: StepStats, orientation: Orientation): Int =
        stats.orientationCounts[orientation.label] ?: 0

    /** 跨档数：记录跨过分界的进度占比，供调度侧看推进节奏。 */
    fun crossedCount(result: StepResult): Int = result.crossedBoundaries.size

    /** 边界命中率：命中条数占合法记录之比，空批回零。 */
    fun boundaryHitRate(stats: StepStats): Double {
        if (stats.validCount == 0) return 0.0
        return stats.boundaryHits.toDouble() / stats.validCount.toDouble()
    }

    /** 末阶占比：清盘记录占合法记录之比，供收尾进度判断。 */
    fun lastStageRate(stats: StepStats): Double =
        stageCount(stats, Stage.QING_PAN).toDouble() / stats.validCount.coerceAtLeast(1)

    /** 阶序清单：按 code 升序返回阶名，供台账表头固定排列。 */
    fun stageOrder(): List<String> = Stage.entries.map { it.label }

    /** 各阶起始进度清单：与阶序一一对应，供带宽图绘制。 */
    fun stageStartList(): List<Double> = Stage.entries.map { host.stageStart(it) }

    /** 各阶结束进度清单：与阶序一一对应，供带宽图绘制。 */
    fun stageEndList(): List<Double> = Stage.entries.map { host.stageEnd(it) }

    /** 纵筹出现次数：取向台账的单侧汇总，供纵横配比对照。 */
    fun zongCount(stats: StepStats): Int =
        orientationCount(stats, Orientation.ZONG)

    /** 绌筹出现次数：取向台账的单侧汇总，供纵横配比对照。 */
    fun chuCount(stats: StepStats): Int =
        orientationCount(stats, Orientation.CHU)

    /** 首阶占比：正置记录占合法记录之比，供起步节奏判断。 */
    fun firstStageRate(stats: StepStats): Double =
        stageCount(stats, Stage.ZHENG_ZHI).toDouble() / stats.validCount.coerceAtLeast(1)

    /** 各阶带宽清单：与阶序一一对应，供进度分段刻度对照。 */
    fun stageWidthList(): List<Double> = host.stageWidths()

    /** 边界阈值清单：对外暴露四档切换位，供边界归属验收对照。 */
    fun boundaryList(): List<Double> = StepLimits.BOUNDARIES
}
