package io.legado.app.core.campaign.supply2

/**
 * 粮道载重画像只读快照。
 *
 * @param routeCount 上报的路线条数
 * @param invalidCount 非法路线（空点列 / 单点）次数
 * @param cappedCount 超载节点累计次数
 * @param avgLoad 平均单节点载重；无记录时为 0，不除零
 */
data class SupplyStats(
    val routeCount: Long,
    val invalidCount: Long,
    val cappedCount: Long,
    val avgLoad: Double,
) {
    companion object {
        /** 空基线：四项归零，避免下游对 null 快照拆字段。 */
        val Empty: SupplyStats = SupplyStats(0, 0, 0, 0.0)
    }
}

/**
 * 粮道载重计数累加器：逐次上报路线与分配结果，快照冻结一帧。
 *
 * 为什么计数与求解器分件：求解器保持纯函数口径，统计由上层链路按需挂载，
 * 互不引用类型，三包可独立复用。
 */
class SupplyStatsRecorder {

    private var routeCount = 0L
    private var invalidCount = 0L
    private var cappedCount = 0L
    private var loadSum = 0.0
    private var loadNodes = 0L

    /** 上报一条粮道路线。 */
    fun recordRoute(route: RouteTrace) {
        routeCount++
        if (route.invalid) invalidCount++
    }

    /** 上报一次载重分配。 */
    fun recordLoad(load: LoadOutcome) {
        loadSum += load.allocations.fold(0.0) { acc, v -> acc + v }
        loadNodes += load.allocations.size.toLong()
        cappedCount += load.capped.count { it }.toLong()
    }

    /** 取只读快照；平均单节点载重按节点数摊，零记录返 0。 */
    fun snapshot(): SupplyStats {
        val avg = if (loadNodes == 0L) 0.0 else loadSum / loadNodes
        return SupplyStats(routeCount, invalidCount, cappedCount, avg)
    }
}
