package io.legado.app.core.host.fanbladestep

// 统计件：最近落定阶段标签与动作要点、是否命中边界、累计落谷速率与切换次数；明细留在报告里
data class FanbladestepStats(
    val valid: Boolean,
    val stageLabel: String,
    val guideLabel: String,
    val boundaryHit: Boolean,
    val throughputTotal: Double,
    val averageThroughput: Double,
    val classifyCount: Int,
    val invalidCount: Int,
    val transitionCount: Int,
    val stageCount: Int,
    val boundaryCount: Int,
    val loadCount: Int,
    val openCount: Int,
    val fallCount: Int,
    val splitCount: Int,
    val cleanCount: Int,
) {

    fun snapshot(): FanbladestepStats = this

    companion object {
        // 空态：valid=false，五阶计数与判阶总数归零；上层取统计件不会拿到 null
        val Empty = FanbladestepStats(
            valid = false,
            stageLabel = StepStage.LOAD.label,
            guideLabel = StepStage.LOAD.guide,
            boundaryHit = false,
            throughputTotal = 0.0,
            averageThroughput = 0.0,
            classifyCount = 0,
            invalidCount = 0,
            transitionCount = 0,
            stageCount = StepStage.values().size,
            boundaryCount = 4,
            loadCount = 0,
            openCount = 0,
            fallCount = 0,
            splitCount = 0,
            cleanCount = 0,
        )
    }
}

// 报告转统计：计数由宿主带入；valid 只认 OK 码，阶段标签与要点取当前报告落定的阶
internal fun StepReport.toStats(
    classifyCount: Int,
    invalidCount: Int,
    transitionCount: Int,
    throughputTotal: Double,
    loadCount: Int,
    openCount: Int,
    fallCount: Int,
    splitCount: Int,
    cleanCount: Int,
): FanbladestepStats = FanbladestepStats(
    valid = valid,
    stageLabel = stage.label,
    guideLabel = stage.guide,
    boundaryHit = boundaryHit,
    throughputTotal = throughputTotal,
    averageThroughput = if (classifyCount > 0) throughputTotal / classifyCount else 0.0,
    classifyCount = classifyCount,
    invalidCount = invalidCount,
    transitionCount = transitionCount,
    stageCount = StepStage.values().size,
    boundaryCount = 4,
    loadCount = loadCount,
    openCount = openCount,
    fallCount = fallCount,
    splitCount = splitCount,
    cleanCount = cleanCount,
)
