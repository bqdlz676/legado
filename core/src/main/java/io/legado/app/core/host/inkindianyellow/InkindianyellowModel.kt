package io.legado.app.core.host.inkindianyellow

/**
 * 印度黄墨纯数据模型（为什么这样做：把牛尿浓缩度与蒸发时长折算成亮黄澄澈度与是否结皮的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有书页 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 印度黄墨规格（不可变，外部只读）。
 *
 * @property concentrateRatio 浓缩度，钳到 [0, 1]（判据①）。
 * @property evaporateMinutes 蒸发时长（分钟），钳到 [0, 240]（判据②）。
 */
data class IndianyellowSpec(
    val concentrateRatio: Float,
    val evaporateMinutes: Int,
)

/**
 * 印度黄墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前黄墨规格；未设浓缩度时浓缩度恒 0、时长恒 0（判据⑥ Empty 口径）。
 * @property radiance 亮黄澄澈度归一值，按判据③折算并钳到 [0, 1]。
 * @property skinned 蒸发时长严格小于 60 分钟时判为结皮（判据④）。
 */
data class IndianyellowState(
    val spec: IndianyellowSpec,
    val radiance: Float,
    val skinned: Boolean,
)

/** 事件封闭集合：墨色侧发动作，浓缩度 / 时长规则收口在 [InkindianyellowHost]。 */
sealed interface InkindianyellowEvent {

    /** 设浓缩度；越界钳到 [0, 1]，连续同浓同时长幂等（判据①⑤）。 */
    data class SetConcentrate(val r: Float) : InkindianyellowEvent

    /** 设蒸发时长（分钟）；越界钳到 [0, 240]，连续同时长同浓幂等（判据②⑤）。 */
    data class SetMinutes(val m: Int) : InkindianyellowEvent

    /** 复位到未设浓缩态；累计统计不清零。 */
    data object Reset : InkindianyellowEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 结皮 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkindianyellowMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 浓缩度或时长越界被钳回区间。 */
    CLAMPED,

    /** 时长 < 60 分钟，判为结皮。 */
    SKINNED,

    /** 连续同浓同时长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / skinned）/ Empty（未设浓缩）/ Failed。 */
enum class InkindianyellowStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
