package io.legado.app.core.a2.grid2

/**
 * 邻接方向：四向 + 四对角。
 *
 * 偏移量固定挂在枚举上：内核步进与邻居列举共用同一份方向表，
 * 避免四邻接 / 八邻接各写一份偏移导致对角漏配。
 */
enum class Grid2Dir2(val dx: Int, val dy: Int) {
    N(0, -1), E(1, 0), S(0, 1), W(-1, 0),
    NE(1, -1), SE(1, 1), SW(-1, 1), NW(-1, -1),
}

/**
 * 邻接内核：四 / 八邻接列举、方向步进。
 *
 * 列举只收网格内坐标；起点本身不在网格内时返空，不对外抛越界。
 * 环绕步进走 [Grid2.wrap]，供环形网格按方向跨边移动。
 */
object Grid2Adjacency2 {

    /** 四向方向表：上下左右。 */
    fun fourDirections(): List<Grid2Dir2> =
        listOf(Grid2Dir2.N, Grid2Dir2.E, Grid2Dir2.S, Grid2Dir2.W)

    /** 八向方向表：四向 + 四对角，顺序固定便于对账。 */
    fun eightDirections(): List<Grid2Dir2> =
        listOf(
            Grid2Dir2.N, Grid2Dir2.NE, Grid2Dir2.E, Grid2Dir2.SE,
            Grid2Dir2.S, Grid2Dir2.SW, Grid2Dir2.W, Grid2Dir2.NW,
        )

    /** 四邻接：起点在网格内才列举，越界邻居剔除。 */
    fun neighbors4(grid: Grid2, x: Int, y: Int): List<Grid2Point2> =
        neighbors(grid, x, y, fourDirections())

    /** 八邻接：含对角方向，越界邻居剔除。 */
    fun neighbors8(grid: Grid2, x: Int, y: Int): List<Grid2Point2> =
        neighbors(grid, x, y, eightDirections())

    /** 按方向走一步并环形折回；退化网格返 null。 */
    fun step(grid: Grid2, x: Int, y: Int, dir: Grid2Dir2): Grid2Point2? =
        grid.wrap(x + dir.dx, y + dir.dy)

    private fun neighbors(
        grid: Grid2,
        x: Int,
        y: Int,
        dirs: List<Grid2Dir2>,
    ): List<Grid2Point2> {
        if (!grid.contains(x, y)) return emptyList()
        return dirs.mapNotNull { dir ->
            val nx = x + dir.dx
            val ny = y + dir.dy
            if (grid.contains(nx, ny)) Grid2Point2(nx, ny) else null
        }
    }
}
