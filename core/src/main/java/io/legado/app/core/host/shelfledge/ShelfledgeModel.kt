package io.legado.app.core.host.shelfledge

/**
 * 书架压条纯数据模型（为什么这样做：把层板前缘压条厚度与书宽折算成挡书率与塌边标志的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 压条规格（不可变，外部只读）。
 *
 * @property stripThickMm 压条厚度 mm，钳到 [0.5, 6]，越界计 clamped（判据①）。
 * @property bookWidthMm 书宽 mm，钳到 [80, 400]，越界计 clamped（判据②）。
 */
data class LedgeSpec(
    val stripThickMm: Float,
    val bookWidthMm: Float,
)

/**
 * 压条状态快照（不可变，外部只读）。
 *
 * @property spec 当前压条规格；未设压条时厚度 0、书宽 0（判据⑥ Empty 口径）。
 * @property holdRate 挡书率 = min(1, 压条厚 / 书宽 × 60)，钳到 [0, 1]（判据③）。
 * @property sags 挡书率 < 0.08 判为塌边（判据④）。
 */
data class LedgeState(
    val spec: LedgeSpec,
    val holdRate: Float,
    val sags: Boolean,
)

/** 事件封闭集合：书架侧发动作，挡书率与塌边规则收口在 [ShelfledgeHost]。 */
sealed interface ShelfledgeEvent {

    /** 上报压条厚度 mm；越界钳到 [0.5, 6]，连续同厚同宽幂等（判据①⑤）。 */
    data class SetStrip(val mm: Float) : ShelfledgeEvent

    /** 上报书宽 mm；越界钳到 [80, 400]，连续同宽同厚幂等（判据②⑤）。 */
    data class SetWidth(val mm: Float) : ShelfledgeEvent

    /** 复位到未设压条态；累计统计不清零。 */
    data object Reset : ShelfledgeEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 塌边 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfledgeMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 压条厚度或书宽越界被钳回。 */
    CLAMPED,

    /** 挡书率过低，塌边置位。 */
    SAG,

    /** 连续同厚同宽，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / sags）/ Empty（未设压条）/ Failed。 */
enum class ShelfledgeStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
