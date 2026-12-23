package io.legado.app.ui.map.garden.module

/**
 * 网格吸附纯函数：给定锚点（整数格坐标）+ 尺寸 + 朝向，算出占用格集合与各连接口的世界格边。
 * 纯函数、无可变状态、不依赖 Android。
 */
object ModuleLayout {

    /** 旋转后的占位尺寸：东西向（宽）× 南北向（高）；EAST / WEST 时宽高互换。 */
    fun rotatedDims(spec: ModuleSpec, orientation: Orientation): Pair<Int, Int> {
        val w = spec.footprint.width
        val h = spec.footprint.height
        return if (orientation == Orientation.EAST || orientation == Orientation.WEST) {
            h to w
        } else {
            w to h
        }
    }

    /** 放置后占用的世界格集合。 */
    fun occupiedCells(placed: PlacedModule): Set<GridCell> {
        val spec = placed.spec
        val w = spec.footprint.width
        val h = spec.footprint.height
        val cells = LinkedHashSet<GridCell>()
        for (lx in 0 until w) {
            for (ly in 0 until h) {
                val (rx, ry) = rotateLocalCell(lx, ly, w, h, placed.orientation)
                cells.add(GridCell(placed.anchor.x + rx, placed.anchor.y + ry))
            }
        }
        return cells
    }

    /** 放置后的世界连接口清单（本地边旋转、本地格旋转后平移到世界坐标）。 */
    fun worldPorts(placed: PlacedModule): List<WorldPort> {
        val spec = placed.spec
        val w = spec.footprint.width
        val h = spec.footprint.height
        val result = mutableListOf<WorldPort>()
        for (port in spec.ports) {
            val localCells = cellsOnLocalEdge(port, w, h)
            for ((lx, ly) in localCells) {
                val (rx, ry) = rotateLocalCell(lx, ly, w, h, placed.orientation)
                val worldCell = GridCell(placed.anchor.x + rx, placed.anchor.y + ry)
                val worldEdge = port.edge.rotated(placed.orientation)
                result.add(WorldPort(worldCell, worldEdge, port.type))
            }
        }
        return result
    }

    /** 某格沿指定边的邻格（越界与否由调用方结合边界判断）。 */
    fun neighbor(cell: GridCell, edge: Edge): GridCell = when (edge) {
        Edge.NORTH -> cell.copy(y = cell.y - 1)
        Edge.EAST -> cell.copy(x = cell.x + 1)
        Edge.SOUTH -> cell.copy(y = cell.y + 1)
        Edge.WEST -> cell.copy(x = cell.x - 1)
    }

    /** 边的对边：N↔S，E↔W。 */
    fun opposite(edge: Edge): Edge = when (edge) {
        Edge.NORTH -> Edge.SOUTH
        Edge.SOUTH -> Edge.NORTH
        Edge.EAST -> Edge.WEST
        Edge.WEST -> Edge.EAST
    }

    /**
     * 本地格坐标旋转。本地坐标 x 向东、y 向南；按朝向把本地北方转到世界对应方向。
     * EAST 为顺时针 90°，SOUTH 为 180°，WEST 为逆时针 90°。
     */
    private fun rotateLocalCell(
        lx: Int,
        ly: Int,
        w: Int,
        h: Int,
        orientation: Orientation,
    ): Pair<Int, Int> = when (orientation) {
        Orientation.NORTH -> lx to ly
        Orientation.EAST -> ly to (w - 1 - lx)
        Orientation.SOUTH -> (w - 1 - lx) to (h - 1 - ly)
        Orientation.WEST -> (h - 1 - ly) to lx
    }

    /**
     * 本地边上的格：slot >= 0 取序号对应格；slot = -1 展开为整条边的全部格。
     * 南北边 slot 自西向东，东西边 slot 自北向南。
     */
    private fun cellsOnLocalEdge(port: PortSpec, w: Int, h: Int): List<Pair<Int, Int>> {
        return when (port.edge) {
            Edge.NORTH -> {
                if (port.slot >= 0) listOf(port.slot to 0)
                else (0 until w).map { it to 0 }
            }
            Edge.SOUTH -> {
                if (port.slot >= 0) listOf(port.slot to h - 1)
                else (0 until w).map { it to h - 1 }
            }
            Edge.WEST -> {
                if (port.slot >= 0) listOf(0 to port.slot)
                else (0 until h).map { 0 to it }
            }
            Edge.EAST -> {
                if (port.slot >= 0) listOf(w - 1 to port.slot)
                else (0 until h).map { w - 1 to it }
            }
        }
    }

    private fun Edge.rotated(orientation: Orientation): Edge = when (orientation) {
        Orientation.NORTH -> this
        Orientation.EAST -> when (this) {
            Edge.NORTH -> Edge.EAST
            Edge.EAST -> Edge.SOUTH
            Edge.SOUTH -> Edge.WEST
            Edge.WEST -> Edge.NORTH
        }
        Orientation.SOUTH -> when (this) {
            Edge.NORTH -> Edge.SOUTH
            Edge.EAST -> Edge.WEST
            Edge.SOUTH -> Edge.NORTH
            Edge.WEST -> Edge.EAST
        }
        Orientation.WEST -> when (this) {
            Edge.NORTH -> Edge.WEST
            Edge.EAST -> Edge.NORTH
            Edge.SOUTH -> Edge.EAST
            Edge.WEST -> Edge.SOUTH
        }
    }
}
