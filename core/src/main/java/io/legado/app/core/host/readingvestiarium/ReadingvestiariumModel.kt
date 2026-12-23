package io.legado.app.core.host.readingvestiarium

/**
 * 藏书前室纯数据模型（为什么这样做：把挂架数与借还周转折算成取还顺畅度与是否积压的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藏书前室规格（不可变，外部只读）。
 *
 * @property hooks 挂架数，钳到 [1, 120]（判据①）。
 * @property turnoverPerDay 每日借还周转，钳到 [0, 40]（判据②）。
 */
data class VestiariumSpec(
    val hooks: Int,
    val turnoverPerDay: Int,
)

/**
 * 藏书前室状态快照（不可变，外部只读）。
 *
 * @property spec 当前前室规格；未设挂架时挂架恒 0、周转 0（判据⑥ Empty 口径）。
 * @property flow 取还顺畅度，按判据③折算并钳到 [0, 1]。
 * @property backlogged 每日周转 > 30 判为积压（判据④）。
 */
data class VestiariumState(
    val spec: VestiariumSpec,
    val flow: Float,
    val backlogged: Boolean,
)

/** 事件封闭集合：藏书前室发动作，挂架 / 周转规则收口在 [ReadingvestiariumHost]。 */
sealed interface ReadingvestiariumEvent {

    /** 设挂架数；越界钳到 [1, 120]，同挂架同周转幂等（判据①⑤）。 */
    data class SetHooks(val n: Int) : ReadingvestiariumEvent

    /** 设每日周转；越界钳到 [0, 40]，同周转同挂架幂等（判据②⑤）。 */
    data class SetTurnover(val k: Int) : ReadingvestiariumEvent

    /** 复位到未设挂架态；累计统计不清零。 */
    data object Reset : ReadingvestiariumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 积压 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingvestiariumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 挂架或周转越界被钳回。 */
    CLAMPED,

    /** 周转高于积压阈值，判积压。 */
    BACKLOGGED,

    /** 同挂架同周转，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包 Int 入口预留收口，当前公共事件不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / backlogged）/ Empty（未设挂架）/ Failed。 */
enum class ReadingvestiariumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
