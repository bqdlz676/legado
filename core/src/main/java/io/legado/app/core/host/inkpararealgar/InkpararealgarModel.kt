package io.legado.app.core.host.inkpararealgar

/**
 * 雌黄（pararealgar）纯数据模型（为什么这样做：把矿粉比例与日照时数折算成明黄显色
 * 与是否转橙的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他
 * host 子包互不 import）。
 */

/**
 * 雌黄颜料规格（不可变，外部只读）。
 *
 * @property powderRatio 矿粉比例，钳到 [0, 1]（判据①）。
 * @property sunlightHours 日照时数（小时），钳到 [0, 24]（判据②）。
 */
data class PararealgarSpec(
    val powderRatio: Float,
    val sunlightHours: Int,
)

/**
 * 雌黄显色状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设矿粉时矿粉恒取下限、日照恒取下限（判据⑥ Empty 口径）。
 * @property yellow 明黄显色归一值，按判据③折算并钳到 [0, 1]。
 * @property orangeShift 日照时数 > 16 时判为转橙（判据④）。
 */
data class PararealgarState(
    val spec: PararealgarSpec,
    val yellow: Float,
    val orangeShift: Boolean,
)

/** 事件封闭集合：雌黄显色发动作，矿粉 / 日照规则收口在 [InkpararealgarHost]。 */
sealed interface InkpararealgarEvent {

    /** 设矿粉比例；越界钳到 [0, 1]，连续同粉同日幂等（判据①⑤）。 */
    data class SetPowder(val v: Float) : InkpararealgarEvent

    /** 设日照时数（小时）；越界钳到 [0, 24]，连续同日同粉幂等（判据②⑤）。 */
    data class SetSun(val n: Int) : InkpararealgarEvent

    /** 复位到未设矿粉态；累计统计不清零。 */
    data object Reset : InkpararealgarEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 转橙 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkpararealgarMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 矿粉比例或日照时数越界被钳回区间。 */
    CLAMPED,

    /** 日照时数 > 16，判为转橙。 */
    ORANGESHIFT,

    /** 连续同粉同日，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / orangeShift）/ Empty（未设矿粉）/ Failed。 */
enum class InkpararealgarStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
