package io.legado.app.ui.map.build.kit

/**
 * 模块化建筑单元占格（MAP-BUILD-01）：组件在地块网格上占用的行列数。
 *
 * 为什么单独枚举：占格是布局规则而非渲染细节，planner 与宿主两侧都要按同一套尺寸
 * 记账；取值只此三档，wire 串与场景包资产清单逐字对齐，未知串不穿透。
 */
enum class Footprint(
    /** 横向占格数。 */
    val cols: Int,
    /** 纵向占格数。 */
    val rows: Int,
    /** wire 键：资产清单里 footprint 字段的小写写法。 */
    val wire: String,
) {
    ONE_BY_ONE(1, 1, "1x1"),
    ONE_BY_TWO(1, 2, "1x2"),
    TWO_BY_TWO(2, 2, "2x2");

    /** 占格总数（cols 乘 rows），供密度规则粗算占地。 */
    val area: Int get() = cols * rows

    companion object {
        /** 按 wire 键解析；认不出回落 [ONE_BY_ONE] 内置最小档，畸形输入不崩。 */
        fun fromWire(raw: String?): Footprint =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() } ?: ONE_BY_ONE
    }
}

/**
 * 建筑组件类型（MAP-BUILD-01）：屋顶 / 墙角 / 墙面 / 走廊 / 入口连接件。
 */
enum class ComponentKind(
    /** wire 键：规则与资产清单里 kind 字段的小写蛇形写法。 */
    val wire: String,
    /** 中文标签，供宿主侧卡片直显。 */
    val label: String,
) {
    ROOFT("roof", "屋顶"),
    CORNER("corner", "墙角"),
    WALL("wall", "墙面"),
    CORRIDOR("corridor", "走廊"),
    ENTRANCE_LINK("entrance_link", "入口连接件");

    companion object {
        /** 按 wire 键解析；认不出回落 null，由调用方记 Unknown 而非抛穿透。 */
        fun fromWire(raw: String?): ComponentKind? =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() }
    }
}

/**
 * 单个建筑组件登记项（纯 JVM 不可变记录）。
 *
 * 为什么字段全 val：注册表是只读目录，planner 只读取用，不得回写；允许变体表随
 * 组件本身走，宿主侧据此过滤可渲染状态，不在组件外再挂一份易漂移的映射。
 */
data class BuildingComponent(
    /** 稳定小写蛇形 id，注册表内唯一，查询键。 */
    val id: String,
    /** 组件类型。 */
    val kind: ComponentKind,
    /** 占格尺寸。 */
    val footprint: Footprint,
    /** 该组件可进入的状态变体集合；空集表示仅默认完好态。 */
    val allowedVariants: Set<BuildingStateVariant>,
)

/**
 * 内置建筑组件注册表（MAP-BUILD-01 组件库）。
 *
 * 为什么清单写死有序：生成确定性要求同一代码版本下目录顺序恒定；按 id 查询，未知 id
 * 安全返回 null，绝不抛异常。清单只登记组件目录，模型资源挂载留给宿主 / 场景包装配。
 */
object BuildingKit {

    /** 内置组件稳定有序清单；新增条目只能追加，不得插入既有位置（保存档可复算）。 */
    val components: List<BuildingComponent> = listOf(
        BuildingComponent(
            id = "roof_1x1",
            kind = ComponentKind.ROOFT,
            footprint = Footprint.ONE_BY_ONE,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "corner_1x1",
            kind = ComponentKind.CORNER,
            footprint = Footprint.ONE_BY_ONE,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "wall_1x2",
            kind = ComponentKind.WALL,
            footprint = Footprint.ONE_BY_TWO,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "corridor_2x2",
            kind = ComponentKind.CORRIDOR,
            footprint = Footprint.TWO_BY_TWO,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "entrance_link_1x1",
            kind = ComponentKind.ENTRANCE_LINK,
            footprint = Footprint.ONE_BY_ONE,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "wall_2x2",
            kind = ComponentKind.WALL,
            footprint = Footprint.TWO_BY_TWO,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
        BuildingComponent(
            id = "roof_2x2",
            kind = ComponentKind.ROOFT,
            footprint = Footprint.TWO_BY_TWO,
            allowedVariants = BuildingStateVariant.entries.toSet(),
        ),
    )

    /** 按 id 精确查询；空白或未知 id 返回 null，调用方走兜底分支不崩。 */
    fun findById(id: String?): BuildingComponent? {
        if (id.isNullOrBlank()) return null
        return components.firstOrNull { it.id == id.trim() }
    }

    /** 按类型过滤清单，顺序与 [components] 一致。 */
    fun byKind(kind: ComponentKind): List<BuildingComponent> =
        components.filter { it.kind == kind }
}
