package io.legado.app.core.host.inkcochineal

/**
 * 胭脂虫墨纯数据模型（为什么这样做：把虫胶浓度与明矾比例折算成红艳度与是否沉淀的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有构件 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 胭脂虫墨规格（不可变，外部只读）。
 *
 * @property lacRatio 虫胶浓度（比值），钳到 [0, 1]（判据①）。
 * @property alumRatio 明矾比例（比值），钳到 [0, 0.6]（判据②）。
 */
data class CochinealSpec(
    val lacRatio: Float,
    val alumRatio: Float,
)

/**
 * 胭脂虫墨状态快照（不可变，外部只读）。
 *
 * @property spec 当前墨色规格；未设虫胶时虫胶恒 0、明矾恒 0（判据⑥ Empty 口径）。
 * @property vividness 红艳度归一值，按判据③折算并钳到 [0, 1]。
 * @property precipitated 明矾比例严格大于 0.35 时判为沉淀（判据④）。
 */
data class CochinealState(
    val spec: CochinealSpec,
    val vividness: Float,
    val precipitated: Boolean,
)

/** 事件封闭集合：胭脂虫墨侧发动作，虫胶 / 明矾规则收口在 [InkcochinealHost]。 */
sealed interface InkcochinealEvent {

    /** 设虫胶浓度（比值）；越界钳到 [0, 1]，连续同虫胶同明矾幂等（判据①⑤）。 */
    data class SetLac(val v: Float) : InkcochinealEvent

    /** 设明矾比例（比值）；越界钳到 [0, 0.6]，连续同明矾同虫胶幂等（判据②⑤）。 */
    data class SetAlum(val v: Float) : InkcochinealEvent

    /** 复位到未设虫胶态；累计统计不清零。 */
    data object Reset : InkcochinealEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 沉淀 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class InkcochinealMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 虫胶或明矾越界被钳回区间。 */
    CLAMPED,

    /** 明矾比例 > 0.35，判为沉淀。 */
    PRECIPITATED,

    /** 连续同虫胶同明矾，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / precipitated）/ Empty（未设虫胶）/ Failed。 */
enum class InkcochinealStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
