package io.legado.app.core.host.readingbasilica

/**
 * 大厅（basilica）纯数据模型（为什么这样做：把开间数与侧廊数折算成通览开阔度与是否
 * 局促的不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host
 * 子包互不 import）。
 */

/**
 * 大厅规格（不可变，外部只读）。
 *
 * @property naves 开间数，钳到 [1, 9]（判据①）。
 * @property aisles 侧廊数，钳到 [0, 8]（判据②）。
 */
data class BasilicaSpec(
    val naves: Int,
    val aisles: Int,
)

/**
 * 大厅状态快照（不可变，外部只读）。
 *
 * @property spec 当前规格；未设开间时开间数恒 1、侧廊恒 0（判据⑥ Empty 口径）。
 * @property spaciousness 开阔度归一值，按判据③折算并钳到 [0, 1]。
 * @property cramped 侧廊严格少于 2 时判为局促（判据④）。
 */
data class BasilicaState(
    val spec: BasilicaSpec,
    val spaciousness: Float,
    val cramped: Boolean,
)

/** 事件封闭集合：大厅发动作，开间 / 侧廊规则收口在 [ReadingbasilicaHost]。 */
sealed interface ReadingbasilicaEvent {

    /** 设开间数；越界钳到 [1, 9]，连续同开间同侧廊幂等（判据①⑤）。 */
    data class SetNaves(val n: Int) : ReadingbasilicaEvent

    /** 设侧廊数；越界钳到 [0, 8]，连续同侧廊同开间幂等（判据②⑤）。 */
    data class SetAisles(val k: Int) : ReadingbasilicaEvent

    /** 复位到未设开间态；累计统计不清零。 */
    data object Reset : ReadingbasilicaEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 局促 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadingbasilicaMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开间或侧廊越界被钳回区间。 */
    CLAMPED,

    /** 侧廊 < 2，判为局促。 */
    CRAMPED,

    /** 连续同开间同侧廊，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限输入进 Failed（本包字段均为 Int，该标记为结构对齐防御保留）。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cramped）/ Empty（未设开间）/ Failed。 */
enum class ReadingbasilicaStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
