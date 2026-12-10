package io.legado.app.core.a2.binding2

/**
 * 装帧批次画像只读快照。
 *
 * @param bindingCount 装帧事件总数（含非法件，作分母对账）
 * @param overflowCount 针位越脊截断次数
 * @param tooWideCount 版心超半幅截断次数
 * @param invalidCount 非法件条数（针脚与版式两路合计）
 * @param averageStitches 合法针脚件平均针数；无合法件记 0 不除零
 * @param averageCoreRatio 平均版心占比；空集记 0
 */
data class BindingStats(
    val bindingCount: Int,
    val overflowCount: Int,
    val tooWideCount: Int,
    val invalidCount: Int,
    val averageStitches: Double,
    val averageCoreRatio: Double,
) {

    companion object {
        /** 空基线：计数归零、均值记 0，避免下游对 null 快照拆字段。 */
        val Empty: BindingStats = BindingStats(0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 装帧画像装配器：针脚结果与版式结果各取一口径，拼成一张对账快照。
 *
 * 本层不重判越界，只做归拢与均值换算；同一标记不在两层各算一遍，避免口径漂移。
 */
object BindingStatsBuilder {

    /**
     * 由针脚清单 [threads] 与版式清单 [layouts] 生成画像。
     *
     * 平均针数分母只取合法针脚件；版心占比按版式件摊算；空集或全非法时记 0，不除零。
     */
    fun build(threads: List<StitchResult>, layouts: List<LayoutResult>): BindingStats {
        val validThreads = threads.filter { !it.invalid }
        val averageStitches = if (validThreads.isEmpty()) {
            0.0
        } else {
            validThreads.map { it.positions.size.toDouble() }.average()
        }
        val ratios = layouts.map { it.coreRatio }
        val averageCoreRatio = if (ratios.isEmpty()) 0.0 else ratios.average()
        return BindingStats(
            bindingCount = threads.size,
            overflowCount = threads.count { it.overflow },
            tooWideCount = layouts.count { it.tooWide },
            invalidCount = threads.count { it.invalid } + layouts.count { it.invalid },
            averageStitches = averageStitches,
            averageCoreRatio = averageCoreRatio,
        )
    }
}
