package io.legado.app.core.host.inkmiltos

/**
 * 红赭纯数据模型（为什么这样做：把赤铁矿含铁量与煅烧时长折算成砖红沉稳度与是否发暗的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 红赭规格（不可变，外部只读）。
 *
 * @property hematiteRatio 赤铁矿含铁量比例，钳到 [0, 1]（判据①）。
 * @property calcineMinutes 煅烧时长（分钟），钳到 [0, 180]（判据②）。
 */
data class MiltosSpec(
    val hematiteRatio: Float,
    val calcineMinutes: Int,
)

/**
 * 红赭状态快照（不可变，外部只读）。
 *
 * @property spec 当前红赭规格；未设含铁量时比例恒 0、时长恒 0（判据⑥ Empty 口径）。
 * @property brickRed 砖红沉稳度，钳到 [0, 1]（判据③）。
 * @property dimmed 煅烧时长 > 140 分钟判为发暗（判据④）。
 */
data class MiltosState(
    val spec: MiltosSpec,
    val brickRed: Float,
    val dimmed: Boolean,
)

/** 事件封闭集合：红赭发动作，含铁量 / 煅烧时长规则收口在 [InkmiltosHost]。 */
sealed interface InkmiltosEvent {

    /** 设含铁量比例；越界钳到 [0, 1]，连续同比例同时长幂等（判据①⑤）。 */
    data class SetHematite(val v: Float) : InkmiltosEvent

    /** 设煅烧时长；越界钳到 [0, 180]，连续同时长同比例幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkmiltosEvent

    /** 复位到未设含铁量态；累计统计不清零。 */
    data object Reset : InkmiltosEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 发暗 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkmiltosMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 含铁量或时长越界被钳回区间。 */
    CLAMPED,

    /** 煅烧时长 > 140 分钟，判为发暗。 */
    DIMMED,

    /** 连续同比例同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dimmed）/ Empty（未设含铁量）/ Failed。 */
enum class InkmiltosStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
