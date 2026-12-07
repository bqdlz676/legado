package io.legado.app.core.host.gesturetap

/**
 * 点击与长按判定模型。纯 JVM 纯数据，不持有 MotionEvent / 平台类型；
 * 本包独立声明判定结果、状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 判定口径（阈值全部入参，不读系统钟）：
 * - 位移超过抖动容差 [slopPx]：抖动忽略，时长再长也不算长按；
 * - 位移在容差内且时长 ≥ [longPressMs]：长按；
 * - 位移在容差内且时长不足：点击。
 */

/** 判定结论三态加抖动忽略：点击 / 长按 / 抖动丢弃。 */
enum class TapDecision {
    /** 短按：位移在容差内，时长不足长按阈值。 */
    TAP,

    /** 长按：位移在容差内，时长达到长按阈值。 */
    LONG_PRESS,

    /** 抖动忽略：位移超出抖动容差，本次按压不构成点击或长按。 */
    JITTER_IGNORED,
}

/**
 * 一次按压判定的不可变快照（外部只读）。
 *
 * @property decision 最近一次判定结论；尚未抬起时由 [pending] 标记。
 * @property durationMs 按下到抬起的时长（恒 ≥ 0；非法入参不落负值）。
 * @property displacementPx 按下点到抬起点的欧氏距离（px）。
 * @property downX 按下点横坐标。
 * @property downY 按下点纵坐标。
 * @property upX 抬起点横坐标。
 * @property upY 抬起点纵坐标。
 * @property pending 是否已按下、尚未抬起。
 */
data class TapState(
    val decision: TapDecision,
    val durationMs: Long,
    val displacementPx: Float,
    val downX: Int,
    val downY: Int,
    val upX: Int,
    val upY: Int,
    val pending: Boolean,
)

/** 事件封闭集合：壳层把坐标与时刻换算成事件，迁移规则收口在 [GesturetapHost]。 */
sealed interface TapEvent {
    /** 按下；坐标与时刻由壳层换算，nowMs 入参代替系统钟。 */
    data class Down(val x: Int, val y: Int, val nowMs: Long) : TapEvent

    /** 抬起；与最近一次 [Down] 配对完成判定。 */
    data class Up(val x: Int, val y: Int, val nowMs: Long) : TapEvent

    /** 重设判定阈值；负值阈值落非法态，不抛异常。 */
    data class Configure(val longPressMs: Long, val slopPx: Float) : TapEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : TapEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class TapMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 判定为点击。 */
    TAP,

    /** 判定为长按。 */
    LONG_PRESS,

    /** 位移越容差，按抖动丢弃。 */
    JITTER,

    /** 乱序：抬起没有配对按下。 */
    REJECTED,

    /** 非法入参：负时长 / 负阈值。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 已完成有效判定；
 * - [Degraded] 出现过抖动丢弃；
 * - [Empty] 尚无按压样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class TapStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
