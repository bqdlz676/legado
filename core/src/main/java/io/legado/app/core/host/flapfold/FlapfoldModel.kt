package io.legado.app.core.host.flapfold

/**
 * 护封勒口与折线 · 纯几何模型（为什么这样做：把展开总宽、两条折线 x 坐标与压线判定收口成不可变整数快照；
 * 适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：护封展开 = 左折口 + 封面 + 右折口，左右折口等宽；坐标原点取展开条带左端，x 向右，全整数不取浮点。
 */

/**
 * 折口几何结果快照（不可变，外部只读）。
 *
 * @property coverW 封面宽 px；@property flapW 折口宽 px（夹紧后生效值）。
 * @property totalW 展开总宽 px；@property leftFoldX 左折线 x 坐标；@property rightFoldX 右折线 x 坐标。
 * @property scoreNeeded 折角是否需要压线；@property oversize 折口是否曾宽过封面被夹紧。
 */
data class FoldResult(
    val coverW: Int,
    val flapW: Int,
    val totalW: Int,
    val leftFoldX: Int,
    val rightFoldX: Int,
    val scoreNeeded: Boolean,
    val oversize: Boolean,
)

/** 事件封闭集合：携入封面与折口宽 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FlapfoldEvent {

    /** 携入封面宽 coverW 与折口宽 flapW；nowMs 为接线侧时间戳，仅打点不参与几何判定。 */
    data class SetCover(val coverW: Int, val flapW: Int, val nowMs: Long) : FlapfoldEvent

    /** 复位到无封面态；累计统计不清零。 */
    data object Reset : FlapfoldEvent
}

/** 本包内收口标记：常规 / 折口超宽夹紧 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FlapfoldMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 折口宽过封面被夹紧到封面宽。 */
    CLAMPED,

    /** 封面宽为 0，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同宽高，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready / Degraded（折口超宽夹紧降级）/ Empty（封面宽为 0）/ Failed（非法输入）。 */
enum class FlapfoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
