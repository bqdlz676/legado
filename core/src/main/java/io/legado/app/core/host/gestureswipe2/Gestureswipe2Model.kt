package io.legado.app.core.host.gestureswipe2

/**
 * 翻页滑动判定模型（纯 JVM 纯数据，不持有 MotionEvent / View / 平台类型）。
 * 本包独立声明方向、状态快照、事件封闭集合与标记，不引用其他 host 包。
 *
 * 判定口径（阈值全部由宿主入参，全程整数运算）：
 * - 方向取首末两点主横轴 / 主纵轴；首末重合记 NONE；
 * - 位移 = max(|dx|, |dy|)，速度 = 位移 * 1000 / 时长（px/s，整数截断）；
 * - 有效翻页 = 位移达最小位移阈值且速度达最小速度阈值；
 * - 时长非正、阈值为负一律落 Failed，不抛异常、不用 null 兜底。
 */

/** 滑动方向四向加静止。 */
enum class Swipe2Direction {
    LEFT,
    RIGHT,
    UP,
    DOWN,
    NONE,
}

/**
 * 一次轨迹分析的不可变快照（外部只读）。
 *
 * @property direction 判定方向。
 * @property dx 末点 x 减首点 x（px，可负）。
 * @property dy 末点 y 减首点 y（px，可负）。
 * @property displacementPx 主轴位移（px，恒 ≥ 0）。
 * @property velocityPxPerSec 平均速度（px/s，整数，恒 ≥ 0）。
 * @property effective 是否构成有效翻页。
 * @property reason 拒收或降级原因；正常通过为空串。
 */
data class Swipe2State(
    val direction: Swipe2Direction,
    val dx: Int,
    val dy: Int,
    val displacementPx: Int,
    val velocityPxPerSec: Int,
    val effective: Boolean,
    val reason: String,
)

/** 事件处置标记：PLAIN 有效；SHORT_DISPLACEMENT 位移不足；SLOW_VELOCITY 速度不足；INVALID 非法入参。 */
enum class Swipe2Mark {
    PLAIN,
    SHORT_DISPLACEMENT,
    SLOW_VELOCITY,
    INVALID,
}

/** 宿主显式四态：Ready / Degraded / Empty / Failed。 */
enum class Swipe2Stage {
    Ready,
    Degraded,
    Empty,
    Failed,
}

/**
 * 状态机输入事件封闭集合。视觉层只把触摸轨迹翻译成这些事件；
 * 阈值与判定规则全部收口在 [Gestureswipe2Host]，外部不得就地改判。
 */
sealed interface Swipe2Event {

    /** 一条完整轨迹：起止坐标与起止时刻（ms）均由外部入参，宿主不取系统钟。 */
    data class Track(
        val startX: Int,
        val startY: Int,
        val startMs: Long,
        val endX: Int,
        val endY: Int,
        val endMs: Long,
    ) : Swipe2Event

    /** 复位：回到无样本初始态；累计统计不清零。 */
    data object Reset : Swipe2Event
}
