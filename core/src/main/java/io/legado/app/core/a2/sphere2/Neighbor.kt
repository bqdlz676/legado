package io.legado.app.core.a2.sphere2

/**
 * 单个相邻瓦片条目。
 *
 * @param direction 方位标号：N / S / E / W / NE / NW / SE / SW
 * @param x 相邻瓦片横向号；极点占位时退回原 x
 * @param y 相邻瓦片纵向号；极点占位时退回原 y
 * @param wrapX 横向跨反子午线，x 已绕回环带另一端
 * @param pole 纵向越出极点行，无相邻瓦片，返回自身占位
 */
data class NeighborEntry(
    val direction: String,
    val x: Int,
    val y: Int,
    val wrapX: Boolean,
    val pole: Boolean,
)

/**
 * 瓦片八邻域查表器：四邻加四角，横向按环带回绕，纵向到极点截断。
 *
 * 为什么横向绕回而纵向截断：瓦片环带在东西向首尾相接，越过 180° 经线应当接到
 * 对面的 x；南北向到了最高/最低行之外没有瓦片，继续往下走会落到不存在的行列，
 * 只能以自身占位并标 pole，把「这里贴极点」的事实交上层决定是否收边。
 */
object NeighborGrid {

    const val NORTH: String = "N"
    const val SOUTH: String = "S"
    const val EAST: String = "E"
    const val WEST: String = "W"
    const val NORTH_EAST: String = "NE"
    const val NORTH_WEST: String = "NW"
    const val SOUTH_EAST: String = "SE"
    const val SOUTH_WEST: String = "SW"

    /** 八邻方向表：方位名、横向位移、纵向位移。 */
    private val DIRECTIONS: List<Triple<String, Int, Int>> = listOf(
        Triple(NORTH, 0, -1),
        Triple(SOUTH, 0, 1),
        Triple(EAST, 1, 0),
        Triple(WEST, -1, 0),
        Triple(NORTH_EAST, 1, -1),
        Triple(NORTH_WEST, -1, -1),
        Triple(SOUTH_EAST, 1, 1),
        Triple(SOUTH_WEST, -1, 1),
    )

    /**
     * 求层级 [z]、行列 ([x], [y]) 的八邻域。
     *
     * 层级越界时八个方位一律返自身占位并标 pole，避免上层按非法层级展开邻居环。
     */
    fun neighbors(z: Int, x: Int, y: Int): List<NeighborEntry> {
        if (z < 0 || z > TileMapper.MAX_ZOOM) {
            return DIRECTIONS.map { (dir, _, _) -> NeighborEntry(dir, x, y, wrapX = false, pole = true) }
        }
        val n = 1 shl z
        val baseX = x.coerceIn(0, n - 1)
        val baseY = y.coerceIn(0, n - 1)
        return DIRECTIONS.map { (dir, dx, dy) ->
            val rawX = baseX + dx
            // 仅正东西向跨反子午线记 wrapX；对角方位的横向回绕随 pole 占位口径处理，不重复记绕回。
            val wrapX = dy == 0 && (rawX < 0 || rawX >= n)
            val nx = ((rawX % n) + n) % n
            val rawY = baseY + dy
            val pole = rawY < 0 || rawY >= n
            val ny = if (pole) baseY else rawY
            NeighborEntry(dir, nx, ny, wrapX, pole)
        }
    }
}
