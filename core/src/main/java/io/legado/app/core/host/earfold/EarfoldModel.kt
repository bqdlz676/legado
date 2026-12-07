package io.legado.app.core.host.earfold

/**
 * 书耳折口几何模型（为什么这样做：把耳宽、封宽、折入深、折后可见宽与加宽判定收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：书耳贴在封边外侧，沿封边折入封面内侧；折入深不越过封面内缘，折后残余耳宽露在封口之外。
 * 全整数运算，除法先判零，不取浮点。
 */

/**
 * 书耳几何结果快照（不可变，外部只读）。
 *
 * @property earW 书耳宽 px；@property coverW 封宽 px。
 * @property foldDepth 折入深 px（夹紧到封宽以内）；@property visibleW 折后可见宽 px（耳宽减折入深）。
 * @property needWiden 耳宽是否低于加宽阈值；@property clamped 耳宽是否曾超封宽被夹紧；
 * @property narrow 耳宽是否低于阈值的窄耳标记。
 */
data class EarfoldResult(
    val earW: Int,
    val coverW: Int,
    val foldDepth: Int,
    val visibleW: Int,
    val needWiden: Boolean,
    val clamped: Boolean,
    val narrow: Boolean,
)

/** 事件封闭集合：携入耳宽与封宽 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface EarfoldEvent {

    /** 携入耳宽 earW 与封宽 coverW；nowMs 为接线侧时间戳，仅打点不参与几何判定。 */
    data class SetEar(val earW: Int, val coverW: Int, val nowMs: Long) : EarfoldEvent

    /** 复位到无耳态；累计统计不清零。 */
    data object Reset : EarfoldEvent
}

/** 本包内收口标记：常规 / 超封宽夹紧 / 窄耳需加宽 / 空态拒入 / 非法输入 / 幂等 / 复位。 */
enum class EarfoldMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 耳宽超过封宽，折入深被夹紧到封宽。 */
    CLAMPED,

    /** 耳宽低于加宽阈值，需加宽。 */
    NARROW,

    /** 耳宽或封宽为 0，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同宽，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（超封宽夹紧或窄耳降级）/ Empty（宽为 0）/ Failed（非法输入）。 */
enum class EarfoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
