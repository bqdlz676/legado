package io.legado.app.core.host.readingdiplois

/**
 * 双层架（diplois）取阅纯数据模型。
 * 为什么这样做：把架层数与架宽（毫米）收口成不可变快照，取阅可达度与局促判定由
 * Host 归一后回填；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与
 * core/host 其他子包互不 import。
 */

/**
 * 双层架规格（不可变，外部只读）。
 *
 * @property tiers 架层数，钳到 [1, 8]，越界计 clamped（判据①）。
 * @property railMm 架宽毫米数，钳到 [400, 2000]，越界计 clamped（判据②）。
 */
data class DiploisSpec(
    val tiers: Int,
    val railMm: Int,
)

/**
 * 双层架状态快照（不可变，外部只读）。
 *
 * @property spec 当前层数与架宽；未设层数时为 Empty（判据⑥）。
 * @property access 取阅可达度 = min(1, 架宽/2000×0.65 + (8−层数)/7×0.35)，钳到 [0,1]（判据③）。
 * @property cramped 是否局促；架宽严格小于 600mm 时为 true（判据④）。
 */
data class DiploisState(
    val spec: DiploisSpec,
    val access: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：设层数 / 设架宽 / 复位；钳制、局促与幂等规则收口在 [ReadingdiploisHost]。 */
sealed interface ReadingdiploisEvent {

    /** 设架层数；钳到 [1, 8]，越界计 clamped（判据①）。 */
    data class SetTiers(val n: Int) : ReadingdiploisEvent

    /** 设架宽毫米数；钳到 [400, 2000]，越界计 clamped（判据②）。 */
    data class SetRail(val mm: Int) : ReadingdiploisEvent

    /** 复位到未设层数态；累计统计不清零。 */
    data object Reset : ReadingdiploisEvent
}

/** 本包内收口标记：常规接受 / 层数或架宽钳制 / 局促触发 / 连续相同幂等 / 拒入 / 非法输入。 */
enum class ReadingdiploisMark {

    /** 常规接受并改了状态。 */
    PLAIN,

    /** 架层数或架宽越界被钳回区间。 */
    CLAMPED,

    /** 架宽严格小于 600mm，取阅局促。 */
    CRAMPED,

    /** 连续相同 (tiers, railMm)，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 输入非法，状态机进 Failed（本包入参为 Int，此标记不可达）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设层数）/ Failed。 */
enum class ReadingdiploisStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
