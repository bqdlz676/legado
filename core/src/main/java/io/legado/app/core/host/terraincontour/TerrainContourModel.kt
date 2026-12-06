package io.legado.app.core.host.terraincontour

/**
 * 地形等高线层级模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明自己的
 * 事件、标记与状态枚举，不引用包 A（sandboxturn）/ 包 B（relativitylab）。
 *
 * 主线：等高线按海拔排序去重，密度联动标签频率，Host 负责归一化与可见性切换。
 */

/**
 * 等高线层级。
 *
 * @property elevation 海拔高度；同层按此升序排列，浮点比较带 [EPS] 容差。
 * @property visible 该层是否可见。
 * @property labelEvery 每隔几条等高线打一个标签；取值 ∈ {1,2,3,5}，由密度联动。
 */
data class ContourLevel(
    val elevation: Float,
    val visible: Boolean,
    val labelEvery: Int,
)

/**
 * 等高线状态快照（不可变）。
 *
 * @property levels 已排序去重后的层级表。
 * @property density 线条密度，恒 ∈ [0,1]。
 */
data class ContourState(
    val levels: List<ContourLevel>,
    val density: Float,
)

/** 事件封闭集合：动作只经此进入 Host。 */
sealed interface ContourEvent {
    /** 装载层级表；空表进入 Empty 态。 */
    data class SetLevels(val levels: List<ContourLevel>) : ContourEvent

    /** 设置密度：越界钳制到 [0,1]，并联动重算各层标签频率。 */
    data class SetDensity(val density: Float) : ContourEvent

    /** 按海拔精确匹配切换可见性；无匹配计 invalid。 */
    data class ToggleLevel(val elevation: Float) : ContourEvent

    /** 重置为空基线。 */
    data object Reset : ContourEvent
}

/** 事件处置标记。 */
enum class ContourMark {
    /** 常规落账。 */
    PLAIN,

    /** 密度越界被钳制到 [0,1]。 */
    CLAMPED,

    /** 重复海拔被去重。 */
    DEDUPED,

    /** 海拔无匹配，切换未生效。 */
    INVALID,
}

/** 宿主显式状态：Ready / Degraded（发生过钳制或无效匹配）/ Empty（零层级）/ Failed（不可解释的坏状态）。 */
enum class ContourStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
