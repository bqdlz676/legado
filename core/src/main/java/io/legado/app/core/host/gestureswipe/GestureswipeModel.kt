package io.legado.app.core.host.gestureswipe

/**
 * 滑动方向与速度判定模型。纯 JVM 纯数据，不持有 MotionEvent / 平台类型；
 * 本包独立声明方向枚举、状态快照与事件封闭集合，不引用其他 host 包。
 *
 * 判定口径（阈值全部入参）：
 * - 方向由首末两点的主横轴 / 主纵轴决定，位移为零时记 [SwipeDirection.NONE]；
 * - 速度 = 首末欧氏距离 / 时长（px 每 ms），非负；
 * - 有效翻页 = 距离达最小位移阈值且速度达最小速度阈值。
 */

/** 滑动方向四向加静止。 */
enum class SwipeDirection {
    /** 向右（末点 x 大于首点 x，且横轴为主轴）。 */
    RIGHT,

    /** 向左（末点 x 小于首点 x，且横轴为主轴）。 */
    LEFT,

    /** 向下（末点 y 大于首点 y，且纵轴为主轴）。 */
    DOWN,

    /** 向上（末点 y 小于首点 y，且纵轴为主轴）。 */
    UP,

    /** 首末重合，无方向。 */
    NONE,
}

/**
 * 一次轨迹分析的不可变快照（外部只读）。
 *
 * @property direction 判定方向。
 * @property distancePx 首末欧氏距离（px，恒 ≥ 0）。
 * @property velocityPxPerMs 平均速度（px / ms，恒 ≥ 0）。
 * @property effective 是否构成有效翻页。
 * @property pointCount 纳入分析的轨迹点数。
 * @property durationMs 首末时刻差（ms；非法入参不落负值）。
 */
data class SwipeState(
    val direction: SwipeDirection,
    val distancePx: Float,
    val velocityPxPerMs: Float,
    val effective: Boolean,
    val pointCount: Int,
    val durationMs: Long,
)

/** 事件封闭集合：壳层把采样点换算成事件，迁移规则收口在 [GestureswipeHost]。 */
sealed interface SwipeEvent {
    /** 追加一个采样点；坐标 Int，时刻 nowMs 入参代替系统钟。 */
    data class AddPoint(val x: Int, val y: Int, val nowMs: Long) : SwipeEvent

    /** 重设判定阈值；负值阈值落非法态，不抛异常。 */
    data class Configure(val minDistancePx: Float, val minVelocityPxPerMs: Float) : SwipeEvent

    /** 用已累积的轨迹点完成一次分析。 */
    data object Analyze : SwipeEvent

    /** 复位到初始快照（累计统计不清零）。 */
    data object Reset : SwipeEvent
}

/** 本包内收口标记：最近一条事件的处置结果。 */
enum class SwipeMark {
    /** 常规接受并改态。 */
    PLAIN,

    /** 轨迹有效，构成翻页。 */
    SWIPE,

    /** 距离不足最小位移阈值。 */
    SHORT,

    /** 速度不足最小速度阈值。 */
    SLOW,

    /** 轨迹点不足两次，无法分析。 */
    REJECTED,

    /** 非法入参：负时刻 / 负阈值 / 时长非正。 */
    INVALID,
}

/**
 * 宿主显式状态。
 *
 * - [Ready] 完成过有效翻页；
 * - [Degraded] 出现过距离或速度不足的无效轨迹；
 * - [Empty] 尚无轨迹样本；
 * - [Failed] 状态不变量被破坏（非法入参）。
 */
enum class SwipeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
