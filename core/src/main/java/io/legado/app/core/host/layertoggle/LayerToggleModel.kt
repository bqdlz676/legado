package io.legado.app.core.host.layertoggle

/**
 * 图层开关状态机模型（地图页图层栏）。
 *
 * 边界：本包只产出状态快照与事件封闭集合，纯 JVM 纯数据，不持有任何平台 / Compose /
 * UI 类型；视觉侧只消费 [LayerSnapshot] 并把点击翻译成 [LayerEvent]，迁移规则收口在
 * [LayerToggleHost]。三包互不 import，本包的 [Mark] / [LayerStage] 均在包内独立声明。
 */

/** 图层种类：地形 / 水系 / 行军路线 / 星空 / 物候节气线 / 势力面 / 标签 / 地名标注。 */
enum class LayerKind { TERRAIN, RIVER, ROUTE, STAR, PHENOLOGY, TERRITORY, TAG, LABEL }

/**
 * 单个图层快照。
 *
 * @property id 图层种类。
 * @property visible 是否可见。
 * @property opacityTier 不透明度档位，取值 0..3；0 等价于不可见。
 * @property zIndex 叠放次序，小者在下。
 */
data class LayerState(
    val id: LayerKind,
    val visible: Boolean,
    val opacityTier: Int,
    val zIndex: Int,
)

/** 整页图层快照：图层有序列表 + 当前聚焦图层（全部不可见时为 null）。 */
data class LayerSnapshot(
    val layers: List<LayerState>,
    val focus: LayerKind?,
)

/**
 * 事件封闭集合：视觉侧只发动作，Host 只认这一集合，不允许外部就地改状态。
 */
sealed interface LayerEvent {
    /** 切换某图层可见性。 */
    data class Toggle(val id: LayerKind) : LayerEvent

    /** 设置某图层不透明度档位。 */
    data class SetOpacity(val id: LayerKind, val tier: Int) : LayerEvent

    /** 聚焦某图层（不改可见性）。 */
    data class Focus(val id: LayerKind) : LayerEvent

    /** 回到默认可见集合。 */
    data object Reset : LayerEvent

    /** 数据源给出图层清单（部分缺失时进入 Degraded）。 */
    data class DataReady(val layers: List<LayerState>) : LayerEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : LayerEvent
}

/**
 * 本包内收口标记：描述最近一次事件被 Host 如何处置。
 * [PLAIN] 常规通过；[REJECTED] 超可见上限被拒；[IMPLICIT_OFF] 互斥对先开者被隐式关闭；
 * [CLAMPED] 档位越界被钳制；[INVALID] 落点非法、状态不变。
 */
enum class Mark { PLAIN, REJECTED, IMPLICIT_OFF, CLAMPED, INVALID }

/**
 * 宿主四态：必须显式落态，禁止用 null 或空列表代替状态。
 * [Ready] 数据齐全；[Degraded] 部分图层无数据，已有图层仍可切；
 * [Empty] 报缺且零图层；[Failed] 数据源报错，携带 reason。
 */
enum class LayerStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
