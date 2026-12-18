package io.legado.app.ui.map.build.kit

import io.legado.app.core.world.Season

/**
 * 建筑状态变体（MAP-BUILD-01）：完好 / 破损 / 苔痕 / 雪覆。
 *
 * 为什么与季节枚举分离：变体是建筑表皮状态，季节是世界状态；二者经规则表映射，
 * 不互相推导，避免表皮随季节名硬绑。
 */
enum class BuildingStateVariant(
    /** wire 键：规则与资产清单里变体字段的小写蛇形写法。 */
    val wire: String,
    /** 中文标签，供宿主侧直显。 */
    val label: String,
) {
    INTACT("intact", "完好"),
    DAMAGED("damaged", "破损"),
    MOSSY("mossy", "苔痕"),
    SNOW_COVERED("snow_covered", "雪覆");

    companion object {
        /** 按 wire 键解析；认不出回落 null，由调用方兜底完好态。 */
        fun fromWire(raw: String?): BuildingStateVariant? =
            entries.firstOrNull { it.wire == raw?.trim()?.lowercase() }
    }
}

/**
 * 变体规则表（纯函数确定性）：季节 → 默认变体；变体 → 适用组件类型。
 *
 * 规则是纯数据查表，不做随机、不读系统时钟；同一 season 加 kind 永远解析到同一结果。
 */
object VariantRules {

    /**
     * 季节 → 默认变体映射（逐格锁定）：
     * 春→完好（新季初葺）；夏→苔痕（湿热生苔）；秋→完好（规则表取晴爽口径，萧瑟破损
     * 场景可在剧本侧切 DAMAGED，见 [resolve] 注释）；冬→雪覆（冬雪压顶）。
     */
    private val seasonDefault: Map<Season, BuildingStateVariant> = mapOf(
        Season.SPRING to BuildingStateVariant.INTACT,
        Season.SUMMER to BuildingStateVariant.MOSSY,
        Season.AUTUMN to BuildingStateVariant.INTACT,
        Season.WINTER to BuildingStateVariant.SNOW_COVERED,
    )

    /**
     * 变体适用性表：某变体可施加到哪些组件类型。
     * 理由：屋顶 / 墙角 / 墙面承接雨雪苔痕四态齐全；走廊与入口连接件的雪覆影响通行
     * 观感，仅保留完好 / 破损 / 苔痕；表随场景剧本可扩，纯查表不抛穿透。
     */
    private val applicability: Map<ComponentKind, Set<BuildingStateVariant>> = mapOf(
        ComponentKind.ROOFT to BuildingStateVariant.entries.toSet(),
        ComponentKind.CORNER to BuildingStateVariant.entries.toSet(),
        ComponentKind.WALL to BuildingStateVariant.entries.toSet(),
        ComponentKind.CORRIDOR to setOf(
            BuildingStateVariant.INTACT,
            BuildingStateVariant.DAMAGED,
            BuildingStateVariant.MOSSY,
        ),
        ComponentKind.ENTRANCE_LINK to setOf(
            BuildingStateVariant.INTACT,
            BuildingStateVariant.DAMAGED,
            BuildingStateVariant.MOSSY,
        ),
    )

    /** 季节默认变体；表内缺省（理论不会）回落 [INTACT] 内置默认。 */
    fun defaultFor(season: Season): BuildingStateVariant =
        seasonDefault[season] ?: BuildingStateVariant.INTACT

    /** 变体是否适用于该组件类型；表内缺省视为不适用（保守口径）。 */
    fun appliesTo(kind: ComponentKind, variant: BuildingStateVariant): Boolean =
        applicability[kind]?.contains(variant) == true

    /**
     * 解析某季节某组件的落地变体：先取季节默认；默认不适用于该类型时，按固定枚举
     * 顺序回退到第一个适用变体；全无适用变体返回 null（调用方兜底完好态）。
     *
     * 秋口径说明：规则表把秋默认定完好；若剧本需要萧瑟感，可在装配侧把 AUTUMN 的
     * 默认改为 DAMAGED，本表只负责查表与回退，不内置随机取舍。
     */
    fun resolve(season: Season, kind: ComponentKind): BuildingStateVariant? {
        val def = defaultFor(season)
        if (appliesTo(kind, def)) return def
        return BuildingStateVariant.entries.firstOrNull { appliesTo(kind, it) }
    }
}
