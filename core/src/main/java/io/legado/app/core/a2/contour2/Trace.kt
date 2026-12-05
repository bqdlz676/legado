package io.legado.app.core.a2.contour2

/**
 * 一条等高线折线的只读结果。
 *
 * @param points 折线上的格点坐标 (row, col)；开放折线保留断点不丢弃
 * @param closed 拼接成闭合环时为 true
 * @param open 未能闭合、在网格边缘或断点处终止时为 true
 */
data class Segment(
    val points: List<Pair<Int, Int>>,
    val closed: Boolean,
    val open: Boolean,
)

/**
 * 等高线追踪器：在整数层网格内按 4 邻域拼接同层格点。
 *
 * 为什么开放折线要保留而不是丢弃：网格边缘截断、数据断点本就是常见边界，
 * 丢掉会让山体外圈等高线凭空消失；保留开放折线，闭合判定只看环是否接得上。
 */
object Trace {

    private data class Cell(val row: Int, val col: Int)

    /** 按 4 邻域连通性把 [grid] 切成若干同层折线；空网格返空表。 */
    fun trace(grid: List<List<Int>>): List<Segment> {
        val rows = grid.size
        if (rows == 0) return emptyList()
        val visited = List(rows) { BooleanArray(grid[it].size) }
        val segments = mutableListOf<Segment>()

        for (r in 0 until rows) {
            for (c in grid[r].indices) {
                if (visited[r][c]) continue
                // 0 为背景格，不属于任何等高层，不参与同层拼接。
                if (grid[r][c] == 0) {
                    visited[r][c] = true
                    continue
                }
                val component = collect(grid, visited, r, c)
                if (component.isEmpty()) continue
                segments += classify(grid, component)
            }
        }
        return segments
    }

    private fun collect(
        grid: List<List<Int>>,
        visited: List<BooleanArray>,
        startRow: Int,
        startCol: Int,
    ): List<Cell> {
        val target = grid[startRow][startCol]
        val queue = ArrayDeque<Cell>()
        val component = mutableListOf<Cell>()
        queue.add(Cell(startRow, startCol))
        visited[startRow][startCol] = true
        while (queue.isNotEmpty()) {
            val cell = queue.removeFirst()
            component += cell
            for (neighbor in neighbors(grid, cell)) {
                if (grid[neighbor.row][neighbor.col] == target &&
                    !visited[neighbor.row][neighbor.col]
                ) {
                    visited[neighbor.row][neighbor.col] = true
                    queue.add(neighbor)
                }
            }
        }
        return component
    }

    private fun classify(grid: List<List<Int>>, component: List<Cell>): Segment {
        val degree = component.associateWith { degreeOf(grid, it, component) }
        // 闭合环要求每个格点都有 ≥2 个同层邻点；存在端点（度 1）即开放，孤立点度 0 也算开放。
        val closed = component.all { (degree[it] ?: 0) >= 2 }
        val points = orderPoints(grid, component, closed)
        return Segment(
            points = points.map { it.row to it.col },
            closed = closed,
            open = !closed,
        )
    }

    private fun orderPoints(
        grid: List<List<Int>>,
        component: List<Cell>,
        closed: Boolean,
    ): List<Cell> {
        if (closed || component.size <= 2) return component
        // 开放折线从端点出发沿邻点走链，避免 BFS 顺序让折线来回折返；
        // 找不到度 1 端点（环带尾等退化结构）时退回整组顺序，不抛无端点异常。
        val start = component.firstOrNull { degreeOf(grid, it, component) == 1 }
            ?: return component
        val ordered = mutableListOf<Cell>()
        var current: Cell? = start
        var prev: Cell? = null
        while (current != null && current !in ordered) {
            ordered += current
            val next = neighbors(grid, current)
                .filter { cand -> component.contains(cand) && cand != prev }
                .firstOrNull()
            prev = current
            current = next
        }
        if (ordered.size < component.size) {
            ordered += component.filterNot { it in ordered }
        }
        return ordered
    }

    private fun degreeOf(grid: List<List<Int>>, cell: Cell, component: List<Cell>): Int =
        neighbors(grid, cell).count { it in component }

    private fun neighbors(grid: List<List<Int>>, cell: Cell): List<Cell> {
        val result = mutableListOf<Cell>()
        val rows = grid.size
        if (cell.row > 0) result += Cell(cell.row - 1, cell.col)
        if (cell.row + 1 < rows) result += Cell(cell.row + 1, cell.col)
        if (cell.col > 0) result += Cell(cell.row, cell.col - 1)
        if (cell.col + 1 < grid[cell.row].size) result += Cell(cell.row, cell.col + 1)
        return result
    }
}
