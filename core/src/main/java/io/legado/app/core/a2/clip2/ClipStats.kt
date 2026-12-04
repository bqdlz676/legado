package io.legado.app.core.a2.clip2

/**
 * 裁剪与脏区支路的只读统计快照。
 *
 * @param intersectCount 求交上报次数
 * @param emptyCount 空交集次数
 * @param swappedCount 宽高为负被归一的次数
 * @param oversizedCount 超画布被钳回的矩形数
 * @param invalidCount 矩形非法与批次非法合计次数
 * @param averageDirtyArea 脏区矩形平均面积；无矩形时为 0，不除零
 * @param mergeRate 合并后矩形数 / 入参矩形数；入参为空时为 0
 */
data class ClipStats(
    val intersectCount: Long,
    val emptyCount: Long,
    val swappedCount: Long,
    val oversizedCount: Long,
    val invalidCount: Long,
    val averageDirtyArea: Double,
    val mergeRate: Double,
) {
    companion object {
        /** 空基线：计数归零、比率为 0，避免下游对 null 快照拆字段。 */
        val Empty: ClipStats = ClipStats(0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 可变累加器：求交、差集、合并三条支路就地递增，取 [snapshot] 冻结一帧上报。
 *
 * 为什么面积只在快照时除：分片陆续上报，中途均值被先到的大片脏区拉偏；
 * 留求和与计数，快照时刻一次性算平均。
 */
class ClipStatsRecorder {

    private var intersectCount = 0L
    private var emptyCount = 0L
    private var swappedCount = 0L
    private var oversizedCount = 0L
    private var invalidCount = 0L
    private var areaSum = 0.0
    private var areaCount = 0L
    private var inputCount = 0L
    private var mergedCount = 0L

    /** 上报一次求交：分流 empty/swapped/invalid。 */
    fun recordIntersect(result: IntersectResult) {
        intersectCount++
        if (result.empty) emptyCount++
        if (result.swapped) swappedCount++
        if (result.invalid) invalidCount++
    }

    /** 上报一轮差集：残余分片面积计入脏区均值。 */
    fun recordSubtract(result: SubtractResult) {
        if (result.invalid) invalidCount++
        result.parts.forEach { part ->
            areaSum += part.w * part.h
            areaCount++
        }
    }

    /** 上报一轮合并：累加超画布与批次非法，并留输入/输出矩形数算合并率。 */
    fun recordMerge(result: MergeResult, inputCount: Int) {
        oversizedCount += result.oversizedCount
        invalidCount += result.invalidCount
        this.inputCount += inputCount
        mergedCount += result.merged.size
        result.merged.forEach { rect ->
            areaSum += rect.w * rect.h
            areaCount++
        }
    }

    /** 取当前计数只读快照；空基线比率归零，不做除零。 */
    fun snapshot(): ClipStats = ClipStats(
        intersectCount = intersectCount,
        emptyCount = emptyCount,
        swappedCount = swappedCount,
        oversizedCount = oversizedCount,
        invalidCount = invalidCount,
        averageDirtyArea = if (areaCount == 0L) 0.0 else areaSum / areaCount,
        mergeRate = if (inputCount == 0L) 0.0 else mergedCount.toDouble() / inputCount,
    )
}
