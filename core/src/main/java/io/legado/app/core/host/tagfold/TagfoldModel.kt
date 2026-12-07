package io.legado.app.core.host.tagfold

/**
 * 纸条折角 · 纯整数模型（为什么这样做：把条宽与书架高折算成折角宽度、折几折与折后可见高，
 * 收口成不可变快照；适用条件：纯 JVM 调度层，不持有画布与平台类型，本包与其他 host 子包互不 import）。
 *
 * 口径：折角宽 = 条宽 整除 折角系数；条宽不超高架不折，超高架一倍内折一折，
 * 超出两倍折两折；折后可见高按折数整除条宽，除数均为常量先判零。
 */

/**
 * 折角结果快照（不可变，外部只读）。
 *
 * @property stripWidth 条宽（像素）；@property shelfHeight 书架高（像素）。
 * @property cornerW 折角宽度；@property folds 折数（0 / 1 / 2）。
 * @property doubleFold 是否折两折；@property visibleH 折后可见高。
 */
data class FoldResult(
    val stripWidth: Int,
    val shelfHeight: Int,
    val cornerW: Int,
    val folds: Int,
    val doubleFold: Boolean,
    val visibleH: Int,
)

/** 事件封闭集合：携入条宽与书架高 / 复位；nowMs 由接线侧入参，Host 不取系统钟。 */
sealed interface FoldEvent {

    /** 携入条宽 stripWidth 与书架高 shelfHeight；nowMs 为接线侧时间戳，仅打点不参与判定。 */
    data class SetFold(val stripWidth: Int, val shelfHeight: Int, val nowMs: Long) : FoldEvent

    /** 复位到无折角态；累计统计不清零。 */
    data object Reset : FoldEvent
}

/** 本包内收口标记：不折 / 一折 / 两折 / 空态拒入 / 幂等 / 非法输入 / 复位。 */
enum class FoldMark {

    /** 条宽不超高架，不折。 */
    PLAIN,

    /** 折一折即可适配书架高。 */
    ONCE,

    /** 超出两倍书架高，折两折。 */
    DOUBLE,

    /** 尚无折角规格，动作落空态。 */
    EMPTY,

    /** Failed 或空态下被挡回的动作。 */
    REJECTED,

    /** 连续相同规格，状态未改。 */
    IDEMPOTENT,

    /** 非法整数输入进 Failed。 */
    INVALID,

    /** 复位事件。 */
    RESET,
}

/** 宿主四态：Ready（不折）/ Degraded（已折）/ Empty（尚无规格或条宽为零）/ Failed（非法输入）。 */
enum class FoldStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
