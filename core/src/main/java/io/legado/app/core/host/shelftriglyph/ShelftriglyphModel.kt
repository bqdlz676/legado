package io.legado.app.core.host.shelftriglyph

/**
 * 书架三陇板纯数据模型（为什么这样做：把陇槽数与槽深折算的节奏分隔、开裂判定收口成
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 三陇板规格（不可变，外部只读）。
 *
 * @property grooveCount 陇槽数，钳到 [1, 9]（判据①）。
 * @property grooveDepthMm 槽深（mm），钳到 [1, 16]（判据②）。
 */
data class TriglyphSpec(
    val grooveCount: Int,
    val grooveDepthMm: Float,
)

/**
 * 三陇板状态快照（不可变，外部只读）。
 *
 * @property spec 当前三陇板规格；未设陇槽时槽数取下限、槽深取下限（判据⑥ Empty）。
 * @property rhythm 节奏分隔归一值，钳到 [0, 1]（判据③）。
 * @property cracked 是否开裂；槽深 > 12 为 true（判据④）。
 */
data class TriglyphState(
    val spec: TriglyphSpec,
    val rhythm: Float,
    val cracked: Boolean,
)

/** 事件封闭集合：排版侧发动作，陇槽数 / 槽深钳制与开裂判定收口在 [ShelftriglyphHost]。 */
sealed interface ShelftriglyphEvent {

    /** 设陇槽数；钳到 [1, 9]，同槽同深幂等（判据①⑤）。 */
    data class SetGrooves(val n: Int) : ShelftriglyphEvent

    /** 设槽深（mm）；钳到 [1, 16]，同槽同深幂等（判据②⑤）。 */
    data class SetDepth(val d: Float) : ShelftriglyphEvent

    /** 复位到未设陇槽态；累计统计不清零。 */
    data object Reset : ShelftriglyphEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 开裂 / 同参幂等 / 拒入 / 非法输入进 Failed。 */
enum class ShelftriglyphMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 陇槽数或槽深越界被钳回。 */
    CLAMPED,

    /** 槽深越过开裂闸门。 */
    CRACKED,

    /** 连续同槽同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非法输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / cracked）/ Empty（未设陇槽）/ Failed。 */
enum class ShelftriglyphStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
