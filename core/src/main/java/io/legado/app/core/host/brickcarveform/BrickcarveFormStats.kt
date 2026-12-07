package io.legado.app.core.host.brickcarveform

/**
 * 砖坯形制统计快照：汇总最近一次成功折算的量值、排布与累计调用情况。
 *
 * 约定：Stats 为纯 data class，不手写 copy/equals/hashCode；
 * Empty 作为初始空态，字段全零，供无数据界面直接展示。
 */
data class BrickcarveFormStats(
    val brickCount: Int,
    val jointCount: Int,
    val colCount: Int,
    val rowCount: Int,
    val faceAreaCm2: Double,
    val rawVolumeCm3: Double,
    val carvableVolumeCm3: Double,
    val readyCalls: Int,
    val invalidCalls: Int
) {

    /** 快照即自身；不可变对象无需防御性复制。 */
    fun snapshot(): BrickcarveFormStats = this

    companion object {
        /** 初始空态：未做任何折算时使用。 */
        val Empty = BrickcarveFormStats(0, 0, 0, 0, 0.0, 0.0, 0.0, 0, 0)
    }
}

/** 由 Host 当前状态拼装统计快照；非法态量值记零，只保留调用计数。 */
fun BrickcarveFormHost.toStats(): BrickcarveFormStats {
    val summary = currentSummary()
    return BrickcarveFormStats(
        brickCount = summary.second,
        jointCount = summary.third,
        colCount = currentColCount(),
        rowCount = currentRowCount(),
        faceAreaCm2 = currentFaceArea(),
        rawVolumeCm3 = currentRawVolume(),
        carvableVolumeCm3 = summary.first,
        readyCalls = readyCallCount(),
        invalidCalls = invalidCallCount()
    )
}
