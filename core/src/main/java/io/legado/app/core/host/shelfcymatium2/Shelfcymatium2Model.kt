package io.legado.app.core.host.shelfcymatium2

/**
 * 反曲线纯数据模型（为什么这样做：把弧弯深与卷挑档折算成浪形扫过度与已卷次数的不可变快照；
 * 适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 反曲线规格（不可变，外部只读）。
 *
 * @property curveDepth 弧弯深归一值，钳到 [0, 1]（判据①）。
 * @property rollCount 卷挑档，钳到 [1, 6]（判据②）。
 */
data class CymatiumSpec(
    val curveDepth: Float,
    val rollCount: Int,
)

/**
 * 反曲线状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；构造入参越界在 Host 入口钳回区间。
 * @property sweep 浪形扫过度 = min(1, 弧弯深×0.8 + 已卷次×0.04)，钳到 [0, 1]（判据③）。
 * @property rolls 当前已卷次数；Roll 一次 +1，扫过度 > 0.8 即入 Swept（判据④）。
 */
data class CymatiumState(
    val spec: CymatiumSpec,
    val sweep: Float,
    val rolls: Int,
)

/** 事件封闭集合：反曲线发动作，弧弯深 / 卷挑档 / 卷挑规则收口在 [Shelfcymatium2Host]。 */
sealed interface CymatiumEvent {

    /** 设弧弯深；越界钳到 [0, 1]，连续同参幂等（判据①⑤）。 */
    data class SetCurve(val c: Float) : CymatiumEvent

    /** 设卷挑档；越界钳到 [1, 6]，连续同参幂等（判据②⑤）。 */
    data class SetRolls(val n: Int) : CymatiumEvent

    /** 卷挑一次：rolls += 1，sweep > 0.8 即入 Swept（判据④）。 */
    data object Roll : CymatiumEvent

    /** 复位到构造初始规格；累计统计不清零。 */
    data object Reset : CymatiumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 扫过达成 / 同参幂等 / 空态拒入 / 非有限输入进 INVALID。 */
enum class CymatiumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 弧弯深或卷挑档越界被钳回区间。 */
    CLAMPED,

    /** 卷挑后 sweep > 0.8，判为扫过达成。 */
    SWEPT,

    /** 连续同参，状态未改。 */
    IDEMPOTENT,

    /** 空态 / 非法下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 INVALID。 */
    INVALID,
}

/** 宿主四态：Plain（初始未调）/ Curved（已调参未达扫过）/ Swept（扫过达成）/ Reset（已复位）。 */
enum class CymatiumStage {
    Plain,
    Curved,
    Swept,
    Reset,
}
