package io.legado.app.core.host.gesturepinch

/**
 * 双指缩放倍率判定模型。纯 JVM 纯数据，不持有 MotionEvent / 平台类型；
 * 本包独立声明状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 判定口径（上下限全部入参）：
 * - 原始倍率 = 当前距离 / 前次距离；
 * - 输出倍率把原始倍率夹紧到 [minScale, maxScale]；
 * - 当前距离为零记重叠（零距离），倍率落到下限；
 * - 前次距离为零且当前距离非零时倍率无定义，落非法态。
 */

/**
 * 一次双指测量的不可变快照（外部只读）。
 *
 * @property scale 夹紧后的输出倍率。
 * @property rawScale 夹紧前的原始倍率。
 * @property overlap 当前两指是否重叠（距离为零）。
 * @property clamped 原始倍率是否越出上下限并被夹紧。
 * @property minScale 允许的倍率下限。
 * @property maxScale 允许的倍率上限。
 */
data class PinchState(
    val scale: Float,
    val rawScale: Float,
    val overlap: Boolean,
    val clamped: Boolean,
    val minScale: Float,
    val maxScale: Float,
)

/** 事件封闭集合：壳层把两指距离换算成事件，迁移规则收口在 [GesturepinchHost]。 */
sealed interface PinchEvent {
    /** 一次前后距离采样；距离 Float 入参，不读平台类型。 */
    data class Measure(val prevDistance: Float, val currentDistance: Float) : PinchEvent

    /** 重设倍率上下限；下限非正或下限大于上限落非法态，不抛异常。 */
    data class Configure(val minScale: Float, val maxScale: Float) : PinchEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : PinchEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class PinchMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 倍率大于 1，放大。 */
    ZOOM_IN,

    /** 倍率小于 1，缩小。 */
    ZOOM_OUT,

    /** 倍率等于 1，距离不变。 */
    STEADY,

    /** 原始倍率越限被夹紧。 */
    CLAMPED,

    /** 非法入参：负距离 / 零除 / 非法上下限。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 完成过常规测量；
 * - [Degraded] 出现过倍率夹紧；
 * - [Empty] 尚无测量样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class PinchStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
