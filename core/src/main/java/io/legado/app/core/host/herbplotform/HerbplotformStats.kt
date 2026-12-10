package io.legado.app.core.host.herbplotform

/** 圃畦形制统计快照：成功/失败计数、面积与株数汇总、利用率均值极值及错误码分布。 */
data class PlotFormStats(
    val sampleCount: Int,
    val okCount: Int,
    val failCount: Int,
    val okRatio: Double,
    val totalBedArea: Double,
    val totalPlantCount: Long,
    val maxPlantCount: Long,
    val avgBedArea: Double,
    val avgUtilization: Double,
    val maxUtilization: Double,
    val avgAreaPerPlant: Double,
    val failByCode: Map<Int, Int>,
    val failRatioByCode: Map<Int, Double>,
) {
    /** 快照出口：统计件不暴露内部可变结构，调用方拿到的是只读视图。 */
    fun snapshot(): PlotFormStats = this

    companion object {
        /** 空批次兜底：所有汇总值为确定零值，错误码分布为空表。 */
        val Empty = PlotFormStats(
            sampleCount = 0,
            okCount = 0,
            failCount = 0,
            okRatio = 0.0,
            totalBedArea = 0.0,
            totalPlantCount = 0L,
            maxPlantCount = 0L,
            avgBedArea = 0.0,
            avgUtilization = 0.0,
            maxUtilization = 0.0,
            avgAreaPerPlant = 0.0,
            failByCode = emptyMap(),
            failRatioByCode = emptyMap(),
        )
    }
}

/** 圃畦形制统计宿主：纯聚合，只依赖本包状态类型，不跨包引用。 */
class HerbplotformStats {

    /** 汇总一批测算状态；空列表直接返回 Empty，避免除零与空指针。 */
    fun summarize(results: List<PlotFormState>): PlotFormStats {
        if (results.isEmpty()) return PlotFormStats.Empty
        val okList = results.filter { it.ok }
        val failList = results.filter { !it.ok }
        val totalPlant = okList.sumOf { it.plantCount }
        val totalArea = okList.sumOf { it.bedArea }
        val avgUtil = if (okList.isEmpty()) 0.0 else okList.map { it.utilizationRate }.average()
        val maxUtil = if (okList.isEmpty()) 0.0 else okList.maxOf { it.utilizationRate }
        val maxPlant = if (okList.isEmpty()) 0L else okList.maxOf { it.plantCount }
        val avgArea = if (okList.isEmpty()) 0.0 else okList.map { it.bedArea }.average()
        val avgPlantArea = if (okList.isEmpty()) 0.0 else okList.map { it.areaPerPlant }.average()
        val codeTally = failList.groupingBy { it.errorCode }.eachCount()
        val codeRatio = codeTally.mapValues { entry ->
            if (failList.isEmpty()) 0.0 else entry.value.toDouble() / failList.size
        }
        val okRatio = if (results.isEmpty()) 0.0 else okList.size.toDouble() / results.size
        return PlotFormStats(
            sampleCount = results.size,
            okCount = okList.size,
            failCount = failList.size,
            okRatio = okRatio,
            totalBedArea = totalArea,
            totalPlantCount = totalPlant,
            maxPlantCount = maxPlant,
            avgBedArea = avgArea,
            avgUtilization = avgUtil,
            maxUtilization = maxUtil,
            avgAreaPerPlant = avgPlantArea,
            failByCode = codeTally,
            failRatioByCode = codeRatio,
        )
    }

    /** 仅统计成功批次的平均单株占地，供版式排布参考；无成功批次时回落 0.0。 */
    fun averageAreaPerPlant(results: List<PlotFormState>): Double {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return 0.0
        return okList.map { it.areaPerPlant }.average()
    }

    /** 取出利用率最高的成功批次；无成功批次时回落 null 由上层兜底。 */
    fun bestUtilization(results: List<PlotFormState>): PlotFormState? {
        val okList = results.filter { it.ok }
        if (okList.isEmpty()) return null
        return okList.maxByOrNull { it.utilizationRate }
    }
}
