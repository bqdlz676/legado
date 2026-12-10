package io.legado.app.core.a2.grid2

/**
 * 三态探针标记：坐标落点的收口口径。
 *
 * - [ASSUMED]：请求坐标本就在网格内，直接落格。
 * - [CLAMPED]：请求坐标越界，被裁剪到最近边界格，回执保留原始请求坐标便于对账。
 * - [INVALID]：网格本身退化（宽或高 ≤0），任何坐标都无法落格。
 */
enum class Grid2Probe2 { ASSUMED, CLAMPED, INVALID }

/** 二维格坐标，0 基行列；x 为列序，y 为行序。 */
data class Grid2Point2(val x: Int, val y: Int)

/**
 * 探针回执：落格坐标、行优先序号、三态标记与原始请求坐标。
 *
 * 为什么保留 sourceX / sourceY：越界裁剪后下游需要知道请求本来指向哪里，
 * 只给裁剪后坐标会丢掉「用户点到了边界外」这一信息。
 */
data class Grid2ProbeOutcome2(
    val point: Grid2Point2?,
    val index: Int?,
    val probe: Grid2Probe2,
    val sourceX: Int,
    val sourceY: Int,
)

/**
 * 纯二维网格内核：只做坐标 ↔ 序号换算、边界裁剪与环形环绕，不持有任何像素数据。
 *
 * 行优先序号口径：`index = y * width + x`；宽或高 ≤0 视为退化网格，
 * 退化网格上的一切查询收口为无效态，不抛异常、不产生负序号。
 */
data class Grid2(val width: Int, val height: Int) {

    /** 网格是否可落格：宽高都必须为正。 */
    val isValid: Boolean get() = width > 0 && height > 0

    /** 格点总数；退化网格记 0。 */
    val cellCount: Int get() = if (isValid) width * height else 0

    /** 坐标是否落在网格内；退化网格恒 false。 */
    fun contains(x: Int, y: Int): Boolean =
        isValid && x in 0 until width && y in 0 until height

    /**
     * 行优先序号。调用前须由 [contains] 收口，越界坐标的序号结果不在本件保证范围内。
     */
    fun indexOf(x: Int, y: Int): Int = y * width + x

    /** 序号反解坐标；序号为负或越过末格返 null。 */
    fun coordsOf(index: Int): Grid2Point2? {
        if (!isValid || index < 0 || index >= cellCount) return null
        val y = index / width
        val x = index % width
        return Grid2Point2(x, y)
    }

    /**
     * 探针收口：合法网格内 → [Grid2Probe2.ASSUMED]；越界 → [Grid2Probe2.CLAMPED]；
     * 退化网格 → [Grid2Probe2.INVALID]。
     */
    fun probe(x: Int, y: Int): Grid2ProbeOutcome2 {
        if (!isValid) return Grid2ProbeOutcome2(null, null, Grid2Probe2.INVALID, x, y)
        if (contains(x, y)) {
            return Grid2ProbeOutcome2(
                point = Grid2Point2(x, y),
                index = indexOf(x, y),
                probe = Grid2Probe2.ASSUMED,
                sourceX = x,
                sourceY = y,
            )
        }
        val clippedX = x.coerceIn(0, width - 1)
        val clippedY = y.coerceIn(0, height - 1)
        return Grid2ProbeOutcome2(
            point = Grid2Point2(clippedX, clippedY),
            index = indexOf(clippedX, clippedY),
            probe = Grid2Probe2.CLAMPED,
            sourceX = x,
            sourceY = y,
        )
    }

    /** 边界裁剪：把越界坐标夹到最近边界格；退化网格返 null。 */
    fun clip(x: Int, y: Int): Grid2Point2? {
        if (!isValid) return null
        return Grid2Point2(x.coerceIn(0, width - 1), y.coerceIn(0, height - 1))
    }

    /** 环形环绕：按宽高取模折回对面；负坐标按补数取模；退化网格返 null。 */
    fun wrap(x: Int, y: Int): Grid2Point2? {
        if (!isValid) return null
        val wx = ((x % width) + width) % width
        val wy = ((y % height) + height) % height
        return Grid2Point2(wx, wy)
    }
}
