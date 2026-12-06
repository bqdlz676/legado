package io.legado.app.core.host.shelfsele

/**
 * 月牙饰纯数据模型（为什么这样做：把月牙开口角与弧深折算成咬合节奏与是否失衡的
 * 不可变快照；适用条件：纯 JVM 调度层，不持有画布 / 平台类型，本包与其他 host 子包互不 import）。
 */

/**
 * 月牙饰规格（不可变，外部只读）。
 *
 * @property openingAngleDeg 开口角（度），钳到 [20, 180]（判据①）。
 * @property arcDepthMm 弧深（mm），钳到 [2, 40]（判据②）。
 */
data class SeleSpec(
    val openingAngleDeg: Int,
    val arcDepthMm: Float,
)

/**
 * 月牙饰状态快照（不可变，外部只读）。
 *
 * @property spec 当前月牙饰规格；未设开口角时角度恒 0、弧深恒 0f（判据⑥ Empty 口径）。
 * @property bite 咬合节奏归一值，钳到 [0, 1]（判据③）。
 * @property lopsided 开口角严格大于 140 度时判失衡（判据④）。
 */
data class SeleState(
    val spec: SeleSpec,
    val bite: Float,
    val lopsided: Boolean,
)

/** 事件封闭集合：月牙饰发动作，咬合规则收口在 [ShelseleHost]。 */
sealed interface ShelseleEvent {

    /** 设开口角；越界钳到 [20, 180]，连续同角同深幂等（判据①⑤）。 */
    data class SetAngle(val n: Int) : ShelseleEvent

    /** 设弧深；越界钳到 [2, 40]，连续同深同角幂等（判据②⑤）。 */
    data class SetDepth(val v: Float) : ShelseleEvent

    /** 复位到未设开口态；累计统计不清零。 */
    data object Reset : ShelseleEvent
}

/** 本包内收口标记：常规接受 / 越界钳制 / 失衡 / 同参幂等 / 空态拒入 / 非有限输入进 Failed。 */
enum class ShelseleMark {
    /** 常规接受并改了状态。 */
    PLAIN,

    /** 开口角或弧深越界被钳回。 */
    CLAMPED,

    /** 开口角落失衡闸门以内，判失衡。 */
    LOPSIDED,

    /** 连续同角同深，状态未改。 */
    IDEMPOTENT,

    /** 空态 / Failed 下被挡回的动作。 */
    REJECTED,

    /** 非有限浮点输入进 Failed。 */
    INVALID,
}

/** 宿主四态：Ready / Degraded（有 clamped / lopsided）/ Empty（未设开口角）/ Failed。 */
enum class ShelseleStage {
    Ready,
    Degraded,
    Empty,
    Failed,
}
