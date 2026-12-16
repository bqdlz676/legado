package io.legado.app.contrast.sim

import kotlin.math.abs

/**
 * A* 寻路（ENG-012/013）：代价 = 步数 × 坡度惩罚 × 路况；四邻展开 + 二叉堆开放表。
 * 边界兜底：目标不可达时不死循环、不抛，返回"能走到的最接近目标的路径"（可能几步就到头，甚至空路径=原地）。
 * flankPath：先要求路径绕开敌方视野（ENG-013），若因此到不了目标，退回普通 A*（不抛、不摆烂）。
 */
object Pathfinder {

    private class Heap {
        val idx = IntArray(4096)
        val f = DoubleArray(4096)
        var n = 0
        fun push(node: Int, score: Double) {
            var i = n++
            idx[i] = node; f[i] = score
            while (i > 0) {
                val p = (i - 1) / 2
                if (f[p] <= f[i]) break
                swap(i, p); i = p
            }
        }
        fun pop(): Int {
            val top = idx[0]
            n--
            if (n > 0) {
                idx[0] = idx[n]; f[0] = f[n]
                var i = 0
                while (true) {
                    val l = i * 2 + 1; val r = l + 1
                    var m = i
                    if (l < n && f[l] < f[m]) m = l
                    if (r < n && f[r] < f[m]) m = r
                    if (m == i) break
                    swap(i, m); i = m
                }
            }
            return top
        }
        fun isEmpty() = n == 0
        private fun swap(a: Int, b: Int) {
            val ti = idx[a]; idx[a] = idx[b]; idx[b] = ti
            val tf = f[a]; f[a] = f[b]; f[b] = tf
        }
    }

    private val DX = intArrayOf(1, -1, 0, 0)
    private val DY = intArrayOf(0, 0, 1, -1)

    fun find(
        grid: TerrainGrid,
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
        armyType: String,
        blocked: (Int, Int) -> Boolean = { _, _ -> false },
    ): List<Pair<Int, Int>> {
        val size = grid.size
        val n = size * size
        val sx = fromX.coerceIn(0, size - 1); val sy = fromY.coerceIn(0, size - 1)
        val tx = toX.coerceIn(0, size - 1); val ty = toY.coerceIn(0, size - 1)
        if (sx == tx && sy == ty) return emptyList()
        val start = sy * size + sx
        val goal = ty * size + tx
        val g = DoubleArray(n) { Double.MAX_VALUE }
        val parent = IntArray(n) { -1 }
        val closed = BooleanArray(n)
        val heap = Heap()
        g[start] = 0.0
        heap.push(start, 0.0)
        var bestNode = start
        var bestH = heuristic(sx, sy, tx, ty)
        while (!heap.isEmpty()) {
            val cur = heap.pop()
            if (closed[cur]) continue
            closed[cur] = true
            val cx = cur % size; val cy = cur / size
            val hCur = heuristic(cx, cy, tx, ty)
            if (hCur < bestH) { bestH = hCur; bestNode = cur }
            if (cur == goal) { bestNode = goal; break }
            for (d in 0 until 4) {
                val nx = cx + DX[d]; val ny = cy + DY[d]
                if (!grid.inBounds(nx, ny)) continue
                if (!grid.traversable(cx, cy, nx, ny, armyType)) continue
                val nidx = ny * size + nx
                if (closed[nidx]) continue
                if (nidx != goal && blocked(nx, ny)) continue
                val ng = g[cur] + grid.moveCost(cx, cy, nx, ny)
                if (ng < g[nidx]) {
                    g[nidx] = ng
                    parent[nidx] = cur
                    heap.push(nidx, ng + heuristic(nx, ny, tx, ty))
                }
            }
        }
        // 回溯：从 bestNode 到 start 的父链翻转
        val rev = ArrayList<Pair<Int, Int>>()
        var cur = bestNode
        while (cur != -1 && cur != start) {
            rev.add((cur % size) to (cur / size))
            cur = parent[cur]
        }
        rev.reverse()
        return rev
    }

    /** 包抄路线（ENG-013）：绕开敌方视线；绕不开就退回普通 A*。 */
    fun flankPath(
        grid: TerrainGrid,
        fromX: Int,
        fromY: Int,
        toX: Int,
        toY: Int,
        armyType: String,
        enemyX: Int,
        enemyY: Int,
    ): List<Pair<Int, Int>> {
        val hidden = find(grid, fromX, fromY, toX, toY, armyType) { x, y ->
            !grid.visibility(enemyX, enemyY, x, y)
        }
        val reached = hidden.lastOrNull() == (toX to toY)
        return if (reached || (toX == fromX && toY == fromY)) hidden
        else find(grid, fromX, fromY, toX, toY, armyType)
    }

    private fun heuristic(x: Int, y: Int, tx: Int, ty: Int): Double = (abs(x - tx) + abs(y - ty)).toDouble()
}