package io.legado.app.core.text.layout.atlas

/**
 * 地图一趟渲染的统计快照：覆盖瓦片、可见标注、被裁标注、被裁路线、钳制次数。
 * 快照与内部计数脱钩，后续累加不改快照。
 */
data class AtlasStatsSnapshot(
    val coveredTiles: Int,
    val visibleLabels: Int,
    val droppedLabels: Int,
    val clippedRoutes: Int,
    val clampedCount: Int,
)

/**
 * 地图计数器：逐次喂入瓦片范围 / 标注取舍 / 折线 / 视口，出与输入逐项对账的快照。
 *
 * 〔口径〕可见标注 = 落在 zoom 区间内的标注（含因超上限被裁下的）；钳制次数累加
 * 瓦片范围越界与视口 zoom 钳制两类事件。
 */
class AtlasStats {
    private var coveredTiles: Int = 0
    private var visibleLabels: Int = 0
    private var droppedLabels: Int = 0
    private var clippedRoutes: Int = 0
    private var clampedCount: Int = 0

    /** 记录一次瓦片覆盖；范围越界钳制计入 [clampedCount]。 */
    fun recordTiles(range: TileRange) {
        coveredTiles += range.tileCount
        if (range.clamped) clampedCount += 1
    }

    /** 记录一批标注取舍；可见数含被裁下的标注。 */
    fun recordLabels(pick: LabelPick) {
        visibleLabels += pick.kept.size + pick.dropped.size
        droppedLabels += pick.dropped.size
    }

    /** 记录一条折线；被视口裁断的路线计入 [clippedRoutes]。 */
    fun recordRoute(route: RoutePolyline) {
        if (route.clipped) clippedRoutes += 1
    }

    /** 记录一个视口；zoom 被钳制计入 [clampedCount]。 */
    fun recordViewport(viewport: Viewport) {
        if (viewport.clamped) clampedCount += 1
    }

    /** 取当前统计快照；返回值与内部计数脱钩。 */
    fun snapshot(): AtlasStatsSnapshot = AtlasStatsSnapshot(
        coveredTiles = coveredTiles,
        visibleLabels = visibleLabels,
        droppedLabels = droppedLabels,
        clippedRoutes = clippedRoutes,
        clampedCount = clampedCount,
    )
}
