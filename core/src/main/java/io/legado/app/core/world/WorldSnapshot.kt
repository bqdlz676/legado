package io.legado.app.core.world

/**
 * 世界状态只读快照：季节 / 时间 / 缩放层级 / 选中对象的一份不可变记录。
 *
 * 为什么只读不可变：总纲 §八「单一世界状态」——渲染、通行规则、知识卡片、事件回放全读
 * 同一份快照；任何消费方都不得回写快照字段，避免同一帧内多份派生状态互相漂移。
 * 当前先承载季节预设；时间 / 缩放层级 / 选中对象为预留槽位，后续装配层填值。
 *
 * 不可变口径：字段全 `val`；时刻与档位在 [WorldStateService] 构造侧收束到合法区间，
 * 快照自身不持有可变状态、不读时钟、不依赖遍历序。
 */
data class WorldSnapshot(
    /** 当前季节；未知 / 缺配置由枚举解析侧回落春季。 */
    val season: Season,
    /** 该季节对应的只读预设（雾曲线 / 物象 / 材质键）。 */
    val preset: SeasonPreset,
    /** 当日时刻（0–24 小时）；越界在构造侧夹取到最近合法值。 */
    val timeOfDay: Double,
    /** 缩放 LOD 档位（0 = 最近视角档，递增逐级拉远）；负值在构造侧收束到 0。 */
    val zoomTier: Int,
    /** 当前选中对象引用（地点 / 人物 / 星宿等键）；未选中为 null。 */
    val selectedObjectId: String?,
) {
    companion object {
        /** 默认时刻：正午；首屏 / 缺配置占位用。 */
        const val DEFAULT_TIME_OF_DAY: Double = 12.0

        /** 默认缩放档位：最近视角档。 */
        const val DEFAULT_ZOOM_TIER: Int = 0

        /** 时刻合法下限（含本值）。 */
        const val MIN_TIME_OF_DAY: Double = 0.0

        /** 时刻合法上限（含本值）；24.0 与 0.0 同为日界。 */
        const val MAX_TIME_OF_DAY: Double = 24.0
    }
}
