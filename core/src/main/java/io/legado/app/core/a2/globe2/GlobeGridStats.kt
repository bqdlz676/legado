package io.legado.app.core.a2.globe2

/**
 * 球面网格与可见性画像只读快照。
 *
 * @param indexCount 累计网格编号次数
 * @param assumedCount 记 Assumed 的编号 / 判定条数
 * @param clampedCount 记 Clamped（夹取 / 环绕）的条数
 * @param invalidCount 记 Invalid 的条数
 * @param visibleCount 判 VISIBLE 的目标条数
 * @param hiddenCount 判 HIDDEN 的目标条数
 * @param edgeCount 判 EDGE 的目标条数
 */
data class GlobeGridStats(
    val indexCount: Long,
    val assumedCount: Long,
    val clampedCount: Long,
    val invalidCount: Long,
    val visibleCount: Long,
    val hiddenCount: Long,
    val edgeCount: Long,
) {
    companion object {
        /** 空基线：计数全部归零，供初始帧与测试断言对账。 */
        val Empty: GlobeGridStats = GlobeGridStats(0, 0, 0, 0, 0, 0, 0)
    }
}

/**
 * 网格与可见性画像累加器：编号结果与可见性结果同条到达，就地递增后冻结一帧快照。
 *
 * 为什么编号口径与可见性口径记在同一画像：瓦片调度一轮里既要知道归一化触发了多少次
 * 夹取，也要知道半球剔掉了多少目标；分两个累加器会让一轮调度的计数对不齐，合并后
 * 快照一帧即可回答整批口径。
 */
class GlobeGridStatsRecorder {

    private var indexCount = 0L
    private var assumedCount = 0L
    private var clampedCount = 0L
    private var invalidCount = 0L
    private var visibleCount = 0L
    private var hiddenCount = 0L
    private var edgeCount = 0L

    /** 上报一条网格单元编号结果，按三态归类。 */
    fun recordCell(cell: SphereCell) {
        indexCount++
        when (cell.state) {
            GeoState.Assumed -> assumedCount++
            GeoState.Clamped -> clampedCount++
            GeoState.Invalid -> invalidCount++
        }
    }

    /** 上报一条可见性结果：先按三态归类，再按结论累计可见 / 隐藏 / 相切。 */
    fun recordResult(result: HemisphereResult) {
        indexCount++
        when (result.state) {
            GeoState.Assumed -> assumedCount++
            GeoState.Clamped -> clampedCount++
            GeoState.Invalid -> invalidCount++
        }
        when (result.verdict) {
            FaceVerdict.VISIBLE -> visibleCount++
            FaceVerdict.HIDDEN -> hiddenCount++
            FaceVerdict.EDGE -> edgeCount++
        }
    }

    /** 取当前计数只读快照；无记录时各字段归零。 */
    fun snapshot(): GlobeGridStats = GlobeGridStats(
        indexCount = indexCount,
        assumedCount = assumedCount,
        clampedCount = clampedCount,
        invalidCount = invalidCount,
        visibleCount = visibleCount,
        hiddenCount = hiddenCount,
        edgeCount = edgeCount,
    )
}
