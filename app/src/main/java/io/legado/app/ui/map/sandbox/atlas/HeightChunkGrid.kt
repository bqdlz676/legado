package io.legado.app.ui.map.sandbox.atlas

import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.log2

/** 世界包围盒，半开区间 [minX, maxX) 乘 [minY, maxY)。 */
data class WorldBounds(
    val minX: Double,
    val minY: Double,
    val maxX: Double,
    val maxY: Double,
)

/** 块行列坐标：col 为横轴块号，row 为纵轴块号。 */
data class ChunkCoord(val col: Int, val row: Int)

/**
 * 高度图分块网格（纯 JVM）。
 *
 * 规格 MAP-ATLAS-01：高度图分块，按需加载可见块；世界坐标与块坐标双向换算，
 * 边界归属明确：半开区间，落在块右边界 / 下边界上的点归相邻块，不归本块。
 *
 * @param chunkCellsX 每块横向单元数（如 32）
 * @param chunkCellsY 每块纵向单元数（如 32）
 * @param cellWorldWidth 每单元世界宽度
 * @param cellWorldHeight 每单元世界高度
 */
class HeightChunkGrid(
    val bounds: WorldBounds,
    val chunkCellsX: Int,
    val chunkCellsY: Int,
    val cellWorldWidth: Double,
    val cellWorldHeight: Double,
) {
    init {
        // fail-fast 挡除零：单元尺寸或块单元数为 0 会让块世界尺寸为 0，后续坐标换算
        // 得到 NaN/Infinity，块号与可见块判定全部失真；构造期抛异常比运行期出脏值可诊断。
        require(chunkCellsX > 0) { "chunkCellsX 必须为正整数，当前 $chunkCellsX" }
        require(chunkCellsY > 0) { "chunkCellsY 必须为正整数，当前 $chunkCellsY" }
        require(cellWorldWidth > 0.0) { "cellWorldWidth 必须大于 0，当前 $cellWorldWidth" }
        require(cellWorldHeight > 0.0) { "cellWorldHeight 必须大于 0，当前 $cellWorldHeight" }
    }

    val chunkWorldWidth: Double = chunkCellsX * cellWorldWidth
    val chunkWorldHeight: Double = chunkCellsY * cellWorldHeight

    private val worldWidth: Double = bounds.maxX - bounds.minX
    private val worldHeight: Double = bounds.maxY - bounds.minY

    /** 横向块数（向上取整，边缘不足一块也算一块）。 */
    val chunkCountX: Int = ceil(worldWidth / chunkWorldWidth).toInt().coerceAtLeast(0)

    /** 纵向块数（向上取整）。 */
    val chunkCountY: Int = ceil(worldHeight / chunkWorldHeight).toInt().coerceAtLeast(0)

    /** 世界 x 坐标 → 横向块号；越界返回负号或超范围号，调用方先用 [inRange] 判。 */
    fun chunkColAt(x: Double): Int = floor((x - bounds.minX) / chunkWorldWidth).toInt()

    /** 世界 y 坐标 → 纵向块号。 */
    fun chunkRowAt(y: Double): Int = floor((y - bounds.minY) / chunkWorldHeight).toInt()

    /** 世界坐标 → 块坐标（原始值，不做越界裁剪）。 */
    fun worldToChunk(x: Double, y: Double): ChunkCoord =
        ChunkCoord(chunkColAt(x), chunkRowAt(y))

    /** 块坐标是否落在网格范围内。 */
    fun inRange(coord: ChunkCoord): Boolean =
        coord.col in 0 until chunkCountX && coord.row in 0 until chunkCountY

    /** 块左上角世界坐标（半开区间起点）。 */
    fun chunkTopLeft(coord: ChunkCoord): Pair<Double, Double> =
        bounds.minX + coord.col * chunkWorldWidth to bounds.minY + coord.row * chunkWorldHeight

    /** 块世界包围盒（半开区间）。 */
    fun chunkBounds(coord: ChunkCoord): WorldBounds {
        val (x, y) = chunkTopLeft(coord)
        return WorldBounds(x, y, x + chunkWorldWidth, y + chunkWorldHeight)
    }

    /**
     * 给定可见世界矩形，返回可见块集合：越界裁剪到网格内，行优先排序，去重。
     * 矩形与块半开相交即算可见；边界点归属相邻块，不漏不重。
     */
    fun visibleChunks(rect: WorldBounds): List<ChunkCoord> {
        if (chunkCountX == 0 || chunkCountY == 0) return emptyList()

        // 半开区间右端点不算本块：扣一个极小量，避免恰落在边界上时多算相邻块。
        val firstCol = chunkColAt(rect.minX).coerceIn(0, chunkCountX - 1)
        val lastCol = chunkColAt(rect.maxX - BOUNDARY_EPSILON).coerceIn(0, chunkCountX - 1)
        val firstRow = chunkRowAt(rect.minY).coerceIn(0, chunkCountY - 1)
        val lastRow = chunkRowAt(rect.maxY - BOUNDARY_EPSILON).coerceIn(0, chunkCountY - 1)

        val out = LinkedHashSet<ChunkCoord>()
        for (row in firstRow..lastRow) {
            for (col in firstCol..lastCol) {
                out.add(ChunkCoord(col, row))
            }
        }
        return out.toList()
    }

    /**
     * 块级 LOD 建议：返回 0..levels-1，0 最细。世界单位每像素越大（看得越远），
     * 档位越高；按二倍递进，封顶 levels-1。
     * @param worldUnitsPerPixel 当前每像素对应的世界尺寸
     * @param levels 最大档位数量
     * @param referenceUnitsPerPixel 0 档对应的每像素世界尺寸
     */
    fun lodLevel(
        worldUnitsPerPixel: Double,
        levels: Int,
        referenceUnitsPerPixel: Double,
    ): Int {
        if (levels <= 1) return 0
        if (referenceUnitsPerPixel <= 0.0) return 0
        if (worldUnitsPerPixel <= referenceUnitsPerPixel) return 0
        val step = floor(log2(worldUnitsPerPixel / referenceUnitsPerPixel)).toInt()
        return step.coerceIn(0, levels - 1)
    }

    private companion object {
        /** 边界归属判定用的极小量，避免浮点误差把边界点错判给相邻块。 */
        const val BOUNDARY_EPSILON: Double = 1e-12
    }
}
