package io.legado.app.ui.map.garden.module

/**
 * 大观园 / 长安模块化建筑组件库——最小骨架与连接件协议（纯 JVM，零 Android / Compose 依赖）。
 *
 * 本包只落「数据模型 + 吸附 / 校验纯函数 + 最小件样板」，不做整园生成、不做 UI、不持渲染资源。
 * 特征与生成规则与模型分离：模型层只描述「是什么、占哪格、哪里有口」，具体造型 / 材质 / 粒子
 * 由后续生成层与渲染层按 [ModuleSpec] 的 id / state 取资源。
 */

/** 整数格坐标：x 向东增大，y 向南增大；吸附以格为单位，不允许半格。 */
data class GridCell(val x: Int, val y: Int)

/**
 * 朝向：piece 的本地北方在世界中所朝方向。
 * NORTH 为原始朝向；EAST / SOUTH / WEST 为顺时针 90° / 180° / 270° 旋转。
 */
enum class Orientation { NORTH, EAST, SOUTH, WEST }

/** 占位四边。 */
enum class Edge { NORTH, EAST, SOUTH, WEST }

/**
 * 连接口类型。
 * WALL_PORT 墙口：墙面 / 墙角之间的墙体拼接；
 * CORRIDOR_PORT 廊口：走廊贯通，两侧廊口才能走通；
 * ENTRANCE_PORT 入口口：对外出入口，只开向园外，不与室内件连通。
 */
enum class PortType { WALL_PORT, CORRIDOR_PORT, ENTRANCE_PORT }

/** 占位尺寸（footprint）：宽为东西向格数，高为南北向格数。 */
enum class Footprint(val width: Int, val height: Int) {
    SIZE_1X1(1, 1),
    SIZE_1X2(1, 2),
    SIZE_2X2(2, 2),
}

/** 组件类别：屋顶、墙角、墙面、走廊、入口连接件。 */
enum class ComponentCategory { ROOFTOP, CORNER, WALL, CORRIDOR, ENTRANCE }

/**
 * 建筑状态变体。
 * materialKey 为占位材质键字符串，渲染层据此取完好 / 破损 / 苔痕 / 雪覆的外观资源；
 * 模型层不持有纹理。四个变体一一对应规格要求的「完好、破损、苔痕、雪覆」。
 */
enum class StateVariant(val label: String, val materialKey: String) {
    INTACT("完好", "mat_intact"),
    DAMAGED("破损", "mat_damaged"),
    MOSS("苔痕", "mat_moss"),
    SNOW("雪覆", "mat_snow"),
}

/**
 * 连接口声明（相对占位的本地边，未旋转）。
 *
 * slot 为该边上沿边的格子序号（0 起）：南北边自西向东、东西边自北向南；
 * slot = -1 表示整条边汇总（不展开到单格），落格时由布局层展开为边上每格一个口。
 * 这样 1x2 / 2x2 的长边既支持按格精确对位，也支持整条边汇总声明。
 */
data class PortSpec(
    val edge: Edge,
    val slot: Int,
    val type: PortType,
)

/**
 * 不可变模块样板：一件可放置的建筑组件。
 *
 * @param id 组件稳定标识，供生成规则 / 资源表回查
 * @param name 展示名（中文）
 * @param category 组件类别
 * @param footprint 占位尺寸
 * @param state 状态变体
 * @param ports 本地连接口声明；屋顶等封闭件可为空
 */
data class ModuleSpec(
    val id: String,
    val name: String,
    val category: ComponentCategory,
    val footprint: Footprint,
    val state: StateVariant,
    val ports: List<PortSpec> = emptyList(),
)

/** 放置结果：一件已落在网格上的模块（锚点 + 朝向 + 不可变样板）。 */
data class PlacedModule(
    val spec: ModuleSpec,
    val anchor: GridCell,
    val orientation: Orientation,
) {

    /** 世界格集合（吸附后占用的全部格）。 */
    val occupied: Set<GridCell>
        get() = ModuleLayout.occupiedCells(this)

    /** 世界连接口清单（已旋转、已平移到世界格边）。 */
    val ports: List<WorldPort>
        get() = ModuleLayout.worldPorts(this)
}

/** 世界连接口：落在某格的某条世界边上，带口类型。 */
data class WorldPort(
    val cell: GridCell,
    val edge: Edge,
    val type: PortType,
)

/** 网格边界（闭区间）；null 表示不设边界（仅用于内部校验，入口件必须有边界）。 */
data class GridBounds(
    val minX: Int,
    val minY: Int,
    val maxX: Int,
    val maxY: Int,
) {

    fun contains(cell: GridCell): Boolean =
        cell.x in minX..maxX && cell.y in minY..maxY
}
