package io.legado.app.core.host.readinglectern

/**
 * 阅读诵经架纯数据模型（为什么这样做：把斜面角与页夹力折算成翻页省力度与是否夹伤的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 诵经架规格（不可变，外部只读）。
 *
 * @property slopeDeg 斜面角（度），钳到 [10, 60]（判据①）。
 * @property clipForceN 页夹力（N），钳到 [0, 8]（判据②）。
 */
data class LecternSpec(
    val slopeDeg: Float,
    val clipForceN: Float,
)

/**
 * 诵经架状态快照（不可变，外部只读）。
 *
 * @property spec 当前诵经架规格；未设斜面时倾角恒 0、夹力 0（判据⑥ Empty 口径）。
 * @property pageEase 翻页省力度归一值，钳到 [0, 1]（判据③）。
 * @property pinching 页夹力严格大于 6 时判为夹伤（判据④）。
 */
data class LecternState(
    val spec: LecternSpec,
    val pageEase: Float,
    val pinching: Boolean,
)

/** 事件封闭集合：诵经架发动作，架体规则收口在 [ReadinglecternHost]。 */
sealed interface ReadinglecternEvent {

    /** 设斜面角；越界钳到 [10, 60]，连续同倾角同夹力幂等（判据①⑤）。 */
    data class SetSlope(val a: Float) : ReadinglecternEvent

    /** 设页夹力；越界钳到 [0, 8]，连续同夹力同倾角幂等（判据②⑤）。 */
    data class SetClip(val f: Float) : ReadinglecternEvent

    /** 复位到未设斜面态；累计统计不清零。 */
    data object Reset : ReadinglecternEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 夹伤 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ReadinglecternMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 倾角或夹力越界被钳回。 */
    CLAMPED,

    /** 夹力超限，架体判夹伤。 */
    PINCHING,

    /** 连续同倾角同夹力，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / pinching）/ Empty（未设斜面）/ Failed。 */
enum class ReadinglecternStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
