package io.legado.app.core.world

/**
 * 世界状态只读快照：季节 / 天气 / 时间 / 缩放层级 / 选中对象的一份不可变记录。
 *
 * 为什么只读不可变：总纲 §6.0 MAP-STATE-01「单一世界状态」——渲染、通行规则、知识卡片、
 * 事件回放全读同一份快照；任何消费方都不得回写快照字段，避免同一帧内多份派生状态互相漂移。
 *
 * 兼容口径：[weather] / [version] 为后补字段，构造侧均带默认值；既有按具名参数构造
 * 快照的调用不破坏。[version] 只由 [WorldStateService] 单向更新时递增，快照自身不改写。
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
    /** 当前天气；缺配置 / 畸形串由枚举解析侧回落晴。 */
    val weather: Weather = Weather.CLEAR,
    /** 快照版本号：每次单向更新递增，供装配层判断快照是否换代；缺省 0。 */
    val version: Int = 0,
) {
    companion object {
        /** 默认时刻：正午；首屏 / 缺配置占位用。 */
        const val DEFAULT_TIME_OF_DAY: Double = 12.0

        /** 默认缩放档位：最近视角档。 */
        const val DEFAULT_ZOOM_TIER: Int = 0

        /** 默认天气：晴；缺配置占位用。 */
        val DEFAULT_WEATHER: Weather = Weather.CLEAR

        /** 时刻合法下限（含本值）。 */
        const val MIN_TIME_OF_DAY: Double = 0.0

        /** 时刻合法上限（含本值）；24.0 与 0.0 同为日界。 */
        const val MAX_TIME_OF_DAY: Double = 24.0
    }
}
