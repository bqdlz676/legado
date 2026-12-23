package io.legado.app.core.host.shelfvalance

/**
 * 书架挡帘纯数据模型（为什么这样做：把帘长与帘重折算成遮尘率与是否拖地的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 挡帘规格（不可变，外部只读）。
 *
 * @property curtainLengthMm 帘长（毫米），钳到 [50, 400]（判据①）。
 * @property curtainWeightG 帘重（克），钳到 [20, 600]（判据②）。
 */
data class ValanceSpec(
    val curtainLengthMm: Float,
    val curtainWeightG: Float,
)

/**
 * 挡帘状态快照（不可变，外部只读）。
 *
 * @property spec 当前挡帘规格；未设帘长时帘长恒 0、帘重 0（判据⑥ Empty 口径）。
 * @property dustShield 遮尘率，钳到 [0, 1]（判据③）。
 * @property dragging 帘长 > 350 且帘重 > 400 判为拖地（判据④）。
 */
data class ValanceState(
    val spec: ValanceSpec,
    val dustShield: Float,
    val dragging: Boolean,
)

/** 事件封闭集合：挡帘发动作，帘长 / 帘重规则收口在 [ShelfvalanceHost]。 */
sealed interface ShelfvalanceEvent {

    /** 设帘长；越界钳到 [50, 400]，连续同帘长同帘重幂等（判据①⑤）。 */
    data class SetLength(val l: Float) : ShelfvalanceEvent

    /** 设帘重；越界钳到 [20, 600]，连续同帘重同帘长幂等（判据②⑤）。 */
    data class SetWeight(val w: Float) : ShelfvalanceEvent

    /** 复位到未设帘长态；累计统计不清零。 */
    data object Reset : ShelfvalanceEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 拖地 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelfvalanceMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 帘长或帘重越界被钳回。 */
    CLAMPED,

    /** 帘长 > 350 且帘重 > 400，判为拖地。 */
    DRAGGING,

    /** 连续同帘长同帘重，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / dragging）/ Empty（未设帘长）/ Failed。 */
enum class ShelfvalanceStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
