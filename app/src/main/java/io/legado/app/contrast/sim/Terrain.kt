package io.legado.app.contrast.sim

import kotlin.math.abs
import kotlin.math.atan
import kotlin.math.max
import kotlin.math.roundToInt

/**
 * 地形网格（ENG-007~011）：高度 0..9，0 = 河道，1..9 = 高程档。
 * 坡度口径：一格高差 = 100m，一格水平 = 400m，坡度 = atan(Δh × 100 / 400)。
 * 于是 Δh=1→14.0°、Δh=2→26.6°、Δh=3→36.9°、Δh=4→45°：
 *   步兵（含 elite/regular/militia）可过 ≤45° → Δh≤4；
 *   骑兵可过 ≤30° → Δh≤2；
 *   辎重（supply）可过 ≤15° → Δh≤1。
 * 全部纯函数、无随机、越界一律返回哨兵值（不抛异常，GL-039）。
 */
class TerrainGrid(val size: Int, val heights: IntArray) {

    fun inBounds(x: Int, y: Int): Boolean = x in 0 until size && y in 0 until size

    fun h(x: Int, y: Int): Int = if (inBounds(x, y)) heights[y * size + x] else -1

    fun isRiver(x: Int, y: Int): Boolean = h(x, y) == RIVER

    /** 两点高差换算成坡度（度）。越界返回 90（视为绝壁不可过）。 */
    fun slopeDeg(x: Int, y: Int, nx: Int, ny: Int): Double {
        if (!inBounds(x, y) || !inBounds(nx, ny)) return 90.0
        val dh = abs(h(x, y) - h(nx, ny))
        return Math.toDegrees(atan(dh * LEVEL_METERS / CELL_METERS))
    }

    /** 涉渡点（ENG-008）：河道窄段（横穿方向宽度 ≤2 格）里可涉水而过的水格。 */
    val fords: Set<Int> by lazy {
        val out = HashSet<Int>()
        for (y in 0 until size) for (x in 0 until size) {
            if (!isRiver(x, y)) continue
            // 左右皆为岸：看该水格所在的横向连续河段长度
            val hRun = runLength(x, y, dx = 1, dy = 0)
            if (!isRiver(x - 1, y) && !isRiver(x + 1, y) && hRun <= 2) out.add(y * size + x)
            val vRun = runLength(x, y, dx = 0, dy = 1)
            if (!isRiver(x, y - 1) && !isRiver(x, y + 1) && vRun <= 2) out.add(y * size + x)
        }
        out
    }

    private fun runLength(x: Int, y: Int, dx: Int, dy: Int): Int {
        var n = 1
        var cx = x + dx; var cy = y + dy
        while (isRiver(cx, cy)) { n++; cx += dx; cy += dy }
        cx = x - dx; cy = y - dy
        while (isRiver(cx, cy)) { n++; cx -= dx; cy -= dy }
        return n
    }

    fun isFord(x: Int, y: Int): Boolean = inBounds(x, y) && (y * size + x) in fords

    /** 能否从 (x,y) 走到相邻 (nx,ny)（只处理四邻；非四邻直接 false）。 */
    fun traversable(x: Int, y: Int, nx: Int, ny: Int, armyType: String): Boolean {
        if (!inBounds(nx, ny) || abs(nx - x) + abs(ny - y) != 1) return false
        if (isRiver(nx, ny) && !isFord(nx, ny)) return false
        if (isRiver(x, y) && !isFord(x, y)) return false
        val maxDeg = when (armyType) {
            "cavalry" -> 30.0
            "supply" -> 15.0
            else -> 45.0
        }
        return slopeDeg(x, y, nx, ny) <= maxDeg + 1e-6
    }

    /**
     * 关隘（ENG-009）：两侧（东西或南北）紧邻高坡（≥6）夹着的低地（本格 ≤4、宽 1 格）。
     * 返回全部关隘格的下标集合。
     */
    val chokePoints: Set<Int> by lazy {
        val out = HashSet<Int>()
        for (y in 0 until size) for (x in 0 until size) {
            val c = h(x, y)
            if (c == RIVER || c > 4) continue
            val ew = h(x - 1, y) in 6..9 && h(x + 1, y) in 6..9
            val ns = h(x, y - 1) in 6..9 && h(x, y + 1) in 6..9
            if (ew || ns) out.add(y * size + x)
        }
        out
    }

    fun isChoke(x: Int, y: Int): Boolean = inBounds(x, y) && (y * size + x) in chokePoints

    /** 制高点（ENG-010）：该格高度比半径 radius 内平均高度高出 >2 档。 */
    fun highGround(x: Int, y: Int, radius: Int = 2): Boolean {
        if (!inBounds(x, y) || isRiver(x, y)) return false
        var sum = 0; var n = 0
        for (dy in -radius..radius) for (dx in -radius..radius) {
            if (dx == 0 && dy == 0) continue
            val hh = h(x + dx, y + dy)
            if (hh >= 0) { sum += hh; n++ }
        }
        if (n == 0) return false
        return h(x, y) - sum.toDouble() / n > 2.0
    }

    /** 视线（ENG-011）：两点连线中点被山脊抬高一档即视为遮挡；端点自身不遮挡。 */
    fun visibility(fx: Int, fy: Int, tx: Int, ty: Int): Boolean {
        if (!inBounds(fx, fy) || !inBounds(tx, ty)) return false
        val steps = max(abs(tx - fx), abs(ty - fy))
        if (steps <= 1) return true
        val h0 = h(fx, fy); val h1 = h(tx, ty)
        for (i in 1 until steps) {
            val t = i.toDouble() / steps
            val x = (fx + (tx - fx) * t).roundToInt()
            val y = (fy + (ty - fy) * t).roundToInt()
            val los = h0 + (h1 - h0) * t
            if (h(x, y) > los + 0.5) return false
        }
        return true
    }

    /** 路况系数（ENG-012）：平地 1.0 > 丘陵 1.3 > 山地 1.8 > 渡河 2.5；再叠坡度惩罚 1+坡度/45×0.5。 */
    fun moveCost(x: Int, y: Int, nx: Int, ny: Int): Double {
        val base = when {
            isRiver(nx, ny) -> 2.5
            else -> when (h(nx, ny)) {
                in 1..3 -> 1.0
                in 4..6 -> 1.3
                in 7..9 -> 1.8
                else -> 99.0
            }
        }
        val slopePenalty = 1.0 + (slopeDeg(x, y, nx, ny) / 45.0) * 0.5
        return base * slopePenalty
    }

    companion object {
        const val RIVER = 0
        const val LEVEL_METERS = 100.0
        const val CELL_METERS = 400.0

        /** 解析文本高度图：每行一段纯数字（每字一档 0..9），行数即边长。空/畸形抛 IllegalArgumentException 由调用方兜底。 */
        fun parse(text: String): TerrainGrid {
            val rows = text.lines().map { it.trim() }.filter { it.isNotEmpty() }
            require(rows.isNotEmpty()) { "empty height map" }
            val size = rows.size
            val heights = IntArray(size * size)
            for (y in 0 until size) {
                val row = rows[y]
                require(row.length == size) { "height map row $y length ${row.length} != $size" }
                for (x in 0 until size) {
                    val c = row[x]
                    heights[y * size + x] = if (c in '0'..'9') c - '0' else 0
                }
            }
            return TerrainGrid(size, heights)
        }
    }
}