package io.legado.app.core.host.dynastyslider

/**
 * 朝代滑条联动状态机模型。纯 JVM 纯数据，不持有任何 UI / 平台类型；本包独立声明
 * 自己的标记与三态枚举，不引用包 A / 包 C。
 */

/**
 * 朝代带。
 *
 * @property id 带唯一标识。
 * @property name 朝代名。
 * @property startYear 始年；null 表示缺年份。
 * @property endYear 终年；null 表示缺年份。
 */
data class DynastyBand(
    val id: String,
    val name: String,
    val startYear: Int?,
    val endYear: Int?,
)

/**
 * 滑条状态。
 *
 * @property offset 归一化位置，恒 ∈ [0,1]。
 * @property snappedIndex 吸附到的可选带下标；-1 表示未吸附。
 * @property dragging 是否正在拖拽。
 * @property velocity 最近一次松手速度（每秒归一化单位）。
 */
data class SliderState(
    val offset: Float,
    val snappedIndex: Int,
    val dragging: Boolean,
    val velocity: Float,
)

/** 事件封闭集合：视觉侧发动作，迁移规则收口在 [DynastySliderHost]。 */
sealed interface SliderEvent {
    /** 开始拖拽。 */
    data object DragStart : SliderEvent

    /** 拖拽位移增量（归一化单位）。 */
    data class Drag(val delta: Float) : SliderEvent

    /** 松手，携带惯性速度。 */
    data class DragEnd(val velocity: Float) : SliderEvent

    /** 直接吸附到指定下标。 */
    data class SnapTo(val index: Int) : SliderEvent

    /** 数据源给出朝代带清单。 */
    data class DataReady(val bands: List<DynastyBand>) : SliderEvent

    /** 数据源报缺 / 报错，携带原因。 */
    data class DataMissing(val reason: String) : SliderEvent
}

/**
 * 本包内收口标记。[PLAIN] 常规；[CLAMPED] offset 越界被钳；[INVALID] 下标越界不动作；
 * [SKIPPED] 落点缺年份带，跳过吸附；[DRAGGED] 常规拖拽位移。
 */
enum class SliderMark { PLAIN, CLAMPED, INVALID, SKIPPED, DRAGGED }

/** 宿主四态：Ready / Degraded（存在缺年份带）/ Empty（零带）/ Failed（携带 reason）。 */
enum class SliderStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
