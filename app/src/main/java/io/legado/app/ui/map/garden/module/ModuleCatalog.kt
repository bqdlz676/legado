package io.legado.app.ui.map.garden.module

/**
 * 最小件样板目录：每个类别至少 1 件，1x1 / 1x2 / 2x2 三种尺寸各至少出现一次。
 * 样板只声明占位、类别、状态变体与连接口；具体造型 / 贴图由后续生成层按 id 取资源。
 */
object ModuleCatalog {

    /** 屋顶（1x1，封闭件，无连接口）。 */
    val roof1x1 = ModuleSpec(
        id = "garden.roof.1x1",
        name = "屋顶",
        category = ComponentCategory.ROOFTOP,
        footprint = Footprint.SIZE_1X1,
        state = StateVariant.INTACT,
    )

    /** 墙角（1x1，北、西两侧出墙口，与相邻墙体拼角）。 */
    val corner1x1 = ModuleSpec(
        id = "garden.corner.1x1",
        name = "墙角",
        category = ComponentCategory.CORNER,
        footprint = Footprint.SIZE_1X1,
        state = StateVariant.INTACT,
        ports = listOf(
            PortSpec(Edge.NORTH, 0, PortType.WALL_PORT),
            PortSpec(Edge.WEST, 0, PortType.WALL_PORT),
        ),
    )

    /** 墙面（1x2，东西两侧墙口整条边汇总；苔痕变体）。 */
    val wall1x2 = ModuleSpec(
        id = "garden.wall.1x2",
        name = "墙面",
        category = ComponentCategory.WALL,
        footprint = Footprint.SIZE_1X2,
        state = StateVariant.MOSS,
        ports = listOf(
            PortSpec(Edge.EAST, -1, PortType.WALL_PORT),
            PortSpec(Edge.WEST, -1, PortType.WALL_PORT),
        ),
    )

    /** 走廊（1x2，东西两侧廊口整条边汇总，供两件走廊贯通）。 */
    val corridor1x2 = ModuleSpec(
        id = "garden.corridor.1x2",
        name = "走廊",
        category = ComponentCategory.CORRIDOR,
        footprint = Footprint.SIZE_1X2,
        state = StateVariant.INTACT,
        ports = listOf(
            PortSpec(Edge.EAST, -1, PortType.CORRIDOR_PORT),
            PortSpec(Edge.WEST, -1, PortType.CORRIDOR_PORT),
        ),
    )

    /** 入口连接件（2x2，南侧整条边为入口口；雪覆变体）。 */
    val entrance2x2 = ModuleSpec(
        id = "garden.entrance.2x2",
        name = "入口",
        category = ComponentCategory.ENTRANCE,
        footprint = Footprint.SIZE_2X2,
        state = StateVariant.SNOW,
        ports = listOf(
            PortSpec(Edge.SOUTH, -1, PortType.ENTRANCE_PORT),
        ),
    )

    /** 全部最小件样板。 */
    val samples: List<ModuleSpec> = listOf(
        roof1x1,
        corner1x1,
        wall1x2,
        corridor1x2,
        entrance2x2,
    )
}
