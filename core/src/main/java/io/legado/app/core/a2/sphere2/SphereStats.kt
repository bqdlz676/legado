package io.legado.app.core.a2.sphere2

/**
 * 瓦片换算画像只读快照。
 *
 * @param convertCount 瓦片换算上报总次数
 * @param clampedCount 纬度越界被钳制次数
 * @param wrappedCount 经度归一（跨反子午线）次数
 * @param wrapXCount 邻居横向绕回次数
 * @param poleCount 邻居落到极点行占位次数
 * @param invalidCount 层级或输入判 invalid 次数
 * @param avgTileArea 平均瓦片面积（平方米）；无记录为 0，不除零
 * @param coverageLonSpan 已覆盖瓦片的经度跨度（度，最西到最东）；无记录为 0
 */
data class SphereStats(
    val convertCount: Long,
    val clampedCount: Long,
    val wrappedCount: Long,
    val wrapXCount: Long,
    val poleCount: Long,
    val invalidCount: Long,
    val avgTileArea: Double,
    val coverageLonSpan: Double,
) {
    companion object {
        /** 空基线：计数归零、平均面积与跨度均为 0。 */
        val Empty: SphereStats = SphereStats(0, 0, 0, 0, 0, 0, 0.0, 0.0)
    }
}

/**
 * 球面瓦片累加器：瓦片结果与邻居条目同条到达，就地递增后取快照冻结一帧。
 *
 * 为什么平均面积只摊合法瓦片：invalid 占位瓦片面积为 0，计入平均会把高纬合法
 * 瓦片的面积趋势拉低；跨度同样只累计合法瓦片的经度边缘，非法输入不污染覆盖范围。
 */
class SphereStatsRecorder {

    private var convertCount = 0L
    private var clampedCount = 0L
    private var wrappedCount = 0L
    private var wrapXCount = 0L
    private var poleCount = 0L
    private var invalidCount = 0L
    private var areaSum = 0.0
    private var validTiles = 0L
    private var minWest: Double = Double.POSITIVE_INFINITY
    private var maxEast: Double = Double.NEGATIVE_INFINITY

    /** 上报一条瓦片换算结果：累计标记、面积与经度边缘。 */
    fun recordTile(tile: TileResult) {
        convertCount++
        if (tile.clamped) clampedCount++
        if (tile.wrapped) wrappedCount++
        if (tile.invalid) {
            invalidCount++
            return
        }
        validTiles++
        areaSum += TileMapper.tileArea(tile)
        val width = TileMapper.lonSpan(tile)
        val west = tile.centerLon - width / 2.0
        val east = tile.centerLon + width / 2.0
        if (west < minWest) minWest = west
        if (east > maxEast) maxEast = east
    }

    /** 上报一批邻居条目：累计横向绕回与极点占位。 */
    fun recordNeighbors(entries: List<NeighborEntry>) {
        for (entry in entries) {
            if (entry.wrapX) wrapXCount++
            if (entry.pole) poleCount++
        }
    }

    /** 取当前计数只读快照；平均面积按合法瓦片摊，跨度按已覆盖边缘求差，零记录返 0。 */
    fun snapshot(): SphereStats {
        val avgArea = if (validTiles == 0L) 0.0 else areaSum / validTiles
        val span = if (validTiles == 0L) 0.0 else maxEast - minWest
        return SphereStats(
            convertCount = convertCount,
            clampedCount = clampedCount,
            wrappedCount = wrappedCount,
            wrapXCount = wrapXCount,
            poleCount = poleCount,
            invalidCount = invalidCount,
            avgTileArea = avgArea,
            coverageLonSpan = span,
        )
    }
}
