package io.legado.app.core.host.shelfmitre

/**
 * 书架斜接角纯数据模型（为什么这样做：把斜接角与接缝长折算成拼合严密度与是否开裂的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 斜接角规格（不可变，外部只读）。
 *
 * @property mitreAngleDeg 斜接角（度），钳到 [30, 60]，越界计 clamped（判据①）。
 * @property jointLengthMm 接缝长（毫米），钳到 [20, 300]，越界计 clamped（判据②）。
 */
data class MitreSpec(
    val mitreAngleDeg: Float,
    val jointLengthMm: Float,
)

/**
 * 斜接角状态快照（不可变，外部只读）。
 *
 * @property spec 当前斜接角规格；未设斜接角时角度恒 0、接缝长恒 20（判据⑥ Empty 口径）。
 * @property tightness 拼合严密度 = min(1, (1 - |角-45|/15) × 0.7 + 接缝长/300 × 0.3)，钳到 [0, 1]（判据③）。
 * @property cracked 严密度 < 0.3 时为 true，计 cracked（判据④）。
 */
data class MitreState(
    val spec: MitreSpec,
    val tightness: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：排版侧发动作，斜接角 / 接缝长钳制与开裂判定规则收口在 [ShelfmitreHost]。 */
sealed interface ShelfmitreEvent {

    /** 设斜接角（度）；越界钳到 [30, 60]，连续同角同长幂等（判据①⑤）。 */
    data class SetAngle(val a: Float) : ShelfmitreEvent

    /** 设接缝长（毫米）；越界钳到 [20, 300]，连续同角同长幂等（判据②⑤）。 */
    data class SetLength(val l: Float) : ShelfmitreEvent

    /** 复位到未设斜接角态；累计统计不清零。 */
    data object Reset : ShelfmitreEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开裂 / 重复幂等 / 空态或 Failed 拒入 / 非有限输入进 Failed。 */
enum class ShelfmitreMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 斜接角或接缝长越界被钳回区间。 */
    CLAMPED,

    /** 严密度低于闸门，拼缝开裂。 */
    CRACKED,

    /** 连续同角同长，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设斜接角）/ Failed。 */
enum class ShelfmitreStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
