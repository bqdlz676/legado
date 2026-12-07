package io.legado.app.core.host.readinggazophylacium

/**
 * 藏宝室纯数据模型（为什么这样做：把柜匣数与锁检频率折算成取阅安全度与是否失守的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 藏宝室规格（不可变，外部只读）。
 *
 * @property chests 柜匣数，钳到 [1, 96]（判据①）。
 * @property lockChecks 锁检次数，钳到 [0, 16]（判据②）。
 */
data class GazophylaciumSpec(
    val chests: Int,
    val lockChecks: Int,
)

/**
 * 藏宝室状态快照（不可变，外部只读）。
 *
 * @property spec 当前藏宝室规格；未设柜匣时柜匣数恒 0、锁检 0（判据⑥ Empty 口径）。
 * @property safety 取阅安全度，按判据③折算并钳到 [0, 1]。
 * @property breached 锁检次数 < 3 判为失守（判据④）。
 */
data class GazophylaciumState(
    val spec: GazophylaciumSpec,
    val safety: Float,
    val breached: Boolean,
)

/** 事件封闭集合：藏宝室发动作，柜匣数 / 锁检次数规则收口在 [ReadinggazophylaciumHost]。 */
sealed interface ReadinggazophylaciumEvent {

    /** 设柜匣数；越界钳到 [1, 96]，连续同柜匣同锁检幂等（判据①⑤）。 */
    data class SetChests(val n: Int) : ReadinggazophylaciumEvent

    /** 设锁检次数；越界钳到 [0, 16]，连续同锁检同柜匣幂等（判据②⑤）。 */
    data class SetChecks(val k: Int) : ReadinggazophylaciumEvent

    /** 复位到未设柜匣态；累计统计不清零。 */
    data object Reset : ReadinggazophylaciumEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失守 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinggazophylaciumMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 柜匣数或锁检次数越界被钳回。 */
    CLAMPED,

    /** 锁检次数低于失守阈值，判失守。 */
    BREACHED,

    /** 连续同柜匣同锁检，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed（本包参数均为 Int，保留以对齐四态契约）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / breached）/ Empty（未设柜匣）/ Failed。 */
enum class ReadinggazophylaciumStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
